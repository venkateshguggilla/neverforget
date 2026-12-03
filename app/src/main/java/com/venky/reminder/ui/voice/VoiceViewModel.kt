package com.venky.reminder.ui.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.ai.AiStatus
import com.venky.reminder.ai.VoiceAi
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.data.ReminderRepository
import com.venky.reminder.model.AiAction
import com.venky.reminder.model.AiMerge
import com.venky.reminder.model.AlertSettings
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.Limits
import com.venky.reminder.model.Recurrence
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.VoiceCommand
import com.venky.reminder.model.VoiceParser
import com.venky.reminder.model.withAlert
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

/** A voice command about an existing reminder, waiting for the user to confirm. */
sealed interface VoiceManage {
    val heard: String

    data class ConfirmDelete(override val heard: String, val target: ReminderEntity, val busy: Boolean = false) : VoiceManage

    /** [after] is null when the change can't be applied; [problem] then says why. */
    data class ConfirmEdit(
        override val heard: String,
        val before: ReminderEntity,
        val after: ReminderEntity?,
        val problem: String?,
        val busy: Boolean = false,
    ) : VoiceManage

    /** Several reminders fit the title; the user picks one. */
    data class Pick(override val heard: String, val candidates: List<ReminderEntity>, val action: Action) : VoiceManage

    data class NotFound(override val heard: String, val message: String) : VoiceManage

    /** The on-device model is reading what was said. */
    data class Thinking(override val heard: String) : VoiceManage

    /** What to do once the reminder is known. */
    sealed interface Action {
        data object Delete : Action
        data class Edit(val change: VoiceParser.Result) : Action
        data class Rename(val title: String) : Action
    }
}

/** A confirmed voice command, for the snackbar. */
sealed interface VoiceDone {
    data class Deleted(val reminder: ReminderEntity) : VoiceDone
    data class Updated(val reminder: ReminderEntity) : VoiceDone
}

class VoiceViewModel(
    private val engine: ReminderEngine,
    private val repository: ReminderRepository,
    private val ai: VoiceAi?,
) : ViewModel() {
    /** False in the plain app, which has no AI. */
    val hasAi: Boolean = ai != null
    val aiStatus: StateFlow<AiStatus> = ai?.status ?: MutableStateFlow(AiStatus.NotDownloaded)

    /** The card on screen came from the on-device model, not the built-in parser. */
    private val _viaAi = MutableStateFlow(false)
    val viaAi: StateFlow<Boolean> = _viaAi.asStateFlow()

    fun downloadAi() = ai?.download()

    fun useMobileDataForAi() = ai?.useMobileData()

    fun removeAi() = ai?.remove()

    private val _review = MutableStateFlow<VoiceReview?>(null)
    val review: StateFlow<VoiceReview?> = _review.asStateFlow()

    /** The saved reminder's next time, for the confirmation message. */
    private val _saved = Channel<ZonedDateTime>(Channel.BUFFERED)
    val saved: Flow<ZonedDateTime> = _saved.receiveAsFlow()

    private val _manage = MutableStateFlow<VoiceManage?>(null)
    val manage: StateFlow<VoiceManage?> = _manage.asStateFlow()

    private val _done = Channel<VoiceDone>(Channel.BUFFERED)
    val done: Flow<VoiceDone> = _done.receiveAsFlow()

    /** Works out whether [text] adds a reminder or changes / deletes one, and shows the right card. */
    fun onHeard(text: String, now: ZonedDateTime = ZonedDateTime.now()) {
        _review.value = null
        _manage.value = null
        _viaAi.value = false
        val intent = VoiceCommand.classify(text)
        if (intent is VoiceCommand.Intent.Create) {
            create(text, now)
            return
        }
        viewModelScope.launch {
            val reminders = repository.reminders.first()
            when (intent) {
                is VoiceCommand.Intent.Create -> Unit
                is VoiceCommand.Intent.Delete ->
                    resolve(text, VoiceCommand.matches(intent.query, reminders), VoiceManage.Action.Delete, intent.query, now)
                is VoiceCommand.Intent.SetAlert -> {
                    val change = VoiceParser.Result.NotUnderstood("", "", alert = intent.style, noTime = true)
                    resolve(text, VoiceCommand.matches(intent.query, reminders), VoiceManage.Action.Edit(change), intent.query, now)
                }
                is VoiceCommand.Intent.Rename -> {
                    val split = VoiceCommand.split(intent.rest, reminders) { it.isNotBlank() }
                    if (split == null) {
                        notFound(text, intent.rest.substringBefore(" to ").substringBefore(" as "), now)
                    } else {
                        val title = VoiceCommand.newTitle(split.remainder).take(Limits.MAX_TITLE_LENGTH)
                        resolve(text, split.matches, VoiceManage.Action.Rename(title), "", now)
                    }
                }
                is VoiceCommand.Intent.Change -> {
                    // Prefer a split whose right side is a real change; else any title match, to explain the problem.
                    val split = VoiceCommand.split(intent.rest, reminders) {
                        VoiceCommand.isChange(VoiceCommand.parseChange(it, now))
                    } ?: VoiceCommand.split(intent.rest, reminders) { true }
                    when {
                        split != null -> {
                            val action = VoiceManage.Action.Edit(VoiceCommand.parseChange(split.remainder, now))
                            resolve(text, split.matches, action, "", now)
                        }
                        // "move the car at 5" is a new reminder, not an edit.
                        VoiceParser.parse(text, now) is VoiceParser.Result.Understood -> create(text, now)
                        else -> notFound(text, intent.rest.substringBefore(" to "), now)
                    }
                }
            }
        }
    }

    private fun notFound(heard: String, query: String, now: ZonedDateTime) {
        askAiOr(heard, now) { showNotFound(heard, query) }
    }

    private fun showNotFound(heard: String, query: String) {
        _manage.value = VoiceManage.NotFound(
            heard,
            "I couldn't find a reminder called “${query.trim()}”. Say its title as it appears in your list.",
        )
    }

    private fun resolve(
        heard: String,
        matches: List<VoiceCommand.Match>,
        action: VoiceManage.Action,
        query: String,
        now: ZonedDateTime,
    ) {
        when (matches.size) {
            0 -> notFound(heard, query, now)
            1 -> proceed(heard, matches.single().reminder, action, now)
            else -> _manage.value = VoiceManage.Pick(heard, matches.map { it.reminder }, action)
        }
    }

    /** The user picked one of several reminders that fit the title. */
    fun pick(target: ReminderEntity, now: ZonedDateTime = ZonedDateTime.now()) {
        val pick = _manage.value as? VoiceManage.Pick ?: return
        proceed(pick.heard, target, pick.action, now)
    }

    private fun proceed(heard: String, target: ReminderEntity, action: VoiceManage.Action, now: ZonedDateTime) {
        _manage.value = when (action) {
            VoiceManage.Action.Delete -> VoiceManage.ConfirmDelete(heard, target)
            is VoiceManage.Action.Rename -> VoiceManage.ConfirmEdit(heard, target, target.copy(title = action.title), null)
            is VoiceManage.Action.Edit -> when (val outcome = VoiceCommand.applyChange(target, action.change, now)) {
                is VoiceCommand.EditOutcome.Updated -> VoiceManage.ConfirmEdit(heard, target, outcome.reminder, null)
                is VoiceCommand.EditOutcome.Problem -> VoiceManage.ConfirmEdit(heard, target, null, outcome.reason)
            }
        }
    }

    fun confirm(now: ZonedDateTime = ZonedDateTime.now()) {
        when (val state = _manage.value) {
            is VoiceManage.ConfirmDelete -> {
                if (state.busy) return
                _manage.value = state.copy(busy = true)
                viewModelScope.launch {
                    engine.delete(state.target)
                    _manage.value = null
                    _done.send(VoiceDone.Deleted(state.target))
                }
            }
            is VoiceManage.ConfirmEdit -> {
                val after = state.after ?: return
                if (state.busy) return
                val at = after.triggerAt
                // The card may have been open a while.
                if (after.type == ReminderType.ONE_TIME && at != null && at != state.before.triggerAt &&
                    at <= now.toInstant().toEpochMilli()
                ) {
                    _manage.value = state.copy(after = null, problem = "That time has already passed.")
                    return
                }
                _manage.value = state.copy(busy = true)
                viewModelScope.launch {
                    val saved = engine.save(after)
                    _manage.value = null
                    _done.send(VoiceDone.Updated(saved))
                }
            }
            else -> Unit
        }
    }

    fun undoDelete(reminder: ReminderEntity) {
        viewModelScope.launch { engine.undoDelete(reminder) }
    }

    fun dismissManage() {
        _manage.value = null
    }

    private fun create(text: String, now: ZonedDateTime) {
        val result = VoiceParser.parse(text, now)
        // A guessed 9 AM ("dentist tomorrow, after lunch-ish") is worth a second opinion too.
        val unsure = result is VoiceParser.Result.NotUnderstood ||
            (result is VoiceParser.Result.Understood && result.timeGuessed)
        if (unsure) {
            askAiOr(text, now, parsed = result) { showCreate(text, result) }
        } else {
            showCreate(text, result)
        }
    }

    /**
     * When there's a model, lets it try a sentence the parser couldn't read; [orElse] shows
     * the parser's own answer if the model can't help either.
     */
    private fun askAiOr(heard: String, now: ZonedDateTime, parsed: VoiceParser.Result? = null, orElse: () -> Unit) {
        if (ai == null || !ai.isReady) {
            orElse()
            return
        }
        val thinking = VoiceManage.Thinking(heard)
        _manage.value = thinking
        viewModelScope.launch {
            val reminders = repository.reminders.first()
            val action = ai.interpret(heard, now, reminders.map { it.title }.distinct())
            if (_manage.value !== thinking) return@launch // cancelled meanwhile
            _manage.value = null
            if (action != null && applyAi(heard, action, reminders, now, parsed)) {
                _viaAi.value = true
            } else {
                orElse()
            }
        }
    }

    /** Shows the card for what the model asked for; false when it doesn't fit the reminders. */
    private fun applyAi(
        heard: String,
        action: AiAction,
        reminders: List<ReminderEntity>,
        now: ZonedDateTime,
        parsed: VoiceParser.Result?,
    ): Boolean {
        fun found(title: String) = VoiceCommand.matches(title, reminders)
        when (action) {
            is AiAction.Create -> {
                // The model's tidy title always; its time only where the parser had no better answer.
                val fromAi = action.whenText?.let { VoiceCommand.parseChange(it, now) } as? VoiceParser.Result.Understood
                val fromParser = parsed as? VoiceParser.Result.Understood
                val schedule = AiMerge.schedule(fromParser?.schedule, fromAi?.schedule)
                _review.value = VoiceReview(
                    heard,
                    action.title.take(Limits.MAX_TITLE_LENGTH),
                    schedule,
                    problem = if (schedule == null) (parsed as? VoiceParser.Result.NotUnderstood)?.reason
                        ?: "I didn't catch when. Try saying \"in 15 minutes\" or \"tomorrow at 9\"." else null,
                    alert = action.alert ?: fromAi?.alert ?: parsed?.alert ?: AlertStyle.NOTIFICATION,
                )
            }
            is AiAction.Delete -> {
                val matches = found(action.title).ifEmpty { return false }
                resolve(heard, matches, VoiceManage.Action.Delete, action.title, now)
            }
            is AiAction.Rename -> {
                val matches = found(action.title).ifEmpty { return false }
                val title = action.newTitle.take(Limits.MAX_TITLE_LENGTH)
                resolve(heard, matches, VoiceManage.Action.Rename(title), action.title, now)
            }
            is AiAction.Change -> {
                val matches = found(action.title).ifEmpty { return false }
                val alertOnly = action.alert?.let { VoiceParser.Result.NotUnderstood("", "", alert = it, noTime = true) }
                val change = when (val parsed = action.whenText?.let { VoiceCommand.parseChange(it, now) }) {
                    is VoiceParser.Result.Understood -> parsed.copy(alert = action.alert ?: parsed.alert)
                    else -> alertOnly ?: return false
                }
                resolve(heard, matches, VoiceManage.Action.Edit(change), action.title, now)
            }
        }
        return true
    }

    private fun showCreate(text: String, result: VoiceParser.Result) {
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
            initializer {
                val app = this[APPLICATION_KEY] as ReminderApp
                VoiceViewModel(app.engine, app.repository, app.ai)
            }
        }
    }
}
