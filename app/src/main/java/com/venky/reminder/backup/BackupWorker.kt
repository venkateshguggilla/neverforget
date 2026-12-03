package com.venky.reminder.backup

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.venky.reminder.ReminderApp

/** The daily automatic backup to Google Drive. Quietly waits for the user if sign-in expired. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backup = (applicationContext as ReminderApp).backup
        return try {
            val token = backup.silentToken() ?: return Result.success() // the Backup screen asks to sign in
            backup.backUp(token)
            Result.success()
        } catch (e: DriveException) {
            Log.w("BackupWorker", "Daily backup failed", e)
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
