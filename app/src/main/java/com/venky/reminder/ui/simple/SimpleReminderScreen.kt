package com.venky.reminder.ui.simple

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsTextField
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.DateButton
import com.venky.reminder.ui.TimeButton
import com.venky.reminder.ui.UnitDropdown
import com.venky.reminder.ui.bs.BsButtonGroup
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val triggerFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

@Composable
fun SimpleReminderScreen(
    onMessage: (String) -> Unit,
    onSaved: () -> Unit = {},
    /** Fills an empty title, e.g. from voice input that didn't catch a time. */
    initialTitle: String? = null,
    viewModel: SimpleReminderViewModel = viewModel(factory = SimpleReminderViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialTitle) {
        if (!initialTitle.isNullOrBlank() && viewModel.state.value.title.isBlank()) viewModel.onTitleChange(initialTitle)
    }
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.saved.collect { at ->
            val message = "Reminder set for ${at.format(triggerFormat)}"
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
            // Keeps the focused field and Save reachable above the keyboard.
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

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BsLabel("When", heading = true)
            BsButtonGroup(
                options = listOf(SimpleMode.IN to "In a while", SimpleMode.AT to "At a time"),
                selected = state.mode,
                onSelect = viewModel::onModeChange,
                modifier = Modifier.fillMaxWidth(),
            )
            when (state.mode) {
                SimpleMode.IN -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BsTextField(
                        value = state.amount,
                        onValueChange = viewModel::onAmountChange,
                        label = "Remind me in",
                        placeholder = "e.g. 15",
                        error = state.amountError,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    UnitDropdown(
                        selected = state.unit,
                        options = ReminderUnit.entries,
                        onSelect = viewModel::onUnitChange,
                        modifier = Modifier.weight(1f),
                    )
                }
                SimpleMode.AT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TimeButton("Time", state.time, { viewModel.onTimeChange(it) }, Modifier.weight(1f))
                        DateButton("Date", state.date, viewModel::onDateChange, Modifier.weight(1f))
                    }
                    when {
                        state.timeError != null -> BsHelp(state.timeError!!, error = true)
                        state.movedToTomorrow ->
                            BsHelp("${state.time.format(timeFormat)} has already passed today, so it's set for tomorrow.")
                    }
                }
            }
        }

        AlertOptions(state.alert, viewModel::onAlertChange)

        BsButton(
            text = "Save reminder",
            onClick = { viewModel.save() },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
