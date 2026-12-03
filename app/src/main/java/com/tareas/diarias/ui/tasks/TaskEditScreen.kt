package com.tareas.diarias.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.data.DAY_LETTERS
import com.tareas.diarias.data.Repeat
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.dayBit
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.longLabel
import com.tareas.diarias.data.today
import com.tareas.diarias.ui.ColorPicker
import com.tareas.diarias.ui.ConfirmDialog
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.rememberMembers
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private const val NONE = "__privada__"

@Composable
fun TaskEditScreen(taskId: String?, presetAssignee: String?, onDone: () -> Unit) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val members = rememberMembers(c)
    val groupId by c.prefs.groupId.collectAsStateWithLifecycle()
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()

    val t0 = today()
    var loaded by rememberSaveable { mutableStateOf(taskId == null) }
    var original by remember { mutableStateOf<TaskEntity?>(null) }

    var title by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableIntStateOf((0..9).random()) }
    var assignee by rememberSaveable { mutableStateOf(presetAssignee ?: NONE) }
    var repeat by rememberSaveable { mutableStateOf(Repeat.DAILY) }
    var interval by rememberSaveable { mutableIntStateOf(1) }
    var weekDays by rememberSaveable { mutableIntStateOf(dayBit(t0.dayOfWeek)) }
    var monthDay by rememberSaveable { mutableIntStateOf(t0.dayOfMonth) }
    var startDate by rememberSaveable { mutableLongStateOf(t0.toEpochDay()) }
    var hasEnd by rememberSaveable { mutableStateOf(false) }
    var endDate by rememberSaveable { mutableLongStateOf(t0.plusMonths(1).toEpochDay()) }
    var hasTime by rememberSaveable { mutableStateOf(false) }
    var timeMinutes by rememberSaveable { mutableIntStateOf(9 * 60) }
    var remind by rememberSaveable { mutableStateOf(true) }

    var pickDate by remember { mutableStateOf<String?>(null) } // "start" | "end"
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(taskId) {
        if (taskId == null) return@LaunchedEffect
        val t = c.repo.task(taskId) ?: return@LaunchedEffect
        original = t
        if (!loaded) {
            title = t.title
            notes = t.notes
            color = t.color
            assignee = if (t.groupId == null) NONE else (t.assigneeId ?: NONE)
            repeat = t.repeat
            interval = t.interval
            weekDays = if (t.weekDays == 0) dayBit(LocalDate.ofEpochDay(t.startDate).dayOfWeek) else t.weekDays
            monthDay = t.monthDay
            startDate = t.startDate
            hasEnd = t.endDate != null
            t.endDate?.let { endDate = it }
            hasTime = t.timeMinutes != null
            t.timeMinutes?.let { timeMinutes = it }
            remind = t.remind
            loaded = true
        }
    }

    val valid = title.isNotBlank() && (repeat != Repeat.WEEKLY || weekDays != 0) &&
        (!hasEnd || endDate >= startDate)

    fun save() {
        val base = original
        val task = TaskEntity(
            id = base?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            notes = notes.trim(),
            color = color,
            assigneeId = if (assignee == NONE) null else assignee,
            groupId = base?.groupId,
            repeat = repeat,
            interval = interval.coerceAtLeast(1),
            weekDays = if (repeat == Repeat.WEEKLY) weekDays else 0,
            monthDay = monthDay,
            startDate = startDate,
            endDate = if (hasEnd && repeat != Repeat.ONCE) endDate else null,
            timeMinutes = if (hasTime) timeMinutes else null,
            remind = hasTime && remind,
            createdBy = base?.createdBy ?: "",
            createdAt = base?.createdAt ?: System.currentTimeMillis(),
        )
        scope.launch {
            c.repo.saveTask(task)
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (taskId == null) "Nueva tarea" else "Editar tarea") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                },
                actions = {
                    if (taskId != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Borrar") }
                    }
                    TextButton(onClick = ::save, enabled = valid && loaded) {
                        Text("Guardar", fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Tarea") },
                placeholder = { Text("Ej.: Sacar la basura") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Detalle (opcional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )

            // ---------------------------------------------------- Asignación
            if (groupId != null && members.isNotEmpty()) {
                FormCard("¿De quién es?") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = assignee == NONE,
                            onClick = { assignee = NONE },
                            label = { Text("Privada (sólo yo)") },
                        )
                        members.sortedBy { if (it.id == myId) 0 else 1 }.forEach { m ->
                            FilterChip(
                                selected = assignee == m.id,
                                onClick = { assignee = m.id },
                                label = { Text(if (m.id == myId) "${m.name} (vos)" else m.name) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(paletteColor(m.color)),
                                    )
                                },
                            )
                        }
                    }
                    Text(
                        if (assignee == NONE) "Sólo la ves en este teléfono."
                        else "La ve todo el grupo y se puede seguir su cumplimiento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---------------------------------------------------- Repetición
            FormCard("Repetición") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Repeat.ONCE to "Una vez",
                        Repeat.DAILY to "Diaria",
                        Repeat.WEEKLY to "Semanal",
                        Repeat.MONTHLY to "Mensual",
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = repeat == key,
                            onClick = {
                                repeat = key
                                interval = 1
                                if (key == Repeat.WEEKLY && weekDays == 0) {
                                    weekDays = dayBit(LocalDate.ofEpochDay(startDate).dayOfWeek)
                                }
                            },
                            label = { Text(label) },
                        )
                    }
                }

                when (repeat) {
                    Repeat.DAILY -> Stepper("Cada", interval, if (interval == 1) "día" else "días", 1..365) { interval = it }
                    Repeat.WEEKLY -> {
                        Text("Días", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DAY_LETTERS.forEachIndexed { i, letter ->
                                val bit = 1 shl i
                                DayToggle(letter, weekDays and bit != 0) { weekDays = weekDays xor bit }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickChip("Lun a vie") { weekDays = 0b0011111 }
                            QuickChip("Fin de semana") { weekDays = 0b1100000 }
                            QuickChip("Todos") { weekDays = 0b1111111 }
                        }
                        Stepper("Cada", interval, if (interval == 1) "semana" else "semanas", 1..52) { interval = it }
                    }
                    Repeat.MONTHLY -> {
                        Stepper("El día", monthDay, "del mes", 1..31) { monthDay = it }
                        Stepper("Cada", interval, if (interval == 1) "mes" else "meses", 1..24) { interval = it }
                        if (monthDay > 28) {
                            Text(
                                "En los meses más cortos se hace el último día.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                DateLine(if (repeat == Repeat.ONCE) "Fecha" else "Empieza", startDate) { pickDate = "start" }

                if (repeat != Repeat.ONCE) {
                    SwitchLine("Tiene fecha de fin", hasEnd) { hasEnd = it }
                    if (hasEnd) DateLine("Termina", endDate) { pickDate = "end" }
                    if (hasEnd && endDate < startDate) {
                        Text("La fecha de fin es anterior al inicio.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // ---------------------------------------------------- Hora y aviso
            FormCard("Hora") {
                SwitchLine("A una hora determinada", hasTime) { hasTime = it }
                if (hasTime) {
                    OutlinedButton(onClick = { pickTime = true }) {
                        Text(formatTime(timeMinutes), style = MaterialTheme.typography.titleMedium)
                    }
                    SwitchLine("Avisarme con una notificación", remind) { remind = it }
                    if (remind && assignee != NONE && assignee != myId) {
                        Text(
                            "El aviso suena en el teléfono de quien tiene la tarea.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            FormCard("Color") { ColorPicker(color) { color = it } }

            original?.let { o ->
                if (o.createdBy.isNotBlank()) {
                    Text(
                        "Creada por ${o.createdBy}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ------------------------------------------------------------ Diálogos
    pickDate?.let { which ->
        val initial = if (which == "end") endDate else startDate
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(initial).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (which == "end") {
                            endDate = d.toEpochDay()
                        } else {
                            startDate = d.toEpochDay()
                            if (repeat == Repeat.MONTHLY) monthDay = d.dayOfMonth
                            if (repeat == Repeat.WEEKLY && weekDays == 0) weekDays = dayBit(d.dayOfWeek)
                        }
                    }
                    pickDate = null
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickDate = null }) { Text("Cancelar") } },
        ) {
            DatePicker(state = state)
        }
    }

    if (pickTime) {
        val state = rememberTimePickerState(timeMinutes / 60, timeMinutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Hora") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    timeMinutes = state.hour * 60 + state.minute
                    pickTime = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancelar") } },
        )
    }

    if (confirmDelete && taskId != null) {
        ConfirmDialog(
            title = "Borrar tarea",
            text = if (original?.groupId != null) "Se borra para todo el grupo, con su historial." else "Se borra con su historial.",
            confirm = "Borrar",
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            scope.launch {
                c.repo.deleteTask(taskId)
                onDone()
            }
        }
    }
}

@Composable
private fun FormCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(title, Modifier.padding(0.dp))
            content()
        }
    }
}

@Composable
private fun Stepper(prefix: String, value: Int, suffix: String, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(prefix, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(onClick = { onChange((value - 1).coerceIn(range)) }, enabled = value > range.first) {
            Icon(Icons.Default.Remove, "Menos")
        }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        FilledTonalIconButton(onClick = { onChange((value + 1).coerceIn(range)) }, enabled = value < range.last) {
            Icon(Icons.Default.Add, "Más")
        }
        Spacer(Modifier.width(8.dp))
        Text(suffix, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DayToggle(letter: String, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (selected) primary else Color.Transparent)
            .border(1.5.dp, if (selected) primary else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letter,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

@Composable
private fun DateLine(label: String, day: Long, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onClick) { Text(LocalDate.ofEpochDay(day).longLabel()) }
    }
}

@Composable
private fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
