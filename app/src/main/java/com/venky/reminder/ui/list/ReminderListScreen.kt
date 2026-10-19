package com.venky.reminder.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.R
import com.venky.reminder.data.ReminderEntity

@Composable
fun ReminderListScreen(
    onEdit: (ReminderEntity) -> Unit,
    onUndoable: (message: String, undo: () -> Unit) -> Unit,
    viewModel: ReminderListViewModel = viewModel(factory = ReminderListViewModel.Factory),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val current = groups ?: return

    if (current.isEmpty) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "No reminders yet. Add one from the Simple or Advanced tab.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val onDelete: (ReminderEntity) -> Unit = { reminder ->
        viewModel.delete(reminder)
        onUndoable("Deleted \"${reminder.title}\"") { viewModel.undoDelete(reminder) }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        section("Upcoming", current.upcoming, onEdit, viewModel::setEnabled, onDelete)
        section("Paused", current.paused, onEdit, viewModel::setEnabled, onDelete)
        section("Done", current.done, onEdit, viewModel::setEnabled, onDelete)
    }
}

private fun LazyListScope.section(
    title: String,
    reminders: List<ReminderEntity>,
    onEdit: (ReminderEntity) -> Unit,
    onToggle: (ReminderEntity, Boolean) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
) {
    if (reminders.isEmpty()) return
    item(key = "header-$title") {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        )
    }
    items(reminders, key = { it.id }) { reminder ->
        ReminderRow(reminder, onEdit, onToggle, onDelete)
        HorizontalDivider()
    }
}

@Composable
private fun ReminderRow(
    reminder: ReminderEntity,
    onEdit: (ReminderEntity) -> Unit,
    onToggle: (ReminderEntity, Boolean) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
) {
    val status = reminder.status
    ListItem(
        modifier = Modifier.clickable { onEdit(reminder) },
        headlineContent = {
            Text(
                reminder.title,
                textDecoration = if (status == ReminderStatus.DONE) TextDecoration.LineThrough else null,
            )
        },
        supportingContent = { Text(reminder.summary()) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // A finished reminder can't be resumed; editing it gives it a new time instead.
                if (status != ReminderStatus.DONE) {
                    Switch(
                        checked = reminder.enabled,
                        onCheckedChange = { onToggle(reminder, it) },
                    )
                }
                IconButton(onClick = { onDelete(reminder) }) {
                    Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete ${reminder.title}")
                }
            }
        },
    )
}
