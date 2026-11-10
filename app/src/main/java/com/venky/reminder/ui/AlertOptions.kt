package com.venky.reminder.ui

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.venky.reminder.alarm.Sounds
import com.venky.reminder.model.AlertSettings
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsButtonGroup
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsSwitchRow
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.BsWarningAlert

private val styles = listOf(AlertStyle.NOTIFICATION to "Notification", AlertStyle.ALARM to "Alarm")

/** Alert style, sound and vibration for one reminder. */
@Composable
fun AlertOptions(alert: AlertSettings, onChange: (AlertSettings) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val soundTitle = remember(alert.soundUri, alert.style) { Sounds.title(context, alert.soundUri, alert.style) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked = result.data?.let {
            IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        }
        // Store "default" as null so it follows the phone's setting if that changes later.
        val sound = picked?.takeIf { it != Sounds.defaultUri(alert.style) }?.toString()
        onChange(alert.copy(soundUri = sound))
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            BsLabel("Alert", heading = true)
            BsButtonGroup(
                options = styles,
                selected = alert.style,
                onSelect = { onChange(alert.copy(style = it)) },
                modifier = Modifier.fillMaxWidth(),
            )
            BsHelp(
                when (alert.style) {
                    AlertStyle.NOTIFICATION -> "Plays the sound once, like a message."
                    AlertStyle.ALARM -> "Rings full-screen on alarm volume (even on silent) until you tap Snooze or Done."
                }
            )
        }
        if (alert.style == AlertStyle.ALARM) FullScreenPermissionNote()

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Sound",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                // Announced as part of the button below.
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
            BsButton(
                text = soundTitle,
                variant = BsVariant.OUTLINE_SECONDARY,
                semanticsLabel = "Sound, $soundTitle",
                modifier = Modifier.widthIn(max = 220.dp),
                onClick = {
                    picker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, Sounds.ringtoneType(alert.style))
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Sounds.defaultUri(alert.style))
                            .putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                Sounds.resolve(alert.soundUri, alert.style),
                            )
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Reminder sound")
                    )
                },
            )
        }
        BsSwitchRow(
            label = "Vibrate",
            checked = alert.vibrate,
            onCheckedChange = { onChange(alert.copy(vibrate = it)) },
        )
    }
}

/** Android 14+ can withhold full-screen alerts; without them an alarm still rings as a heads-up. */
@Composable
private fun FullScreenPermissionNote() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val context = LocalContext.current
    val manager = remember { context.getSystemService(NotificationManager::class.java) }
    var allowed by remember { mutableStateOf(manager.canUseFullScreenIntent()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = manager.canUseFullScreenIntent() }
    if (allowed) return

    BsWarningAlert(
        text = "Full-screen alarms are off for NeverForget, so it will ring as a notification instead.",
        action = "Allow",
        onAction = {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
            )
        },
    )
}
