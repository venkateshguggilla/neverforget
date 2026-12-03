package com.venky.reminder.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.venky.reminder.R
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsListGroup
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.BsWarningAlert
import com.venky.reminder.ui.list.summary
import com.venky.reminder.ui.theme.LocalBsColors

/**
 * Confirms a spoken delete or change before anything happens: which reminder was found,
 * and (for a change) how it looks before and after.
 */
@Composable
fun VoiceManageDialog(
    state: VoiceManage,
    onConfirm: () -> Unit,
    onPick: (ReminderEntity) -> Unit,
    onTryAgain: () -> Unit,
    onDismiss: () -> Unit,
    viaAi: Boolean = false,
) {
    val title = when (state) {
        is VoiceManage.ConfirmDelete -> "Delete this reminder?"
        is VoiceManage.ConfirmEdit -> if (state.after != null) "Change this reminder?" else "Can't change that"
        is VoiceManage.Pick -> "Which one?"
        is VoiceManage.NotFound -> "Reminder not found"
        is VoiceManage.Thinking -> "Thinking\u2026"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "“${state.heard}”",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = LocalBsColors.current.muted,
                    modifier = Modifier.semantics { contentDescription = "You said: ${state.heard}" },
                )
                if (viaAi) AiNote()
                when (state) {
                    is VoiceManage.ConfirmDelete -> ReminderCard(state.target)
                    is VoiceManage.ConfirmEdit -> {
                        if (state.after != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                BsLabel("Now", heading = true)
                                ReminderCard(state.before, muted = true)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                BsLabel("After", heading = true)
                                ReminderCard(state.after)
                            }
                        } else {
                            ReminderCard(state.before)
                            BsWarningAlert(state.problem ?: "I didn't catch the change.")
                        }
                    }
                    is VoiceManage.Pick -> {
                        Text("More than one reminder fits. Pick the one you meant.", style = MaterialTheme.typography.bodyMedium)
                        BsListGroup {
                            state.candidates.forEach { r ->
                                Item(onClick = { onPick(r) }, onClickLabel = "Choose") { ReminderLine(r) }
                            }
                        }
                    }
                    is VoiceManage.NotFound -> BsWarningAlert(state.message)
                    is VoiceManage.Thinking -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Text("Reading that with the on-device AI", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is VoiceManage.ConfirmDelete ->
                    BsButton("Delete", onClick = onConfirm, variant = BsVariant.DANGER, enabled = !state.busy)
                is VoiceManage.ConfirmEdit ->
                    if (state.after != null) {
                        BsButton("Save", onClick = onConfirm, enabled = !state.busy)
                    } else {
                        BsButton("Try again", onClick = onTryAgain)
                    }
                is VoiceManage.NotFound -> BsButton("Try again", onClick = onTryAgain)
                is VoiceManage.Pick, is VoiceManage.Thinking -> Unit
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = LocalBsColors.current.link) }
                val canConfirm = state is VoiceManage.ConfirmDelete || (state is VoiceManage.ConfirmEdit && state.after != null)
                if (canConfirm) BsButton("Try again", onClick = onTryAgain, variant = BsVariant.OUTLINE_PRIMARY)
            }
        },
    )
}

/** Says the card came from the on-device model, so an odd result is easier to understand. */
@Composable
fun AiNote() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(
            painterResource(R.drawable.ic_ai),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp).size(18.dp),
        )
        Text("Understood by on-device AI", style = MaterialTheme.typography.bodySmall, color = LocalBsColors.current.muted)
    }
}

@Composable
private fun ReminderCard(reminder: ReminderEntity, muted: Boolean = false) {
    BsListGroup { Item { ReminderLine(reminder, muted) } }
}

/** Icon, title, schedule and alert style, read as one sentence by TalkBack. */
@Composable
private fun ReminderLine(reminder: ReminderEntity, muted: Boolean = false) {
    val isAlarm = reminder.alertStyle == AlertStyle.ALARM
    val kind = if (isAlarm) "Alarm" else "Notification"
    val summary = reminder.summary()
    val color = if (muted) LocalBsColors.current.muted else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "${reminder.title}, $summary, $kind" },
    ) {
        Icon(
            painterResource(if (isAlarm) R.drawable.ic_alarm else R.drawable.ic_stat_notify),
            contentDescription = null,
            tint = if (isAlarm && !muted) MaterialTheme.colorScheme.primary else LocalBsColors.current.muted,
            modifier = Modifier.padding(end = 12.dp).size(24.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(reminder.title, style = MaterialTheme.typography.bodyLarge, color = color)
            Text("$summary · $kind", style = MaterialTheme.typography.bodySmall, color = LocalBsColors.current.muted)
        }
    }
}
