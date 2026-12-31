package com.tareas.diarias.sync

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.tareas.diarias.data.CompletionEntity
import com.tareas.diarias.data.FirebaseConfig
import com.tareas.diarias.data.ListEntity
import com.tareas.diarias.data.ListItemEntity
import com.tareas.diarias.data.ListKind
import com.tareas.diarias.data.MemberEntity
import com.tareas.diarias.data.Prefs
import com.tareas.diarias.data.TareasDao
import com.tareas.diarias.data.TaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

sealed interface SyncStatus {
    data object NotConfigured : SyncStatus
    data object NoGroup : SyncStatus
    data object Connecting : SyncStatus
    data object Online : SyncStatus
    data object Offline : SyncStatus
    data class Error(val message: String) : SyncStatus
}

/**
 * Sincroniza los datos del grupo con Firestore:
 *  groups/{grupo}/members|tasks|completions/{id}  y  groups/{grupo}/meta/info
 * Cada registro lleva updatedAt; gana el más reciente. Los borrados son lógicos (deleted = true).
 * Firestore guarda en el teléfono lo pendiente y lo sube cuando vuelve la conexión.
 */
class SyncManager(
    private val context: Context,
    private val dao: TareasDao,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    private val onRemoteChange: () -> Unit,
) {
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.NotConfigured)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private var firestore: FirebaseFirestore? = null
    private var activeGroup: String? = null
    private val regs = mutableListOf<ListenerRegistration>()
    private var job: Job? = null
    private val pushLock = Mutex()
    private val applyLock = Mutex()

    @Synchronized
    fun restart() {
        job?.cancel()
        regs.forEach { it.remove() }
        regs.clear()
        firestore = null
        activeGroup = null

        val cfg = prefs.config.value
        val gid = prefs.groupId.value
        if (cfg == null) {
            _status.value = SyncStatus.NotConfigured; return
        }
        if (gid == null) {
            _status.value = SyncStatus.NoGroup; return
        }
        _status.value = SyncStatus.Connecting
        job = scope.launch {
            try {
                val app = firebaseApp(cfg)
                val auth = FirebaseAuth.getInstance(app)
                if (auth.currentUser == null) auth.signInAnonymously().await()
                val fs = FirebaseFirestore.getInstance(app)
                synchronized(this@SyncManager) {
                    firestore = fs
                    activeGroup = gid
                    listen(fs, gid)
                }
                _status.value = SyncStatus.Online
                pushDirty()
            } catch (e: Exception) {
                _status.value = SyncStatus.Error(describe(e))
            }
        }
    }

    private fun firebaseApp(cfg: FirebaseConfig): FirebaseApp {
        val name = "tareas"
        FirebaseApp.getApps(context).firstOrNull { it.name == name }?.let { existing ->
            val o = existing.options
            if (o.projectId == cfg.projectId && o.applicationId == cfg.appId && o.apiKey == cfg.apiKey) return existing
            existing.delete()
        }
        val options = FirebaseOptions.Builder()
            .setProjectId(cfg.projectId)
            .setApplicationId(cfg.appId)
            .setApiKey(cfg.apiKey)
            .build()
        return FirebaseApp.initializeApp(context, options, name)
    }

    private fun describe(e: Exception): String {
        val msg = e.message ?: e.javaClass.simpleName
        return when {
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Firebase rechazó el acceso. Revisá que las reglas de Firestore estén publicadas."
            msg.contains("ADMIN_ONLY_OPERATION") || msg.contains("OPERATION_NOT_ALLOWED") || msg.contains("restricted to administrators") ->
                "Falta activar el acceso Anónimo en Firebase (Authentication → Método de acceso)."
            msg.contains("API key", ignoreCase = true) || msg.contains("API_KEY") ->
                "La clave de Firebase no es válida. Volvé a cargar el google-services.json."
            msg.contains("network", ignoreCase = true) ->
                "Sin conexión. Se va a reintentar al abrir la app."
            msg.contains("NOT_FOUND") || msg.contains("does not exist") ->
                "La base Firestore no está creada en el proyecto de Firebase."
            else -> msg
        }
    }

    // ------------------------------------------------------------------ Bajada

    private fun listen(fs: FirebaseFirestore, gid: String) {
        val root = fs.collection("groups").document(gid)
        regs += root.collection("members").addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            handle(snap, err) { docs -> docs.forEach { applyMember(gid, it) } }
        }
        regs += root.collection("tasks").addSnapshotListener { snap, err ->
            handle(snap, err) { docs -> docs.forEach { applyTask(gid, it) } }
        }
        regs += root.collection("completions").addSnapshotListener { snap, err ->
            handle(snap, err) { docs -> docs.forEach { applyCompletion(gid, it) } }
        }
        regs += root.collection("lists").addSnapshotListener { snap, err ->
            handle(snap, err) { docs -> docs.forEach { applyList(gid, it) } }
        }
        regs += root.collection("items").addSnapshotListener { snap, err ->
            handle(snap, err) { docs -> docs.forEach { applyItem(gid, it) } }
        }
        regs += root.collection("meta").document("info").addSnapshotListener { snap, err ->
            if (err == null && snap != null && snap.exists()) {
                val name = snap.getString("name")
                if (!name.isNullOrBlank() && prefs.groupId.value == gid && !prefs.metaDirty) prefs.setGroupName(name)
            }
        }
    }

    private fun handle(
        snap: QuerySnapshot?,
        err: FirebaseFirestoreException?,
        block: suspend (List<DocumentSnapshot>) -> Unit,
    ) {
        if (err != null) {
            _status.value = SyncStatus.Error(describe(err))
            return
        }
        if (snap == null) return
        _status.value = if (snap.metadata.isFromCache) SyncStatus.Offline else SyncStatus.Online
        val docs = snap.documentChanges
            .filter { it.type != DocumentChange.Type.REMOVED }
            .map { it.document }
        if (docs.isEmpty()) return
        scope.launch {
            applyLock.withLock { block(docs) }
            onRemoteChange()
        }
    }

    private suspend fun applyTask(gid: String, d: DocumentSnapshot) {
        val remote = d.toTask(gid) ?: return
        val local = dao.task(remote.id)
        if (local == null || remote.updatedAt > local.updatedAt) dao.upsertTask(remote)
    }

    private suspend fun applyCompletion(gid: String, d: DocumentSnapshot) {
        val remote = d.toCompletion(gid) ?: return
        val local = dao.completion(remote.id)
        if (local == null || remote.updatedAt > local.updatedAt) dao.upsertCompletion(remote)
    }

    private suspend fun applyList(gid: String, d: DocumentSnapshot) {
        val remote = d.toList(gid) ?: return
        val local = dao.list(remote.id)
        if (local == null || remote.updatedAt > local.updatedAt) dao.upsertList(remote)
    }

    private suspend fun applyItem(gid: String, d: DocumentSnapshot) {
        val remote = d.toItem(gid) ?: return
        val local = dao.item(remote.id)
        if (local == null || remote.updatedAt > local.updatedAt) dao.upsertItem(remote)
    }

    private suspend fun applyMember(gid: String, d: DocumentSnapshot) {
        val remote = d.toMember(gid) ?: return
        val local = dao.member(remote.id)
        if (local == null || remote.updatedAt > local.updatedAt) dao.upsertMember(remote)
    }

    // ------------------------------------------------------------------ Subida

    fun requestPush() {
        scope.launch { pushDirty() }
    }

    private suspend fun pushDirty() = pushLock.withLock {
        val (fs, gid) = synchronized(this) { firestore to activeGroup }
        if (fs == null || gid == null) return@withLock
        val root = fs.collection("groups").document(gid)
        val onFail: (Exception) -> Unit = { e -> _status.value = SyncStatus.Error(describe(e)) }

        for (m in dao.dirtyMembers(gid)) {
            root.collection("members").document(m.id).set(m.toMap()).addOnFailureListener(onFail)
            dao.cleanMember(m.id, m.updatedAt)
        }
        for (t in dao.dirtyTasks(gid)) {
            root.collection("tasks").document(t.id).set(t.toMap()).addOnFailureListener(onFail)
            dao.cleanTask(t.id, t.updatedAt)
        }
        for (c in dao.dirtyCompletions(gid)) {
            root.collection("completions").document(c.id).set(c.toMap()).addOnFailureListener(onFail)
            dao.cleanCompletion(c.id, c.updatedAt)
        }
        for (l in dao.dirtyLists(gid)) {
            root.collection("lists").document(l.id).set(l.toMap()).addOnFailureListener(onFail)
            dao.cleanList(l.id, l.updatedAt)
        }
        for (i in dao.dirtyItems(gid)) {
            root.collection("items").document(i.id).set(i.toMap()).addOnFailureListener(onFail)
            dao.cleanItem(i.id, i.updatedAt)
        }
        if (prefs.metaDirty && prefs.groupId.value == gid) {
            root.collection("meta").document("info")
                .set(mapOf("name" to prefs.groupName.value, "updatedAt" to System.currentTimeMillis()))
                .addOnFailureListener(onFail)
            prefs.metaDirty = false
        }
    }
}

// ---------------------------------------------------------------------- Conversión

private fun TaskEntity.toMap(): Map<String, Any?> = mapOf(
    "title" to title,
    "notes" to notes,
    "color" to color,
    "assigneeId" to assigneeId,
    "repeat" to repeat,
    "interval" to interval,
    "weekDays" to weekDays,
    "monthDay" to monthDay,
    "startDate" to startDate,
    "endDate" to endDate,
    "timeMinutes" to timeMinutes,
    "remind" to remind,
    "createdBy" to createdBy,
    "createdAt" to createdAt,
    "updatedAt" to updatedAt,
    "deleted" to deleted,
)

private fun DocumentSnapshot.int(key: String, def: Int = 0): Int = getLong(key)?.toInt() ?: def

private fun DocumentSnapshot.toTask(gid: String): TaskEntity? {
    val title = getString("title") ?: return null
    return TaskEntity(
        id = id,
        title = title,
        notes = getString("notes") ?: "",
        color = int("color"),
        assigneeId = getString("assigneeId"),
        groupId = gid,
        repeat = getString("repeat") ?: "DAILY",
        interval = int("interval", 1),
        weekDays = int("weekDays"),
        monthDay = int("monthDay", 1),
        startDate = getLong("startDate") ?: return null,
        endDate = getLong("endDate"),
        timeMinutes = getLong("timeMinutes")?.toInt(),
        remind = getBoolean("remind") ?: false,
        createdBy = getString("createdBy") ?: "",
        createdAt = getLong("createdAt") ?: 0L,
        updatedAt = getLong("updatedAt") ?: 0L,
        deleted = getBoolean("deleted") ?: false,
        dirty = false,
    )
}

private fun CompletionEntity.toMap(): Map<String, Any?> = mapOf(
    "taskId" to taskId,
    "date" to date,
    "done" to done,
    "doneAt" to doneAt,
    "doneBy" to doneBy,
    "updatedAt" to updatedAt,
)

private fun DocumentSnapshot.toCompletion(gid: String): CompletionEntity? {
    val taskId = getString("taskId") ?: return null
    val date = getLong("date") ?: return null
    return CompletionEntity(
    id = id,
    taskId = taskId,
    date = date,
    done = getBoolean("done") ?: false,
    doneAt = getLong("doneAt") ?: 0L,
    doneBy = getString("doneBy") ?: "",
    groupId = gid,
    updatedAt = getLong("updatedAt") ?: 0L,
    dirty = false,
)
}

private fun MemberEntity.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "color" to color,
    "deviceId" to deviceId,
    "updatedAt" to updatedAt,
    "deleted" to deleted,
)

private fun DocumentSnapshot.toMember(gid: String): MemberEntity? {
    val name = getString("name") ?: return null
    return MemberEntity(
    id = id,
    groupId = gid,
    name = name,
    color = int("color"),
    deviceId = getString("deviceId"),
    updatedAt = getLong("updatedAt") ?: 0L,
    deleted = getBoolean("deleted") ?: false,
    dirty = false,
)
}

private fun ListEntity.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "color" to color,
    "kind" to kind,
    "people" to people,
    "createdBy" to createdBy,
    "createdAt" to createdAt,
    "updatedAt" to updatedAt,
    "deleted" to deleted,
)

private fun DocumentSnapshot.toList(gid: String): ListEntity? {
    val name = getString("name") ?: return null
    return ListEntity(
        id = id,
        name = name,
        color = int("color"),
        kind = getString("kind") ?: ListKind.ITEMS,
        people = int("people", 1),
        groupId = gid,
        createdBy = getString("createdBy") ?: "",
        createdAt = getLong("createdAt") ?: 0L,
        updatedAt = getLong("updatedAt") ?: 0L,
        deleted = getBoolean("deleted") ?: false,
        dirty = false,
    )
}

private fun ListItemEntity.toMap(): Map<String, Any?> = mapOf(
    "listId" to listId,
    "text" to text,
    "amount" to amount,
    "paidBy" to paidBy,
    "checked" to checked,
    "position" to position,
    "checkedBy" to checkedBy,
    "updatedAt" to updatedAt,
    "deleted" to deleted,
)

private fun DocumentSnapshot.toItem(gid: String): ListItemEntity? {
    val listId = getString("listId") ?: return null
    val text = getString("text") ?: return null
    return ListItemEntity(
        id = id,
        listId = listId,
        text = text,
        amount = getDouble("amount"),
        paidBy = getString("paidBy") ?: "",
        checked = getBoolean("checked") ?: false,
        position = getLong("position") ?: 0L,
        checkedBy = getString("checkedBy") ?: "",
        groupId = gid,
        updatedAt = getLong("updatedAt") ?: 0L,
        deleted = getBoolean("deleted") ?: false,
        dirty = false,
    )
}
