package com.venky.reminder.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Repeats on chosen days rather than every N units: weekly on some weekdays, monthly on some
 * days of the month, or yearly on some dates, always at one time of day.
 */
enum class RepeatOn { WEEK, MONTH, YEAR }

/**
 * Rules for [ReminderType.ON_DAYS]. Days are stored as numbers:
 * weekly 1-7 (Monday-Sunday), monthly 1-31, yearly month * 100 + day (e.g. 1225 for Dec 25).
 * A day a month doesn't have (the 31st, Feb 29) falls on that month's last day.
 */
object RepeatOnRules {
    /** Every candidate lies within a year and a bit of any date, so this always finds one. */
    private const val SEARCH_DAYS = 400L

    fun encodeWeekdays(days: Collection<DayOfWeek>): List<Int> = days.map { it.value }.sorted()
    fun encodeMonthDays(days: Collection<Int>): List<Int> = days.filter { it in 1..31 }.sorted()
    fun encodeYearDates(dates: Collection<MonthDay>): List<Int> = dates.map { it.monthValue * 100 + it.dayOfMonth }.sorted()

    fun weekdays(days: List<Int>): Set<DayOfWeek> = days.filter { it in 1..7 }.map(DayOfWeek::of).toSet()
    fun yearDates(days: List<Int>): Set<MonthDay> =
        days.mapNotNull { runCatching { MonthDay.of(it / 100, it % 100) }.getOrNull() }.toSet()

    /** Whether [date] is one of the chosen days. */
    fun matches(kind: RepeatOn, days: List<Int>, date: LocalDate): Boolean = when (kind) {
        RepeatOn.WEEK -> date.dayOfWeek.value in days
        RepeatOn.MONTH -> days.any { minOf(it, date.lengthOfMonth()) == date.dayOfMonth }
        RepeatOn.YEAR -> days.any { code ->
            val month = code / 100
            month == date.monthValue && minOf(code % 100, date.lengthOfMonth()) == date.dayOfMonth
        }
    }

    /** First chosen day, at [time], strictly after [after]; null when no days are chosen. */
    fun next(kind: RepeatOn, days: List<Int>, time: LocalTime, zone: ZoneId, after: ZonedDateTime): ZonedDateTime? {
        if (days.isEmpty()) return null
        val start = after.withZoneSameInstant(zone).toLocalDate()
        return (0..SEARCH_DAYS).asSequence()
            .map { start.plusDays(it) }
            .filter { matches(kind, days, it) }
            .map { ZonedDateTime.of(it, time, zone) }
            .firstOrNull { it.isAfter(after) }
    }

    /** Last chosen day, at [time], at or before [at]; null when none in the past year. */
    fun latestAtOrBefore(kind: RepeatOn, days: List<Int>, time: LocalTime, zone: ZoneId, at: ZonedDateTime): ZonedDateTime? {
        if (days.isEmpty()) return null
        val start = at.withZoneSameInstant(zone).toLocalDate()
        return (0..SEARCH_DAYS).asSequence()
            .map { start.minusDays(it) }
            .filter { matches(kind, days, it) }
            .map { ZonedDateTime.of(it, time, zone) }
            .firstOrNull { !it.isAfter(at) }
    }

    /**
     * Shortest gap between two occurrences, for checking "remind before": e.g. 1 day for
     * Monday + Tuesday, 28 days for the 5th of every month (via February).
     */
    fun shortestGap(kind: RepeatOn, days: List<Int>): Duration {
        if (days.isEmpty()) return Duration.ZERO
        // Two years from a leap year cover every short month and Feb 29.
        val from = LocalDate.of(2024, 1, 1)
        val dates = (0L until 2 * 366 + 31).map { from.plusDays(it) }.filter { matches(kind, days, it) }
        val gapDays = dates.zipWithNext { a, b -> b.toEpochDay() - a.toEpochDay() }.minOrNull()
            ?: return Duration.ofDays(365)
        return Duration.ofDays(gapDays)
    }

    /** "Mon, Wed", "5th, 10th", "Jan 5, Mar 10". */
    fun describeDays(kind: RepeatOn, days: List<Int>, locale: Locale = Locale.getDefault()): String = when (kind) {
        RepeatOn.WEEK -> days.sorted().joinToString { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale) }
        RepeatOn.MONTH -> days.sorted().joinToString { ordinal(it) }
        RepeatOn.YEAR -> days.sorted().joinToString { code ->
            "${Month.of(code / 100).getDisplayName(TextStyle.SHORT, locale)} ${code % 100}"
        }
    }

    /** "Every Mon, Wed", "Every weekday", "Every month on the 5th, 10th", "Every year on Jan 5". */
    fun summary(kind: RepeatOn, days: List<Int>, locale: Locale = Locale.getDefault()): String = when (kind) {
        RepeatOn.WEEK -> when (days.toSet()) {
            setOf(1, 2, 3, 4, 5, 6, 7) -> "Every day"
            setOf(1, 2, 3, 4, 5) -> "Every weekday"
            setOf(6, 7) -> "Every weekend"
            else -> "Every ${describeDays(kind, days, locale)}"
        }
        RepeatOn.MONTH -> "Every month on the ${describeDays(kind, days, locale)}"
        RepeatOn.YEAR -> "Every year on ${describeDays(kind, days, locale)}"
    }

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }
}
