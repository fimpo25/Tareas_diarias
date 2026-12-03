package com.tareas.diarias.widget

import android.content.Context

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
    }

    fun delete(context: Context, widgetId: Int) {
        sp(context).edit()
            .remove("t_$widgetId").remove("dark_$widgetId").remove("done_$widgetId").remove("who_$widgetId")
            .apply()
    }
}
