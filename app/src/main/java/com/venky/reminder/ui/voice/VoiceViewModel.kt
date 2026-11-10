package com.venky.reminder.ui.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertSettings
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.Limits
import com.venky.reminder.model.Recurrence
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.VoiceParser
import com.venky.reminder.model.withAlert
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime

/** What was heard and understood, shown for confirmation before anything is saved. */
data class VoiceReview(
    val heard: String,
    val title: String,
    /** Null when no usable time was understood; [problem] then says why. */
    val schedule: VoiceParser.Schedule?,
    val problem: String?,
    /** Preset from what was said ("set an alarm"), changeable on the card. */
    val alert: AlertStyle = AlertStyle.NOTIFICATION,
    val saving: Boolean = false,
) {
    val canSave get() = schedule != null && title.isNotBlank() && !saving
}

class VoiceViewModel(private val engine: ReminderEngine) : ViewModel() {
    private val _review = MutableStateFlow<VoiceReview?>(null)
    val review: StateFlow<VoiceReview?> = _review.asStateFlow()

    /** The saved reminder's next time, for the confirmation message. */
    private val _saved = Channel<ZonedDateTime>(Channel.BUFFERED)
    val saved: Flow<ZonedDateTime> = _saved.receiveAsFlow()

    fun onHeard(text: String, now: ZonedDateTime = ZonedDateTime.now()) {
        val result = VoiceParser.parse(text, now)
        val alert = result.alert ?: AlertStyle.NOTIFICATION
        _review.value = when (result) {
            is VoiceParser.Result.Understood -> VoiceReview(text, result.title, result.schedule, problem = null, alert = alert)
            is VoiceParser.Result.NotUnderstood ->
                VoiceReview(text, result.title, schedule = null, problem = result.reason, alert = alert)
        }
    }

    fun onAlertChange(value: AlertStyle) = _review.update { it?.copy(alert = value) }

    fun onTitleChange(value: String) = _review.update { it?.copy(title = value.take(Limits.MAX_TITLE_LENGTH)) }

    fun dismiss() {
        _review.value = null
    }

    fun save(now: ZonedDateTime = ZonedDateTime.now()) {
        val review = _review.value ?: return
        val schedule = review.schedule ?: return
        if (!review.canSave) return
        val reminder = when (schedule) {
            is VoiceParser.Schedule.Once -> {
                // The card may have been open a while; don't save a time that has gone by.
                if (!schedule.at.isAfter(now)) {
                    _review.value = review.copy(schedule = null, problem = "That time has already passed.")
                    return
                }
                ReminderEntity(
                    title = review.title.trim(),
                    type = ReminderType.ONE_TIME,
                    triggerAt = schedule.at.toInstant().toEpochMilli(),
                )
            }
            is VoiceParser.Schedule.Repeat -> ReminderEntity(
                title = review.title.trim(),
                type = ReminderType.REPEAT,
                triggerAt = next(schedule, now).toInstant().toEpochMilli(),
                startAt = schedule.start.toInstant().toEpochMilli(),
                repeatEvery = schedule.every,
                repeatUnit = schedule.unit,
            )
        }
        _review.value = review.copy(saving = true)
        viewModelScope.launch {
            val saved = engine.save(reminder.withAlert(AlertSettings(style = review.alert)))
            _review.value = null
            _saved.send(ZonedDateTime.ofInstant(Instant.ofEpochMilli(saved.triggerAt!!), now.zone))
        }
    }

    companion object {
        /** First time a repeat will actually fire. */
        fun next(repeat: VoiceParser.Schedule.Repeat, now: ZonedDateTime): ZonedDateTime =
            Recurrence.nextOccurrence(repeat.start, repeat.every, repeat.unit, after = now)

        val Factory = viewModelFactory {
            initializer { VoiceViewModel((this[APPLICATION_KEY] as ReminderApp).engine) }
        }
    }
}
