package com.venky.reminder.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.venky.reminder.MainActivity
import com.venky.reminder.R
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.RepeatOnRules
import com.venky.reminder.model.ReminderUnit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object ReminderNotifier {
    /** Channel used before sounds were per reminder; removed so it doesn't linger in settings. */
    private const val LEGACY_CHANNEL_MAIN = "reminders"
    private const val CHANNEL_HEADS_UP = "heads_up"
    private const val CHANNEL_ALARM = "alarm"
    private const val SOUND_CHANNEL_PREFIX = "reminder_"
    /** Snooze choices offered as chips, in minutes. */
    val SNOOZE_OPTIONS = listOf(5, 10, 15)

    /** Used for auto-snooze and anything without a chosen length. */
    const val DEFAULT_SNOOZE_MINUTES = 10

    private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val dateTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_MAIN)
        // Alarm-style reminders: the ringing service plays the sound and vibrates itself.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alarm-style reminders that ring until you respond"
                setSound(null, null)
                enableVibration(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_HEADS_UP, "Heads-up", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Early \"remind before\" alerts" }
        )
    }

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED)

    /** The main alert, with Snooze and Done buttons. [snoozed] marks a re-alert after Snooze. */
    fun show(context: Context, reminder: ReminderEntity, snoozed: Boolean = false) {
        val text = when {
            snoozed -> "Snoozed reminder"
            reminder.type == ReminderType.REPEAT && reminder.repeatEvery != null ->
                "Repeats every ${reminder.repeatUnit!!.format(reminder.repeatEvery.toLong())}"
            reminder.type == ReminderType.ON_DAYS && reminder.repeatOn != null ->
                "Repeats ${RepeatOnRules.summary(reminder.repeatOn, reminder.repeatOnDays).replaceFirstChar { it.lowercase() }}"
            else -> "Don't forget!"
        }
        val notification = builder(context, reminder, soundChannel(context, reminder), AlarmKind.MAIN)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .withSnoozeChips(context, reminder, text)
            .build()
        notify(context, AlarmKind.MAIN.requestCode(reminder.id), notification)
    }

    fun showHeadsUp(context: Context, reminder: ReminderEntity) {
        val triggerAt = reminder.triggerAt ?: return
        val amount = reminder.remindBeforeAmount ?: return
        val unit = reminder.remindBeforeUnit ?: return
        val main = Instant.ofEpochMilli(triggerAt).atZone(ZoneId.systemDefault())
        val at = main.format(if (unit == ReminderUnit.DAYS) dateTimeFormat else timeFormat)
        val notification = builder(context, reminder, CHANNEL_HEADS_UP, AlarmKind.EARLY)
            .setContentText("Coming up in ${unit.format(amount.toLong())} · $at")
            .build()
        notify(context, AlarmKind.EARLY.requestCode(reminder.id), notification)
    }

    /**
     * One notification per reminder that went off while the phone was off (or the app was force-stopped).
     * Uses the quieter channel so a reboot doesn't set off a burst of loud alerts.
     */
    fun showMissed(context: Context, reminder: ReminderEntity, missedAt: Long, next: Long?) {
        val zone = ZoneId.systemDefault()
        val missed = Instant.ofEpochMilli(missedAt).atZone(zone).format(dateTimeFormat)
        val text = if (next != null) {
            "Missed at $missed · next ${Instant.ofEpochMilli(next).atZone(zone).format(dateTimeFormat)}"
        } else {
            "Missed at $missed"
        }
        val notification = builder(context, reminder, CHANNEL_HEADS_UP, AlarmKind.MAIN)
            .setContentText(text)
            .build()
        notify(context, AlarmKind.MAIN.requestCode(reminder.id), notification)
    }

    /**
     * The ongoing notification for a ringing alarm. Its full-screen intent opens [AlarmActivity]
     * over the lock screen; where full-screen alerts aren't allowed it still shows as a heads-up.
     */
    fun alarmNotification(context: Context, reminder: ReminderEntity, alarmScreen: PendingIntent): Notification =
        builder(context, reminder, CHANNEL_ALARM, AlarmKind.MAIN)
            .setContentText("Ringing…")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(alarmScreen, true)
            .setContentIntent(alarmScreen)
            .withSnoozeChips(context, reminder, "Ringing…")
            .build()

    /** After an alarm rang [rings] times with no answer. */
    fun showUnanswered(context: Context, reminder: ReminderEntity, rings: Int) {
        val notification = builder(context, reminder, CHANNEL_HEADS_UP, AlarmKind.MAIN)
            .setContentText("Missed · rang $rings times")
            .build()
        notify(context, AlarmKind.MAIN.requestCode(reminder.id), notification)
    }

    /**
     * Android fixes a channel's sound once created, so each sound + vibrate combination gets
     * its own channel, created on first use.
     */
    private fun soundChannel(context: Context, reminder: ReminderEntity): String {
        val key = "${reminder.soundUri ?: "default"}|${reminder.vibrate}"
        val id = SOUND_CHANNEL_PREFIX + Integer.toHexString(key.hashCode())
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(id) == null) {
            val title = Sounds.title(context, reminder.soundUri, AlertStyle.NOTIFICATION)
            val name = "Reminders · $title" + if (reminder.vibrate) "" else " · no vibration"
            manager.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Reminders that use this sound"
                    setSound(
                        Sounds.resolve(reminder.soundUri, AlertStyle.NOTIFICATION),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    enableVibration(reminder.vibrate)
                }
            )
        }
        return id
    }

    /** Removes any of this reminder's notifications that are still showing. */
    fun cancel(context: Context, reminderId: Long) {
        val manager = NotificationManagerCompat.from(context)
        AlarmKind.entries.forEach { manager.cancel(it.requestCode(reminderId)) }
    }

    /**
     * Snooze 5 / 10 / 15 and Done as chips. Android shows at most three action buttons,
     * so these live in a custom layout used when the notification is expanded or pops up;
     * the collapsed notification keeps the standard title and text.
     */
    private fun NotificationCompat.Builder.withSnoozeChips(
        context: Context,
        reminder: ReminderEntity,
        text: String,
    ): NotificationCompat.Builder {
        val views = RemoteViews(context.packageName, R.layout.notification_reminder).apply {
            setTextViewText(R.id.title, reminder.title)
            setTextViewText(R.id.text, text)
            SNOOZE_CHIP_IDS.zip(SNOOZE_OPTIONS).forEach { (viewId, minutes) ->
                setTextViewText(viewId, context.getString(R.string.snooze_minutes, minutes))
                // "Snooze 5 minutes" rather than a bare "5 min" for screen readers.
                setContentDescription(
                    viewId,
                    context.resources.getQuantityString(R.plurals.snooze_minutes_description, minutes, minutes),
                )
                setOnClickPendingIntent(viewId, actionIntent(context, reminder.id, ReminderReceiver.ACTION_SNOOZE, minutes))
            }
            setOnClickPendingIntent(R.id.done, actionIntent(context, reminder.id, ReminderReceiver.ACTION_DONE))
        }
        return setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomBigContentView(views)
            .setCustomHeadsUpContentView(views)
    }

    private val SNOOZE_CHIP_IDS = listOf(R.id.snooze_5, R.id.snooze_10, R.id.snooze_15)

    private fun actionIntent(context: Context, reminderId: Long, action: String, minutes: Int? = null): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            AlarmKind.MAIN.requestCode(reminderId),
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                // Extras don't make PendingIntents distinct; the data URI does, so each chip keeps its own length.
                .setData(Uri.parse("neverforget://reminder/$reminderId/$action/${minutes ?: 0}"))
                .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                .apply { if (minutes != null) putExtra(ReminderReceiver.EXTRA_SNOOZE_MINUTES, minutes) },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun builder(
        context: Context,
        reminder: ReminderEntity,
        channel: String,
        kind: AlarmKind,
    ): NotificationCompat.Builder {
        val openApp = PendingIntent.getActivity(
            context,
            kind.requestCode(reminder.id),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(reminder.title)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp)
            .setAutoCancel(true)
    }

    private fun notify(context: Context, id: Int, notification: Notification) {
        if (!canNotify(context)) return
        @Suppress("MissingPermission") // checked in canNotify()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
