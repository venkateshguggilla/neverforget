package com.venky.reminder

import android.app.Application
import com.venky.reminder.alarm.AlarmScheduler
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.alarm.ReminderNotifier
import com.venky.reminder.data.ReminderDatabase
import com.venky.reminder.data.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderApp : Application() {
    /** For work that must outlive a screen, e.g. broadcast receivers. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val repository: ReminderRepository by lazy {
        ReminderRepository(ReminderDatabase.create(this).reminderDao())
    }

    val scheduler: AlarmScheduler by lazy { AlarmScheduler(this) }

    val engine: ReminderEngine by lazy { ReminderEngine(this, repository, scheduler) }

    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.createChannels(this)
        // A force-stop clears alarms without any broadcast, so re-arm whenever the process starts.
        scope.launch { engine.restoreAll() }
    }
}
