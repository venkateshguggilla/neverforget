package com.venky.reminder.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Rules for the Simple tab's "At a time" mode, kept pure so they're unit tested. */
object SpecificTime {
    /** The next half hour from [now], at least 5 minutes away: 12:05 -> 12:30, 12:27 -> 13:00. */
    fun suggested(now: ZonedDateTime): ZonedDateTime {
        val base = now.plusMinutes(5).truncatedTo(ChronoUnit.MINUTES)
        val extra = (30 - base.minute % 30) % 30
        return base.plusMinutes(extra.toLong())
    }

    /**
     * Picking a time that has already gone by today means tomorrow: at 3 PM, "12:30 PM" is
     * tomorrow at 12:30. Returns the date to use; any other date is kept.
     */
    fun dateFor(date: LocalDate, time: LocalTime, now: ZonedDateTime): LocalDate =
        if (date == now.toLocalDate() && !ZonedDateTime.of(date, time, now.zone).isAfter(now)) date.plusDays(1) else date

    fun at(date: LocalDate, time: LocalTime, now: ZonedDateTime): ZonedDateTime = ZonedDateTime.of(date, time, now.zone)
}
