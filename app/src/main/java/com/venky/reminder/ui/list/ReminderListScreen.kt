package com.venky.reminder.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.R
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.ui.bs.BsBadge
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsListGroup
import com.venky.reminder.ui.bs.BsSwitch
import com.venky.reminder.ui.theme.LocalBsColors

@Composable
fun ReminderListScreen(
    onAdd: () -> Unit,
    onEdit: (ReminderEntity) -> Unit,
    onUndoable: (message: String, undo: () -> Unit) -> Unit,
    viewModel: ReminderListViewModel = viewModel(factory = ReminderListViewModel.Factory),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val current = groups ?: return

    if (current.isEmpty) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    "No reminders yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = LocalBsColors.current.muted,
                    textAlign = TextAlign.Center,
                )
                BsButton("+ New reminder", onClick = onAdd)
            }
        }
        return
    }

    val onDelete: (ReminderEntity) -> Unit = { reminder ->
        viewModel.delete(reminder)
        onUndoable("Deleted \"${reminder.title}\"") { viewModel.undoDelete(reminder) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val success = LocalBsColors.current.success
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        section("Upcoming", primary, current.upcoming, onEdit, viewModel::setEnabled, onDelete)
        section("Paused", secondary, current.paused, onEdit, viewModel::setEnabled, onDelete)
        section("Done", success, current.done, onEdit, viewModel::setEnabled, onDelete)
        item { Spacer(Modifier.padding(bottom = 16.dp)) }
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(8.dp))
                BsBadge(reminders.size.toString(), badgeColor)
            }
            BsListGroup {
                reminders.forEach { reminder ->
                    Item(onClick = { onEdit(reminder) }) {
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
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                reminder.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (status == ReminderStatus.DONE) LocalBsColors.current.muted else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (status == ReminderStatus.DONE) {
                Spacer(Modifier.width(8.dp))
                BsBadge("Done", LocalBsColors.current.success)
            }
        }
        Text(reminder.summary(), style = MaterialTheme.typography.bodySmall, color = LocalBsColors.current.muted)
    }
    // A finished reminder can't be resumed; editing it gives it a new time instead.
    if (status != ReminderStatus.DONE) {
        BsSwitch(checked = reminder.enabled, onCheckedChange = { onToggle(reminder, it) })
    }
    IconButton(onClick = { onDelete(reminder) }) {
        Icon(
            painterResource(R.drawable.ic_delete),
            contentDescription = "Delete ${reminder.title}",
            tint = MaterialTheme.colorScheme.error,
        )
    }
}
