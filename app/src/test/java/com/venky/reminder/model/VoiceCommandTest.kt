package com.venky.reminder.model

import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.VoiceCommand.EditOutcome
import com.venky.reminder.model.VoiceCommand.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceCommandTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    /** Tuesday, Nov 10 2026, 3:27 PM. */
    private val now = ZonedDateTime.of(2026, 11, 10, 15, 27, 42, 0, zone)

    private fun at(d: Int, h: Int, m: Int = 0, mo: Int = 11) = ZonedDateTime.of(2026, mo, d, h, m, 0, 0, zone)
    private fun ms(z: ZonedDateTime) = z.toInstant().toEpochMilli()

    private fun once(id: Long, title: String, at: ZonedDateTime = at(11, 9)) =
        ReminderEntity(id = id, title = title, type = ReminderType.ONE_TIME, triggerAt = ms(at))

    private val reminders = listOf(
        once(1, "Call mom"),
        once(2, "Go to gym"),
        once(3, "Pay rent"),
        once(4, "Pay electricity bill"),
    )

    // --- classify ---

    @Test fun delete_phrases() {
        assertEquals(Intent.Delete("call mom"), VoiceCommand.classify("Delete call mom"))
        assertEquals(Intent.Delete("call mom"), VoiceCommand.classify("remove the reminder to call mom"))
        assertEquals(Intent.Delete("gym"), VoiceCommand.classify("cancel my gym alarm"))
        assertEquals(Intent.Delete("pay rent"), VoiceCommand.classify("please get rid of pay rent reminder."))
    }

    @Test fun change_rename_alert_phrases() {
        assertEquals(Intent.Change("call mom to 6 pm"), VoiceCommand.classify("Move call mom to 6 pm"))
        assertEquals(Intent.Change("dentist to friday at 10"), VoiceCommand.classify("reschedule my dentist to Friday at 10"))
        assertEquals(Intent.Rename("call mom to call dad"), VoiceCommand.classify("rename call mom to call dad"))
        assertEquals(Intent.SetAlert("call mom", AlertStyle.ALARM), VoiceCommand.classify("make call mom an alarm"))
        assertEquals(Intent.SetAlert("gym", AlertStyle.NOTIFICATION), VoiceCommand.classify("change gym to a notification"))
    }

    @Test fun creates_stay_creates() {
        assertTrue(VoiceCommand.classify("remind me to call mom in 15 minutes") is Intent.Create)
        assertTrue(VoiceCommand.classify("set an alarm for 6 am") is Intent.Create)
        assertTrue(VoiceCommand.classify("wake me up at 7") is Intent.Create)
    }

    // --- matching ---

    @Test fun forgiving_match() {
        assertEquals(1L, VoiceCommand.matches("call mum", reminders).single().reminder.id)
        assertEquals(2L, VoiceCommand.matches("gym", reminders).single().reminder.id)
        assertEquals(4L, VoiceCommand.matches("electricity bill", reminders).single().reminder.id)
        assertTrue(VoiceCommand.matches("buy milk", reminders).isEmpty())
    }

    @Test fun ties_are_returned_for_picking() {
        val twins = listOf(once(1, "Call mom"), once(2, "Call mom"))
        assertEquals(2, VoiceCommand.matches("call mom", twins).size)
    }

    @Test fun active_beats_finished() {
        val list = listOf(once(1, "Call mom").copy(triggerAt = null), once(2, "Call mom"))
        assertEquals(2L, VoiceCommand.matches("call mom", list).single().reminder.id)
    }

    @Test fun split_picks_the_right_to() {
        val split = VoiceCommand.split("go to gym to 7 am", reminders) {
            VoiceCommand.isChange(VoiceCommand.parseChange(it, now))
        }!!
        assertEquals(2L, split.matches.single().reminder.id)
        assertEquals("7 am", split.remainder)
    }

    // --- applying ---

    private fun apply(target: ReminderEntity, spoken: String): ReminderEntity {
        val outcome = VoiceCommand.applyChange(target, VoiceCommand.parseChange(spoken, now), now)
        assertTrue("problem: $outcome", outcome is EditOutcome.Updated)
        return (outcome as EditOutcome.Updated).reminder
    }

    @Test fun one_time_moves() {
        assertEquals(ms(at(10, 18)), apply(once(1, "Call mom"), "6 pm").triggerAt)
        assertEquals(ms(at(13, 10)), apply(once(1, "Call mom"), "friday at 10").triggerAt)
        assertEquals(ms(at(10, 19)), apply(once(1, "Call mom"), "7 pm").triggerAt)
    }

    @Test fun new_day_without_time_keeps_old_time() {
        // Call mom tomorrow at 6 PM -> "saturday": Saturday at 6 PM, not 9 AM.
        assertEquals(ms(at(14, 18)), apply(once(1, "Call mom", at(11, 18)), "saturday").triggerAt)
        // A time that was said still wins.
        assertEquals(ms(at(14, 10)), apply(once(1, "Call mom", at(11, 18)), "saturday at 10 am").triggerAt)
    }

    @Test fun alert_only_change_keeps_time() {
        val r = apply(once(1, "Call mom"), "an alarm")
        assertEquals(AlertStyle.ALARM, r.alertStyle)
        assertEquals(ms(at(11, 9)), r.triggerAt)
        val paused = apply(once(1, "Call mom").copy(enabled = false), "an alarm")
        assertEquals(false, paused.enabled)
    }

    @Test fun repeat_keeps_days_for_bare_time() {
        // Every week from Monday Nov 9 at 6 pm.
        val gym = ReminderEntity(
            id = 2, title = "Gym", type = ReminderType.REPEAT, triggerAt = ms(at(16, 18)),
            startAt = ms(at(9, 18)), repeatEvery = 7, repeatUnit = ReminderUnit.DAYS,
        )
        val r = apply(gym, "7 am")
        assertEquals(ms(at(9, 7)), r.startAt)
        assertEquals(ms(at(16, 7)), r.triggerAt)
        assertEquals(ReminderType.REPEAT, r.type)
    }

    @Test fun repeat_can_become_a_new_repeat_and_drops_bad_remind_before() {
        val gym = ReminderEntity(
            id = 2, title = "Gym", type = ReminderType.REPEAT, triggerAt = ms(at(16, 18)),
            startAt = ms(at(9, 18)), repeatEvery = 7, repeatUnit = ReminderUnit.DAYS,
            remindBeforeAmount = 2, remindBeforeUnit = ReminderUnit.DAYS,
        )
        val r = apply(gym, "every day at 7")
        assertEquals(ReminderUnit.DAYS, r.repeatUnit)
        assertNull(r.remindBeforeAmount)
    }

    @Test fun dates_change_only_the_time() {
        val dates = ReminderEntity(
            id = 5, title = "Class", type = ReminderType.SPECIFIC_DATES, triggerAt = ms(at(12, 9)),
            dates = listOf(LocalDate.of(2026, 11, 12), LocalDate.of(2026, 11, 20)), timeOfDay = LocalTime.of(9, 0),
        )
        val r = apply(dates, "10:30 am")
        assertEquals(LocalTime.of(10, 30), r.timeOfDay)
        assertEquals(ms(at(12, 10, 30)), r.triggerAt)
        val outcome = VoiceCommand.applyChange(dates, VoiceCommand.parseChange("tomorrow at 9", now), now)
        assertTrue(outcome is EditOutcome.Problem)
    }

    @Test fun editing_resumes_and_clears_snooze() {
        val paused = once(1, "Call mom").copy(enabled = false, snoozeUntil = 5L, snoozeCount = 2)
        val r = apply(paused, "6 pm")
        assertTrue(r.enabled)
        assertNull(r.snoozeUntil)
        assertEquals(0, r.snoozeCount)
    }
}
