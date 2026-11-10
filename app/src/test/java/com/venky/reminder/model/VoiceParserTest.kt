package com.venky.reminder.model

import com.venky.reminder.model.VoiceParser.Result
import com.venky.reminder.model.VoiceParser.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    /** Tuesday, Nov 10 2026, 3:27 PM. */
    private val now = ZonedDateTime.of(2026, 11, 10, 15, 27, 42, 0, zone)

    private fun at(d: Int, h: Int, m: Int = 0, mo: Int = 11, y: Int = 2026, s: Int = 0) =
        ZonedDateTime.of(y, mo, d, h, m, s, 0, zone)

    /** Relative times keep the current second (42). */
    private fun later(d: Int, h: Int, m: Int, mo: Int = 11) = at(d, h, m, mo, s = 42)

    private fun once(text: String): Pair<String, ZonedDateTime> {
        val result = VoiceParser.parse(text, now)
        assertTrue("not understood: $text -> $result", result is Result.Understood)
        val schedule = (result as Result.Understood).schedule
        assertTrue("not one-time: $text -> $schedule", schedule is Schedule.Once)
        return result.title to (schedule as Schedule.Once).at
    }

    private fun repeat(text: String): Pair<String, Schedule.Repeat> {
        val result = VoiceParser.parse(text, now)
        assertTrue("not understood: $text -> $result", result is Result.Understood)
        val schedule = (result as Result.Understood).schedule
        assertTrue("not a repeat: $text -> $schedule", schedule is Schedule.Repeat)
        return result.title to (schedule as Schedule.Repeat)
    }

    // --- relative ---

    @Test
    fun theExampleFromTheRequest() {
        assertEquals("Call mom" to later(10, 15, 42), once("reminder me to call mom in 15 min"))
        assertEquals("Call mom" to later(10, 15, 42), once("Remind me to call mom in 15 minutes."))
    }

    @Test
    fun relativeTimesInManyForms() {
        assertEquals("Check the oven" to later(10, 16, 27), once("check the oven in an hour"))
        assertEquals("Check the oven" to later(10, 15, 57), once("in half an hour check the oven"))
        assertEquals("Take medicine" to later(10, 15, 47), once("remind me in twenty minutes to take medicine"))
        assertEquals("Leave" to later(10, 16, 57), once("leave in an hour and a half"))
        assertEquals("Stretch" to later(10, 17, 57), once("stretch in 2 hours and 30 minutes"))
        assertEquals("Pay rent" to later(12, 15, 27), once("pay rent in 2 days"))
        assertEquals("Renew passport" to later(10, 15, 27, mo = 12), once("renew passport in a month"))
        assertEquals("Water plants" to later(17, 15, 27), once("water plants in a week"))
        assertEquals("Call back" to later(10, 15, 32), once("call back 5 minutes from now"))
    }

    // --- day and time ---

    @Test
    fun timeWithoutADayIsTheNextOneComingUp() {
        assertEquals("Pick up kids" to at(10, 17), once("pick up kids at 5 pm"))
        assertEquals("Pick up kids" to at(10, 17), once("at 5 pick up kids")) // 5 am has passed today
        assertEquals("Lunch" to at(11, 13), once("lunch at 1 pm")) // already past today
        assertEquals("Meeting" to at(10, 17, 30), once("meeting at 17:30"))
        assertEquals("Meeting" to at(10, 17, 30), once("meeting at 5.30 p.m."))
        assertEquals("Lunch" to at(11, 12), once("lunch at noon"))
    }

    @Test
    fun daysAndPartsOfTheDay() {
        assertEquals("Submit the report" to at(11, 9), once("remind me tomorrow at 9 to submit the report"))
        assertEquals("Call dad" to at(11, 17), once("call dad tomorrow at 5")) // 1-6 means pm
        assertEquals("Gym" to at(11, 7), once("gym tomorrow at 7")) // 7-11 means am
        assertEquals("Call mom" to at(10, 19, 30), once("call mom at 7:30 tonight"))
        assertEquals("Run" to at(11, 9), once("run tomorrow morning"))
        assertEquals("Read" to at(10, 18), once("read this evening"))
        assertEquals("Groceries" to at(11, 9), once("groceries tomorrow"))
        assertEquals("Dentist" to at(13, 9), once("dentist on friday"))
        assertEquals("Standup" to at(17, 10), once("standup next tuesday at 10 am")) // today is Tuesday
        assertEquals("Party" to at(12, 20), once("party the day after tomorrow at 8 pm"))
        assertEquals("Dentist" to at(20, 10), once("dentist on november 20 at 10 am"))
        assertEquals("Birthday" to at(5, 9, mo = 1, y = 2027), once("birthday on the 5th of january"))
        assertEquals("Bill" to at(15, 9), once("bill on the 15th"))
    }

    @Test
    fun aDayThatHasPassedIsReported() {
        val result = VoiceParser.parse("water plants today at 9 am", now)
        assertEquals(Result.NotUnderstood("Water plants", "That time has already passed."), result)
    }

    // --- repeats ---

    @Test
    fun repeats() {
        val (title, r) = repeat("every 2 hours drink water")
        assertEquals("Drink water", title)
        assertEquals(Schedule.Repeat(2, ReminderUnit.HOURS, now.withSecond(0)), r)

        assertEquals("Take vitamins" to Schedule.Repeat(1, ReminderUnit.DAYS, at(10, 8)), repeat("take vitamins every day at 8"))
        assertEquals("Meditate" to Schedule.Repeat(1, ReminderUnit.DAYS, at(10, 9)), repeat("meditate every morning"))
        assertEquals("Journal" to Schedule.Repeat(1, ReminderUnit.DAYS, at(10, 21)), repeat("journal every night"))
        assertEquals(
            "Take out the trash" to Schedule.Repeat(7, ReminderUnit.DAYS, at(16, 8)),
            repeat("remind me every monday at 8 to take out the trash"),
        )
        assertEquals("Yoga" to Schedule.Repeat(7, ReminderUnit.DAYS, at(10, 18)), repeat("yoga on tuesdays at 6 pm"))
        assertEquals("Pay rent" to Schedule.Repeat(1, ReminderUnit.MONTHS, at(10, 9)), repeat("pay rent monthly"))
        assertEquals("Stand up" to Schedule.Repeat(30, ReminderUnit.MINUTES, now.withSecond(0)), repeat("stand up every 30 minutes"))
        assertEquals("Backup" to Schedule.Repeat(7, ReminderUnit.DAYS, at(10, 9)), repeat("backup every week"))
    }

    @Test
    fun repeatsTooCloseTogetherAreRejected() {
        val result = VoiceParser.parse("blink every 2 minutes", now)
        assertTrue(result is Result.NotUnderstood)
        assertEquals("Blink", result.title)
    }

    // --- titles and failures ---

    @Test
    fun leadInsAreRemovedFromTheTitle() {
        assertEquals("Buy milk", once("set a reminder to buy milk in 10 minutes").first)
        assertEquals("Buy milk", once("hey can you remind me to buy milk in 10 minutes").first)
        assertEquals("Lock the door", once("don't forget to lock the door at 10 pm").first)
        assertEquals("Reminder", once("remind me in 10 minutes").first)
    }

    @Test
    fun noTimeIsReportedWithTheTitleKept() {
        val result = VoiceParser.parse("remind me to call mom", now)
        assertTrue(result is Result.NotUnderstood)
        assertEquals("Call mom", result.title)
    }

    @Test
    fun numbersInTheTitleThatAreNotTimesStay() {
        assertEquals("Buy 2 notebooks", once("buy two notebooks in 15 minutes").first)
    }
}
