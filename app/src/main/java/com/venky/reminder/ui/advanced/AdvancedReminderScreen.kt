package com.venky.reminder.ui.advanced

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OutlinedTextField(
            value = state.title,
            onValueChange = viewModel::onTitleChange,
            label = { Text("Title") },
            singleLine = true,
            isError = state.titleError != null,
            supportingText = state.titleError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            AdvancedMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { viewModel.onModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, AdvancedMode.entries.size),
                ) { Text(mode.label) }
            }
        }

        when (state.mode) {
            AdvancedMode.REPEAT -> RepeatSection(state, viewModel)
            AdvancedMode.DATES -> DatesSection(state, viewModel)
        }
        RemindBeforeSection(state, viewModel)
        AlertOptions(state.alert, viewModel::onAlertChange)

        Button(
            onClick = { viewModel.save() },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.editing) "Save changes" else "Save reminder")
        }
    }
}

@Composable
private fun RepeatSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Text("Repeat", style = MaterialTheme.typography.titleSmall)
    AmountAndUnitRow(
        prefix = "Every",
        amount = state.every,
        onAmountChange = viewModel::onEveryChange,
        error = state.everyError,
        unit = state.unit,
        units = ReminderUnit.entries,
        onUnitChange = viewModel::onUnitChange,
    )

    Text("Starts", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DateButton(state.startDate, viewModel::onStartDateChange, Modifier.weight(1f))
        TimeButton(state.startTime, viewModel::onStartTimeChange, Modifier.weight(1f))
    }
}

@Composable
private fun DatesSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    Text("Pick dates", style = MaterialTheme.typography.titleSmall)
    MultiDateCalendar(
        selected = state.dates,
        onToggle = viewModel::onToggleDate,
        today = LocalDate.now(),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (state.dates.isEmpty()) "No dates picked"
            else state.dates.sorted().joinToString { it.format(shortDateFormat) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (state.dates.isNotEmpty()) TextButton(onClick = viewModel::onClearDates) { Text("Clear") }
    }

    Text("At", style = MaterialTheme.typography.titleSmall)
    TimeButton(state.timeOfDay, viewModel::onTimeOfDayChange, Modifier.fillMaxWidth())
    state.datesError?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun RemindBeforeSection(state: AdvancedReminderState, viewModel: AdvancedReminderViewModel) {
    val beforeUnits = state.remindBeforeUnits
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Remind before", style = MaterialTheme.typography.titleSmall)
            Text(
                if (beforeUnits.isEmpty()) "Not available for minute cycles"
                else "Get an early heads-up before each reminder",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = state.remindBeforeOn,
            onCheckedChange = viewModel::onRemindBeforeToggle,
            enabled = beforeUnits.isNotEmpty(),
        )
    }
    if (state.remindBeforeOn && state.remindBeforeUnit != null) {
        AmountAndUnitRow(
            prefix = null,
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

@Composable
private fun AmountAndUnitRow(
    prefix: String?,
    amount: String,
    onAmountChange: (String) -> Unit,
    error: String?,
    unit: ReminderUnit,
    units: List<ReminderUnit>,
    onUnitChange: (ReminderUnit) -> Unit,
    unitLabel: String = "Unit",
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = amount,
            onValueChange = onAmountChange,
            label = { Text(prefix ?: "Amount") },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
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
