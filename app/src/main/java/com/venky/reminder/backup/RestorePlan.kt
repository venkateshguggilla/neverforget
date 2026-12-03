package com.venky.reminder.backup

import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.Schedule
import java.time.ZoneId

/** Replace the current list with the backup, or add the backup's reminders to it. */
enum class RestoreMode { REPLACE, ADD }

/**
 * Turns a backup into rows ready to insert: new ids, no snooze, and each one's next time
 * worked out from now, so a reminder that came due while the app was gone doesn't ring.
 * Pure, so it's unit tested.
 */
object RestorePlan {
    fun prepare(
        backup: List<ReminderEntity>,
        existing: List<ReminderEntity>,
        mode: RestoreMode,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReminderEntity> {
        // When adding, skip exact copies of reminders that are already there.
        val skip = if (mode == RestoreMode.ADD) existing.map(::sameness).toSet() else emptySet()
        return backup
            .filterNot { sameness(it) in skip }
            .map { r ->
                val fresh = r.copy(id = 0, snoozeUntil = null, snoozeCount = 0)
                val next = when {
                    !r.enabled -> r.triggerAt?.takeIf { r.type != ReminderType.ONE_TIME || it > now }
                    // A one-time reminder whose time has passed stays in the list as done.
                    r.type == ReminderType.ONE_TIME -> r.triggerAt?.takeIf { it > now }
                    else -> Schedule.upcoming(fresh, now, zone)
                }
                fresh.copy(triggerAt = next)
            }
    }

    private fun sameness(r: ReminderEntity) = listOf(
        r.title.trim().lowercase(), r.type, r.startAt, r.repeatEvery, r.repeatUnit, r.dates, r.timeOfDay,
        r.repeatOn, r.repeatOnDays, if (r.type == ReminderType.ONE_TIME) r.triggerAt else null,
    )
}
