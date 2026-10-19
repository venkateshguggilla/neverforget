package com.venky.reminder.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.venky.reminder.ui.AlertOptions
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsTextField
import com.venky.reminder.ui.DateButton
import com.venky.reminder.ui.TimeButton
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

@Composable
fun EditOneTimeScreen(
    id: Long,
    onMessage: (String) -> Unit,
    onSaved: () -> Unit,
    viewModel: EditOneTimeViewModel = viewModel(key = "edit-$id", factory = EditOneTimeViewModel.factory(id)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.saved.collect { at ->
            onMessage("Reminder set for ${at.format(dateTimeFormat)}")
            onSaved()
        }
    }
    if (!state.loaded) return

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
            error = state.titleError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                BsLabel("Date")
                DateButton(state.date, viewModel::onDateChange, Modifier.fillMaxWidth())
            }
            Column(Modifier.weight(1f)) {
                BsLabel("Time")
                TimeButton(state.time, viewModel::onTimeChange, Modifier.fillMaxWidth())
            }
        }
        state.timeError?.let { BsHelp(it, error = true) }

        AlertOptions(state.alert, viewModel::onAlertChange)

        BsButton(
            text = "Save changes",
            onClick = { viewModel.save() },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
