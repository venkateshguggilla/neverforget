package com.venky.reminder.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class RepeatOnTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val nine = LocalTime.of(9, 0)
    private fun at(y: Int, mo: Int, d: Int, h: Int = 9, m: Int = 0) = ZonedDateTime.of(y, mo, d, h, m, 0, 0, zone)

    /** Thursday, Dec 3 2026, 12:15. */
    private val now = at(2026, 12, 3, 12, 15)

    private fun next(kind: RepeatOn, days: List<Int>, after: ZonedDateTime = now, time: LocalTime = nine) =
        RepeatOnRules.next(kind, days, time, zone, after)

    @Test fun weekly_next_chosen_weekday() {
        // Mon (1) and Tue (2): next is Monday Dec 7.
        assertEquals(at(2026, 12, 7), next(RepeatOn.WEEK, listOf(1, 2)))
        // Thursday itself, but 9:00 has passed: next Thursday.
        assertEquals(at(2026, 12, 10), next(RepeatOn.WEEK, listOf(4)))
        // Thursday at 18:00 is still today.
        assertEquals(at(2026, 12, 3, 18), next(RepeatOn.WEEK, listOf(4), time = LocalTime.of(18, 0)))
    }

    @Test fun monthly_days_and_short_months() {
        assertEquals(at(2026, 12, 5), next(RepeatOn.MONTH, listOf(5, 10)))
        assertEquals(at(2026, 12, 10), next(RepeatOn.MONTH, listOf(10), after = at(2026, 12, 5)))
        // The 31st falls on Feb 28 in February 2027.
        assertEquals(at(2027, 2, 28), next(RepeatOn.MONTH, listOf(31), after = at(2027, 1, 31)))
        // 30 and 31 both chosen: Feb 28 once, then Mar 30.
        assertEquals(at(2027, 3, 30), next(RepeatOn.MONTH, listOf(30, 31), after = at(2027, 2, 28)))
    }

    @Test fun yearly_dates_and_leap_day() {
        // Jan 5 and Mar 10 -> Jan 5 2027.
        assertEquals(at(2027, 1, 5), next(RepeatOn.YEAR, listOf(105, 310)))
        assertEquals(at(2027, 3, 10), next(RepeatOn.YEAR, listOf(105, 310), after = at(2027, 1, 5)))
        // Feb 29 falls on Feb 28 in 2027, then Feb 29 in 2028.
        assertEquals(at(2027, 2, 28), next(RepeatOn.YEAR, listOf(229)))
        assertEquals(at(2028, 2, 29), next(RepeatOn.YEAR, listOf(229), after = at(2027, 2, 28)))
    }

    @Test fun nothing_chosen() {
        assertNull(next(RepeatOn.WEEK, emptyList()))
    }

    @Test fun latest_occurrence_before() {
        assertEquals(at(2026, 12, 1), RepeatOnRules.latestAtOrBefore(RepeatOn.WEEK, listOf(2), nine, zone, now))
        assertEquals(at(2026, 11, 10), RepeatOnRules.latestAtOrBefore(RepeatOn.MONTH, listOf(10), nine, zone, now))
    }

    @Test fun shortest_gaps() {
        assertEquals(Duration.ofDays(1), RepeatOnRules.shortestGap(RepeatOn.WEEK, listOf(1, 2)))
        assertEquals(Duration.ofDays(7), RepeatOnRules.shortestGap(RepeatOn.WEEK, listOf(3)))
        assertEquals(Duration.ofDays(28), RepeatOnRules.shortestGap(RepeatOn.MONTH, listOf(5)))
        assertEquals(Duration.ofDays(5), RepeatOnRules.shortestGap(RepeatOn.MONTH, listOf(5, 10)))
        assertEquals(Duration.ofDays(365), RepeatOnRules.shortestGap(RepeatOn.YEAR, listOf(105)))
    }

    @Test fun summaries() {
        val en = Locale.ENGLISH
        assertEquals("Every Mon, Tue", RepeatOnRules.summary(RepeatOn.WEEK, listOf(2, 1), en))
        assertEquals("Every weekday", RepeatOnRules.summary(RepeatOn.WEEK, listOf(1, 2, 3, 4, 5), en))
        assertEquals("Every month on the 1st, 2nd, 3rd, 11th, 22nd", RepeatOnRules.summary(RepeatOn.MONTH, listOf(22, 11, 3, 2, 1), en))
        assertEquals("Every year on Jan 5, Mar 10", RepeatOnRules.summary(RepeatOn.YEAR, listOf(310, 105), en))
    }
}
