package com.venky.reminder.model

import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class ReminderUnit(val label: String, private val chronoUnit: ChronoUnit) {
    MINUTES("Minutes", ChronoUnit.MINUTES),
    HOURS("Hours", ChronoUnit.HOURS),
    DAYS("Days", ChronoUnit.DAYS),
    MONTHS("Months", ChronoUnit.MONTHS),
    YEARS("Years", ChronoUnit.YEARS);

    /** Calendar-aware add: Jan 31 + 1 month = Feb 28/29; DST shifts are handled by the zone. */
    fun addTo(time: ZonedDateTime, amount: Long): ZonedDateTime = time.plus(amount, chronoUnit)

    /** "1 day", "2 days". */
    fun format(amount: Long): String =
        "$amount ${if (amount == 1L) label.dropLast(1) else label}".lowercase()
}
