package com.venky.reminder.ui.advanced

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.venky.reminder.R
import com.venky.reminder.model.RepeatOnRules
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.theme.LocalBsColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset
import java.time.format.TextStyle

private val CellHeight = 48.dp
private val MarkSize = 40.dp

/** Seven toggles, Monday to Sunday. */
@Composable
fun WeekdayPicker(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    Row(modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach { day ->
            ToggleCell(
                text = day.getDisplayName(TextStyle.SHORT, locale).take(3),
                description = day.getDisplayName(TextStyle.FULL, locale),
                selected = day in selected,
                onToggle = { onToggle(day) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Days 1 to 31 of the month, seven to a row. */
@Composable
fun MonthDayPicker(selected: Set<Int>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (1..31).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    ToggleCell(
                        text = day.toString(),
                        description = "The ${RepeatOnRules.ordinal(day)}",
                        selected = day in selected,
                        onToggle = { onToggle(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Keep the last row's cells the same width as the others.
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** The chosen dates as removable chips, plus a button that adds one from a calendar. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun YearDatesPicker(
    selected: Set<MonthDay>,
    onAdd: (MonthDay) -> Unit,
    onRemove: (MonthDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selected.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                selected.sorted().forEach { date ->
                    val text = "${date.month.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .border(1.dp, LocalBsColors.current.border, MaterialTheme.shapes.small)
                            .padding(start = 12.dp),
                    ) {
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { onRemove(date) }) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = "Remove $text",
                                tint = LocalBsColors.current.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        BsButton("Add a date", onClick = { open = true }, variant = BsVariant.OUTLINE_PRIMARY, modifier = Modifier.fillMaxWidth())
    }
    if (!open) return

    // Any day of the coming year can be picked; only its month and day are kept.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let {
                    onAdd(MonthDay.from(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                }
                open = false
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun ToggleCell(
    text: String,
    description: String,
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // The whole cell is the 48dp touch target; the rounded square inside shows the state.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(CellHeight)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                contentDescription = description
                stateDescription = if (selected) "Selected" else "Not selected"
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(MarkSize)
                .clip(MaterialTheme.shapes.small)
                .then(
                    if (selected) Modifier.background(colors.primary)
                    else Modifier.border(1.dp, LocalBsColors.current.border, MaterialTheme.shapes.small)
                ),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onPrimary else colors.onSurface,
                maxLines = 1,
            )
        }
    }
}
