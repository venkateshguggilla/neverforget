package com.venky.reminder.alarm

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import com.venky.reminder.model.AlertStyle

/** Sound choices: a stored null means "the phone's default sound for this alert style". */
object Sounds {
    fun defaultUri(style: AlertStyle): Uri = when (style) {
        AlertStyle.NOTIFICATION -> Settings.System.DEFAULT_NOTIFICATION_URI
        AlertStyle.ALARM -> Settings.System.DEFAULT_ALARM_ALERT_URI
    }

    fun ringtoneType(style: AlertStyle): Int = when (style) {
        AlertStyle.NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
        AlertStyle.ALARM -> RingtoneManager.TYPE_ALARM
    }

    fun resolve(soundUri: String?, style: AlertStyle): Uri = soundUri?.let(Uri::parse) ?: defaultUri(style)

    /** e.g. "Default (Oxygen)" or "Argon". */
    fun title(context: Context, soundUri: String?, style: AlertStyle): String =
        runCatching { RingtoneManager.getRingtone(context, resolve(soundUri, style))?.getTitle(context) }
            .getOrNull() ?: if (soundUri == null) "Default" else "Custom sound"

    /** The sound to actually play for an alarm, falling back when a picked sound is gone. */
    fun playableAlarmUri(context: Context, soundUri: String?): Uri =
        soundUri?.let(Uri::parse)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
            ?: Settings.System.DEFAULT_NOTIFICATION_URI
}
