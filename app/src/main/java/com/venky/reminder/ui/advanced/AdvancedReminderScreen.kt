package com.venky.reminder.ui.advanced

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.alarm.ReminderNotifier
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.ui.AlertOptions
import com.venky.reminder.ui.DateButton
import com.venky.reminder.ui.TimeButton
import com.venky.reminder.ui.UnitDropdown
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsButtonGroup
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsSwitchRow
import com.venky.reminder.ui.bs.BsTextField
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.theme.LocalBsColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val shortDateFormat = DateTimeFormatter.ofPattern("MMM d")
private val dateTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

@Composable
fun AdvancedReminderScreen(
    onMessage: (String) -> Unit,
    editId: Long? = null,
    onSaved: () -> Unit = {},
    /** Fills an empty title of a new reminder, e.g. from voice input that didn't catch a time. */
    initialTitle: String? = null,
    viewModel: AdvancedReminderViewModel = viewModel(
        key = editId?.let { "edit-$it" },
        factory = AdvancedReminderViewModel.factory(editId),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialTitle) {
        val current = viewModel.state.value
        if (!initialTitle.isNullOrBlank() && !current.editing && current.title.isBlank()) viewModel.onTitleChange(initialTitle)
    }
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.saved.collect { saved ->
            val message = "${saved.summary} · next ${saved.next.format(dateTimeFormat)}"
            onMessage(
                if (ReminderNotifier.canNotify(context)) message
                else "$message, but notifications are turned off for NeverForget"
            )
            onSaved()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Keeps the focused field and Save reachable above the keyboard (edge-to-edge
            // windows don't resize for it by themselves).
            .imePadding()
            .verticalScroll(rememberScrollState())
            .readableWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BsTextField(
            value = state.title,
            onValueChange = viewModel::onTitleChange,
            label = "Title",
            placeholder = "What should I remind you about?",
            error = state.titleError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
        )

        BsButtonGroup(
            options = AdvancedMode.entries.map { it to it.label },
            selected = state.mode,
            onSelect = viewModel::onModeChange,
            modifier = Modifier.fillMaxWidth(),
        )

        when (state.mode) {
            AdvancedMode.REPEAT -> RepeatSection(state, viewModel)
            AdvancedMode.DATES -> DatesSection(state, viewModel)
        }
        RemindBeforeSection(state, viewModel)
        AlertOptions(state.alert, viewModel::onAlertChange)

        BsButton(
            text = if (state.editing) "Save changes" else "Save reminder",
            onClick = { viewModel.save() },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RepeatSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BsLabel("Repeat", heading = true)
        BsButtonGroup(
            options = RepeatKind.entries.map { it to it.label },
            selected = state.repeatKind,
            onSelect = viewModel::onRepeatKindChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    when (state.repeatKind) {
        RepeatKind.INTERVAL -> {
            AmountAndUnitRow(
                label = "Repeat every",
                amount = state.every,
                onAmountChange = viewModel::onEveryChange,
                error = state.everyError,
                unit = state.unit,
                units = ReminderUnit.entries,
                onUnitChange = viewModel::onUnitChange,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateButton("Start date", state.startDate, viewModel::onStartDateChange, Modifier.weight(1f))
                TimeButton("Start time", state.startTime, viewModel::onStartTimeChange, Modifier.weight(1f))
            }
        }
        else -> OnDaysSection(state, viewModel)
    }
}

@Composable
private fun OnDaysSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (state.repeatKind) {
            RepeatKind.WEEKLY -> {
                BsLabel("On these days", heading = true)
                WeekdayPicker(state.weekdays, viewModel::onToggleWeekday)
            }
            RepeatKind.MONTHLY -> {
                BsLabel("On these days of the month", heading = true)
                MonthDayPicker(
                    state.monthDays,
                    viewModel::onToggleMonthDay,
                    Modifier
                        .border(1.dp, LocalBsColors.current.border, MaterialTheme.shapes.small)
                        .padding(4.dp),
                )
                if (state.monthDays.any { it > 28 }) {
                    BsHelp("In shorter months, the 29th to 31st fall on the month's last day.")
                }
            }
            RepeatKind.YEARLY -> {
                BsLabel("On these dates every year", heading = true)
                YearDatesPicker(state.yearDates, viewModel::onAddYearDate, viewModel::onRemoveYearDate)
                if (state.yearDates.any { it.monthValue == 2 && it.dayOfMonth == 29 }) {
                    BsHelp("Feb 29 falls on Feb 28 in years without it.")
                }
            }
            RepeatKind.INTERVAL -> Unit
        }
        state.daysError?.let { BsHelp(it, error = true) }
    }
    TimeButton("At", state.onTime, viewModel::onOnTimeChange, Modifier.fillMaxWidth())
}

@Composable
private fun DatesSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Column {
        BsLabel("Pick dates", heading = true)
        MultiDateCalendar(
            selected = state.dates,
            onToggle = viewModel::onToggleDate,
            today = LocalDate.now(),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, LocalBsColors.current.border, MaterialTheme.shapes.small)
                .padding(8.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.dates.isEmpty()) "No dates picked"
                else state.dates.sorted().joinToString { it.format(shortDateFormat) },
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBsColors.current.muted,
                modifier = Modifier.weight(1f),
            )
            if (state.dates.isNotEmpty()) {
                TextButton(onClick = viewModel::onClearDates) { Text("Clear", color = LocalBsColors.current.link) }
            }
        }
    }

    Column {
        TimeButton("At", state.timeOfDay, viewModel::onTimeOfDayChange, Modifier.fillMaxWidth())
        state.datesError?.let { BsHelp(it, error = true) }
    }
}

@Composable
private fun RemindBeforeSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    val beforeUnits = state.remindBeforeUnits
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BsSwitchRow(
            label = "Remind before",
            help = if (beforeUnits.isEmpty()) "Not available for minute cycles"
            else "Get an early heads-up before each reminder",
            checked = state.remindBeforeOn,
            onCheckedChange = viewModel::onRemindBeforeToggle,
            enabled = beforeUnits.isNotEmpty(),
        )
        if (state.remindBeforeOn && state.remindBeforeUnit != null) {
            AmountAndUnitRow(
                label = "How long before",
                amount = state.remindBeforeAmount,
                onAmountChange = viewModel::onRemindBeforeAmountChange,
                error = state.remindBeforeError,
                unit = state.remindBeforeUnit,
                units = beforeUnits,
                onUnitChange = viewModel::onRemindBeforeUnitChange,
                unitLabel = "Unit",
            )
        }
    }
}

@Composable
private fun AmountAndUnitRow(
    label: String,
    amount: String,
    onAmountChange: (String) -> Unit,
    error: String?,
    unit: ReminderUnit,
    units: List<ReminderUnit>,
    onUnitChange: (ReminderUnit) -> Unit,
    unitLabel: String = "Unit",
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BsTextField(
            value = amount,
            onValueChange = onAmountChange,
            label = label,
            error = error,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.weight(1f),
        )
        UnitDropdown(
            selected = unit,
            options = units,
            onSelect = onUnitChange,
            label = unitLabel,
            modifier = Modifier.weight(1f),
        )
    }
}
