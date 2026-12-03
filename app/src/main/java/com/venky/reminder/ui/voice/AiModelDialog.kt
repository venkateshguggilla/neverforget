package com.venky.reminder.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.venky.reminder.ai.AiStatus
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.BsWarningAlert
import com.venky.reminder.ui.theme.LocalBsColors

/** Shows the AI model's download and lets the user hurry it, retry it or remove the model. */
@Composable
fun AiModelDialog(
    status: AiStatus,
    onDownload: () -> Unit,
    onUseMobileData: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("On-device AI") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "When the voice parser doesn't understand you, Google's Gemma model reads the request " +
                        "on your phone. Nothing you say leaves the phone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                ) {
                    BsLabel("Status", heading = true)
                    StatusLine(status)
                }
                Text(
                    "The model is downloaded once (about 2.6 GB, on Wi-Fi) and checked before use.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalBsColors.current.muted,
                )
            }
        },
        confirmButton = {
            when (status) {
                AiStatus.NotDownloaded -> BsButton("Download", onClick = onDownload)
                is AiStatus.Failed -> BsButton("Try again", onClick = onDownload)
                AiStatus.WaitingForWifi -> BsButton("Use mobile data", onClick = onUseMobileData, semanticsLabel = "Download now using mobile data")
                else -> BsButton("Close", onClick = onDismiss)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val closeIsConfirm = status !is AiStatus.NotDownloaded && status !is AiStatus.Failed && status !is AiStatus.WaitingForWifi
                if (!closeIsConfirm) TextButton(onClick = onDismiss) { Text("Close", color = LocalBsColors.current.link) }
                if (status is AiStatus.Ready) {
                    BsButton("Remove", onClick = onRemove, variant = BsVariant.OUTLINE_SECONDARY, semanticsLabel = "Remove the AI model")
                }
            }
        },
    )
}

@Composable
private fun StatusLine(status: AiStatus) {
    when (status) {
        AiStatus.NotDownloaded -> Text("Not downloaded. Voice uses the built-in parser only.")
        AiStatus.WaitingForWifi -> Text("Waiting for Wi-Fi to download the model.")
        AiStatus.WaitingForNetwork -> Text("Waiting for a connection to continue the download.")
        is AiStatus.Downloading -> {
            Text(
                if (status.doneBytes == 0L) "Starting the download…"
                else "Downloading: ${status.percent}% (${status.doneBytes / MB} of ${status.totalBytes / MB} MB)"
            )
            LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
        AiStatus.Verifying -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 3.dp)
            Text("Checking the download…")
        }
        is AiStatus.Ready -> Text("Ready (${status.sizeMb} MB on the phone).")
        is AiStatus.Failed -> BsWarningAlert(status.message)
    }
}

private const val MB = 1_000_000L
