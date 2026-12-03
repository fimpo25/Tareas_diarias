package com.tareas.diarias.ui.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.CompletionEntity
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.countsOn
import com.tareas.diarias.data.dayStats
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.occursOn
import com.tareas.diarias.data.percent
import com.tareas.diarias.data.repeatLabel
import com.tareas.diarias.data.streak
import com.tareas.diarias.data.today
import com.tareas.diarias.ui.Avatar
import com.tareas.diarias.ui.ConfirmDialog
import com.tareas.diarias.ui.DateNavigator
import com.tareas.diarias.ui.DayBars
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.TaskRow
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.rememberMembers
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Seguimiento de un integrante. memberKey = id del integrante, o "me" para mis tareas (privadas + mías). */
@Composable
fun MemberScreen(
    memberKey: String,
    onBack: () -> Unit,
    onEditTask: (String) -> Unit,
    onAssignTask: (String?) -> Unit,
) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val members = rememberMembers(c)
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()
    val allTasks by remember { c.repo.tasks() }.collectAsStateWithLifecycle(emptyList())

    val isMeKey = memberKey == "me"
    val member = if (isMeKey) members.firstOrNull { it.id == myId } else members.firstOrNull { it.id == memberKey }
    val isMe = isMeKey || memberKey == myId
    val tasks: List<TaskEntity> = if (isMeKey) {
        allTasks.filter { it.groupId == null || (myId != null && it.assigneeId == myId) }
    } else {
        allTasks.filter { it.groupId != null && it.assigneeId == memberKey }
    }

    var dayN by rememberSaveable { mutableLongStateOf(today().toEpochDay()) }
    val day = LocalDate.ofEpochDay(dayN)
    val t0 = today()
    val fromN = minOf(dayN, t0.minusDays(29).toEpochDay())
    val toN = maxOf(dayN, t0.toEpochDay())
    val comps by remember(fromN, toN) { c.repo.completionsBetween(fromN, toN) }.collectAsStateWithLifecycle(emptyList())
    val done: Map<String, CompletionEntity> = comps.filter { it.done }.associateBy { it.id }
    val doneSet = done.keys

    val stats30 = dayStats(tasks, doneSet, t0.minusDays(29), t0)
    val week = stats30.takeLast(7)
    val last14 = stats30.takeLast(14)
    val color = paletteColor(member?.color ?: 0)

    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val title = when {
        member == null && isMeKey -> "Mi progreso"
        member == null -> "Integrante"
        isMe -> "${member.name} (vos)"
        else -> member.name
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (member != null) {
                            Avatar(member.name, member.color, 32.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                },
                actions = {
                    if (member != null) {
                        IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Editar") }
                        if (!isMe) {
                            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Quitar") }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAssignTask(if (isMeKey) myId else memberKey) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (isMe) "Nueva tarea" else "Asignar tarea") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ------------------------------------------------ Resumen
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            val todayStat = stats30.last()
                            Metric("Hoy", if (todayStat.scheduled == 0) "—" else "${todayStat.done}/${todayStat.scheduled}")
                            Metric("Racha", streak(stats30).let { if (it == 1) "1 día" else "$it días" })
                            Metric("7 días", percent(week)?.let { "$it %" } ?: "—")
                            Metric("30 días", percent(stats30)?.let { "$it %" } ?: "—")
                        }
                        Text("Últimos 14 días", style = MaterialTheme.typography.labelLarge)
                        DayBars(last14, color, barHeight = 56.dp)
                    }
                }
            }

            // ------------------------------------------------ Día
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) { DateNavigator(day, { dayN = it.toEpochDay() }) }
            }
            val dayTasks = tasks.filter { it.occursOn(day) }
            if (dayTasks.isEmpty()) {
                item {
                    Text(
                        "No tiene tareas ese día.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(dayTasks, key = { "d" + it.id }) { t ->
                val comp = done[CompletionEntity.idFor(t.id, dayN)]
                val sub = buildList {
                    t.timeMinutes?.let { add(formatTime(it)) }
                    if (comp != null) {
                        val hour = java.time.Instant.ofEpochMilli(comp.doneAt)
                            .atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                        add("Hecha ${"%02d:%02d".format(hour.hour, hour.minute)}" + if (comp.doneBy.isNotBlank()) " por ${comp.doneBy}" else "")
                    }
                }.joinToString(" · ")
                TaskRow(
                    title = t.title,
                    subtitle = sub,
                    color = paletteColor(t.color),
                    done = comp != null,
                    onToggle = { scope.launch { c.repo.toggle(t, dayN) } },
                    onClick = { onEditTask(t.id) },
                )
            }

            // ------------------------------------------------ Por tarea
            if (tasks.isNotEmpty()) {
                item { SectionTitle("Cumplimiento por tarea (14 días)") }
                items(tasks, key = { "t" + it.id }) { t ->
                    TaskHistory(t, doneSet, t0) { onEditTask(t.id) }
                }
            }
        }
    }

    if (editing && member != null) {
        MemberDialog("Editar integrante", member.name, member.color, onDismiss = { editing = false }) { name, col ->
            editing = false
            scope.launch { c.repo.updateMember(member.id, name, col) }
        }
    }
    if (confirmDelete && member != null) {
        ConfirmDialog(
            title = "Quitar a ${member.name}",
            text = "Se quita del grupo junto con sus tareas, en todos los teléfonos.",
            confirm = "Quitar",
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            scope.launch {
                c.repo.deleteMember(member.id)
                onBack()
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Fila con los últimos 14 días de una tarea: verde hecha, rojo no hecha, gris no tocaba. */
@Composable
private fun TaskHistory(t: TaskEntity, doneSet: Set<String>, t0: LocalDate, onClick: () -> Unit) {
    val days = (13 downTo 0).map { t0.minusDays(it.toLong()) }
    var sched = 0
    var ok = 0
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(paletteColor(t.color)),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.repeatLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val green = Color(0xFF2E9E6B)
                val red = MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                val none = MaterialTheme.colorScheme.surfaceContainerHighest
                val pending = MaterialTheme.colorScheme.outlineVariant
                for (d in days) {
                    val counts = t.countsOn(d)
                    val isDone = CompletionEntity.idFor(t.id, d.toEpochDay()) in doneSet
                    if (counts) {
                        sched++
                        if (isDone) ok++
                    }
                    val col = when {
                        isDone -> green
                        !counts -> none
                        d == t0 -> pending
                        else -> red
                    }
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(col),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (sched == 0) "—" else "${ok * 100 / sched} %",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
