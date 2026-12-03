package com.venky.reminder.ui.backup

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.venky.reminder.backup.BackupInfo
import com.venky.reminder.backup.RestoreMode
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsSwitchRow
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.BsWarningAlert
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.theme.LocalBsColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val whenFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun formatAt(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(whenFormat)

/** Google Drive backup (like WhatsApp's chat backup), plus saving to and restoring from a file. */
@Composable
fun BackupScreen(viewModel: BackupViewModel, onMessage: (String) -> Unit) {
    val info by viewModel.info.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver

    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onAuthResult(result.resultCode == Activity.RESULT_OK, result.data)
    }
    LaunchedEffect(viewModel) {
        viewModel.authNeeded.collect { authLauncher.launch(IntentSenderRequest.Builder(it).build()) }
    }
    LaunchedEffect(viewModel) { viewModel.messages.collect(onMessage) }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportTo(resolver, uri)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFrom(resolver, uri)
    }

    val busy = state.busy != null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .readableWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            "Back up your reminders to your Google Drive, and get them back when you reinstall the app or " +
                "change phones. The backup is in a hidden app folder that only NeverForget can see.",
            style = MaterialTheme.typography.bodyMedium,
        )

        GoogleAccount(info, busy, onConnect = viewModel::connect, onDisconnect = viewModel::disconnect)

        if (info.email != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BsLabel("Last backup", heading = true)
                Text(
                    info.lastBackupAt?.let {
                        "${formatAt(it)} · ${if (info.lastBackupCount == 1) "1 reminder" else "${info.lastBackupCount} reminders"}"
                    } ?: "Not backed up yet",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            BsButton("Back up now", onClick = viewModel::backUpNow, enabled = !busy, modifier = Modifier.fillMaxWidth())
            BsSwitchRow(
                label = "Back up every day",
                help = "Automatically, when the phone is online",
                checked = info.autoDaily,
                onCheckedChange = viewModel::setAutoDaily,
            )
            BsButton(
                "Restore from Google Drive",
                onClick = viewModel::restoreFromDrive,
                enabled = !busy,
                variant = BsVariant.OUTLINE_PRIMARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        state.busy?.let { Busy(it) }
        state.error?.let { BsWarningAlert(it, action = "OK", onAction = viewModel::clearError) }

        HorizontalDivider(color = LocalBsColors.current.border)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BsLabel("Backup file", heading = true)
            BsHelp("Works without a Google account. Keep the file anywhere, for example in Downloads or send it to yourself.")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BsButton(
                    "Save to file",
                    onClick = { saveFile.launch("NeverForget-backup-${LocalDate.now()}.json") },
                    enabled = !busy,
                    variant = BsVariant.OUTLINE_SECONDARY,
                    modifier = Modifier.weight(1f),
                )
                BsButton(
                    "Restore from file",
                    onClick = { openFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                    enabled = !busy,
                    variant = BsVariant.OUTLINE_SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    state.pendingRestore?.let { pending ->
        RestoreDialog(pending, onChoose = viewModel::confirmRestore, onCancel = viewModel::cancelRestore)
    }
}

@Composable
private fun GoogleAccount(info: BackupInfo, busy: Boolean, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BsLabel("Google account", heading = true)
        if (info.email == null) {
            BsButton("Connect Google account", onClick = onConnect, enabled = !busy, modifier = Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.email, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDisconnect, enabled = !busy) { Text("Disconnect", color = LocalBsColors.current.link) }
            }
            if (info.needsSignIn) {
                BsWarningAlert("Google needs you to sign in again before backups can continue.", action = "Sign in", onAction = onConnect)
            }
        }
    }
}

@Composable
private fun Busy(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 3.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Restore everything over the current list, or add the backup to it. */
@Composable
fun RestoreDialog(pending: PendingRestore, onChoose: (RestoreMode) -> Unit, onCancel: () -> Unit) {
    val count = pending.backup.reminders.size
    val reminders = if (count == 1) "1 reminder" else "$count reminders"
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Restore reminders?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Backup from ${pending.source}: $reminders, saved ${formatAt(pending.backup.createdAt)}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (pending.currentCount > 0) {
                    Text(
                        "You have ${pending.currentCount} reminder${if (pending.currentCount == 1) "" else "s"} now. " +
                            "Replace them, or add the backup to them?",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    "Reminders that came due while the app was gone won't ring; repeats continue from their next time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalBsColors.current.muted,
                )
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pending.currentCount == 0) {
                    BsButton("Restore", onClick = { onChoose(RestoreMode.REPLACE) })
                } else {
                    BsButton("Add to my list", onClick = { onChoose(RestoreMode.ADD) })
                    BsButton("Replace my list", onClick = { onChoose(RestoreMode.REPLACE) }, variant = BsVariant.DANGER)
                }
                TextButton(onClick = onCancel) { Text("Cancel", color = LocalBsColors.current.link) }
            }
        },
    )
}

/** After a fresh install with nothing in the list: offer to bring reminders back. */
@Composable
fun FirstRestoreDialog(onRestore: () -> Unit, onNotNow: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNotNow,
        title = { Text("Restore your reminders?") },
        text = {
            Text(
                "If you backed up NeverForget to Google Drive before, sign in to bring your reminders back.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = { BsButton("Restore from Google Drive", onClick = onRestore) },
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now", color = LocalBsColors.current.link) } },
    )
}
