package com.venky.reminder

import android.app.Application
import com.venky.reminder.ai.AiFactory
import com.venky.reminder.backup.BackupManager
import com.venky.reminder.ai.VoiceAi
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

    /** Backup to the user's Google Drive, and restore from it. */
    val backup: BackupManager by lazy { BackupManager(this, repository, engine) }

    /** The on-device model; null in the plain NeverForget app. */
    val ai: VoiceAi? by lazy { AiFactory.create(this, scope) }

    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.createChannels(this)
        // A force-stop clears alarms without any broadcast, so re-arm whenever the process starts.
        scope.launch { engine.restoreAll() }
        // NeverForget AI: fetch the model on first run (Wi-Fi only), or resume where it left off.
        ai?.start()
        // Re-queue the daily Drive backup in case it was dropped (it no-ops when not connected).
        backup.scheduleDaily()
    }
}
