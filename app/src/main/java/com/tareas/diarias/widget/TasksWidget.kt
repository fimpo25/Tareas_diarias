package com.tareas.diarias.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.tareas.diarias.MainActivity
import com.tareas.diarias.R
import com.tareas.diarias.container
import com.tareas.diarias.data.CompletionEntity
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.occursOn
import com.tareas.diarias.data.shortLabel
import com.tareas.diarias.data.today
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private data class WidgetItem(
    val id: String,
    val title: String,
    val sub: String,
    val color: Color,
    val done: Boolean,
)

private val TaskIdKey = ActionParameters.Key<String>("taskId")
private val DateKey = ActionParameters.Key<Long>("date")

class TasksWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val c = context.container
        provideContent {
            val ctx = LocalContext.current
            // Cada cambio de ajustes, de día o de datos incrementa tick y fuerza a releer todo.
            val tick by WidgetRefresh.tick.collectAsState()
            val style = remember(tick) { WidgetPrefs.get(ctx, widgetId) }
            val day = remember(tick) { today() }
            val dayN = day.toEpochDay()

            val tasks by remember { c.repo.tasks() }.collectAsState(emptyList())
            val myId by c.prefs.myMemberId.collectAsState()
            val groupId by c.prefs.groupId.collectAsState()
            val members by remember(groupId) {
                groupId?.let { c.repo.members(it) } ?: flowOf(emptyList())
            }.collectAsState(emptyList())
            val comps by remember(dayN) { c.repo.completionsBetween(dayN, dayN) }.collectAsState(emptyList())

            val doneMap = comps.filter { it.done }.associateBy { it.id }
            val byId = members.associateBy { it.id }
            val selected = when (style.who) {
                WidgetStyle.WHO_ME -> tasks.filter { it.groupId == null || (myId != null && it.assigneeId == myId) }
                WidgetStyle.WHO_ALL -> tasks
                else -> tasks.filter { it.groupId != null && it.assigneeId == style.who }
            }.filter { it.occursOn(day) }

            val items = selected.map { t ->
                val comp = doneMap[CompletionEntity.idFor(t.id, dayN)]
                val sub = buildList {
                    t.timeMinutes?.let { add(formatTime(it)) }
                    if (style.who == WidgetStyle.WHO_ALL && t.assigneeId != null) {
                        byId[t.assigneeId]?.let { add(it.name) }
                    }
                    if (comp != null && comp.doneBy.isNotBlank() && t.groupId != null && style.who != WidgetStyle.WHO_ME) {
                        add("✓ ${comp.doneBy}")
                    }
                }.joinToString(" · ")
                WidgetItem(t.id, t.title, sub, paletteColor(t.color), comp != null)
            }
            val doneCount = items.count { it.done }
            val shown = items
                .filter { style.showDone || !it.done }
                .sortedBy { if (it.done) 1 else 0 }

            val title = when (style.who) {
                WidgetStyle.WHO_ME -> "Hoy"
                WidgetStyle.WHO_ALL -> "Grupo"
                else -> byId[style.who]?.name ?: "Integrante"
            }
            Content(style, title, day, shown, items.size, doneCount, dayN)
        }
    }
}

@Composable
private fun Content(
    style: WidgetStyle,
    title: String,
    day: LocalDate,
    items: List<WidgetItem>,
    total: Int,
    doneCount: Int,
    dayN: Long,
) {
    val context = LocalContext.current
    val bg = (if (style.dark) Color(0xFF16191E) else Color.White).copy(alpha = style.bgAlpha)
    val fg = if (style.dark) Color(0xFFF1F3F6) else Color(0xFF1A1C1F)
    val sub = if (style.dark) Color(0xFFB4BCC6) else Color(0xFF5D6670)
    val accent = if (style.dark) Color(0xFF9CC7F0) else Color(0xFF2E5E8C)

    val openApp = actionStartActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )
    val newTask = actionStartActivity(
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

    Column(
        GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(22.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            GlanceModifier.fillMaxWidth().clickable(openApp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = TextStyle(color = ColorProvider(fg), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                day.shortLabel(),
                style = TextStyle(color = ColorProvider(sub), fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            if (total > 0) {
                Text(
                    "$doneCount/$total",
                    style = TextStyle(color = ColorProvider(accent), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                )
            }
            Spacer(GlanceModifier.width(10.dp))
            Box(
                GlanceModifier.size(28.dp).clickable(newTask),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = TextStyle(color = ColorProvider(accent), fontSize = 22.sp, fontWeight = FontWeight.Bold))
            }
        }
        if (total > 0) {
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = doneCount.toFloat() / total,
                modifier = GlanceModifier.fillMaxWidth().height(5.dp).cornerRadius(3.dp),
                color = ColorProvider(accent),
                backgroundColor = ColorProvider(sub.copy(alpha = 0.25f)),
            )
        }
        Spacer(GlanceModifier.height(6.dp))

        if (items.isEmpty()) {
            Box(GlanceModifier.fillMaxSize().clickable(openApp), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        total == 0 -> "No hay tareas para hoy"
                        else -> "¡Todo hecho! 🎉"
                    },
                    style = TextStyle(color = ColorProvider(sub), fontSize = 14.sp),
                )
            }
        } else {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(items) { item ->
                    TaskLine(item, dayN, fg, sub)
                }
            }
        }
    }
}

@Composable
private fun TaskLine(item: WidgetItem, dayN: Long, fg: Color, sub: Color) {
    Row(
        GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable(actionRunCallback<ToggleTaskAction>(actionParametersOf(TaskIdKey to item.id, DateKey to dayN))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.size(24.dp), contentAlignment = Alignment.Center) {
            Image(
                provider = ImageProvider(if (item.done) R.drawable.ic_dot else R.drawable.ic_ring),
                contentDescription = if (item.done) "Hecha" else "Pendiente",
                colorFilter = ColorFilter.tint(ColorProvider(item.color)),
                modifier = GlanceModifier.size(24.dp),
            )
            if (item.done) {
                Text("✓", style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold))
            }
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(
                item.title,
                style = TextStyle(
                    color = ColorProvider(if (item.done) sub else fg),
                    fontSize = 14.sp,
                    textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 1,
            )
            if (item.sub.isNotBlank()) {
                Text(item.sub, style = TextStyle(color = ColorProvider(sub), fontSize = 11.sp), maxLines = 1)
            }
        }
    }
}

/** Tocar una tarea en el widget la marca o desmarca. */
class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        val date = parameters[DateKey] ?: today().toEpochDay()
        val c = context.container
        val task = c.repo.task(id) ?: return
        c.repo.toggle(task, date)
        TasksWidget().updateAll(context)
    }
}

class TasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        MidnightReceiver.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.delete(context, it) }
    }
}

/** A las 00:00 cambia el día: refresca los widgets y se reprograma. */
class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        context.container.scope.launch {
            try {
                WidgetRefresh.bump()
                TasksWidget().updateAll(context)
                schedule(context)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        fun schedule(context: Context) {
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(
                context, 4242,
                Intent(context, MidnightReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val at = LocalDateTime.of(today().plusDays(1), java.time.LocalTime.of(0, 0, 30))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setAndAllowWhileIdle(AlarmManager.RTC, at, pi)
        }

        /** ¿Hay algún widget puesto? */
        fun hasWidgets(context: Context): Boolean {
            val ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(android.content.ComponentName(context, TasksWidgetReceiver::class.java))
            return ids.isNotEmpty()
        }
    }
}
