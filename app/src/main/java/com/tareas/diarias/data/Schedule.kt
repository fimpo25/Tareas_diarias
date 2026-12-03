package com.tareas.diarias.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

val ES: Locale = Locale("es", "AR")

fun today(): LocalDate = LocalDate.now()

val DAY_LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")
val DAY_SHORT = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

fun dayBit(d: DayOfWeek): Int = 1 shl (d.value - 1)

/** ¿La tarea toca ese día? */
fun TaskEntity.occursOn(day: LocalDate): Boolean {
    val dayN = day.toEpochDay()
    if (dayN < startDate) return false
    if (endDate != null && dayN > endDate) return false
    val start = LocalDate.ofEpochDay(startDate)
    val n = interval.coerceAtLeast(1).toLong()
    return when (repeat) {
        Repeat.ONCE -> dayN == startDate
        Repeat.DAILY -> (dayN - startDate) % n == 0L
        Repeat.WEEKLY -> {
            val mask = if (weekDays == 0) dayBit(start.dayOfWeek) else weekDays
            if (mask and dayBit(day.dayOfWeek) == 0) {
                false
            } else {
                val w0 = start.with(DayOfWeek.MONDAY)
                val w1 = day.with(DayOfWeek.MONDAY)
                ChronoUnit.WEEKS.between(w0, w1) % n == 0L
            }
        }
        Repeat.MONTHLY -> {
            val target = minOf(monthDay.coerceIn(1, 31), day.lengthOfMonth())
            day.dayOfMonth == target &&
                ChronoUnit.MONTHS.between(start.withDayOfMonth(1), day.withDayOfMonth(1)) % n == 0L
        }
        else -> false
    }
}

fun formatTime(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM", ES)
private val longDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)

fun LocalDate.shortLabel(): String = format(shortDate).replace(".", "")
fun LocalDate.longLabel(): String = format(longDate).replaceFirstChar { it.titlecase(ES) }

fun LocalDate.relativeLabel(): String {
    val t = today()
    return when (this) {
        t -> "Hoy"
        t.minusDays(1) -> "Ayer"
        t.plusDays(1) -> "Mañana"
        else -> longLabel()
    }
}

/** Texto corto de la repetición: "Todos los días", "Lun, Mié, Vie", "Día 15 de cada mes"… */
fun TaskEntity.repeatLabel(): String {
    val n = interval.coerceAtLeast(1)
    val base = when (repeat) {
        Repeat.ONCE -> "Una vez · " + LocalDate.ofEpochDay(startDate).shortLabel()
        Repeat.DAILY -> if (n == 1) "Todos los días" else "Cada $n días"
        Repeat.WEEKLY -> {
            val mask = if (weekDays == 0) dayBit(LocalDate.ofEpochDay(startDate).dayOfWeek) else weekDays
            val days = when (mask) {
                0b1111111 -> "Todos los días"
                0b0011111 -> "Lunes a viernes"
                0b1100000 -> "Fines de semana"
                else -> (0..6).filter { mask and (1 shl it) != 0 }.joinToString(", ") { DAY_SHORT[it] }
            }
            if (n == 1) days else "Cada $n semanas · $days"
        }
        Repeat.MONTHLY -> if (n == 1) "Día $monthDay de cada mes" else "Día $monthDay cada $n meses"
        else -> ""
    }
    return base
}

/** Próximo momento (>= ahora) en que toca la tarea con su hora, o null. */
fun TaskEntity.nextAlarm(now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
    val t = timeMinutes ?: return null
    val time = LocalTime.of(t / 60, t % 60)
    var d = now.toLocalDate()
    for (i in 0 until 400) {
        if (occursOn(d)) {
            val at = d.atTime(time)
            if (at.isAfter(now)) return at
        }
        d = d.plusDays(1)
    }
    return null
}

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

// ------------------------------------------------------------------ Estadísticas

data class DayStat(val date: LocalDate, val scheduled: Int, val done: Int) {
    val ratio: Float get() = if (scheduled == 0) 0f else done.toFloat() / scheduled
}

/** Primer día que cuenta para las estadísticas (no penaliza días anteriores a crear la tarea). */
private fun TaskEntity.statsStart(): Long = maxOf(startDate, createdAt.toLocalDate().toEpochDay())

fun TaskEntity.countsOn(day: LocalDate): Boolean = day.toEpochDay() >= statsStart() && occursOn(day)

/** doneSet: ids "<taskId>_<día>" marcados como hechos. */
fun dayStats(tasks: List<TaskEntity>, doneSet: Set<String>, from: LocalDate, to: LocalDate): List<DayStat> {
    val out = ArrayList<DayStat>()
    var d = from
    while (!d.isAfter(to)) {
        val dayN = d.toEpochDay()
        var sched = 0
        var done = 0
        for (t in tasks) {
            if (t.countsOn(d)) {
                sched++
                if (CompletionEntity.idFor(t.id, dayN) in doneSet) done++
            }
        }
        out += DayStat(d, sched, done)
        d = d.plusDays(1)
    }
    return out
}

/**
 * Racha: días seguidos (hacia atrás) en que se cumplió todo lo programado.
 * Los días sin tareas no cortan la racha; hoy suma sólo si ya está completo.
 */
fun streak(stats: List<DayStat>): Int {
    val byDate = stats.sortedByDescending { it.date }
    var s = 0
    for ((i, st) in byDate.withIndex()) {
        if (st.scheduled == 0) continue
        if (st.done >= st.scheduled) {
            s++
        } else {
            if (i == 0 && st.date == today()) continue // hoy todavía está en curso
            break
        }
    }
    return s
}

fun percent(stats: List<DayStat>): Int? {
    val sched = stats.sumOf { it.scheduled }
    if (sched == 0) return null
    return (stats.sumOf { it.done } * 100f / sched).toInt()
}
