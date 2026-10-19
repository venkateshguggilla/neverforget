package com.venky.reminder.ui.advanced

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.venky.reminder.ui.bs.BsSectionTitle
import com.venky.reminder.ui.bs.BsSwitch
import com.venky.reminder.ui.bs.BsTextField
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
    viewModel: AdvancedReminderViewModel = viewModel(
        key = editId?.let { "edit-$it" },
        factory = AdvancedReminderViewModel.factory(editId),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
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
        Column(Modifier.weight(1f)) {
            BsLabel("Start date")
            DateButton(state.startDate, viewModel::onStartDateChange, Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f)) {
            BsLabel("Start time")
            TimeButton(state.startTime, viewModel::onStartTimeChange, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DatesSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Column {
        BsLabel("Pick dates")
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
        BsLabel("At")
        TimeButton(state.timeOfDay, viewModel::onTimeOfDayChange, Modifier.fillMaxWidth())
        state.datesError?.let { BsHelp(it, error = true) }
    }
}

@Composable
private fun RemindBeforeSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    val beforeUnits = state.remindBeforeUnits
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BsSectionTitle("Remind before")
                BsHelp(
                    if (beforeUnits.isEmpty()) "Not available for minute cycles"
                    else "Get an early heads-up before each reminder"
                )
            }
            BsSwitch(
                checked = state.remindBeforeOn,
                onCheckedChange = viewModel::onRemindBeforeToggle,
                enabled = beforeUnits.isNotEmpty(),
            )
        }
        if (state.remindBeforeOn && state.remindBeforeUnit != null) {
            AmountAndUnitRow(
                label = "Amount",
                amount = state.remindBeforeAmount,
                onAmountChange = viewModel::onRemindBeforeAmountChange,
                error = state.remindBeforeError,
                unit = state.remindBeforeUnit,
                units = beforeUnits,
                onUnitChange = viewModel::onRemindBeforeUnitChange,
                unitLabel = "Before",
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
