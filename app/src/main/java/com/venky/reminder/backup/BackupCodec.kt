package com.venky.reminder.backup

import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.model.AlertStyle
import com.venky.reminder.model.ReminderType
import com.venky.reminder.model.ReminderUnit
import com.venky.reminder.model.RepeatOn
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** A backup as read back: when it was made and the reminders in it. */
data class Backup(val createdAt: Long, val reminders: List<ReminderEntity>)

/**
 * The backup file: plain JSON, so the same file works for Google Drive, a file the user saves,
 * and either app. Snoozes and ids aren't kept; a restore schedules everything fresh.
 */
object BackupCodec {
    const val FORMAT = "neverforget-backup"
    const val VERSION = 1

    fun encode(reminders: List<ReminderEntity>, createdAt: Long = System.currentTimeMillis()): String {
        val items = JSONArray()
        reminders.forEach { r ->
            items.put(
                JSONObject()
                    .put("title", r.title)
                    .put("type", r.type.name)
                    .putOpt("triggerAt", r.triggerAt)
                    .putOpt("startAt", r.startAt)
                    .putOpt("repeatEvery", r.repeatEvery)
                    .putOpt("repeatUnit", r.repeatUnit?.name)
                    .put("dates", JSONArray(r.dates.map { it.toString() }))
                    .putOpt("timeOfDay", r.timeOfDay?.toString())
                    .putOpt("repeatOn", r.repeatOn?.name)
                    .put("repeatOnDays", JSONArray(r.repeatOnDays))
                    .putOpt("remindBeforeAmount", r.remindBeforeAmount)
                    .putOpt("remindBeforeUnit", r.remindBeforeUnit?.name)
                    .put("alertStyle", r.alertStyle.name)
                    .putOpt("soundUri", r.soundUri)
                    .put("vibrate", r.vibrate)
                    .put("enabled", r.enabled)
                    .put("createdAt", r.createdAt)
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", createdAt)
            .put("reminders", items)
            .toString(2)
    }

    /** Throws [BackupException] for a file that isn't a NeverForget backup or is from a newer app. */
    fun decode(text: String): Backup {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw BackupException("That file isn't a NeverForget backup.", e)
        }
        if (root.optString("format") != FORMAT) throw BackupException("That file isn't a NeverForget backup.")
        if (root.optInt("version") > VERSION) throw BackupException("This backup is from a newer version of NeverForget. Update the app first.")
        val items = root.optJSONArray("reminders") ?: JSONArray()
        // A reminder this version can't read is skipped rather than failing the whole restore.
        val reminders = (0 until items.length()).mapNotNull { i -> runCatching { reminder(items.getJSONObject(i)) }.getOrNull() }
        return Backup(root.optLong("createdAt"), reminders)
    }

    private fun reminder(o: JSONObject) = ReminderEntity(
        title = o.getString("title"),
        type = ReminderType.valueOf(o.getString("type")),
        triggerAt = o.longOrNull("triggerAt"),
        startAt = o.longOrNull("startAt"),
        repeatEvery = o.intOrNull("repeatEvery"),
        repeatUnit = o.stringOrNull("repeatUnit")?.let(ReminderUnit::valueOf),
        dates = o.optJSONArray("dates").strings().map(LocalDate::parse),
        timeOfDay = o.stringOrNull("timeOfDay")?.let(LocalTime::parse),
        repeatOn = o.stringOrNull("repeatOn")?.let(RepeatOn::valueOf),
        repeatOnDays = o.optJSONArray("repeatOnDays").ints(),
        remindBeforeAmount = o.intOrNull("remindBeforeAmount"),
        remindBeforeUnit = o.stringOrNull("remindBeforeUnit")?.let(ReminderUnit::valueOf),
        alertStyle = o.stringOrNull("alertStyle")?.let(AlertStyle::valueOf) ?: AlertStyle.NOTIFICATION,
        soundUri = o.stringOrNull("soundUri"),
        vibrate = o.optBoolean("vibrate", true),
        enabled = o.optBoolean("enabled", true),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
    )

    private fun JSONObject.longOrNull(key: String) = if (has(key) && !isNull(key)) getLong(key) else null
    private fun JSONObject.intOrNull(key: String) = if (has(key) && !isNull(key)) getInt(key) else null
    private fun JSONObject.stringOrNull(key: String) = if (has(key) && !isNull(key)) getString(key) else null
    private fun JSONArray?.strings() = if (this == null) emptyList() else (0 until length()).map { getString(it) }
    private fun JSONArray?.ints() = if (this == null) emptyList() else (0 until length()).map { getInt(it) }
}

class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)
