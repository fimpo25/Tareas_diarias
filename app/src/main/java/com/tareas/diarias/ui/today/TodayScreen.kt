package com.tareas.diarias.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.CompletionEntity
import com.tareas.diarias.data.Repeat
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.dayStats
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.occursOn
import com.tareas.diarias.data.repeatLabel
import com.tareas.diarias.data.shortLabel
import com.tareas.diarias.data.streak
import com.tareas.diarias.data.today
import com.tareas.diarias.ui.DateNavigator
import com.tareas.diarias.ui.EmptyState
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.TaskRow
import com.tareas.diarias.ui.WidgetSettingsButton
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.theme.paletteColor
import com.tareas.diarias.update.UpdateManager
import com.tareas.diarias.update.UpdateState
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun TodayScreen(
    onEditTask: (String?) -> Unit,
    onMyProgress: () -> Unit,
    onUpdates: () -> Unit,
) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    var dayN by rememberSaveable { mutableLongStateOf(today().toEpochDay()) }
    val day = LocalDate.ofEpochDay(dayN)
    val todayN = today().toEpochDay()

    val tasks by remember { c.repo.tasks() }.collectAsStateWithLifecycle(emptyList())
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val fromN = minOf(dayN, todayN) - 60
    val toN = maxOf(dayN, todayN)
    val comps by remember(fromN, toN) { c.repo.completionsBetween(fromN, toN) }
        .collectAsStateWithLifecycle(emptyList())
    val update by UpdateManager.state.collectAsStateWithLifecycle()

    val done: Map<String, CompletionEntity> = comps.filter { it.done }.associateBy { it.id }
    val mine = tasks.filter { it.groupId == null || (myId != null && it.assigneeId == myId) }
    val dayTasks = mine.filter { it.occursOn(day) }
    val overdue = if (dayN == todayN) {
        mine.filter {
            it.repeat == Repeat.ONCE && it.startDate < todayN && it.startDate >= todayN - 60 &&
                CompletionEntity.idFor(it.id, it.startDate) !in done
        }
    } else emptyList()
    val doneCount = dayTasks.count { CompletionEntity.idFor(it.id, dayN) in done }
    val doneIds = done.keys
    val myStreak = streak(dayStats(mine, doneIds, today().minusDays(59), today()))

    fun subtitle(t: TaskEntity, date: Long): String = buildList {
        t.timeMinutes?.let { add(formatTime(it)) }
        if (t.repeat != Repeat.ONCE) add(t.repeatLabel())
        if (t.groupId != null) add("Compartida")
        val comp = done[CompletionEntity.idFor(t.id, date)]
        if (comp != null && comp.doneBy.isNotBlank() && t.groupId != null) add("✓ ${comp.doneBy}")
    }.joinToString(" · ")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (groupId != null) "Mis tareas" else "Tareas Diarias") },
                actions = {
                    WidgetSettingsButton()
                    IconButton(onClick = onMyProgress) { Icon(Icons.Default.Insights, "Mi progreso") }
                    IconButton(onClick = onUpdates) {
                        BadgedBox(badge = { if (update is UpdateState.Available) Badge() }) {
                            Icon(Icons.Default.SystemUpdate, "Actualizaciones")
                        }
                    }
                },
            )
        },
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(bottom = 16.dp)) {
                        DateNavigator(day, { dayN = it.toEpochDay() }, Modifier.padding(top = 4.dp))
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (dayTasks.isEmpty()) "Sin tareas" else "$doneCount de ${dayTasks.size} hechas",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                if (myStreak > 0) {
                                    Icon(
                                        Icons.Default.LocalFireDepartment, null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        if (myStreak == 1) "1 día" else "$myStreak días",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { if (dayTasks.isEmpty()) 0f else doneCount.toFloat() / dayTasks.size },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(CircleShape),
                            )
                        }
                    }
                }
            }

            if (overdue.isNotEmpty()) {
                item { SectionTitle("Atrasadas") }
                items(overdue, key = { "o" + it.id }) { t ->
                    TaskRow(
                        title = t.title,
                        subtitle = "Era para el " + LocalDate.ofEpochDay(t.startDate).shortLabel(),
                        color = paletteColor(t.color),
                        done = false,
                        onToggle = { scope.launch { c.repo.setDone(t, t.startDate, true) } },
                        onClick = { onEditTask(t.id) },
                    )
                }
                item { SectionTitle(if (dayN == todayN) "Hoy" else "Del día") }
            }

            if (dayTasks.isEmpty()) {
                item {
                    EmptyState(
                        "No hay tareas para este día",
                        "Creá una tarea y elegí qué días se repite.",
                    ) {
                        Button(onClick = { onEditTask(null) }) { Text("Crear tarea") }
                    }
                }
            } else {
                items(dayTasks, key = { it.id }) { t ->
                    val isDone = CompletionEntity.idFor(t.id, dayN) in done
                    TaskRow(
                        title = t.title,
                        subtitle = subtitle(t, dayN),
                        color = paletteColor(t.color),
                        done = isDone,
                        onToggle = { scope.launch { c.repo.toggle(t, dayN) } },
                        onClick = { onEditTask(t.id) },
                    )
                }
            }

            if (dayN > todayN) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Es un día futuro: podés ver lo que toca, y marcarlo si lo adelantaste.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.width(1.dp)) }
        }
    }
}
