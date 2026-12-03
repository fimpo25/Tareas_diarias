package com.tareas.diarias.ui.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.MemberEntity
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.dayStats
import com.tareas.diarias.data.percent
import com.tareas.diarias.data.streak
import com.tareas.diarias.data.today
import com.tareas.diarias.sync.SyncStatus
import com.tareas.diarias.ui.Avatar
import com.tareas.diarias.ui.ColorPicker
import com.tareas.diarias.ui.ConfirmDialog
import com.tareas.diarias.ui.DayBars
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.TextInputDialog
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.rememberMembers
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch

@Composable
fun TeamScreen(
    onOpenMember: (String) -> Unit,
    onShare: () -> Unit,
    onJoin: () -> Unit,
    onSyncSetup: () -> Unit,
) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val groupName by c.prefs.groupName.collectAsStateWithLifecycle()
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()
    val config by c.prefs.config.collectAsStateWithLifecycle()
    val status by c.sync.status.collectAsStateWithLifecycle()
    val members = rememberMembers(c)

    var menu by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (groupId != null) groupName.ifBlank { "Equipo" } else "Equipo") },
                actions = {
                    if (groupId != null) {
                        SyncIcon(status)
                        IconButton(onClick = onShare) { Icon(Icons.Default.QrCode2, "Vincular otro teléfono") }
                    }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Más") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (groupId != null) {
                            DropdownMenuItem(text = { Text("Renombrar grupo") }, onClick = { menu = false; showRename = true })
                            DropdownMenuItem(text = { Text("Vincular otro teléfono") }, onClick = { menu = false; onShare() })
                        }
                        DropdownMenuItem(text = { Text("Servidor de sincronización") }, onClick = { menu = false; onSyncSetup() })
                        if (groupId != null) {
                            DropdownMenuItem(
                                text = { Text("Salir del grupo", color = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmLeave = true },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (groupId != null && myId != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    icon = { Icon(Icons.Default.PersonAdd, null) },
                    text = { Text("Integrante") },
                )
            }
        },
    ) { padding ->
        when {
            groupId == null -> NoGroup(
                Modifier.padding(padding),
                hasConfig = config != null,
                onCreate = { if (config == null) onSyncSetup() else showCreate = true },
                onJoin = onJoin,
            )
            myId == null -> WhoAreYou(Modifier.padding(padding), groupName, members, status)
            else -> GroupView(Modifier.padding(padding), members, myId, status, onOpenMember, onShare)
        }
    }

    if (showCreate) {
        CreateGroupDialog(
            initialMyName = c.prefs.myName,
            onDismiss = { showCreate = false },
        ) { name, me ->
            showCreate = false
            scope.launch { c.repo.createGroup(name, me) }
        }
    }
    if (showAdd) {
        MemberDialog(
            title = "Nuevo integrante",
            initialName = "",
            initialColor = members.size,
            onDismiss = { showAdd = false },
        ) { name, color ->
            showAdd = false
            scope.launch { c.repo.addMember(name, color) }
        }
    }
    if (showRename) {
        TextInputDialog("Nombre del grupo", groupName, "Nombre", onDismiss = { showRename = false }) {
            showRename = false
            scope.launch { c.repo.renameGroup(it) }
        }
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = "Salir del grupo",
            text = "Se borran de este teléfono las tareas compartidas (en los demás teléfonos siguen). Tus tareas privadas quedan.",
            confirm = "Salir",
            onDismiss = { confirmLeave = false },
        ) {
            confirmLeave = false
            scope.launch { c.repo.leaveGroup() }
        }
    }
}

@Composable
fun SyncIcon(status: SyncStatus) {
    val (icon, desc) = when (status) {
        SyncStatus.Online -> Icons.Default.CloudDone to "Sincronizado"
        SyncStatus.Offline -> Icons.Default.CloudOff to "Sin conexión: se sube al volver"
        SyncStatus.Connecting -> Icons.Default.CloudSync to "Conectando…"
        is SyncStatus.Error -> Icons.Default.ErrorOutline to status.message
        else -> Icons.Default.CloudOff to "Sin sincronización"
    }
    Icon(
        icon, desc,
        tint = if (status is SyncStatus.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun StatusBanner(status: SyncStatus) {
    val text = when (status) {
        is SyncStatus.Error -> status.message
        SyncStatus.Offline -> "Sin conexión. Los cambios se guardan y se suben cuando vuelva internet."
        else -> return
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (status is SyncStatus.Error) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun NoGroup(modifier: Modifier, hasConfig: Boolean, onCreate: () -> Unit, onJoin: () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Groups, null, modifier = Modifier.size(40.dp))
                Text("Tareas en equipo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Vinculá otros teléfonos para asignarles tareas a los integrantes y ver cómo las van cumpliendo día a día.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) { Text("Crear un grupo") }
        OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth()) { Text("Unirme con un código o QR") }
        Text(
            if (hasConfig) "El que crea el grupo después muestra un QR para que los demás se sumen."
            else "Para crear un grupo hay que configurar una vez el servidor gratuito (Firebase). " +
                "Para unirse a un grupo existente no hace falta: alcanza con el QR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WhoAreYou(modifier: Modifier, groupName: String, members: List<MemberEntity>, status: SyncStatus) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf(c.prefs.myName) }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("¿Quién sos en «$groupName»?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        item { StatusBanner(status) }
        if (members.isEmpty() && status !is SyncStatus.Error) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Descargando el grupo…")
                }
            }
        }
        if (members.isNotEmpty()) {
            item { SectionTitle("Elegí tu nombre") }
            items(members, key = { it.id }) { m ->
                Card(
                    onClick = { scope.launch { c.repo.claimMember(m.id) } },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(m.name, m.color)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleMedium)
                            if (m.deviceId != null && m.deviceId != c.prefs.deviceId) {
                                Text(
                                    "Ya tiene un teléfono vinculado",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("O sumate como integrante nuevo") }
        item {
            OutlinedTextField(newName, { newName = it }, label = { Text("Tu nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        item {
            Button(
                onClick = { scope.launch { c.repo.joinAsNew(newName, members.size) } },
                enabled = newName.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Sumarme") }
        }
    }
}

@Composable
private fun GroupView(
    modifier: Modifier,
    members: List<MemberEntity>,
    myId: String?,
    status: SyncStatus,
    onOpenMember: (String) -> Unit,
    onShare: () -> Unit,
) {
    val c = rememberContainer()
    val tasks by remember { c.repo.tasks() }.collectAsStateWithLifecycle(emptyList())
    val t0 = today()
    val from = t0.minusDays(29).toEpochDay()
    val comps by remember(from) { c.repo.completionsBetween(from, t0.toEpochDay()) }.collectAsStateWithLifecycle(emptyList())
    val doneSet = comps.filter { it.done }.map { it.id }.toSet()

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { StatusBanner(status) }
        items(members.sortedBy { if (it.id == myId) 0 else 1 }, key = { it.id }) { m ->
            MemberCard(m, m.id == myId, tasks.filter { it.groupId != null && it.assigneeId == m.id }, doneSet) {
                onOpenMember(m.id)
            }
        }
        if (members.size <= 1) {
            item {
                Card(
                    onClick = onShare,
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.QrCode2, null, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Vinculá otro teléfono", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Mostrá el QR o mandá el código. También podés agregar integrantes sin teléfono con el botón de abajo.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberCard(
    m: MemberEntity,
    isMe: Boolean,
    tasks: List<TaskEntity>,
    doneSet: Set<String>,
    onClick: () -> Unit,
) {
    val t0 = today()
    val stats30 = dayStats(tasks, doneSet, t0.minusDays(29), t0)
    val week = stats30.takeLast(7)
    val todayStat = stats30.last()
    val st = streak(stats30)
    val color = paletteColor(m.color)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(m.name, m.color, 46.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isMe) "${m.name} (vos)" else m.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (m.deviceId != null) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.Smartphone, "Con teléfono vinculado",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    when {
                        tasks.isEmpty() -> "Sin tareas asignadas"
                        todayStat.scheduled == 0 -> "Hoy no tiene tareas"
                        else -> "Hoy: ${todayStat.done} de ${todayStat.scheduled}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                val extras = buildList {
                    percent(week)?.let { add("Semana $it %") }
                    percent(stats30)?.let { add("30 días $it %") }
                }.joinToString(" · ")
                if (extras.isNotEmpty()) {
                    Text(extras, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (st > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocalFireDepartment, null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("Racha de $st ${if (st == 1) "día" else "días"}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (tasks.isNotEmpty()) DayBars(week, color, barHeight = 36.dp)
        }
    }
}

@Composable
private fun CreateGroupDialog(initialMyName: String, onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("Familia") }
    var me by remember { mutableStateOf(initialMyName) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear grupo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre del grupo") }, singleLine = true)
                OutlinedTextField(me, { me = it }, label = { Text("Tu nombre") }, singleLine = true)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onCreate(name, me) }, enabled = me.isNotBlank()) { Text("Crear") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun MemberDialog(
    title: String,
    initialName: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(Math.floorMod(initialColor, 10)) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                ColorPicker(color) { color = it }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onSave(name, color) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
