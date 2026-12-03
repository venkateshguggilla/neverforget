package com.venky.reminder.backup

import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.RepeatOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun ms(d: Int, h: Int, mo: Int = 12) = ZonedDateTime.of(2026, mo, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val now = ms(3, 12)

    private val all = listOf(
        ReminderEntity(id = 7, title = "Call mom", type = ReminderType.ONE_TIME, triggerAt = ms(4, 18),
            alertStyle = AlertStyle.ALARM, snoozeUntil = ms(3, 13), snoozeCount = 2),
        ReminderEntity(id = 8, title = "Stretch", type = ReminderType.REPEAT, triggerAt = ms(3, 13),
            startAt = ms(1, 9), repeatEvery = 2, repeatUnit = ReminderUnit.HOURS,
            remindBeforeAmount = 10, remindBeforeUnit = ReminderUnit.MINUTES, vibrate = false),
        ReminderEntity(id = 9, title = "Class", type = ReminderType.SPECIFIC_DATES, triggerAt = ms(12, 9),
            dates = listOf(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 20)), timeOfDay = LocalTime.of(9, 0)),
        ReminderEntity(id = 10, title = "Gym", type = ReminderType.ON_DAYS, triggerAt = ms(7, 7),
            timeOfDay = LocalTime.of(7, 0), repeatOn = RepeatOn.WEEK, repeatOnDays = listOf(1, 2), enabled = false,
            soundUri = "content://media/internal/audio/media/12"),
    )

    @Test fun round_trip_keeps_everything_but_ids_and_snooze() {
        val back = BackupCodec.decode(BackupCodec.encode(all, createdAt = now))
        assertEquals(now, back.createdAt)
        assertEquals(all.map { it.copy(id = 0) }.map { it.copy(snoozeUntil = null, snoozeCount = 0) },
            back.reminders.map { it.copy(id = 0) })
    }

    @Test fun rejects_other_files() {
        assertThrows(BackupException::class.java) { BackupCodec.decode("hello") }
        assertThrows(BackupException::class.java) { BackupCodec.decode("""{"format":"other"}""") }
        assertThrows(BackupException::class.java) {
            BackupCodec.decode("""{"format":"neverforget-backup","version":99,"reminders":[]}""")
        }
    }

    @Test fun skips_a_reminder_it_cannot_read() {
        val text = """{"format":"neverforget-backup","version":1,"createdAt":1,"reminders":[
            {"title":"ok","type":"ONE_TIME","triggerAt":5},{"title":"bad","type":"FUTURE_KIND"}]}"""
        assertEquals(listOf("ok"), BackupCodec.decode(text).reminders.map { it.title })
    }

    @Test fun restore_moves_repeats_forward_and_keeps_past_one_time_as_done() {
        val pastCall = all[0].copy(triggerAt = ms(2, 18))
        val stretchFromLastWeek = all[1].copy(triggerAt = ms(25, 9, mo = 11))
        val rows = RestorePlan.prepare(listOf(pastCall, stretchFromLastWeek), emptyList(), RestoreMode.REPLACE, now, zone)
        assertNull(rows[0].triggerAt) // done
        assertEquals(ms(3, 13), rows[1].triggerAt) // next 2-hourly slot after 12:00
        rows.forEach { assertEquals(0L, it.id); assertNull(it.snoozeUntil) }
    }

    @Test fun paused_repeat_still_gets_a_next_time() {
        val paused = all[1].copy(enabled = false, triggerAt = null)
        val row = RestorePlan.prepare(listOf(paused), emptyList(), RestoreMode.REPLACE, now, zone).single()
        assertEquals(false, row.enabled)
        assertEquals(ms(3, 13), row.triggerAt)
    }

    @Test fun add_mode_skips_reminders_already_there() {
        val rows = RestorePlan.prepare(all, existing = listOf(all[1].copy(id = 99)), mode = RestoreMode.ADD, now = now, zone = zone)
        assertEquals(listOf("Call mom", "Class", "Gym"), rows.map { it.title })
    }
}
