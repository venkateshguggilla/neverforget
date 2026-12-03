package com.venky.reminder.ui.backup

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.backup.Backup
import com.venky.reminder.backup.BackupCodec
import com.venky.reminder.backup.BackupException
import com.venky.reminder.backup.BackupInfo
import com.venky.reminder.backup.BackupManager
import com.venky.reminder.backup.DriveAuth
import com.venky.reminder.backup.DriveException
import com.venky.reminder.backup.RestoreMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A backup read from Drive or a file, waiting for the user to choose how to restore it. */
data class PendingRestore(val backup: Backup, val source: String, val currentCount: Int)

data class BackupUiState(
    /** What's happening now ("Backing up…"), or null when idle. */
    val busy: String? = null,
    val error: String? = null,
    val pendingRestore: PendingRestore? = null,
    /** Shown once after a fresh install with an empty list. */
    val offerFirstRestore: Boolean = false,
)

class BackupViewModel(private val manager: BackupManager) : ViewModel() {
    val info: StateFlow<BackupInfo> = manager.info

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    /** Google needs the user to pick an account or allow access: launch this. */
    private val _authNeeded = Channel<PendingIntent>(Channel.BUFFERED)
    val authNeeded: Flow<PendingIntent> = _authNeeded.receiveAsFlow()

    /** One-line results for the snackbar. */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** What to do once Google hands over a token after [authNeeded]. */
    private var afterAuth: (suspend (String) -> Unit)? = null

    init {
        viewModelScope.launch {
            if (!manager.restoreOffered && manager.reminderCount() == 0) {
                _state.update { it.copy(offerFirstRestore = true) }
            }
        }
    }

    fun dismissFirstRestore() {
        manager.restoreOffered = true
        _state.update { it.copy(offerFirstRestore = false) }
    }

    fun connect() = withToken("Connecting…", forceNew = true) { token ->
        val email = manager.connected(token)
        // Like WhatsApp: a new device with an empty list goes straight to its backup.
        val backup = manager.findBackup(token)
        if (backup != null && backup.reminders.isNotEmpty()) {
            offerRestore(backup, "Google Drive")
        } else {
            _messages.send("Connected to $email")
        }
    }

    fun backUpNow() = withToken("Backing up…") { token ->
        val count = manager.backUp(token)
        _messages.send(if (count == 1) "Backed up 1 reminder" else "Backed up $count reminders")
    }

    fun restoreFromDrive() = withToken("Looking for a backup…") { token ->
        val backup = manager.findBackup(token)
        if (backup == null || backup.reminders.isEmpty()) {
            _messages.send("No backup found in ${manager.info.value.email ?: "this account"}")
        } else {
            offerRestore(backup, "Google Drive")
        }
    }

    fun disconnect() = run("Disconnecting…") {
        manager.disconnect()
        _messages.send("Disconnected. Your backup stays in your Google Drive.")
    }

    fun setAutoDaily(on: Boolean) = manager.setAutoDaily(on)

    fun confirmRestore(mode: RestoreMode) {
        val pending = _state.value.pendingRestore ?: return
        _state.update { it.copy(pendingRestore = null) }
        run("Restoring…") {
            val count = manager.restore(pending.backup, mode)
            manager.restoreOffered = true
            _state.update { it.copy(offerFirstRestore = false) }
            _messages.send(
                when {
                    count == 0 && mode == RestoreMode.ADD -> "Everything in that backup is already in your list"
                    count == 1 -> "Restored 1 reminder"
                    else -> "Restored $count reminders"
                }
            )
        }
    }

    fun cancelRestore() = _state.update { it.copy(pendingRestore = null) }

    fun clearError() = _state.update { it.copy(error = null) }

    /** The user came back from Google's account / permission screen. */
    fun onAuthResult(ok: Boolean, data: Intent?) {
        val next = afterAuth ?: return
        afterAuth = null
        if (!ok) return // the user backed out of Google's screen
        run("Working…") { next(manager.drive.resultFromIntent(data)) }
    }

    // --- file ---

    fun exportTo(resolver: ContentResolver, uri: Uri) = run("Saving…") {
        val (text, count) = manager.exportText()
        withContext(Dispatchers.IO) {
            resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                ?: throw BackupException("Couldn't write to that file.")
        }
        _messages.send(if (count == 1) "Saved 1 reminder" else "Saved $count reminders")
    }

    fun importFrom(resolver: ContentResolver, uri: Uri) = run("Reading the file…") {
        val text = withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: throw BackupException("Couldn't open that file.")
        }
        val backup = BackupCodec.decode(text)
        if (backup.reminders.isEmpty()) _messages.send("That backup has no reminders") else offerRestore(backup, "file")
    }

    // --- plumbing ---

    private suspend fun offerRestore(backup: Backup, source: String) {
        _state.update { it.copy(pendingRestore = PendingRestore(backup, source, manager.reminderCount())) }
    }

    /**
     * Runs [action] with a Drive token: silently when the account already allowed it, otherwise
     * after Google's account / permission screen. [forceNew] always shows the account picker.
     */
    private fun withToken(busy: String, forceNew: Boolean = false, action: suspend (String) -> Unit) = run(busy) {
        val email = if (forceNew) null else manager.info.value.email
        when (val auth = manager.drive.authorize(email)) {
            is DriveAuth.Granted -> {
                if (manager.info.value.email == null) manager.connected(auth.token)
                action(auth.token)
            }
            is DriveAuth.NeedsUser -> {
                afterAuth = { token ->
                    if (manager.info.value.email == null || forceNew) manager.connected(token)
                    action(token)
                }
                _authNeeded.send(auth.intent)
            }
        }
    }

    private fun run(busy: String?, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = busy, error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: DriveException) {
                _state.update { it.copy(error = e.message) }
            } catch (e: BackupException) {
                _state.update { it.copy(error = e.message) }
            } catch (e: Exception) {
                Log.w("Backup", "Failed", e)
                _state.update { it.copy(error = "Something went wrong: ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { BackupViewModel((this[APPLICATION_KEY] as ReminderApp).backup) }
        }
    }
}
