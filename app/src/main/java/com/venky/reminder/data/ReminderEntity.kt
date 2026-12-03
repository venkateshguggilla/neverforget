package com.venky.reminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.RepeatOn
import com.venky.reminder.model.ReminderUnit
import java.time.LocalDate
import java.time.LocalTime

/**
 * One row per reminder. Columns for later phases (repeat, dates, remind-before, sound)
 * are included now so the schema doesn't need a migration as each phase lands.
 */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: ReminderType,
    /** Next main fire time, epoch millis. Null when nothing is left to fire. */
    @ColumnInfo(name = "trigger_at") val triggerAt: Long?,

    // REPEAT. Occurrences are start + k * every, always counted from the start so that
    // month-end clamping (Jan 31 -> Feb 28) doesn't drift later occurrences.
    @ColumnInfo(name = "start_at") val startAt: Long? = null,
    @ColumnInfo(name = "repeat_every") val repeatEvery: Int? = null,
    @ColumnInfo(name = "repeat_unit") val repeatUnit: ReminderUnit? = null,

    // SPECIFIC_DATES (and ON_DAYS, for the time)
    val dates: List<LocalDate> = emptyList(),
    @ColumnInfo(name = "time_of_day") val timeOfDay: LocalTime? = null,

    // ON_DAYS: which kind of days, and the days as numbers (see RepeatOnRules).
    @ColumnInfo(name = "repeat_on") val repeatOn: RepeatOn? = null,
    @ColumnInfo(name = "repeat_on_days", defaultValue = "") val repeatOnDays: List<Int> = emptyList(),

    // Remind before (Advanced only)
    @ColumnInfo(name = "remind_before_amount") val remindBeforeAmount: Int? = null,
    @ColumnInfo(name = "remind_before_unit") val remindBeforeUnit: ReminderUnit? = null,

    // Sound
    @ColumnInfo(name = "alert_style") val alertStyle: AlertStyle = AlertStyle.NOTIFICATION,
    /** Ringtone URI string; null means the phone's default sound. */
    @ColumnInfo(name = "sound_uri") val soundUri: String? = null,
    val vibrate: Boolean = true,

    // Snooze, kept here (not just as an alarm) so it survives a reboot.
    /** When a snoozed alert comes back, epoch millis; null when nothing is snoozed. */
    @ColumnInfo(name = "snooze_until") val snoozeUntil: Long? = null,
    /** Unanswered rings so far for an alarm-style reminder; resets when answered. */
    @ColumnInfo(name = "snooze_count", defaultValue = "0") val snoozeCount: Int = 0,

    val enabled: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
