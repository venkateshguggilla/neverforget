package com.venky.reminder.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SpecificTimeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun now(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 3, h, m, 20, 0, zone)
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun suggests_the_next_half_hour() {
        assertEquals(LocalTime.of(12, 30), SpecificTime.suggested(now(12, 5)).toLocalTime())
        assertEquals(LocalTime.of(13, 0), SpecificTime.suggested(now(12, 27)).toLocalTime())
        assertEquals(LocalTime.of(12, 30), SpecificTime.suggested(now(12, 25)).toLocalTime())
        // Late at night it rolls into tomorrow.
        assertEquals(ZonedDateTime.of(2026, 12, 4, 0, 0, 0, 0, zone), SpecificTime.suggested(now(23, 50)))
    }

    @Test fun a_time_already_gone_today_means_tomorrow() {
        assertEquals(today.plusDays(1), SpecificTime.dateFor(today, LocalTime.of(12, 30), now(15, 0)))
        assertEquals(today, SpecificTime.dateFor(today, LocalTime.of(16, 30), now(15, 0)))
    }

    @Test fun other_dates_are_kept() {
        val friday = LocalDate.of(2026, 12, 4)
        assertEquals(friday, SpecificTime.dateFor(friday, LocalTime.of(9, 0), now(15, 0)))
    }
}
