package com.tareas.diarias.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tareas.diarias.MainActivity
import com.tareas.diarias.R
import com.tareas.diarias.container
import com.tareas.diarias.data.CompletionEntity
import com.tareas.diarias.data.TaskEntity
import com.tareas.diarias.data.formatTime
import com.tareas.diarias.data.nextAlarm
import com.tareas.diarias.data.today
import kotlinx.coroutines.launch
import java.time.ZoneId

object ReminderScheduler {
    const val CHANNEL = "recordatorios"
    const val ACTION_REMIND = "com.tareas.diarias.REMIND"
    const val ACTION_DONE = "com.tareas.diarias.DONE"
    const val EXTRA_TASK = "taskId"
    const val EXTRA_DATE = "date"

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Recordatorios de tareas", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Aviso a la hora de cada tarea"
            },
        )
    }

    /** ¿Esta tarea me recuerda a mí? (privada o asignada a mí) */
    private fun isMine(t: TaskEntity, myMemberId: String?): Boolean =
        t.groupId == null || (myMemberId != null && t.assigneeId == myMemberId)

    private fun pending(context: Context, taskId: String, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
            .putExtra(EXTRA_TASK, taskId)
        return PendingIntent.getBroadcast(context, taskId.hashCode(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    fun rescheduleAll(context: Context, tasks: List<TaskEntity>, myMemberId: String?) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (t in tasks) {
            val active = !t.deleted && t.remind && t.timeMinutes != null && isMine(t, myMemberId)
            val next = if (active) t.nextAlarm() else null
            if (next == null) {
                pending(context, t.id, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
                continue
            }
            val pi = pending(context, t.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    fun notify(context: Context, task: TaskEntity, date: Long) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val code = task.id.hashCode()
        val open = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context, code + 1,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_DONE)
                .putExtra(EXTRA_TASK, task.id)
                .putExtra(EXTRA_DATE, date),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(task.timeMinutes?.let { "Tarea de las ${formatTime(it)}" } ?: "Tarea pendiente")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Hecha", done)
            .build()
        NotificationManagerCompat.from(context).notify(code, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(ReminderScheduler.EXTRA_TASK) ?: return
        val c = context.container
        val result = goAsync()
        c.scope.launch {
            try {
                val task = c.dao.task(taskId)
                when (intent.action) {
                    ReminderScheduler.ACTION_REMIND -> {
                        if (task != null && !task.deleted) {
                            val day = today().toEpochDay()
                            val already = c.dao.completion(CompletionEntity.idFor(task.id, day))?.done == true
                            if (!already) ReminderScheduler.notify(context, task, day)
                        }
                        c.scheduleReminders()
                    }
                    ReminderScheduler.ACTION_DONE -> {
                        val date = intent.getLongExtra(ReminderScheduler.EXTRA_DATE, today().toEpochDay())
                        if (task != null) c.repo.setDone(task, date, true)
                        NotificationManagerCompat.from(context).cancel(taskId.hashCode())
                    }
                }
            } finally {
                result.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Crear el contenedor (TareasApp.onCreate) ya reprograma todo; esto lo asegura.
        context.container.scheduleReminders()
    }
}
