package com.venky.reminder.model

import com.venky.reminder.data.ReminderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun ms(d: Int, h: Int, mi: Int = 0, s: Int = 0, mo: Int = 10) =
        ZonedDateTime.of(2026, mo, d, h, mi, s, 0, zone).toInstant().toEpochMilli()

    private fun oneTime(at: Long?) =
        ReminderEntity(title = "t", type = ReminderType.ONE_TIME, triggerAt = at)

    /** Every hour from Oct 18, 09:00. */
    private fun hourly(triggerAt: Long?) = ReminderEntity(
        title = "t",
        type = ReminderType.REPEAT,
        triggerAt = triggerAt,
        startAt = ms(18, 9),
        repeatEvery = 1,
        repeatUnit = ReminderUnit.HOURS,
    )

    /** Oct 18, 20 and 25 at 09:00. */
    private fun dates(triggerAt: Long?) = ReminderEntity(
        title = "t",
        type = ReminderType.SPECIFIC_DATES,
        triggerAt = triggerAt,
        dates = listOf(LocalDate.of(2026, 10, 18), LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 25)),
        timeOfDay = LocalTime.of(9, 0),
    )

    // next

    @Test
    fun oneTimeHasNoNextOccurrence() {
        assertNull(Schedule.next(oneTime(ms(18, 9)), after = ms(18, 9), zone = zone))
    }

    @Test
    fun repeatNextIsAfterTheGivenTime() {
        assertEquals(ms(18, 14), Schedule.next(hourly(ms(18, 13)), after = ms(18, 13), zone = zone))
        assertEquals(ms(18, 14), Schedule.next(hourly(ms(18, 13)), after = ms(18, 13, 20), zone = zone))
    }

    @Test
    fun repeatWithMissingFieldsHasNoNext() {
        assertNull(Schedule.next(hourly(ms(18, 9)).copy(repeatUnit = null), after = ms(18, 9), zone = zone))
    }

    @Test
    fun datesNextSkipsToFollowingDateAndEnds() {
        assertEquals(ms(20, 9), Schedule.next(dates(ms(18, 9)), after = ms(18, 9), zone = zone))
        assertNull(Schedule.next(dates(ms(25, 9)), after = ms(25, 9), zone = zone))
    }

    // upcoming (resume and undo)

    @Test
    fun upcomingKeepsAFutureTriggerAndRecomputesAPastOne() {
        assertEquals(ms(18, 15), Schedule.upcoming(hourly(ms(18, 15)), now = ms(18, 13, 30), zone = zone))
        // Paused at 10:00, resumed at 13:30: no catching up on skipped hours.
        assertEquals(ms(18, 14), Schedule.upcoming(hourly(ms(18, 10)), now = ms(18, 13, 30), zone = zone))
        assertNull(Schedule.upcoming(oneTime(ms(18, 10)), now = ms(18, 13, 30), zone = zone))
    }

    // stale main alarms

    @Test
    fun mainAlarmIsStaleOnceTheReminderMovedOn() {
        assertFalse(Schedule.isStale(hourly(ms(18, 10)), now = ms(18, 10)))
        assertFalse(Schedule.isStale(hourly(ms(18, 10)), now = ms(18, 10, 0, 5)))
        assertTrue(Schedule.isStale(hourly(ms(18, 11)), now = ms(18, 10)))
        assertTrue(Schedule.isStale(oneTime(null), now = ms(18, 10)))
    }

    // restore after reboot

    @Test
    fun restoreRearmsFutureAndSlightlyLateOccurrences() {
        assertEquals(Schedule.Restore.Rearm, Schedule.restoreOccurrence(hourly(ms(18, 14)), now = ms(18, 13), zone = zone))
        assertEquals(
            Schedule.Restore.Rearm,
            Schedule.restoreOccurrence(hourly(ms(18, 13)), now = ms(18, 13, 0, 30), zone = zone),
        )
    }

    @Test
    fun restoreReportsLatestMissedRepeatAndMovesOn() {
        // Off from before 10:00 until 13:30: report 13:00 (not 10:00), next is 14:00.
        assertEquals(
            Schedule.Restore.Missed(missedAt = ms(18, 13), next = ms(18, 14)),
            Schedule.restoreOccurrence(hourly(ms(18, 10)), now = ms(18, 13, 30), zone = zone),
        )
    }

    @Test
    fun restoreReportsLatestMissedDate() {
        assertEquals(
            Schedule.Restore.Missed(missedAt = ms(20, 9), next = ms(25, 9)),
            Schedule.restoreOccurrence(dates(ms(18, 9)), now = ms(21, 12), zone = zone),
        )
    }

    @Test
    fun restoreReportsMissedOneTimeAsFinished() {
        assertEquals(
            Schedule.Restore.Missed(missedAt = ms(18, 9), next = null),
            Schedule.restoreOccurrence(oneTime(ms(18, 9)), now = ms(18, 12), zone = zone),
        )
        assertNull(Schedule.restoreOccurrence(oneTime(null), now = ms(18, 12), zone = zone))
    }

    @Test
    fun longDowntimeOnAMinuteRepeatIsCheap() {
        val everyFive = hourly(ms(18, 9)).copy(repeatEvery = 5, repeatUnit = ReminderUnit.MINUTES)
        val yearLater = ZonedDateTime.of(2027, 10, 18, 9, 2, 0, 0, zone).toInstant().toEpochMilli()
        val restore = Schedule.restoreOccurrence(everyFive, now = yearLater, zone = zone) as Schedule.Restore.Missed
        assertEquals(yearLater - 2 * 60_000, restore.missedAt)
        assertEquals(yearLater + 3 * 60_000, restore.next)
    }

    // snooze across reboot

    @Test
    fun restoreSnooze() {
        val snoozed = oneTime(null).copy(snoozeUntil = ms(18, 9, 10))
        assertNull(Schedule.restoreSnooze(oneTime(null), now = ms(18, 9)))
        assertEquals(Schedule.Restore.Rearm, Schedule.restoreSnooze(snoozed, now = ms(18, 9, 5)))
        assertEquals(Schedule.Restore.Rearm, Schedule.restoreSnooze(snoozed, now = ms(18, 9, 10, 30)))
        assertEquals(
            Schedule.Restore.Missed(missedAt = ms(18, 9, 10), next = null),
            Schedule.restoreSnooze(snoozed, now = ms(18, 9, 30)),
        )
    }

    @Test
    fun onDays_nextAndMissed() {
        // Mondays and Wednesdays at 9. Oct 2026: Mon 19, Wed 21.
        val gym = ReminderEntity(
            title = "Gym", type = ReminderType.ON_DAYS, triggerAt = ms(19, 9),
            timeOfDay = LocalTime.of(9, 0), repeatOn = RepeatOn.WEEK, repeatOnDays = listOf(1, 3),
        )
        assertEquals(ms(21, 9), Schedule.next(gym, ms(19, 9), zone))
        // Phone off from Monday 8:00 to Thursday: the missed one reported is Wednesday's.
        assertEquals(ms(21, 9), Schedule.latestMissed(gym, ms(22, 12), zone))
    }
}
