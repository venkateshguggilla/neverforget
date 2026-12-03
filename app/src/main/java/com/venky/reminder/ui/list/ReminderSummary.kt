package com.venky.reminder.ui.list

import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.RepeatOnRules
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dateTimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

enum class ReminderStatus { UPCOMING, PAUSED, DONE }

val ReminderEntity.status: ReminderStatus
    get() = when {
        !enabled -> ReminderStatus.PAUSED
        // A snoozed one-time reminder has fired but isn't finished until answered.
        triggerAt == null && snoozeUntil == null -> ReminderStatus.DONE
        else -> ReminderStatus.UPCOMING
    }

/** One line for the list, e.g. "Every 2 hours · next Oct 19, 2026, 3:00 PM · 30 minutes heads-up". */
fun ReminderEntity.summary(zone: ZoneId = ZoneId.systemDefault()): String {
    val schedule = when (type) {
        ReminderType.ONE_TIME -> "Once"
        ReminderType.REPEAT -> "Every ${repeatUnit?.format(repeatEvery?.toLong() ?: 1) ?: "?"}"
        ReminderType.SPECIFIC_DATES -> if (dates.size == 1) "1 date" else "${dates.size} dates"
        ReminderType.ON_DAYS -> repeatOn?.let { RepeatOnRules.summary(it, repeatOnDays) } ?: "Repeats"
    }
    val next = triggerAt?.let { "next ${Instant.ofEpochMilli(it).atZone(zone).format(dateTimeFormat)}" }
        ?: if (type == ReminderType.ONE_TIME) null else "nothing left to fire" // the list shows a "Done" badge
    val headsUp = if (remindBeforeAmount != null && remindBeforeUnit != null) {
        "${remindBeforeUnit.format(remindBeforeAmount.toLong())} heads-up"
    } else {
        null
    }
    val snoozed = snoozeUntil?.takeIf { enabled }?.let {
        "snoozed until ${Instant.ofEpochMilli(it).atZone(zone).format(timeFormat)}"
    }
    val nextOrState = when {
        !enabled && triggerAt != null -> "paused"
        triggerAt == null && snoozed != null -> null // a fired one-time reminder waiting on its snooze
        else -> next
    }
    return listOfNotNull(schedule, nextOrState, snoozed, headsUp)
        .joinToString(" · ")
}
