package com.venky.reminder.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.data.ReminderRepository
import com.venky.reminder.model.AlertSettings
import com.venky.reminder.model.alert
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class EditOneTimeState(
    val loaded: Boolean = false,
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1),
    val titleError: String? = null,
    val timeError: String? = null,
    val alert: AlertSettings = AlertSettings(),
    val saving: Boolean = false,
)

/** One-time reminders are edited as an absolute date and time ("remind me in" only makes sense when adding). */
class EditOneTimeViewModel(
    private val repository: ReminderRepository,
    private val engine: ReminderEngine,
    private val id: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(EditOneTimeState())
    val state: StateFlow<EditOneTimeState> = _state.asStateFlow()

    private val _saved = Channel<ZonedDateTime>(Channel.BUFFERED)
    val saved: Flow<ZonedDateTime> = _saved.receiveAsFlow()

    private var original: ReminderEntity? = null

    init {
        viewModelScope.launch {
            val reminder = repository.getById(id) ?: return@launch
            original = reminder
            // A finished reminder keeps its title; the date and time default to the next full hour.
            val at = reminder.triggerAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
            _state.update {
                it.copy(
                    loaded = true,
                    title = reminder.title,
                    date = at?.toLocalDate() ?: it.date,
                    time = at?.toLocalTime()?.truncatedTo(ChronoUnit.MINUTES) ?: it.time,
                    alert = reminder.alert,
                )
            }
        }
    }

    fun onTitleChange(value: String) =
        _state.update { it.copy(title = value.take(Limits.MAX_TITLE_LENGTH), titleError = null) }

    fun onDateChange(value: LocalDate) = _state.update { it.copy(date = value, timeError = null) }

    fun onTimeChange(value: LocalTime) = _state.update { it.copy(time = value, timeError = null) }

    fun onAlertChange(value: AlertSettings) = _state.update { it.copy(alert = value) }

    fun save(now: ZonedDateTime = ZonedDateTime.now()) {
        val current = _state.value
        val reminder = original ?: return
        if (current.saving) return
        val at = ZonedDateTime.of(current.date, current.time, ZoneId.systemDefault())
        val titleError = if (current.title.isBlank()) "Enter a title" else null
        val timeError = if (!at.isAfter(now)) "Pick a time in the future" else null
        if (titleError != null || timeError != null) {
            _state.update { it.copy(titleError = titleError, timeError = timeError) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            engine.save(
                reminder.copy(
                    title = current.title.trim(),
                    triggerAt = at.toInstant().toEpochMilli(),
                    enabled = true,
                ).withAlert(current.alert)
            )
            _saved.send(at)
        }
    }

    companion object {
        fun factory(id: Long) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ReminderApp
                EditOneTimeViewModel(app.repository, app.engine, id)
            }
        }
    }
}
