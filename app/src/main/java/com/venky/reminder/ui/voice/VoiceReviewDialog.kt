package com.venky.reminder.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.VoiceParser
import com.venky.reminder.ui.bs.BsButton
import com.venky.reminder.ui.bs.BsButtonGroup
import com.venky.reminder.ui.bs.BsHelp
import com.venky.reminder.ui.bs.BsLabel
import com.venky.reminder.ui.bs.BsTextField
import com.venky.reminder.ui.bs.BsVariant
import com.venky.reminder.ui.bs.BsWarningAlert
import com.venky.reminder.ui.theme.LocalBsColors
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/**
 * Shows what was heard and understood so nothing is saved by mistake: the title can be
 * corrected here; a mis-heard time means trying again, or setting the time on the form.
 */
@Composable
fun VoiceReviewDialog(
    review: VoiceReview,
    onTitleChange: (String) -> Unit,
    onAlertChange: (AlertStyle) -> Unit,
    onSave: () -> Unit,
    onTryAgain: () -> Unit,
    onSetTimeManually: () -> Unit,
    onDismiss: () -> Unit,
    now: ZonedDateTime = ZonedDateTime.now(),
    viaAi: Boolean = false,
) {
    val understood = review.schedule != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (understood) "Add this reminder?" else "Almost there") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    "“${review.heard}”",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = LocalBsColors.current.muted,
                    modifier = Modifier.semantics { contentDescription = "You said: ${review.heard}" },
                )
                if (viaAi) AiNote()
                BsTextField(
                    value = review.title,
                    onValueChange = onTitleChange,
                    label = "Title",
                    error = if (review.title.isBlank()) "Enter a title" else null,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                )
                val schedule = review.schedule
                if (schedule != null) {
                    Column {
                        BsLabel("When", forField = true)
                        val (main, detail) = describe(schedule, now)
                        Text(
                            main,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { contentDescription = "When: $main, $detail" },
                        )
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalBsColors.current.muted,
                            // Already read as part of "When" above.
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                } else {
                    BsWarningAlert(review.problem ?: "I didn't catch when.")
                }
                if (understood) {
                    Column {
                        BsLabel("Alert", heading = true)
                        BsButtonGroup(
                            options = listOf(AlertStyle.NOTIFICATION to "Notification", AlertStyle.ALARM to "Alarm"),
                            selected = review.alert,
                            onSelect = onAlertChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        BsHelp(
                            when (review.alert) {
                                AlertStyle.NOTIFICATION -> "Plays the sound once, like a message."
                                AlertStyle.ALARM -> "Rings full-screen until you tap Snooze or Done."
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (understood) {
                BsButton("Save", onClick = onSave, enabled = review.canSave)
            } else {
                BsButton("Set time", onClick = onSetTimeManually, semanticsLabel = "Set the time yourself")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = LocalBsColors.current.link) }
                BsButton("Try again", onClick = onTryAgain, variant = BsVariant.OUTLINE_PRIMARY)
            }
        },
    )
}

private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d")

/** e.g. "Today at 3:42 PM" / "in 15 minutes", or "Every Monday at 8:00 AM" / "First: Mon, Nov 16". */
fun describe(schedule: VoiceParser.Schedule, now: ZonedDateTime): Pair<String, String> = when (schedule) {
    is VoiceParser.Schedule.Once -> dayAndTime(schedule.at, now) to "in ${untilText(Duration.between(now, schedule.at))}"
    is VoiceParser.Schedule.Repeat -> {
        val start = schedule.start
        val clock = start.format(timeFormat)
        val main = when (schedule.unit) {
            ReminderUnit.MINUTES, ReminderUnit.HOURS -> "Every ${schedule.unit.format(schedule.every.toLong())}"
            ReminderUnit.DAYS -> when (schedule.every) {
                1 -> "Every day at $clock"
                7 -> "Every ${start.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} at $clock"
                else -> "Every ${schedule.every} days at $clock"
            }
            ReminderUnit.MONTHS -> "Every month on day ${start.dayOfMonth} at $clock"
            ReminderUnit.YEARS -> "Every year on ${start.format(DateTimeFormatter.ofPattern("MMM d"))} at $clock"
        }
        main to "First: ${dayAndTime(VoiceViewModel.next(schedule, now), now)}"
    }
}

private fun dayAndTime(at: ZonedDateTime, now: ZonedDateTime): String {
    val day = when (at.toLocalDate()) {
        now.toLocalDate() -> "Today"
        now.toLocalDate().plusDays(1) -> "Tomorrow"
        else -> at.format(dayFormat)
    }
    return "$day at ${at.format(timeFormat)}"
}

private fun untilText(duration: Duration): String {
    // Times are whole minutes, so "in 15 min" said at 3:27:40 is 14m20s away; round, don't floor.
    val minutes = ((duration.seconds + 30) / 60).coerceAtLeast(1)
    fun plural(n: Long, word: String) = if (n == 1L) "1 $word" else "$n ${word}s"
    return when {
        minutes < 60 -> plural(minutes, "minute")
        minutes < 24 * 60 -> {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0L) plural(h, "hour") else "${plural(h, "hour")} ${plural(m, "minute")}"
        }
        else -> plural((minutes + 12 * 60) / (24 * 60), "day")
    }
}
