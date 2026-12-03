package com.tareas.diarias

import android.app.Application
import android.content.Context
import com.tareas.diarias.data.AppDatabase
import com.tareas.diarias.data.Prefs
import com.tareas.diarias.data.Repository
import com.tareas.diarias.reminders.ReminderScheduler
import com.tareas.diarias.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TareasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}

class AppContainer(private val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db = AppDatabase.create(app)
    val dao = db.dao()
    val prefs = Prefs(app)
    val sync = SyncManager(app, dao, prefs, scope) { scheduleReminders() }
    val repo = Repository(dao, prefs, sync) { scheduleReminders() }

    private var reminderJob: Job? = null

    fun start() {
        ReminderScheduler.createChannel(app)
        sync.restart()
        scheduleReminders()
    }

    /** Reprograma los recordatorios (agrupa varios cambios seguidos). */
    @Synchronized
    fun scheduleReminders() {
        reminderJob?.cancel()
        reminderJob = scope.launch {
            delay(800)
            ReminderScheduler.rescheduleAll(app, dao.allTasksIncludingDeleted(), prefs.myMemberId.value)
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as TareasApp).container
