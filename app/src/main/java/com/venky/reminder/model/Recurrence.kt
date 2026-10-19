package com.venky.reminder.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object Recurrence {
    const val MIN_REPEAT_MINUTES = 5

    /**
     * First occurrence of `start + k * every unit` (k >= 0) strictly after [after].
     * Always counted from [start], so month-end clamping doesn't drift: a reminder
     * starting Jan 31 fires Feb 28, then Mar 31.
     */
    fun nextOccurrence(
        start: ZonedDateTime,
        every: Int,
        unit: ReminderUnit,
        after: ZonedDateTime,
    ): ZonedDateTime = unit.addTo(start, indexAfter(start, every, unit, after) * every)

    /** Last occurrence at or before [at]; null if the cycle hasn't started by then. */
    fun latestAtOrBefore(
        start: ZonedDateTime,
        every: Int,
        unit: ReminderUnit,
        at: ZonedDateTime,
    ): ZonedDateTime? {
        val k = indexAfter(start, every, unit, at)
        return if (k == 0L) null else unit.addTo(start, (k - 1) * every)
    }

    /** Smallest k >= 0 with `start + k * every unit` strictly after [after]. */
    private fun indexAfter(start: ZonedDateTime, every: Int, unit: ReminderUnit, after: ZonedDateTime): Long {
        require(every > 0) { "every must be positive" }
        if (start.isAfter(after)) return 0

        // Jump close using an approximate cycle length, then correct both ways.
        val approxCycle = approxMillis(unit) * every
        var k = Duration.between(start, after).toMillis() / approxCycle
        fun at(k: Long) = unit.addTo(start, k * every)
        while (k > 0 && at(k - 1).isAfter(after)) k--
        while (!at(k).isAfter(after)) k++
        return k
    }

    /** First picked date, at [time], strictly after [after]; null when every date has passed. */
    fun nextDate(
        dates: Collection<LocalDate>,
        time: LocalTime,
        zone: ZoneId,
        after: ZonedDateTime,
    ): ZonedDateTime? = dates.sorted()
        .asSequence()
        .map { ZonedDateTime.of(it, time, zone) }
        .firstOrNull { it.isAfter(after) }

    /** Latest picked date, at [time], that falls in ([from], [to]]; null if none. */
    fun lastDateBetween(
        dates: Collection<LocalDate>,
        time: LocalTime,
        zone: ZoneId,
        from: ZonedDateTime,
        to: ZonedDateTime,
    ): ZonedDateTime? = dates
        .map { ZonedDateTime.of(it, time, zone) }
        .filter { it.isAfter(from) && !it.isAfter(to) }
        .maxOrNull()

    /** Units offered for "remind before" in Specific-dates mode. */
    val DATE_REMIND_BEFORE_UNITS = listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS, ReminderUnit.DAYS)

    /** "Remind before" may only use units smaller than the repeat unit (and never months/years). */
    fun remindBeforeUnits(repeatUnit: ReminderUnit): List<ReminderUnit> = when (repeatUnit) {
        ReminderUnit.MINUTES -> emptyList()
        ReminderUnit.HOURS -> listOf(ReminderUnit.MINUTES)
        ReminderUnit.DAYS -> listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS)
        ReminderUnit.MONTHS, ReminderUnit.YEARS ->
            listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS, ReminderUnit.DAYS)
    }

    /** Shortest real length of one cycle (Feb for months, non-leap year for years). */
    fun shortestCycle(every: Int, unit: ReminderUnit): Duration = when (unit) {
        ReminderUnit.MINUTES -> Duration.ofMinutes(every.toLong())
        ReminderUnit.HOURS -> Duration.ofHours(every.toLong())
        ReminderUnit.DAYS -> Duration.ofDays(every.toLong())
        ReminderUnit.MONTHS -> Duration.ofDays(28L * every)
        ReminderUnit.YEARS -> Duration.ofDays(365L * every)
    }

    /** Length of a "remind before" offset; only minutes, hours and days are valid there. */
    fun offset(amount: Int, unit: ReminderUnit): Duration = when (unit) {
        ReminderUnit.MINUTES -> Duration.ofMinutes(amount.toLong())
        ReminderUnit.HOURS -> Duration.ofHours(amount.toLong())
        ReminderUnit.DAYS -> Duration.ofDays(amount.toLong())
        else -> error("Remind before can't be in ${unit.label}")
    }

    /** When the heads-up for an occurrence at [main] fires. Days keep the local clock time across DST. */
    fun earlyAt(main: ZonedDateTime, amount: Int, unit: ReminderUnit): ZonedDateTime =
        unit.addTo(main, -amount.toLong())

    private fun approxMillis(unit: ReminderUnit): Long = when (unit) {
        ReminderUnit.MINUTES -> 60_000L
        ReminderUnit.HOURS -> 3_600_000L
        ReminderUnit.DAYS -> 86_400_000L
        ReminderUnit.MONTHS -> 2_629_746_000L // 30.44 days
        ReminderUnit.YEARS -> 31_556_952_000L // 365.2425 days
    }
}
