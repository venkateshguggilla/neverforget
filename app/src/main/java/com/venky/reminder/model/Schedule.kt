package com.venky.reminder.model

import com.venky.reminder.data.ReminderEntity
import java.time.Instant
import java.time.ZoneId

/**
 * The scheduling rules, as plain functions over a reminder and a clock reading, so they
 * can be unit tested without Android. [com.venky.reminder.alarm.ReminderEngine] applies them.
 */
object Schedule {
    /** Up to this late, a reminder still fires as a normal alert instead of a "missed" one. */
    const val MISSED_GRACE_MILLIS = 60_000L

    /** A main alarm firing this long before the stored time belongs to an occurrence already handled. */
    const val STALE_SLACK_MILLIS = 1_000L

    /** What to do with an alarm that may have been lost (reboot, update, force-stop). */
    sealed interface Restore {
        /** Still due (or only just late): set the alarm again; a past exact alarm fires at once. */
        data object Rearm : Restore

        /** Came due while alarms were gone: say so once and move on to [next]. */
        data class Missed(val missedAt: Long, val next: Long?) : Restore
    }

    /** Next occurrence strictly after [after], or null when nothing is left to fire. */
    fun next(reminder: ReminderEntity, after: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        when (reminder.type) {
            ReminderType.ONE_TIME -> null
            ReminderType.REPEAT -> {
                val start = reminder.startAt
                val every = reminder.repeatEvery
                val unit = reminder.repeatUnit
                if (start == null || every == null || unit == null) {
                    null
                } else {
                    Recurrence.nextOccurrence(start.at(zone), every, unit, after.at(zone)).millis()
                }
            }
            ReminderType.SPECIFIC_DATES -> reminder.timeOfDay?.let { time ->
                Recurrence.nextDate(reminder.dates, time, zone, after.at(zone))?.millis()
            }
            ReminderType.ON_DAYS -> {
                val kind = reminder.repeatOn
                val time = reminder.timeOfDay
                if (kind == null || time == null) {
                    null
                } else {
                    RepeatOnRules.next(kind, reminder.repeatOnDays, time, zone, after.at(zone))?.millis()
                }
            }
        }

    /** The stored trigger time if it's still ahead, otherwise the next occurrence after [now]. */
    fun upcoming(reminder: ReminderEntity, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        reminder.triggerAt?.takeIf { it > now } ?: next(reminder, now, zone)

    /** True when a main alarm fired for an occurrence the reminder has already moved past. */
    fun isStale(reminder: ReminderEntity, now: Long): Boolean =
        reminder.triggerAt == null || reminder.triggerAt > now + STALE_SLACK_MILLIS

    fun restoreOccurrence(reminder: ReminderEntity, now: Long, zone: ZoneId = ZoneId.systemDefault()): Restore? {
        val triggerAt = reminder.triggerAt ?: return null
        if (triggerAt >= now - MISSED_GRACE_MILLIS) return Restore.Rearm
        return Restore.Missed(missedAt = latestMissed(reminder, now, zone), next = next(reminder, now, zone))
    }

    /** A snooze that ran out while alarms were gone is reported, not rung late. */
    fun restoreSnooze(reminder: ReminderEntity, now: Long): Restore? {
        val until = reminder.snoozeUntil ?: return null
        return if (until >= now - MISSED_GRACE_MILLIS) Restore.Rearm else Restore.Missed(until, next = null)
    }

    /** For the "missed" text: the last occurrence at or before [now], not the first one missed. */
    fun latestMissed(reminder: ReminderEntity, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val triggerAt = requireNotNull(reminder.triggerAt)
        return when (reminder.type) {
            ReminderType.ONE_TIME -> triggerAt
            ReminderType.REPEAT -> {
                val start = reminder.startAt
                val every = reminder.repeatEvery
                val unit = reminder.repeatUnit
                if (start == null || every == null || unit == null) {
                    triggerAt
                } else {
                    Recurrence.latestAtOrBefore(start.at(zone), every, unit, now.at(zone))?.millis() ?: triggerAt
                }
            }
            ReminderType.SPECIFIC_DATES -> reminder.timeOfDay?.let { time ->
                Recurrence.lastDateBetween(reminder.dates, time, zone, (triggerAt - 1).at(zone), now.at(zone))?.millis()
            } ?: triggerAt
            ReminderType.ON_DAYS -> {
                val kind = reminder.repeatOn
                val time = reminder.timeOfDay
                val latest = if (kind == null || time == null) null
                else RepeatOnRules.latestAtOrBefore(kind, reminder.repeatOnDays, time, zone, now.at(zone))?.millis()
                latest?.takeIf { it >= triggerAt } ?: triggerAt
            }
        }
    }

    private fun Long.at(zone: ZoneId) = Instant.ofEpochMilli(this).atZone(zone)

    private fun java.time.ZonedDateTime.millis() = toInstant().toEpochMilli()
}
