package com.venky.reminder.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.R
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.ui.bs.BsBadge
import com.venky.reminder.ui.bs.BsListGroup
import com.venky.reminder.ui.bs.BsSwitch
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.theme.LocalBsColors

/** Space under the last row so the floating voice and "New reminder" buttons never cover it. */
private val FabClearance = 168.dp

@Composable
fun ReminderListScreen(
    onEdit: (ReminderEntity) -> Unit,
    onUndoable: (message: String, undo: () -> Unit) -> Unit,
    viewModel: ReminderListViewModel = viewModel(factory = ReminderListViewModel.Factory),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    // The database answers in milliseconds; a spinner would only flash.
    val current = groups ?: return

    if (current.isEmpty) {
        EmptyState()
        return
    }

    val onDelete: (ReminderEntity) -> Unit = { reminder ->
        viewModel.delete(reminder)
        onUndoable("Deleted \"${reminder.title}\"") { viewModel.undoDelete(reminder) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val success = LocalBsColors.current.success
    LazyColumn(
        modifier = Modifier.fillMaxSize().readableWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = FabClearance),
    ) {
        section("Upcoming", primary, current.upcoming, onEdit, viewModel::setEnabled, onDelete)
        section("Paused", secondary, current.paused, onEdit, viewModel::setEnabled, onDelete)
        section("Done", success, current.done, onEdit, viewModel::setEnabled, onDelete)
    }
}

@Composable
private fun EmptyState() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(R.drawable.ic_stat_notify),
                contentDescription = null,
                tint = LocalBsColors.current.muted,
                modifier = Modifier.size(48.dp),
            )
            Text(
                "No reminders yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Tap New reminder to add your first one.",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBsColors.current.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** An `<h6>` with a count badge, then the reminders in one `.list-group`. */
private fun LazyListScope.section(
    title: String,
    badgeColor: Color,
    reminders: List<ReminderEntity>,
    onEdit: (ReminderEntity) -> Unit,
    onToggle: (ReminderEntity, Boolean) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
) {
    if (reminders.isEmpty()) return
    item(key = "section-$title") {
        Column {
            val count = if (reminders.size == 1) "1 reminder" else "${reminders.size} reminders"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 20.dp, bottom = 8.dp)
                    // One heading stop: "Upcoming, 2 reminders", instead of the title and a bare "2".
                    .clearAndSetSemantics {
                        heading()
                        contentDescription = "$title, $count"
                    },
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.width(8.dp))
                BsBadge(reminders.size.toString(), badgeColor)
            }
            BsListGroup {
                reminders.forEach { reminder ->
                    val status = reminder.status
                    Item(
                        onClick = { onEdit(reminder) },
                        onClickLabel = "Edit",
                        actions = buildList {
                            if (status != ReminderStatus.DONE) {
                                val label = if (reminder.enabled) "Pause" else "Resume"
                                add(CustomAccessibilityAction(label) { onToggle(reminder, !reminder.enabled); true })
                            }
                            add(CustomAccessibilityAction("Delete") { onDelete(reminder); true })
                        },
                    ) {
                        ReminderRowContent(reminder, onToggle, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ReminderRowContent(
    reminder: ReminderEntity,
    onToggle: (ReminderEntity, Boolean) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
) {
    val status = reminder.status
    val isAlarm = reminder.alertStyle == AlertStyle.ALARM
    // Alarm clock vs bell, plus an "Alarm" badge, so the difference isn't carried by the icon alone.
    Icon(
        painterResource(if (isAlarm) R.drawable.ic_alarm else R.drawable.ic_stat_notify),
        contentDescription = if (isAlarm) "Alarm" else "Notification",
        tint = if (isAlarm && status != ReminderStatus.DONE) MaterialTheme.colorScheme.primary else LocalBsColors.current.muted,
        modifier = Modifier.padding(end = 12.dp).size(24.dp),
    )
    Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                reminder.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (status == ReminderStatus.DONE) LocalBsColors.current.muted else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isAlarm) {
                Spacer(Modifier.width(8.dp))
                // The icon already says "Alarm" to screen readers.
                BsBadge("Alarm", LocalBsColors.current.warning, modifier = Modifier.clearAndSetSemantics {})
            }
            if (status == ReminderStatus.DONE) {
                Spacer(Modifier.width(8.dp))
                BsBadge("Done", LocalBsColors.current.success)
            }
        }
        Text(reminder.summary(), style = MaterialTheme.typography.bodySmall, color = LocalBsColors.current.muted)
    }
    // A finished reminder can't be resumed; editing it gives it a new time instead.
    if (status != ReminderStatus.DONE) {
        BsSwitch(
            checked = reminder.enabled,
            onCheckedChange = { onToggle(reminder, it) },
            // Otherwise TalkBack says only "Switch, on" with nothing to say what it controls.
            modifier = Modifier.semantics { contentDescription = "Active: ${reminder.title}" },
        )
    }
    IconButton(onClick = { onDelete(reminder) }) {
        Icon(
            painterResource(R.drawable.ic_delete),
            contentDescription = "Delete ${reminder.title}",
            tint = MaterialTheme.colorScheme.error,
        )
    }
}
