package com.venky.reminder.ui.alarm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.venky.reminder.R
import com.venky.reminder.alarm.AlarmService
import com.venky.reminder.alarm.ReminderNotifier
import com.venky.reminder.alarm.ReminderReceiver
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.readableWidth
import com.venky.reminder.ui.theme.ReminderTheme
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Full-screen alarm shown over the lock screen while an alarm-style reminder rings. */
class AlarmActivity : ComponentActivity() {
    private val reminderId get() = intent.getLongExtra(EXTRA_ID, -1L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        setContent {
            ReminderTheme {
                AlarmScreen(
                    title = title,
                    onSnooze = { minutes -> respond(ReminderReceiver.ACTION_SNOOZE, minutes) },
                    onDone = { respond(ReminderReceiver.ACTION_DONE) },
                )
            }
        }
        // Close once this alarm stops ringing for any reason (answered elsewhere, timed out).
        lifecycleScope.launch {
            AlarmService.ringingId.collect { if (it != reminderId) finish() }
        }
    }

    private fun respond(action: String, snoozeMinutes: Int? = null) {
        sendBroadcast(
            Intent(this, ReminderReceiver::class.java)
                .setAction(action)
                .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                .apply { if (snoozeMinutes != null) putExtra(ReminderReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes) }
        )
        finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_ID = "reminder_id"
        private const val EXTRA_TITLE = "title"

        fun intent(context: Context, reminderId: Long, title: String): Intent =
            Intent(context, AlarmActivity::class.java)
                .putExtra(EXTRA_ID, reminderId)
                .putExtra(EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

@Composable
private fun AlarmScreen(title: String, onSnooze: (minutes: Int) -> Unit, onDone: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxSize()) {
        // Scrolls when large fonts or landscape don't leave room, so the buttons stay reachable.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .readableWidth()
                .padding(32.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_stat_notify),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(72.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                LocalTime.now().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(56.dp))
            BsButton("Done", onClick = onDone, large = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
            Text(
                "Snooze for",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                // Each button says "Snooze N minutes" itself.
                modifier = Modifier.clearAndSetSemantics {},
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                ReminderNotifier.SNOOZE_OPTIONS.forEach { minutes ->
                    BsButton(
                        "$minutes min",
                        onClick = { onSnooze(minutes) },
                        large = true,
                        variant = BsVariant.OUTLINE_PRIMARY,
                        semanticsLabel = "Snooze $minutes minutes",
                        // Brand blue is only 3.4:1 on this tinted background; the navy is 10:1.
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
