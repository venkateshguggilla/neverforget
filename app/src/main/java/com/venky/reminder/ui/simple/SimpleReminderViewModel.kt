package com.venky.reminder.ui.simple

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertSettings
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.withAlert
import com.venky.reminder.model.Limits
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

data class SimpleReminderState(
    val title: String = "",
    val amount: String = "",
    val unit: ReminderUnit = ReminderUnit.MINUTES,
    val titleError: String? = null,
    val amountError: String? = null,
    val alert: AlertSettings = AlertSettings(),
    val saving: Boolean = false,
)

class SimpleReminderViewModel(private val engine: ReminderEngine) : ViewModel() {
    private val _state = MutableStateFlow(SimpleReminderState())
    val state: StateFlow<SimpleReminderState> = _state.asStateFlow()

    /** Emits the trigger time of each successfully saved reminder. */
    private val _saved = Channel<ZonedDateTime>(Channel.BUFFERED)
    val saved: Flow<ZonedDateTime> = _saved.receiveAsFlow()

    fun onTitleChange(value: String) =
        _state.update { it.copy(title = value.take(Limits.MAX_TITLE_LENGTH), titleError = null) }

    fun onAmountChange(value: String) {
        if (value.all(Char::isDigit) && value.length <= 4) {
            _state.update { it.copy(amount = value, amountError = null) }
        }
    }

    fun onUnitChange(value: ReminderUnit) = _state.update { it.copy(unit = value) }

    fun onAlertChange(value: AlertSettings) = _state.update { it.copy(alert = value) }

    fun save(now: ZonedDateTime = ZonedDateTime.now()) {
        val current = _state.value
        if (current.saving) return
        val amount = current.amount.toLongOrNull()
        val titleError = if (current.title.isBlank()) "Enter a title" else null
        val amountError = when {
            amount == null || amount <= 0 -> "Enter a number above 0"
            current.unit.addTo(now, amount).isAfter(now.plusYears(Limits.MAX_YEARS_AHEAD)) ->
                "That's more than ${Limits.MAX_YEARS_AHEAD} years away"
            else -> null
        }
        if (titleError != null || amountError != null) {
            _state.update { it.copy(titleError = titleError, amountError = amountError) }
            return
        }
        val triggerAt = current.unit.addTo(now, amount!!)
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            engine.save(
                ReminderEntity(
                    title = current.title.trim(),
                    type = ReminderType.ONE_TIME,
                    triggerAt = triggerAt.toInstant().toEpochMilli(),
                ).withAlert(current.alert)
            )
            // Keep the unit and alert choices for the next reminder.
            _state.value = SimpleReminderState(unit = current.unit, alert = current.alert)
            _saved.send(triggerAt)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                SimpleReminderViewModel((this[APPLICATION_KEY] as ReminderApp).engine)
            }
        }
    }
}
