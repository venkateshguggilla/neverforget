package com.venky.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.venky.reminder.ReminderApp
import kotlinx.coroutines.launch

/** Rebuilds alarms when the system may have dropped or shifted them. */
class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val app = context.applicationContext as ReminderApp
        val pending = goAsync()
        app.scope.launch {
            try {
                app.engine.restoreAll()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
