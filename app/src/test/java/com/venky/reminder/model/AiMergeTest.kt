package com.venky.reminder.model

import com.venky.reminder.model.VoiceParser.Schedule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AiMergeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(d: Int, h: Int) = Schedule.Once(ZonedDateTime.of(2026, 11, d, h, 0, 0, 0, zone))

    @Test fun model_cannot_move_the_day_the_parser_read() {
        // "mom's birthday on the 20th": the model said "tomorrow at 12 pm".
        assertEquals(at(20, 9), AiMerge.schedule(at(20, 9), at(12, 12)))
    }

    @Test fun model_fills_in_the_guessed_time_on_the_same_day() {
        // "dentist tomorrow after dinner": parser guessed 9 AM, model said 7 PM.
        assertEquals(at(12, 19), AiMerge.schedule(at(12, 9), at(12, 19)))
    }

    @Test fun either_alone() {
        assertEquals(at(12, 14), AiMerge.schedule(null, at(12, 14)))
        assertEquals(at(12, 9), AiMerge.schedule(at(12, 9), null))
    }
}
