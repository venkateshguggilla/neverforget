package com.venky.reminder.ui.advanced

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.venky.reminder.R
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy")
private val dayDescriptionFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

private val CellHeight = 48.dp
private val DayMarkSize = 40.dp

/** A month grid where tapping days toggles them. Days before [today] can't be picked. */
@Composable
fun MultiDateCalendar(
    selected: Set<LocalDate>,
    onToggle: (LocalDate) -> Unit,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    // From the configuration, so the calendar follows a language change without a restart.
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }, enabled = month > YearMonth.from(today)) {
                Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "Previous month")
            }
            Text(
                month.format(monthFormat.withLocale(locale)),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    // Announced when the arrows change the month.
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            IconButton(onClick = { month = month.plusMonths(1) }) {
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "Next month")
            }
        }

        // Single letters mean little to a screen reader; each day announces its full date instead.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            repeat(7) { i ->
                Text(
                    firstDayOfWeek.plus(i.toLong()).getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
            }
        }

        val leadingBlanks = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
        val cells = leadingBlanks + month.lengthOfMonth()
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (week in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val day = week * 7 + col - leadingBlanks + 1
                        // A fixed row height keeps the grid compact in landscape and on tablets,
                        // where square cells would be very tall.
                        Box(Modifier.weight(1f).height(CellHeight), contentAlignment = Alignment.Center) {
                            if (day in 1..month.lengthOfMonth()) {
                                val date = month.atDay(day)
                                DayCell(
                                    locale = locale,
                                    date = date,
                                    selected = date in selected,
                                    isToday = date == today,
                                    enabled = !date.isBefore(today),
                                    onToggle = { onToggle(date) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    locale: Locale,
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val description = date.format(dayDescriptionFormat.withLocale(locale)) + if (isToday) ", today" else ""
    // The whole cell is the touch target; the rounded square inside only shows state.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                contentDescription = description
                stateDescription = if (selected) "Selected" else "Not selected"
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(DayMarkSize)
                .clip(MaterialTheme.shapes.small)
                .then(if (selected) Modifier.background(colors.primary) else Modifier)
                .then(if (isToday && !selected) Modifier.border(1.dp, colors.primary, MaterialTheme.shapes.small) else Modifier)
                .alpha(if (enabled) 1f else 0.38f),
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = if (selected) colors.onPrimary else colors.onSurface,
                maxLines = 1,
            )
        }
    }
}
