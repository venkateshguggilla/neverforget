package com.venky.reminder.alarm

import android.content.Context
import com.venky.reminder.backup.RestoreMode
import com.venky.reminder.backup.RestorePlan
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.data.ReminderRepository
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.Schedule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Applies the [Schedule] rules: fires alerts, moves reminders on, and keeps alarms in step
 * with the database. Calls are serialized so a restore running at app start can't race an
 * alarm that fires at the same moment.
 */
class ReminderEngine(
    private val context: Context,
    private val repository: ReminderRepository,
    private val scheduler: AlarmScheduler,
) {
    private val mutex = Mutex()

    suspend fun onAlarm(id: Long, kind: AlarmKind, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val reminder = repository.getById(id) ?: return@withLock
        if (!reminder.enabled) return@withLock
        when (kind) {
            // A snoozed one-time reminder is already marked done, so it has no trigger time.
            AlarmKind.SNOOZE -> {
                if (reminder.snoozeUntil == null) return@withLock // answered or cleared since
                val updated = reminder.copy(snoozeUntil = null)
                repository.update(updated)
                alert(updated, snoozed = true)
            }
            AlarmKind.EARLY -> if (reminder.triggerAt != null) ReminderNotifier.showHeadsUp(context, reminder)
            AlarmKind.MAIN -> {
                if (Schedule.isStale(reminder, now)) return@withLock
                // A fresh occurrence replaces any snooze left over from the previous one.
                if (reminder.snoozeUntil != null) scheduler.cancelSnooze(id)
                val fresh = reminder.copy(snoozeUntil = null, snoozeCount = 0)
                alert(fresh, snoozed = false)
                val after = maxOf(now, reminder.triggerAt!!)
                persist(fresh.copy(triggerAt = Schedule.next(fresh, after)), after)
            }
        }
    }

    /** Snooze chip: hide or stop the alert and bring it back in [minutes]. The schedule is untouched. */
    suspend fun snooze(
        id: Long,
        minutes: Int = ReminderNotifier.DEFAULT_SNOOZE_MINUTES,
        now: Long = System.currentTimeMillis(),
    ) = mutex.withLock {
        AlarmService.stopIfRinging(context, id)
        ReminderNotifier.cancel(context, id)
        val reminder = repository.getById(id) ?: return@withLock
        setSnooze(reminder.copy(snoozeCount = 0), now + minutes.coerceAtLeast(1) * 60_000L)
    }

    /**
     * An alarm rang for a minute with no answer: ring again after the snooze time, up to
     * [AlarmService.MAX_AUTO_SNOOZES] times, then leave a "missed" notification.
     */
    suspend fun autoSnooze(id: Long, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val reminder = repository.getById(id) ?: return@withLock
        if (!reminder.enabled) return@withLock
        if (reminder.snoozeCount >= AlarmService.MAX_AUTO_SNOOZES) {
            repository.update(reminder.copy(snoozeUntil = null, snoozeCount = 0))
            ReminderNotifier.showUnanswered(context, reminder, rings = reminder.snoozeCount + 1)
        } else {
            setSnooze(reminder.copy(snoozeCount = reminder.snoozeCount + 1), now + SNOOZE_MILLIS)
        }
    }

    /** Done button: dismiss the alert and drop any pending snooze. */
    suspend fun done(id: Long) = mutex.withLock {
        AlarmService.stopIfRinging(context, id)
        ReminderNotifier.cancel(context, id)
        scheduler.cancelSnooze(id)
        val reminder = repository.getById(id) ?: return@withLock
        repository.update(reminder.copy(snoozeUntil = null, snoozeCount = 0))
    }

    /** Adds a new reminder (id 0) or replaces an edited one, then re-arms its alarms. */
    suspend fun save(reminder: ReminderEntity): ReminderEntity = mutex.withLock {
        val saved = if (reminder.id == 0L) repository.add(reminder) else reminder.also { repository.update(it) }
        scheduler.schedule(saved)
        saved
    }

    /**
     * Pausing cancels everything, including a snooze. Resuming picks up at the next occurrence
     * from now, so a paused repeat doesn't fire for the cycles it skipped.
     */
    suspend fun setEnabled(id: Long, enabled: Boolean, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val reminder = repository.getById(id) ?: return@withLock
        if (enabled) {
            persist(reminder.copy(enabled = true, triggerAt = Schedule.upcoming(reminder, now)), now)
        } else {
            repository.update(reminder.copy(enabled = false, snoozeUntil = null, snoozeCount = 0))
            scheduler.cancelAll(id)
            AlarmService.stopIfRinging(context, id)
            ReminderNotifier.cancel(context, id)
        }
    }

    suspend fun delete(reminder: ReminderEntity) = mutex.withLock {
        scheduler.cancelAll(reminder.id)
        AlarmService.stopIfRinging(context, reminder.id)
        ReminderNotifier.cancel(context, reminder.id)
        repository.delete(reminder)
    }

    /** Puts back a just-deleted reminder under its old id (without its snooze). */
    suspend fun undoDelete(reminder: ReminderEntity, now: Long = System.currentTimeMillis()) = mutex.withLock {
        val restored = reminder.copy(snoozeUntil = null, snoozeCount = 0)
        repository.add(restored)
        persist(restored.copy(triggerAt = Schedule.upcoming(restored, now)), now)
    }

    /**
     * Re-arms every active reminder after a reboot, time change, app update or force-stop
     * (all of which can drop alarms). Anything that came due meanwhile gets a single
     * "missed" notification and moves on.
     */
    suspend fun restoreAll(now: Long = System.currentTimeMillis()) = mutex.withLock {
        for (stored in repository.getScheduled()) {
            var reminder = stored
            when (val snooze = Schedule.restoreSnooze(reminder, now)) {
                Schedule.Restore.Rearm -> scheduler.scheduleSnooze(reminder.id, reminder.snoozeUntil!!)
                is Schedule.Restore.Missed -> {
                    ReminderNotifier.showMissed(context, reminder, missedAt = snooze.missedAt, next = reminder.triggerAt)
                    reminder = reminder.copy(snoozeUntil = null, snoozeCount = 0)
                    repository.update(reminder)
                }
                null -> Unit
            }
            when (val occurrence = Schedule.restoreOccurrence(reminder, now)) {
                Schedule.Restore.Rearm -> scheduler.schedule(reminder, now)
                is Schedule.Restore.Missed -> {
                    ReminderNotifier.showMissed(context, reminder, missedAt = occurrence.missedAt, next = occurrence.next)
                    persist(reminder.copy(triggerAt = occurrence.next), now)
                }
                null -> Unit
            }
        }
    }

    /**
     * Puts a backup's reminders in: with [RestoreMode.REPLACE] the current ones go first
     * (their alarms and notifications too). Returns how many were added.
     */
    suspend fun restoreBackup(backup: List<ReminderEntity>, mode: RestoreMode, now: Long = System.currentTimeMillis()): Int =
        mutex.withLock {
            val existing = repository.getAll()
            if (mode == RestoreMode.REPLACE) {
                existing.forEach { r ->
                    scheduler.cancelAll(r.id)
                    AlarmService.stopIfRinging(context, r.id)
                    ReminderNotifier.cancel(context, r.id)
                    repository.delete(r)
                }
            }
            val rows = RestorePlan.prepare(backup, existing, mode, now)
            rows.forEach { row ->
                val added = repository.add(row)
                if (added.enabled) scheduler.schedule(added, now)
            }
            rows.size
        }

    /** Rings an alarm-style reminder; otherwise, or if ringing can't start, posts the notification. */
    private fun alert(reminder: ReminderEntity, snoozed: Boolean) {
        if (reminder.alertStyle == AlertStyle.ALARM && AlarmService.start(context, reminder)) return
        ReminderNotifier.show(context, reminder, snoozed)
    }

    private suspend fun setSnooze(reminder: ReminderEntity, until: Long) {
        repository.update(reminder.copy(snoozeUntil = until))
        scheduler.scheduleSnooze(reminder.id, until)
    }

    private suspend fun persist(reminder: ReminderEntity, now: Long) {
        repository.update(reminder)
        scheduler.schedule(reminder, now)
    }

    private companion object {
        /** Auto-snooze after an unanswered alarm. */
        const val SNOOZE_MILLIS = ReminderNotifier.DEFAULT_SNOOZE_MINUTES * 60_000L
    }
}
