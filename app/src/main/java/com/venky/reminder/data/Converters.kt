package com.venky.reminder.data

import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    /** Stored as comma-separated ISO dates, e.g. "2026-10-20,2026-11-01". */
    @TypeConverter
    fun datesToString(dates: List<LocalDate>): String = dates.joinToString(",")

    @TypeConverter
    fun stringToDates(value: String): List<LocalDate> =
        if (value.isEmpty()) emptyList() else value.split(",").map(LocalDate::parse)

    @TypeConverter
    fun timeToString(time: LocalTime?): String? = time?.toString()

    @TypeConverter
    fun stringToTime(value: String?): LocalTime? = value?.let(LocalTime::parse)
}
