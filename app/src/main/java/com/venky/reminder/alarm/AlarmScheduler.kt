package com.venky.reminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.Recurrence
import java.time.Instant
import java.time.ZoneId

/**
 * Each reminder has up to two pending alarms for its next occurrence:
 * the heads-up ("remind before") and the main alert.
 */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** Exact alarms can be revoked by the user on Android 12; fall back to a near-exact window. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /**
     * Replaces the occurrence alarms for [reminder] with ones for its current [ReminderEntity.triggerAt].
     * A pending snooze is left alone.
     */
    fun schedule(reminder: ReminderEntity, now: Long = System.currentTimeMillis()) {
        cancelOccurrence(reminder.id)
        val triggerAt = reminder.triggerAt ?: return
        if (!reminder.enabled) return

        set(reminder.id, AlarmKind.MAIN, triggerAt)

        val amount = reminder.remindBeforeAmount
        val unit = reminder.remindBeforeUnit
        if (amount != null && unit != null) {
            val main = Instant.ofEpochMilli(triggerAt).atZone(ZoneId.systemDefault())
            val early = Recurrence.earlyAt(main, amount, unit).toInstant().toEpochMilli()
            // Skip a heads-up whose time has already passed (e.g. saved 10 min before with a 1 h heads-up).
            if (early > now) set(reminder.id, AlarmKind.EARLY, early)
        }
    }

    fun scheduleSnooze(reminderId: Long, atMillis: Long) = set(reminderId, AlarmKind.SNOOZE, atMillis)

    fun cancelSnooze(reminderId: Long) = alarmManager.cancel(pendingIntent(reminderId, AlarmKind.SNOOZE))

    /** Cancels everything, including a pending snooze (for delete and disable). */
    fun cancelAll(reminderId: Long) {
        AlarmKind.entries.forEach { alarmManager.cancel(pendingIntent(reminderId, it)) }
    }

    private fun cancelOccurrence(reminderId: Long) {
        alarmManager.cancel(pendingIntent(reminderId, AlarmKind.MAIN))
        alarmManager.cancel(pendingIntent(reminderId, AlarmKind.EARLY))
    }

    private fun set(reminderId: Long, kind: AlarmKind, atMillis: Long) {
        val pending = pendingIntent(reminderId, kind)
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, atMillis, WINDOW_MILLIS, pending)
        }
    }

    private fun pendingIntent(reminderId: Long, kind: AlarmKind): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            kind.requestCode(reminderId),
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_FIRE)
                .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                .putExtra(ReminderReceiver.EXTRA_KIND, kind.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val WINDOW_MILLIS = 60_000L
    }
}

enum class AlarmKind {
    MAIN,
    EARLY,

    /** A main alert brought back by the notification's Snooze button. */
    SNOOZE;

    /** Unique per reminder and kind; also used as the notification id. */
    fun requestCode(reminderId: Long): Int = (reminderId * 3 + ordinal).toInt()
}
