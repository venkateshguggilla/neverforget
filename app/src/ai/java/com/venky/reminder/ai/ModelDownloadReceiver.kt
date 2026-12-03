package com.venky.reminder.ai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.venky.reminder.ReminderApp

/**
 * The download manager says a download ended: check and install the model now, rather than
 * the next time the app happens to be opened. It only looks at the app's own download.
 */
class ModelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as ReminderApp).ai?.start()
    }
}
