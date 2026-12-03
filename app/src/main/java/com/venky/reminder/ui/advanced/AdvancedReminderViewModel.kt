package com.venky.reminder.ui.advanced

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
import com.venky.reminder.model.Recurrence
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.RepeatOn
import com.venky.reminder.model.RepeatOnRules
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
import java.time.DayOfWeek
import java.time.Duration
import java.time.MonthDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class AdvancedMode(val label: String) {
    REPEAT("Repeat cycle"),
    DATES("Specific dates"),
}

/** How a repeat cycle repeats: every N units, or on chosen days of the week, month or year. */
enum class RepeatKind(val label: String, val repeatOn: RepeatOn?) {
    INTERVAL("Interval", null),
    WEEKLY("Weekly", RepeatOn.WEEK),
    MONTHLY("Monthly", RepeatOn.MONTH),
    YEARLY("Yearly", RepeatOn.YEAR),
}

data class AdvancedReminderState(
    val title: String = "",
    val mode: AdvancedMode = AdvancedMode.REPEAT,

    // Repeat cycle
    val repeatKind: RepeatKind = RepeatKind.INTERVAL,
    val every: String = "1",
    val unit: ReminderUnit = ReminderUnit.DAYS,
    val startDate: LocalDate,
    val startTime: LocalTime,

    // Weekly / monthly / yearly on chosen days, at onTime
    val weekdays: Set<DayOfWeek> = emptySet(),
    val monthDays: Set<Int> = emptySet(),
    val yearDates: Set<MonthDay> = emptySet(),
    val onTime: LocalTime = LocalTime.of(9, 0),

    // Specific dates
    val dates: Set<LocalDate> = emptySet(),
    val timeOfDay: LocalTime = LocalTime.of(9, 0),

    // Remind before (both modes)
    val remindBeforeOn: Boolean = false,
    val remindBeforeAmount: String = "",
    val remindBeforeUnit: ReminderUnit? = Recurrence.remindBeforeUnits(ReminderUnit.DAYS).last(),

    val alert: AlertSettings = AlertSettings(),

    val titleError: String? = null,
    val everyError: String? = null,
    val datesError: String? = null,
    val daysError: String? = null,
    val remindBeforeError: String? = null,
    val saving: Boolean = false,
    /** True when changing an existing reminder rather than adding one. */
    val editing: Boolean = false,
) {
    /** The chosen days, encoded for storage (see RepeatOnRules). */
    val repeatOnDays: List<Int>
        get() = when (repeatKind) {
            RepeatKind.INTERVAL -> emptyList()
            RepeatKind.WEEKLY -> RepeatOnRules.encodeWeekdays(weekdays)
            RepeatKind.MONTHLY -> RepeatOnRules.encodeMonthDays(monthDays)
            RepeatKind.YEARLY -> RepeatOnRules.encodeYearDates(yearDates)
        }

    val remindBeforeUnits: List<ReminderUnit>
        get() = when (mode) {
            AdvancedMode.REPEAT ->
                if (repeatKind == RepeatKind.INTERVAL) Recurrence.remindBeforeUnits(unit) else Recurrence.DATE_REMIND_BEFORE_UNITS
            AdvancedMode.DATES -> Recurrence.DATE_REMIND_BEFORE_UNITS
        }

    /** Keeps the remind-before unit valid after the mode or repeat unit changes. */
    fun withValidRemindBefore(): AdvancedReminderState {
        val allowed = remindBeforeUnits
        return copy(
            remindBeforeUnit = remindBeforeUnit?.takeIf { it in allowed } ?: allowed.lastOrNull(),
            remindBeforeOn = remindBeforeOn && allowed.isNotEmpty(),
            remindBeforeError = null,
        )
    }

    companion object {
        /** Repeat cycles start at the next full hour. */
        fun initial(now: LocalDateTime = LocalDateTime.now()): AdvancedReminderState {
            val start = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
            return AdvancedReminderState(startDate = start.toLocalDate(), startTime = start.toLocalTime())
        }
    }
}

/** What the screen shows after a successful save, e.g. "Every 2 days" or "3 dates". */
data class SavedReminder(val summary: String, val next: ZonedDateTime)

class AdvancedReminderViewModel(
    private val repository: ReminderRepository,
    private val engine: ReminderEngine,
    private val editId: Long?,
) : ViewModel() {
    private val _state = MutableStateFlow(AdvancedReminderState.initial().copy(editing = editId != null))
    val state: StateFlow<AdvancedReminderState> = _state.asStateFlow()

    /** The reminder being edited, once loaded. */
    private var original: ReminderEntity? = null

    init {
        if (editId != null) viewModelScope.launch { load(editId) }
    }

    private suspend fun load(id: Long) {
        val reminder = repository.getById(id) ?: return
        original = reminder
        val zone = ZoneId.systemDefault()
        val start = reminder.startAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }
        val today = LocalDate.now()
        _state.value = _state.value.copy(
            title = reminder.title,
            mode = if (reminder.type == ReminderType.SPECIFIC_DATES) AdvancedMode.DATES else AdvancedMode.REPEAT,
            repeatKind = RepeatKind.entries.firstOrNull { it.repeatOn != null && it.repeatOn == reminder.repeatOn }
                ?: RepeatKind.INTERVAL,
            weekdays = if (reminder.repeatOn == RepeatOn.WEEK) RepeatOnRules.weekdays(reminder.repeatOnDays) else emptySet(),
            monthDays = if (reminder.repeatOn == RepeatOn.MONTH) reminder.repeatOnDays.toSet() else emptySet(),
            yearDates = if (reminder.repeatOn == RepeatOn.YEAR) RepeatOnRules.yearDates(reminder.repeatOnDays) else emptySet(),
            onTime = reminder.timeOfDay?.takeIf { reminder.type == ReminderType.ON_DAYS } ?: _state.value.onTime,
            every = reminder.repeatEvery?.toString() ?: "1",
            unit = reminder.repeatUnit ?: ReminderUnit.DAYS,
            startDate = start?.toLocalDate() ?: _state.value.startDate,
            startTime = start?.toLocalTime() ?: _state.value.startTime,
            // Past dates can't be toggled in the calendar, so drop them rather than keep them hidden.
            dates = reminder.dates.filterNot { it.isBefore(today) }.toSet(),
            timeOfDay = reminder.timeOfDay ?: _state.value.timeOfDay,
            remindBeforeOn = reminder.remindBeforeAmount != null,
            remindBeforeAmount = reminder.remindBeforeAmount?.toString() ?: "",
            remindBeforeUnit = reminder.remindBeforeUnit ?: _state.value.remindBeforeUnit,
            alert = reminder.alert,
        ).withValidRemindBefore()
    }

    private val _saved = Channel<SavedReminder>(Channel.BUFFERED)
    val saved: Flow<SavedReminder> = _saved.receiveAsFlow()

    fun onTitleChange(value: String) =
        _state.update { it.copy(title = value.take(Limits.MAX_TITLE_LENGTH), titleError = null) }

    fun onModeChange(value: AdvancedMode) = _state.update { it.copy(mode = value).withValidRemindBefore() }

    fun onEveryChange(value: String) {
        if (value.isDigitsOnly(maxLength = 4)) _state.update { it.copy(every = value, everyError = null) }
    }

    fun onUnitChange(value: ReminderUnit) =
        _state.update { it.copy(unit = value, everyError = null).withValidRemindBefore() }

    /** Switching to weekly / monthly / yearly starts with today's day chosen, as a hint. */
    fun onRepeatKindChange(value: RepeatKind) = _state.update {
        val today = LocalDate.now()
        it.copy(
            repeatKind = value,
            weekdays = if (value == RepeatKind.WEEKLY && it.weekdays.isEmpty()) setOf(today.dayOfWeek) else it.weekdays,
            monthDays = if (value == RepeatKind.MONTHLY && it.monthDays.isEmpty()) setOf(today.dayOfMonth) else it.monthDays,
            yearDates = if (value == RepeatKind.YEARLY && it.yearDates.isEmpty()) setOf(MonthDay.from(today)) else it.yearDates,
            daysError = null,
            everyError = null,
        ).withValidRemindBefore()
    }

    fun onToggleWeekday(day: DayOfWeek) = _state.update {
        it.copy(weekdays = if (day in it.weekdays) it.weekdays - day else it.weekdays + day, daysError = null)
    }

    fun onToggleMonthDay(day: Int) = _state.update {
        it.copy(monthDays = if (day in it.monthDays) it.monthDays - day else it.monthDays + day, daysError = null)
    }

    fun onAddYearDate(date: MonthDay) = _state.update { it.copy(yearDates = it.yearDates + date, daysError = null) }

    fun onRemoveYearDate(date: MonthDay) = _state.update { it.copy(yearDates = it.yearDates - date, daysError = null) }

    fun onOnTimeChange(value: LocalTime) = _state.update { it.copy(onTime = value) }

    fun onStartDateChange(value: LocalDate) = _state.update { it.copy(startDate = value) }

    fun onStartTimeChange(value: LocalTime) = _state.update { it.copy(startTime = value) }

    fun onToggleDate(date: LocalDate) = _state.update {
        it.copy(dates = if (date in it.dates) it.dates - date else it.dates + date, datesError = null)
    }

    fun onClearDates() = _state.update { it.copy(dates = emptySet(), datesError = null) }

    fun onTimeOfDayChange(value: LocalTime) = _state.update { it.copy(timeOfDay = value, datesError = null) }

    fun onRemindBeforeToggle(on: Boolean) = _state.update { it.copy(remindBeforeOn = on, remindBeforeError = null) }

    fun onRemindBeforeAmountChange(value: String) {
        if (value.isDigitsOnly(maxLength = 4)) {
            _state.update { it.copy(remindBeforeAmount = value, remindBeforeError = null) }
        }
    }

    fun onAlertChange(value: AlertSettings) = _state.update { it.copy(alert = value) }

    fun onRemindBeforeUnitChange(value: ReminderUnit) =
        _state.update { it.copy(remindBeforeUnit = value, remindBeforeError = null) }

    fun save(now: ZonedDateTime = ZonedDateTime.now()) {
        val current = _state.value
        if (current.saving) return
        val titleError = if (current.title.isBlank()) "Enter a title" else null
        when (current.mode) {
            AdvancedMode.REPEAT ->
                if (current.repeatKind == RepeatKind.INTERVAL) saveRepeat(current, titleError, now)
                else saveOnDays(current, titleError, now)
            AdvancedMode.DATES -> saveDates(current, titleError, now)
        }
    }

    private fun saveRepeat(current: AdvancedReminderState, titleError: String?, now: ZonedDateTime) {
        val every = current.every.toIntOrNull()
        val everyError = when {
            every == null || every <= 0 -> "Enter a number above 0"
            current.unit == ReminderUnit.MINUTES && every < Recurrence.MIN_REPEAT_MINUTES ->
                "Minimum is ${Recurrence.MIN_REPEAT_MINUTES} minutes"
            else -> null
        }
        val remindBeforeError = remindBeforeError(current) { offset ->
            if (everyError == null && offset >= Recurrence.shortestCycle(every!!, current.unit)) {
                "Must be less than one cycle (${current.unit.format(every.toLong())})"
            } else {
                null
            }
        }
        if (titleError != null || everyError != null || remindBeforeError != null) {
            _state.update {
                it.copy(titleError = titleError, everyError = everyError, remindBeforeError = remindBeforeError)
            }
            return
        }

        val start = ZonedDateTime.of(current.startDate, current.startTime, ZoneId.systemDefault())
        val next = Recurrence.nextOccurrence(start, every!!, current.unit, after = now)
        persist(
            ReminderEntity(
                title = current.title.trim(),
                type = ReminderType.REPEAT,
                triggerAt = next.toInstant().toEpochMilli(),
                startAt = start.toInstant().toEpochMilli(),
                repeatEvery = every,
                repeatUnit = current.unit,
            ).withRemindBefore(current),
            SavedReminder("Every ${current.unit.format(every.toLong())}", next),
        )
    }

    private fun saveOnDays(current: AdvancedReminderState, titleError: String?, now: ZonedDateTime) {
        val kind = requireNotNull(current.repeatKind.repeatOn)
        val days = current.repeatOnDays
        val daysError = if (days.isEmpty()) {
            when (current.repeatKind) {
                RepeatKind.YEARLY -> "Add at least one date"
                else -> "Pick at least one day"
            }
        } else {
            null
        }
        val remindBeforeError = remindBeforeError(current) { offset ->
            if (daysError == null && offset >= RepeatOnRules.shortestGap(kind, days)) {
                "Must be less than the time between two reminders"
            } else {
                null
            }
        }
        if (titleError != null || daysError != null || remindBeforeError != null) {
            _state.update { it.copy(titleError = titleError, daysError = daysError, remindBeforeError = remindBeforeError) }
            return
        }
        val next = requireNotNull(RepeatOnRules.next(kind, days, current.onTime, ZoneId.systemDefault(), after = now))
        persist(
            ReminderEntity(
                title = current.title.trim(),
                type = ReminderType.ON_DAYS,
                triggerAt = next.toInstant().toEpochMilli(),
                timeOfDay = current.onTime,
                repeatOn = kind,
                repeatOnDays = days,
            ).withRemindBefore(current),
            SavedReminder(RepeatOnRules.summary(kind, days), next),
        )
    }

    private fun saveDates(current: AdvancedReminderState, titleError: String?, now: ZonedDateTime) {
        val next = Recurrence.nextDate(current.dates, current.timeOfDay, ZoneId.systemDefault(), after = now)
        val datesError = when {
            current.dates.isEmpty() -> "Pick at least one date"
            next == null -> "That time has already passed today; pick a later time or another date"
            else -> null
        }
        val remindBeforeError = remindBeforeError(current) { null }
        if (titleError != null || datesError != null || remindBeforeError != null) {
            _state.update {
                it.copy(titleError = titleError, datesError = datesError, remindBeforeError = remindBeforeError)
            }
            return
        }

        val count = current.dates.size
        persist(
            ReminderEntity(
                title = current.title.trim(),
                type = ReminderType.SPECIFIC_DATES,
                triggerAt = next!!.toInstant().toEpochMilli(),
                dates = current.dates.sorted(),
                timeOfDay = current.timeOfDay,
            ).withRemindBefore(current),
            SavedReminder(if (count == 1) "1 date" else "$count dates", next),
        )
    }

    /** Shared remind-before checks; [extra] adds mode-specific limits on the offset. */
    private inline fun remindBeforeError(
        current: AdvancedReminderState,
        extra: (Duration) -> String?,
    ): String? {
        if (!current.remindBeforeOn) return null
        val amount = current.remindBeforeAmount.toIntOrNull()
        val unit = current.remindBeforeUnit
        if (amount == null || amount <= 0 || unit == null) return "Enter a number above 0"
        return extra(Recurrence.offset(amount, unit))
    }

    private fun ReminderEntity.withRemindBefore(current: AdvancedReminderState) =
        if (current.remindBeforeOn) {
            copy(remindBeforeAmount = current.remindBeforeAmount.toInt(), remindBeforeUnit = current.remindBeforeUnit)
        } else {
            this
        }

    private fun persist(entity: ReminderEntity, saved: SavedReminder) {
        val alert = _state.value.alert
        val reminder = entity.withAlert(alert)
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val previous = original
            if (previous != null) {
                engine.save(reminder.copy(id = previous.id, createdAt = previous.createdAt))
                _state.update { it.copy(saving = false) }
            } else {
                engine.save(reminder)
                // Keep the mode so several date reminders can be added in a row.
                _state.value = AdvancedReminderState.initial()
                    .copy(mode = _state.value.mode, repeatKind = _state.value.repeatKind, alert = alert)
                    .withValidRemindBefore()
            }
            _saved.send(saved)
        }
    }

    private fun String.isDigitsOnly(maxLength: Int) = all(Char::isDigit) && length <= maxLength

    companion object {
        /** [editId] loads that reminder for editing; null starts a new one. */
        fun factory(editId: Long? = null) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ReminderApp
                AdvancedReminderViewModel(app.repository, app.engine, editId)
            }
        }
    }
}
