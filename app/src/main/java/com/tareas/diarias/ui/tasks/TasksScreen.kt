package com.tareas.diarias.ui.tasks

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.Repeat
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.repeatLabel
import com.tareas.diarias.data.today
import com.tareas.diarias.ui.EmptyState
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.rememberMembers
import com.tareas.diarias.ui.theme.paletteColor

@Composable
fun TasksScreen(onEditTask: (String?) -> Unit) {
    val c = rememberContainer()
    val tasks by remember { c.repo.tasks() }.collectAsStateWithLifecycle(emptyList())
    val members = rememberMembers(c)
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()
    var showFinished by rememberSaveable { mutableStateOf(false) }

    val todayN = today().toEpochDay()
    fun finished(t: TaskEntity) =
        (t.endDate != null && t.endDate < todayN) || (t.repeat == Repeat.ONCE && t.startDate < todayN)
    val visible = if (showFinished) tasks else tasks.filterNot(::finished)
    val finishedCount = tasks.count(::finished)

    // Secciones: privadas, yo, el resto de los integrantes
    val sections = buildList {
        add("Privadas (sólo este teléfono)" to visible.filter { it.groupId == null })
        val ordered = members.sortedBy { if (it.id == myId) 0 else 1 }
        for (m in ordered) {
            val label = if (m.id == myId) "${m.name} (vos)" else m.name
            add(label to visible.filter { it.groupId != null && it.assigneeId == m.id })
        }
        val known = members.map { it.id }.toSet()
        add("Sin asignar" to visible.filter { it.groupId != null && it.assigneeId !in known })
    }.filter { it.second.isNotEmpty() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Todas las tareas") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEditTask(null) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Nueva tarea") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (finishedCount > 0) {
                item {
                    FilterChip(
                        selected = showFinished,
                        onClick = { showFinished = !showFinished },
                        label = { Text("Mostrar terminadas ($finishedCount)") },
                    )
                }
            }
            if (sections.isEmpty()) {
                item {
                    EmptyState("Todavía no hay tareas", "Creá la primera: elegí los días y cada cuánto se repite.") {
                        Button(onClick = { onEditTask(null) }) { Text("Crear tarea") }
                    }
                }
            }
            for ((label, list) in sections) {
                item(key = "h$label") { SectionTitle(label) }
                items(list, key = { it.id }) { t ->
                    TaskListItem(t, finished(t)) { onEditTask(t.id) }
                }
            }
        }
    }
}

@Composable
private fun TaskListItem(t: TaskEntity, finished: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(paletteColor(t.color)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (finished) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val sub = buildList {
                    add(t.repeatLabel())
                    t.timeMinutes?.let { add(formatTime(it)) }
                    if (finished) add("terminada")
                }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (t.remind && t.timeMinutes != null) {
                Icon(
                    Icons.Default.NotificationsActive, "Con aviso",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
