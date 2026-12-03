package com.tareas.diarias.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tareas.diarias.widget.TasksWidgetReceiver
import com.tareas.diarias.widget.WidgetConfigActivity
import com.tareas.diarias.widget.WidgetPrefs

/** Botón para ajustar los widgets puestos en la pantalla de inicio (sólo aparece si hay alguno). */
@Composable
fun WidgetSettingsButton() {
    val context = LocalContext.current
    val c = rememberContainer()
    val members = rememberMembers(c)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var ids by remember { mutableStateOf(IntArray(0)) }
    var choose by remember { mutableStateOf(false) }

    // Se vuelve a mirar cada vez que la app pasa a primer plano (por si se agregó o quitó uno).
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            ids = AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, TasksWidgetReceiver::class.java))
        }
    }
    if (ids.isEmpty()) return

    fun open(id: Int) {
        context.startActivity(
            Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        )
    }

    IconButton(onClick = { if (ids.size == 1) open(ids[0]) else choose = true }) {
        Icon(Icons.Default.Widgets, "Ajustar widget")
    }

    if (choose) {
        AlertDialog(
            onDismissRequest = { choose = false },
            title = { Text("¿Qué widget ajustás?") },
            text = {
                Column {
                    ids.forEachIndexed { i, id ->
                        val desc = WidgetPrefs.describe(WidgetPrefs.get(context, id)) { mid ->
                            members.firstOrNull { it.id == mid }?.name
                        }
                        TextButton(onClick = { choose = false; open(id) }) {
                            Text("Widget ${i + 1}: $desc")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choose = false }) { Text("Cerrar") } },
        )
    }
}
