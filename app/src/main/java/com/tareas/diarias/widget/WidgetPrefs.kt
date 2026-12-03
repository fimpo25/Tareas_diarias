package com.tareas.diarias.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Señal para redibujar los widgets que ya están en pantalla. Glance mantiene viva la sesión
 * del widget un rato y, sin esto, no vuelve a leer los ajustes ni la fecha.
 */
object WidgetRefresh {
    private val _tick = MutableStateFlow(0L)
    val tick: StateFlow<Long> = _tick.asStateFlow()
    fun bump() {
        _tick.value = _tick.value + 1
    }
}

/** Ajustes de cada widget (puede haber varios en la pantalla de inicio). */
data class WidgetStyle(
    /** 0 = fondo opaco, 100 = totalmente transparente. */
    val transparency: Int = 25,
    /** Fondo oscuro con texto claro (true) o fondo claro con texto oscuro (false). */
    val dark: Boolean = true,
    val showDone: Boolean = true,
    /** "me" = mis tareas, "all" = todas, o el id de un integrante. */
    val who: String = WHO_ME,
) {
    val bgAlpha: Float get() = 1f - transparency.coerceIn(0, 100) / 100f

    companion object {
        const val WHO_ME = "me"
        const val WHO_ALL = "all"
    }
}

object WidgetPrefs {
    private fun sp(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun get(context: Context, widgetId: Int): WidgetStyle {
        val p = sp(context)
        return WidgetStyle(
            transparency = p.getInt("t_$widgetId", 25),
            dark = p.getBoolean("dark_$widgetId", true),
            showDone = p.getBoolean("done_$widgetId", true),
            who = p.getString("who_$widgetId", WidgetStyle.WHO_ME) ?: WidgetStyle.WHO_ME,
        )
    }

    fun save(context: Context, widgetId: Int, s: WidgetStyle) {
        sp(context).edit()
            .putInt("t_$widgetId", s.transparency)
            .putBoolean("dark_$widgetId", s.dark)
            .putBoolean("done_$widgetId", s.showDone)
            .putString("who_$widgetId", s.who)
            .apply()
        WidgetRefresh.bump()
    }

    /** Descripción corta para elegir entre varios widgets. */
    fun describe(s: WidgetStyle, memberName: (String) -> String?): String {
        val who = when (s.who) {
            WidgetStyle.WHO_ME -> "Mis tareas"
            WidgetStyle.WHO_ALL -> "Todo el grupo"
            else -> memberName(s.who) ?: "Integrante"
        }
        val colors = if (s.dark) "oscuro" else "claro"
        return "$who · $colors · ${s.transparency} % transparente"
    }

    fun delete(context: Context, widgetId: Int) {
        sp(context).edit()
            .remove("t_$widgetId").remove("dark_$widgetId").remove("done_$widgetId").remove("who_$widgetId")
            .apply()
    }
}
