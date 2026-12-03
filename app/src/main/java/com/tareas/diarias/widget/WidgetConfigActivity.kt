package com.tareas.diarias.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tareas.diarias.container
import com.tareas.diarias.ui.SectionTitle
import com.tareas.diarias.ui.rememberContainer
import com.tareas.diarias.ui.rememberMembers
import com.tareas.diarias.ui.theme.TareasTheme
import com.tareas.diarias.ui.theme.paletteColor
import kotlinx.coroutines.launch

/** Se abre al poner el widget (y al mantenerlo apretado → Configurar, en Android 12+). */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Si se cancela al ponerlo, el sistema no agrega el widget.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            TareasTheme {
                ConfigScreen(WidgetPrefs.get(this, widgetId)) { style ->
                    WidgetPrefs.save(this, widgetId, style)
                    container.scope.launch {
                        runCatching {
                            val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
                            TasksWidget().update(this@WidgetConfigActivity, glanceId)
                        }
                        MidnightReceiver.schedule(this@WidgetConfigActivity)
                    }
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                    finish()
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(initial: WidgetStyle, onSave: (WidgetStyle) -> Unit) {
    val c = rememberContainer()
    val members = rememberMembers(c)
    val myId by c.prefs.myMemberId.collectAsStateWithLifecycle()
    var transparency by remember { mutableStateOf(initial.transparency.toFloat()) }
    var dark by remember { mutableStateOf(initial.dark) }
    var showDone by remember { mutableStateOf(initial.showDone) }
    var who by remember { mutableStateOf(initial.who) }
    val style = WidgetStyle(transparency.toInt(), dark, showDone, who)

    Scaffold(topBar = { TopAppBar(title = { Text("Widget de tareas") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Preview(style)

            SectionTitle("Transparencia del fondo: ${transparency.toInt()} %")
            Slider(
                value = transparency,
                onValueChange = { transparency = it },
                valueRange = 0f..100f,
                steps = 19,
            )
            Text(
                "0 % = fondo sólido · 100 % = sin fondo, sólo el texto sobre el fondo de pantalla.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Colores")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dark, onClick = { dark = true }, label = { Text("Oscuro · texto claro") })
                FilterChip(selected = !dark, onClick = { dark = false }, label = { Text("Claro · texto oscuro") })
            }

            if (members.isNotEmpty()) {
                SectionTitle("Qué tareas mostrar")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = who == WidgetStyle.WHO_ME, onClick = { who = WidgetStyle.WHO_ME }, label = { Text("Las mías") })
                    FilterChip(selected = who == WidgetStyle.WHO_ALL, onClick = { who = WidgetStyle.WHO_ALL }, label = { Text("Todo el grupo") })
                    members.filter { it.id != myId }.forEach { m ->
                        FilterChip(selected = who == m.id, onClick = { who = m.id }, label = { Text(m.name) })
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mostrar las tareas ya hechas", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = showDone, onCheckedChange = { showDone = it })
            }

            Button(onClick = { onSave(style) }, modifier = Modifier.fillMaxWidth()) { Text("Listo") }
            Text(
                "En Android 12 o más nuevo podés cambiar esto después manteniendo apretado el widget.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Vista previa del widget sobre un fondo de pantalla de ejemplo. */
@Composable
private fun Preview(style: WidgetStyle) {
    val bg = (if (style.dark) Color(0xFF16191E) else Color.White).copy(alpha = style.bgAlpha)
    val fg = if (style.dark) Color(0xFFF1F3F6) else Color(0xFF1A1C1F)
    val sub = if (style.dark) Color(0xFFB4BCC6) else Color(0xFF5D6670)
    val accent = if (style.dark) Color(0xFF9CC7F0) else Color(0xFF2E5E8C)
    val sample = listOf(
        Triple("Sacar la basura", "20:00", false),
        Triple("Regar las plantas", "", true),
        Triple("Hacer la tarea", "18:00", false),
    ).filter { style.showDone || !it.third }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3B6E8F), Color(0xFFB98A5E), Color(0xFF7A4E7E))))
            .padding(24.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(bg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hoy", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text("jue 3 dic", color = sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("1/3", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("+", color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            sample.forEachIndexed { i, (title, time, done) ->
                val col = paletteColor(i * 3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (done) col else Color.Transparent)
                            .border(2.dp, col, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            title,
                            color = if (done) sub else fg,
                            fontSize = 14.sp,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                        )
                        if (time.isNotBlank()) Text(time, color = sub, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
