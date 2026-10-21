package com.venky.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.venky.reminder.ReminderApp
import kotlinx.coroutines.launch

/** Alarms going off, and the Snooze / Done buttons on reminder notifications. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (id < 0) return
        val app = context.applicationContext as ReminderApp

        val work: suspend () -> Unit = when (intent.action) {
            ACTION_FIRE -> {
                val kind = intent.getStringExtra(EXTRA_KIND)?.let(AlarmKind::valueOf) ?: AlarmKind.MAIN
                ({ app.engine.onAlarm(id, kind) })
            }
            ACTION_SNOOZE -> {
                val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, ReminderNotifier.DEFAULT_SNOOZE_MINUTES)
                ({ app.engine.snooze(id, minutes) })
            }
            ACTION_DONE -> ({ app.engine.done(id) })
            else -> return
        }

        val pending = goAsync()
        app.scope.launch {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.venky.reminder.action.FIRE"
        const val ACTION_SNOOZE = "com.venky.reminder.action.SNOOZE"
        const val ACTION_DONE = "com.venky.reminder.action.DONE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_KIND = "kind"
        const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"
    }
}
