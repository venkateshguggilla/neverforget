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
import com.venky.reminder.model.Limits
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.SpecificTime
import com.venky.reminder.model.withAlert
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** "In 15 minutes" or "at 12:30 PM". */
enum class SimpleMode { IN, AT }

data class SimpleReminderState(
    val title: String = "",
    val mode: SimpleMode = SimpleMode.IN,
    val amount: String = "",
    val unit: ReminderUnit = ReminderUnit.MINUTES,
    val date: LocalDate,
    val time: LocalTime,
    /** Set when a picked time had already gone by today, so the date moved to tomorrow. */
    val movedToTomorrow: Boolean = false,
    val titleError: String? = null,
    val amountError: String? = null,
    val timeError: String? = null,
    val alert: AlertSettings = AlertSettings(),
    val saving: Boolean = false,
) {
    companion object {
        fun fresh(now: ZonedDateTime = ZonedDateTime.now()): SimpleReminderState {
            val suggested = SpecificTime.suggested(now)
            return SimpleReminderState(date = suggested.toLocalDate(), time = suggested.toLocalTime())
        }
    }
}

class SimpleReminderViewModel(private val engine: ReminderEngine) : ViewModel() {
    private val _state = MutableStateFlow(SimpleReminderState.fresh())
    val state: StateFlow<SimpleReminderState> = _state.asStateFlow()

    /** Emits the trigger time of each successfully saved reminder. */
    private val _saved = Channel<ZonedDateTime>(Channel.BUFFERED)
    val saved: Flow<ZonedDateTime> = _saved.receiveAsFlow()

    fun onTitleChange(value: String) =
        _state.update { it.copy(title = value.take(Limits.MAX_TITLE_LENGTH), titleError = null) }

    fun onModeChange(value: SimpleMode) = _state.update { it.copy(mode = value, amountError = null, timeError = null) }

    fun onAmountChange(value: String) {
        if (value.all(Char::isDigit) && value.length <= 4) {
            _state.update { it.copy(amount = value, amountError = null) }
        }
    }

    fun onUnitChange(value: ReminderUnit) = _state.update { it.copy(unit = value) }

    fun onDateChange(value: LocalDate) =
        _state.update { it.copy(date = value, movedToTomorrow = false, timeError = null) }

    fun onTimeChange(value: LocalTime, now: ZonedDateTime = ZonedDateTime.now()) = _state.update {
        val date = SpecificTime.dateFor(it.date, value, now)
        it.copy(time = value, date = date, movedToTomorrow = date != it.date, timeError = null)
    }

    fun onAlertChange(value: AlertSettings) = _state.update { it.copy(alert = value) }

    fun save(now: ZonedDateTime = ZonedDateTime.now()) {
        val current = _state.value
        if (current.saving) return
        val titleError = if (current.title.isBlank()) "Enter a title" else null
        var amountError: String? = null
        var timeError: String? = null
        val triggerAt: ZonedDateTime? = when (current.mode) {
            SimpleMode.IN -> {
                val amount = current.amount.toLongOrNull()
                amountError = when {
                    amount == null || amount <= 0 -> "Enter a number above 0"
                    current.unit.addTo(now, amount).isAfter(now.plusYears(Limits.MAX_YEARS_AHEAD)) ->
                        "That's more than ${Limits.MAX_YEARS_AHEAD} years away"
                    else -> null
                }
                amount?.takeIf { amountError == null }?.let { current.unit.addTo(now, it) }
            }
            SimpleMode.AT -> {
                val at = SpecificTime.at(current.date, current.time, now)
                // The form may have been open a while since the time was picked.
                timeError = if (!at.isAfter(now)) "That time has already passed. Pick a later time." else null
                at.takeIf { timeError == null }
            }
        }
        if (titleError != null || amountError != null || timeError != null || triggerAt == null) {
            _state.update { it.copy(titleError = titleError, amountError = amountError, timeError = timeError) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            engine.save(
                ReminderEntity(
                    title = current.title.trim(),
                    type = ReminderType.ONE_TIME,
                    triggerAt = triggerAt.toInstant().toEpochMilli(),
                ).withAlert(current.alert)
            )
            // Keep the mode, unit and alert choices for the next reminder.
            _state.value = SimpleReminderState.fresh().copy(mode = current.mode, unit = current.unit, alert = current.alert)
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
