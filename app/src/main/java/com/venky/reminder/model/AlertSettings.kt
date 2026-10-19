package com.venky.reminder.model

import com.venky.reminder.data.ReminderEntity

/** How a reminder gets your attention. [soundUri] null means the phone's default sound. */
data class AlertSettings(
    val style: AlertStyle = AlertStyle.NOTIFICATION,
    val soundUri: String? = null,
    val vibrate: Boolean = true,
)

val ReminderEntity.alert: AlertSettings
    get() = AlertSettings(alertStyle, soundUri, vibrate)

fun ReminderEntity.withAlert(alert: AlertSettings) =
    copy(alertStyle = alert.style, soundUri = alert.soundUri, vibrate = alert.vibrate)
