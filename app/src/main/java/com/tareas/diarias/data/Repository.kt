package com.tareas.diarias.data

import com.tareas.diarias.sync.SyncManager
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.util.UUID

class Repository(
    private val dao: TareasDao,
    val prefs: Prefs,
    private val sync: SyncManager,
    private val onLocalChange: () -> Unit,
) {
    fun tasks(): Flow<List<TaskEntity>> = dao.tasks()
    fun taskFlow(id: String): Flow<TaskEntity?> = dao.taskFlow(id)
    fun members(groupId: String): Flow<List<MemberEntity>> = dao.members(groupId)
    fun completionsBetween(from: Long, to: Long): Flow<List<CompletionEntity>> = dao.completionsBetween(from, to)

    suspend fun task(id: String) = dao.task(id)
    suspend fun member(id: String) = dao.member(id)

    private fun changed() {
        sync.requestPush()
        onLocalChange()
    }

    private suspend fun myDisplayName(): String {
        val mid = prefs.myMemberId.value
        if (mid != null) dao.member(mid)?.let { return it.name }
        return prefs.myName
    }

    // ------------------------------------------------------------------ Tareas

    /** Guarda la tarea. Si tiene integrante asignado va al grupo; si no, queda privada en este teléfono. */
    suspend fun saveTask(task: TaskEntity) {
        val now = System.currentTimeMillis()
        val gid = prefs.groupId.value
        val newGroup = if (task.assigneeId != null && gid != null) gid else null
        val existing = dao.task(task.id)
        if (existing != null && existing.groupId != null && newGroup == null) {
            // Pasa de compartida a privada: se borra del grupo y se crea una copia privada.
            dao.upsertTask(existing.copy(deleted = true, updatedAt = now, dirty = true))
            dao.upsertTask(
                task.copy(id = UUID.randomUUID().toString(), assigneeId = null, groupId = null, updatedAt = now, dirty = false),
            )
        } else {
            dao.upsertTask(
                task.copy(
                    assigneeId = if (newGroup == null) null else task.assigneeId,
                    groupId = newGroup,
                    createdBy = task.createdBy.ifBlank { myDisplayName() },
                    updatedAt = now,
                    dirty = newGroup != null,
                ),
            )
        }
        changed()
    }

    suspend fun deleteTask(id: String) {
        val t = dao.task(id) ?: return
        dao.upsertTask(t.copy(deleted = true, updatedAt = System.currentTimeMillis(), dirty = t.groupId != null))
        changed()
    }

    /** Marca o desmarca la tarea en ese día. */
    suspend fun toggle(task: TaskEntity, date: Long) {
        val id = CompletionEntity.idFor(task.id, date)
        val current = dao.completion(id)
        val done = !(current?.done ?: false)
        setDone(task, date, done)
    }

    suspend fun setDone(task: TaskEntity, date: Long, done: Boolean) {
        val now = System.currentTimeMillis()
        dao.upsertCompletion(
            CompletionEntity(
                id = CompletionEntity.idFor(task.id, date),
                taskId = task.id,
                date = date,
                done = done,
                doneAt = if (done) now else 0L,
                doneBy = if (done) myDisplayName() else "",
                groupId = task.groupId,
                updatedAt = now,
                dirty = task.groupId != null,
            ),
        )
        changed()
    }

    // ------------------------------------------------------------------ Grupo

    private fun newGroupId(): String {
        val bytes = ByteArray(18)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun createGroup(groupName: String, myName: String) {
        prefs.groupId.value?.let { leaveGroupData(it) }
        val gid = newGroupId()
        prefs.setGroup(gid, groupName.trim().ifBlank { "Mi grupo" })
        prefs.metaDirty = true
        val me = MemberEntity(
            id = UUID.randomUUID().toString(),
            groupId = gid,
            name = myName.trim().ifBlank { "Yo" },
            color = 0,
            deviceId = prefs.deviceId,
            dirty = true,
        )
        dao.upsertMember(me)
        prefs.setMyMemberId(me.id)
        prefs.myName = me.name
        sync.restart()
        onLocalChange()
    }

    /** Entra al grupo del código. Después hay que elegir quién soy ([claimMember] o [joinAsNew]). */
    suspend fun joinGroup(code: LinkCode) {
        val current = prefs.groupId.value
        if (current != null && current != code.groupId) leaveGroupData(current)
        prefs.setConfig(code.config)
        prefs.setGroup(code.groupId, code.groupName)
        if (current != code.groupId) prefs.setMyMemberId(null)
        sync.restart()
    }

    suspend fun claimMember(memberId: String) {
        val m = dao.member(memberId) ?: return
        dao.upsertMember(m.copy(deviceId = prefs.deviceId, updatedAt = System.currentTimeMillis(), dirty = true))
        prefs.setMyMemberId(m.id)
        prefs.myName = m.name
        changed()
    }

    suspend fun joinAsNew(name: String, color: Int) {
        val gid = prefs.groupId.value ?: return
        val me = MemberEntity(UUID.randomUUID().toString(), gid, name.trim(), color, prefs.deviceId, dirty = true)
        dao.upsertMember(me)
        prefs.setMyMemberId(me.id)
        prefs.myName = me.name
        changed()
    }

    suspend fun addMember(name: String, color: Int) {
        val gid = prefs.groupId.value ?: return
        dao.upsertMember(MemberEntity(UUID.randomUUID().toString(), gid, name.trim(), color, null, dirty = true))
        changed()
    }

    suspend fun updateMember(id: String, name: String, color: Int) {
        val m = dao.member(id) ?: return
        dao.upsertMember(m.copy(name = name.trim(), color = color, updatedAt = System.currentTimeMillis(), dirty = true))
        if (id == prefs.myMemberId.value) prefs.myName = name.trim()
        changed()
    }

    /** Borra el integrante y sus tareas. */
    suspend fun deleteMember(id: String) {
        val m = dao.member(id) ?: return
        val now = System.currentTimeMillis()
        dao.upsertMember(m.copy(deleted = true, updatedAt = now, dirty = true))
        for (t in dao.tasksOf(id)) dao.upsertTask(t.copy(deleted = true, updatedAt = now, dirty = true))
        if (id == prefs.myMemberId.value) prefs.setMyMemberId(null)
        changed()
    }

    suspend fun renameGroup(name: String) {
        prefs.setGroupName(name.trim())
        prefs.metaDirty = true
        changed()
    }

    /** Sale del grupo: borra de este teléfono las tareas compartidas (las privadas quedan). */
    suspend fun leaveGroup() {
        val gid = prefs.groupId.value ?: return
        leaveGroupData(gid)
        prefs.setGroup(null, "")
        prefs.setMyMemberId(null)
        prefs.metaDirty = false
        sync.restart()
        onLocalChange()
    }

    private suspend fun leaveGroupData(gid: String) {
        dao.deleteGroupTasks(gid)
        dao.deleteGroupCompletions(gid)
        dao.deleteGroupMembers(gid)
        dao.deleteGroupLists(gid)
        dao.deleteGroupItems(gid)
    }

    // ------------------------------------------------------------------ Listas

    fun lists(): Flow<List<ListEntity>> = dao.lists()
    fun listFlow(id: String): Flow<ListEntity?> = dao.listFlow(id)
    fun items(listId: String): Flow<List<ListItemEntity>> = dao.items(listId)
    fun allItems(): Flow<List<ListItemEntity>> = dao.allItems()

    suspend fun createList(name: String, color: Int, shared: Boolean, kind: String = ListKind.ITEMS): String {
        val gid = if (shared) prefs.groupId.value else null
        val l = ListEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            color = color,
            kind = kind,
            people = if (kind == ListKind.EXPENSES) 2 else 1,
            groupId = gid,
            createdBy = myDisplayName(),
            dirty = gid != null,
        )
        dao.upsertList(l)
        changed()
        return l.id
    }

    /** Cambia nombre/color; si [share] es true y era privada, pasa a compartirse con el grupo. */
    suspend fun updateList(id: String, name: String, color: Int, share: Boolean) {
        val l = dao.list(id) ?: return
        val now = System.currentTimeMillis()
        val gid = prefs.groupId.value
        val newGroup = if (l.groupId == null && share && gid != null) gid else l.groupId
        dao.upsertList(l.copy(name = name.trim(), color = color, groupId = newGroup, updatedAt = now, dirty = newGroup != null))
        if (l.groupId == null && newGroup != null) {
            dao.upsertItems(dao.itemsNow(id).map { it.copy(groupId = newGroup, updatedAt = now, dirty = true) })
        }
        changed()
    }

    suspend fun deleteList(id: String) {
        val l = dao.list(id) ?: return
        val now = System.currentTimeMillis()
        val shared = l.groupId != null
        dao.upsertList(l.copy(deleted = true, updatedAt = now, dirty = shared))
        dao.upsertItems(dao.itemsNow(id).map { it.copy(deleted = true, updatedAt = now, dirty = shared) })
        changed()
    }

    /**
     * Agrega uno o varios renglones (si el texto tiene varias líneas, una por renglón).
     * En listas de gastos, un número al final de la línea se toma como importe ("Carne 25.000").
     */
    suspend fun addItems(listId: String, text: String, amount: Double? = null, paidBy: String = "") {
        val l = dao.list(listId) ?: return
        val lines = text.lines().map { it.trim().trimStart('-', '•', '*', '☐', '☑', '✓').trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return
        val expenses = l.kind == ListKind.EXPENSES
        val now = System.currentTimeMillis()
        dao.upsertItems(
            lines.mapIndexed { i, raw ->
                val (t, a) = when {
                    !expenses -> raw to null
                    lines.size == 1 && amount != null -> raw to amount
                    else -> splitConceptAmount(raw)
                }
                ListItemEntity(
                    id = UUID.randomUUID().toString(),
                    listId = listId,
                    text = t,
                    amount = a,
                    paidBy = if (expenses) paidBy.trim() else "",
                    position = now + i,
                    groupId = l.groupId,
                    updatedAt = now,
                    dirty = l.groupId != null,
                )
            },
        )
        if (expenses) ensurePeopleCoverPayers(listId)
        changed()
    }

    /** Si hay más personas que pagaron que comensales, sube la cantidad de comensales. */
    private suspend fun ensurePeopleCoverPayers(listId: String) {
        val l = dao.list(listId) ?: return
        val payers = dao.itemsNow(listId).map { it.paidBy.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }.size
        if (payers > l.people) {
            dao.upsertList(l.copy(people = payers, updatedAt = System.currentTimeMillis(), dirty = l.groupId != null))
        }
    }

    /** Nombre sugerido para "pagó" (el mío en el grupo, o el que usé antes). */
    suspend fun defaultPayer(): String = myDisplayName().ifBlank { "Yo" }

    suspend fun toggleItem(id: String) {
        val i = dao.item(id) ?: return
        val checked = !i.checked
        dao.upsertItem(
            i.copy(
                checked = checked,
                checkedBy = if (checked) myDisplayName() else "",
                updatedAt = System.currentTimeMillis(),
                dirty = i.groupId != null,
            ),
        )
        changed()
    }

    suspend fun editItem(id: String, text: String, amount: Double? = null, paidBy: String? = null) {
        val i = dao.item(id) ?: return
        dao.upsertItem(
            i.copy(
                text = text.trim(),
                amount = amount ?: i.amount,
                paidBy = paidBy?.trim() ?: i.paidBy,
                updatedAt = System.currentTimeMillis(),
                dirty = i.groupId != null,
            ),
        )
        if (paidBy != null) ensurePeopleCoverPayers(i.listId)
        changed()
    }

    /** Cantidad de comensales de una lista de gastos. */
    suspend fun setPeople(listId: String, people: Int) {
        val l = dao.list(listId) ?: return
        val n = people.coerceIn(1, 999)
        if (n == l.people) return
        dao.upsertList(l.copy(people = n, updatedAt = System.currentTimeMillis(), dirty = l.groupId != null))
        changed()
    }

    suspend fun deleteItem(id: String) {
        val i = dao.item(id) ?: return
        dao.upsertItem(i.copy(deleted = true, updatedAt = System.currentTimeMillis(), dirty = i.groupId != null))
        changed()
    }

    /** Desmarca todo (para reusar la lista, por ejemplo la de la valija). */
    suspend fun uncheckAll(listId: String) {
        val now = System.currentTimeMillis()
        dao.upsertItems(
            dao.itemsNow(listId).filter { it.checked }
                .map { it.copy(checked = false, checkedBy = "", updatedAt = now, dirty = it.groupId != null) },
        )
        changed()
    }

    /** Borra los renglones tachados. */
    suspend fun clearChecked(listId: String) {
        val now = System.currentTimeMillis()
        dao.upsertItems(
            dao.itemsNow(listId).filter { it.checked }
                .map { it.copy(deleted = true, updatedAt = now, dirty = it.groupId != null) },
        )
        changed()
    }

    fun linkCode(): LinkCode? {
        val cfg = prefs.config.value ?: return null
        val gid = prefs.groupId.value ?: return null
        return LinkCode(cfg, gid, prefs.groupName.value)
    }
}
