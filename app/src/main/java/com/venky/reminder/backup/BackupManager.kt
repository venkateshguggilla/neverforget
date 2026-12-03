package com.venky.reminder.backup

import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/** What the Backup screen shows. */
data class BackupInfo(
    /** The connected Google account, or null. */
    val email: String? = null,
    val lastBackupAt: Long? = null,
    val lastBackupCount: Int = 0,
    val autoDaily: Boolean = true,
    /** Google stopped accepting the saved sign-in; automatic backup waits for the user. */
    val needsSignIn: Boolean = false,
)

/**
 * Backs reminders up to the connected Google account's Drive (hidden app folder) and restores
 * them, like WhatsApp's chat backup. Settings live in their own preferences file, which Android's
 * own device backup leaves out, so a fresh install always starts by asking.
 */
class BackupManager(
    private val context: Context,
    private val repository: ReminderRepository,
    private val engine: ReminderEngine,
) {
    val drive = GoogleDrive(context)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _info = MutableStateFlow(readInfo())
    val info: StateFlow<BackupInfo> = _info.asStateFlow()

    private fun readInfo() = BackupInfo(
        email = prefs.getString(KEY_EMAIL, null),
        lastBackupAt = prefs.getLong(KEY_LAST_AT, 0).takeIf { it > 0 },
        lastBackupCount = prefs.getInt(KEY_LAST_COUNT, 0),
        autoDaily = prefs.getBoolean(KEY_AUTO, true),
        needsSignIn = prefs.getBoolean(KEY_NEEDS_SIGN_IN, false),
    )

    private fun update(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit(commit = true, action = block)
        _info.value = readInfo()
    }

    /** First launch after an install: offer to restore once. */
    var restoreOffered: Boolean
        get() = prefs.getBoolean(KEY_RESTORE_OFFERED, false)
        set(value) = prefs.edit { putBoolean(KEY_RESTORE_OFFERED, value) }

    // --- account ---

    /** Remembers the account behind [token] and turns automatic backup on. */
    suspend fun connected(token: String): String {
        val email = drive.email(token)
        update {
            putString(KEY_EMAIL, email)
            putBoolean(KEY_NEEDS_SIGN_IN, false)
        }
        scheduleDaily()
        return email
    }

    suspend fun disconnect() {
        val email = _info.value.email ?: return
        drive.revoke(email)
        update {
            remove(KEY_EMAIL)
            remove(KEY_LAST_AT)
            remove(KEY_LAST_COUNT)
            putBoolean(KEY_NEEDS_SIGN_IN, false)
        }
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun setAutoDaily(on: Boolean) {
        update { putBoolean(KEY_AUTO, on) }
        if (on) scheduleDaily() else WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    /** Keeps the daily backup queued (it's dropped if the app's data is cleared). */
    fun scheduleDaily() {
        val info = _info.value
        if (info.email == null || !info.autoDaily) return
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    // --- backup and restore ---

    /** A token without asking the user, or null when they need to sign in again. */
    suspend fun silentToken(): String? {
        val email = _info.value.email ?: return null
        return when (val auth = drive.authorize(email)) {
            is DriveAuth.Granted -> auth.token
            is DriveAuth.NeedsUser -> {
                update { putBoolean(KEY_NEEDS_SIGN_IN, true) }
                null
            }
        }
    }

    /** Uploads every reminder; returns how many. Retries once with a fresh token if Google says it expired. */
    suspend fun backUp(token: String): Int = withFreshToken(token) { t ->
        val reminders = repository.getAll()
        val existing = drive.find(t)
        drive.upload(t, existing?.id, BackupCodec.encode(reminders))
        update {
            putLong(KEY_LAST_AT, System.currentTimeMillis())
            putInt(KEY_LAST_COUNT, reminders.size)
            putBoolean(KEY_NEEDS_SIGN_IN, false)
        }
        reminders.size
    }

    /** The backup in Drive, read and checked, or null when there's none. */
    suspend fun findBackup(token: String): Backup? = withFreshToken(token) { t ->
        val file = drive.find(t) ?: return@withFreshToken null
        BackupCodec.decode(drive.download(t, file.id))
    }

    suspend fun restore(backup: Backup, mode: RestoreMode): Int = engine.restoreBackup(backup.reminders, mode)

    /** For saving to a file the user picks. */
    suspend fun exportText(): Pair<String, Int> {
        val reminders = repository.getAll()
        return BackupCodec.encode(reminders) to reminders.size
    }

    suspend fun reminderCount(): Int = repository.getAll().size

    private suspend fun <T> withFreshToken(token: String, block: suspend (String) -> T): T = try {
        block(token)
    } catch (e: DriveException.Unauthorized) {
        drive.clearToken(token)
        val fresh = silentToken() ?: throw e
        block(fresh)
    }

    companion object {
        const val PREFS = "backup"
        private const val KEY_EMAIL = "email"
        private const val KEY_LAST_AT = "last_backup_at"
        private const val KEY_LAST_COUNT = "last_backup_count"
        private const val KEY_AUTO = "auto_daily"
        private const val KEY_NEEDS_SIGN_IN = "needs_sign_in"
        private const val KEY_RESTORE_OFFERED = "restore_offered"
        private const val WORK_NAME = "drive_backup_daily"
    }
}
