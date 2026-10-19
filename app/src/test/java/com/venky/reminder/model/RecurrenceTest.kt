package com.venky.reminder.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, mo: Int, d: Int, h: Int = 9, mi: Int = 0, z: ZoneId = zone) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, z)

    @Test
    fun futureStartIsFirstOccurrence() {
        val start = at(2026, 10, 20)
        assertEquals(start, Recurrence.nextOccurrence(start, 1, ReminderUnit.DAYS, at(2026, 10, 18)))
    }

    @Test
    fun dailyFromPastStartSkipsToNextDay() {
        val next = Recurrence.nextOccurrence(at(2026, 1, 1), 1, ReminderUnit.DAYS, at(2026, 10, 18, 12))
        assertEquals(at(2026, 10, 19), next)
    }

    @Test
    fun occurrenceExactlyNowIsSkipped() {
        val next = Recurrence.nextOccurrence(at(2026, 10, 18), 2, ReminderUnit.HOURS, at(2026, 10, 18, 11))
        assertEquals(at(2026, 10, 18, 13), next)
    }

    @Test
    fun everyFiveMinutes() {
        val next = Recurrence.nextOccurrence(at(2026, 10, 18, 9, 0), 5, ReminderUnit.MINUTES, at(2026, 10, 18, 9, 12))
        assertEquals(at(2026, 10, 18, 9, 15), next)
    }

    @Test
    fun monthEndDoesNotDrift() {
        val start = at(2026, 1, 31)
        assertEquals(at(2026, 2, 28), Recurrence.nextOccurrence(start, 1, ReminderUnit.MONTHS, at(2026, 2, 1)))
        assertEquals(at(2026, 3, 31), Recurrence.nextOccurrence(start, 1, ReminderUnit.MONTHS, at(2026, 3, 1)))
    }

    @Test
    fun yearlyOnLeapDay() {
        val start = at(2024, 2, 29)
        assertEquals(at(2027, 2, 28), Recurrence.nextOccurrence(start, 1, ReminderUnit.YEARS, at(2026, 10, 18)))
        assertEquals(at(2028, 2, 29), Recurrence.nextOccurrence(start, 1, ReminderUnit.YEARS, at(2027, 3, 1)))
    }

    @Test
    fun manyCyclesLaterStaysExact() {
        val start = at(2000, 1, 15)
        assertEquals(at(2026, 11, 15), Recurrence.nextOccurrence(start, 1, ReminderUnit.MONTHS, at(2026, 10, 18)))
        assertEquals(at(2026, 10, 18, 9, 30), Recurrence.nextOccurrence(start, 15, ReminderUnit.MINUTES, at(2026, 10, 18, 9, 20)))
    }

    @Test
    fun dailyKeepsLocalTimeAcrossDst() {
        val ny = ZoneId.of("America/New_York")
        val next = Recurrence.nextOccurrence(at(2026, 3, 1, z = ny), 1, ReminderUnit.DAYS, at(2026, 3, 8, 8, z = ny))
        assertEquals(at(2026, 3, 8, 9, z = ny), next)
    }

    @Test
    fun remindBeforeUnitsAreSmallerThanRepeatUnit() {
        assertEquals(emptyList<ReminderUnit>(), Recurrence.remindBeforeUnits(ReminderUnit.MINUTES))
        assertEquals(listOf(ReminderUnit.MINUTES), Recurrence.remindBeforeUnits(ReminderUnit.HOURS))
        assertEquals(listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS), Recurrence.remindBeforeUnits(ReminderUnit.DAYS))
        assertEquals(
            listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS, ReminderUnit.DAYS),
            Recurrence.remindBeforeUnits(ReminderUnit.YEARS),
        )
    }

    @Test
    fun shortestCycleUsesShortestMonth() {
        assertEquals(Duration.ofDays(56), Recurrence.shortestCycle(2, ReminderUnit.MONTHS))
        assertEquals(Duration.ofHours(48), Recurrence.shortestCycle(2, ReminderUnit.DAYS))
    }

    @Test
    fun latestAtOrBefore() {
        val start = at(2026, 10, 18, 9)
        assertNull(Recurrence.latestAtOrBefore(start, 1, ReminderUnit.HOURS, at(2026, 10, 18, 8, 59)))
        assertEquals(start, Recurrence.latestAtOrBefore(start, 1, ReminderUnit.HOURS, start))
        assertEquals(at(2026, 10, 18, 13), Recurrence.latestAtOrBefore(start, 1, ReminderUnit.HOURS, at(2026, 10, 18, 13)))
        assertEquals(at(2026, 10, 18, 13), Recurrence.latestAtOrBefore(start, 1, ReminderUnit.HOURS, at(2026, 10, 18, 13, 59)))
        assertEquals(at(2026, 2, 28), Recurrence.latestAtOrBefore(at(2026, 1, 31), 1, ReminderUnit.MONTHS, at(2026, 3, 30)))
    }

    private val nine = LocalTime.of(9, 0)
    private val picked = listOf(
        LocalDate.of(2026, 11, 5),
        LocalDate.of(2026, 10, 20),
        LocalDate.of(2026, 10, 18),
    )

    @Test
    fun nextDateIsEarliestFutureDateRegardlessOfOrder() {
        assertEquals(at(2026, 10, 18), Recurrence.nextDate(picked, nine, zone, at(2026, 10, 17, 22)))
        assertEquals(at(2026, 10, 20), Recurrence.nextDate(picked, nine, zone, at(2026, 10, 18, 9)))
        assertEquals(at(2026, 11, 5), Recurrence.nextDate(picked, nine, zone, at(2026, 10, 20, 9, 1)))
    }

    @Test
    fun nextDateIsNullWhenAllPassed() {
        assertNull(Recurrence.nextDate(picked, nine, zone, at(2026, 11, 5, 9)))
        assertNull(Recurrence.nextDate(emptyList(), nine, zone, at(2026, 1, 1)))
    }

    @Test
    fun todayCountsOnlyIfTimeIsStillAhead() {
        val today = listOf(LocalDate.of(2026, 10, 18))
        assertEquals(at(2026, 10, 18, 9), Recurrence.nextDate(today, nine, zone, at(2026, 10, 18, 8, 59)))
        assertNull(Recurrence.nextDate(today, nine, zone, at(2026, 10, 18, 9, 1)))
    }

    @Test
    fun lastDateBetweenPicksLatestInWindow() {
        assertEquals(
            at(2026, 10, 20),
            Recurrence.lastDateBetween(picked, nine, zone, from = at(2026, 10, 17), to = at(2026, 10, 25)),
        )
        assertNull(Recurrence.lastDateBetween(picked, nine, zone, from = at(2026, 10, 21), to = at(2026, 10, 25)))
    }

    @Test
    fun earlyAtSubtractsOffset() {
        assertEquals(at(2026, 10, 19, 8, 30), Recurrence.earlyAt(at(2026, 10, 19, 9), 30, ReminderUnit.MINUTES))
        assertEquals(at(2026, 10, 18), Recurrence.earlyAt(at(2026, 10, 19), 1, ReminderUnit.DAYS))
    }
}
