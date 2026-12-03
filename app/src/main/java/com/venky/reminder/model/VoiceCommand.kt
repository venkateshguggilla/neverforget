package com.venky.reminder.model

import com.venky.reminder.data.ReminderEntity
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Voice commands about existing reminders ("delete call mom", "move call mom to 6 pm",
 * "rename call mom to call dad", "make gym an alarm"), found by title. Anything else is a
 * new reminder for [VoiceParser]. Pure Kotlin, so it's unit tested.
 */
object VoiceCommand {

    /** What the sentence asks for, before looking at which reminders exist. */
    sealed interface Intent {
        data class Create(val text: String) : Intent
        data class Delete(val query: String) : Intent

        /** "<title> to <new time>"; where the title ends is settled against real titles. */
        data class Change(val rest: String) : Intent

        /** "<title> to <new title>". */
        data class Rename(val rest: String) : Intent
        data class SetAlert(val query: String, val style: AlertStyle) : Intent
    }

    private const val LEAD = """^(?:hey |ok |okay )?(?:please )?(?:can you |could you )?(?:please )?"""

    /** "my", "the reminder to", "the alarm for", "called" ... between the verb and the title. */
    private const val OBJECT =
        """(?:(?:my|the|that|this) )?(?:(?:reminder|alarm|notification)s? )?(?:(?:to|for|about|called|named) )?"""

    private val DELETE = Regex("""$LEAD(?:delete|remove|cancel|clear|erase|get rid of) $OBJECT(.+)$""")
    private val RENAME = Regex("""$LEAD(?:rename|retitle) $OBJECT(.+)$""")

    /** Checked before [CHANGE] so "change gym to an alarm" changes the alert, not the time. */
    private val SET_ALERT = Regex(
        """$LEAD(?:make|turn|change|switch|convert) $OBJECT(.+?) (?:into |to |as )?(?:an |a )?(alarm|notification)$"""
    )

    /** No "set": "set an alarm to ..." creates a reminder. */
    private val CHANGE = Regex("""$LEAD(?:change|move|reschedule|update|edit|push|shift|postpone|delay) $OBJECT(.+)$""")

    fun classify(text: String): Intent {
        val s = text.lowercase().replace(Regex("""[.!?,"“”]"""), " ").replace(Regex("""\s+"""), " ").trim()
        DELETE.find(s)?.let { return Intent.Delete(cleanQuery(it.groupValues[1])) }
        RENAME.find(s)?.let { return Intent.Rename(it.groupValues[1]) }
        SET_ALERT.find(s)?.let {
            val style = if (it.groupValues[2] == "alarm") AlertStyle.ALARM else AlertStyle.NOTIFICATION
            return Intent.SetAlert(cleanQuery(it.groupValues[1]), style)
        }
        CHANGE.find(s)?.let { return Intent.Change(it.groupValues[1]) }
        return Intent.Create(text)
    }

    /** "call mom reminder" -> "call mom". */
    private fun cleanQuery(q: String): String =
        q.replace(Regex("""\s+(?:reminder|alarm|notification)s?$"""), "").trim()

    // --- finding the reminder ---

    /** Below this, a title doesn't count as a match. */
    const val MATCH_THRESHOLD = 0.5

    /** Scores this close to the best are treated as a tie, and the user picks. */
    private const val TIE_MARGIN = 0.05

    private val STOP_WORDS = setOf("the", "a", "an", "my", "to", "for", "about", "reminder", "alarm", "notification", "please")

    private fun words(s: String): List<String> =
        s.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() && it !in STOP_WORDS }

    /** Same word, or close enough that speech recognition may have changed it ("mum" / "mom"). */
    private fun similar(a: String, b: String): Boolean =
        a == b || (minOf(a.length, b.length) >= 3 && editDistance(a, b) <= 1)

    /** How well a spoken [query] fits a [title], 0..1 (F1 of matching words, forgiving one typo per word). */
    fun score(query: String, title: String): Double {
        val q = words(query)
        val t = words(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        val matched = q.count { qw -> t.any { similar(qw, it) } }
        if (matched == 0) return 0.0
        val precision = matched.toDouble() / q.size
        val recall = t.count { tw -> q.any { similar(tw, it) } }.toDouble() / t.size
        return 2 * precision * recall / (precision + recall)
    }

    data class Match(val reminder: ReminderEntity, val score: Double)

    /**
     * Reminders matching [query], best first. Only the top group is returned: one when there's
     * a clear winner, several when they tie and the user has to choose. Active reminders beat
     * finished ones with the same title.
     */
    fun matches(query: String, reminders: List<ReminderEntity>): List<Match> {
        val scored = reminders
            .map { Match(it, score(query, it.title)) }
            .filter { it.score >= MATCH_THRESHOLD }
            .sortedWith(compareByDescending<Match> { it.score }.thenBy { if (isFinished(it.reminder)) 1 else 0 })
        val best = scored.firstOrNull() ?: return emptyList()
        val top = scored.filter { best.score - it.score < TIE_MARGIN }
        val active = top.filterNot { isFinished(it.reminder) }
        return active.ifEmpty { top }
    }

    private fun isFinished(r: ReminderEntity) = r.enabled && r.triggerAt == null && r.snoozeUntil == null

    /** A title and what to do to it, split out of "<title> to <rest>". */
    data class Split(val matches: List<Match>, val remainder: String)

    /**
     * "move go to gym to 7 am" could split at either "to"; try each "to"/"for"/"until"/"as"
     * and keep the split whose left side best matches a real title and whose right side
     * [accept]s (e.g. parses as a time).
     */
    fun split(rest: String, reminders: List<ReminderEntity>, accept: (String) -> Boolean): Split? {
        val connector = Regex(""" (?:to|for|until|as|into) """)
        return connector.findAll(rest)
            .mapNotNull { m ->
                val query = cleanQuery(rest.substring(0, m.range.first))
                val remainder = rest.substring(m.range.last + 1).trim()
                if (query.isBlank() || remainder.isBlank() || !accept(remainder)) return@mapNotNull null
                val found = matches(query, reminders)
                if (found.isEmpty()) null else Split(found, remainder)
            }
            .maxWithOrNull(compareBy<Split> { it.matches.first().score }.thenBy { -it.remainder.length })
    }

    // --- applying an edit ---

    sealed interface EditOutcome {
        data class Updated(val reminder: ReminderEntity) : EditOutcome
        data class Problem(val reason: String) : EditOutcome
    }

    /**
     * Applies a spoken change ("6 pm", "tomorrow at 9", "every day at 7", "an alarm") to
     * [target]. A bare time keeps a repeat's or date list's days and changes only the clock.
     */
    fun applyChange(target: ReminderEntity, change: VoiceParser.Result, now: ZonedDateTime): EditOutcome {
        val zone = now.zone
        val base = target.copy(enabled = true, snoozeUntil = null, snoozeCount = 0)
            .let { r -> change.alert?.let { r.copy(alertStyle = it) } ?: r }

        val updated = when (change) {
            is VoiceParser.Result.NotUnderstood ->
                // "make it an alarm" style: only the alert changes.
                // A paused reminder stays paused, and a snooze stays as it is.
                if (change.noTime && change.alert != null) {
                    target.copy(alertStyle = change.alert)
                } else {
                    return EditOutcome.Problem(change.reason)
                }
            is VoiceParser.Result.Understood -> when (val schedule = change.schedule) {
                is VoiceParser.Schedule.Repeat -> base.copy(
                    type = ReminderType.REPEAT,
                    startAt = schedule.start.toInstant().toEpochMilli(),
                    repeatEvery = schedule.every,
                    repeatUnit = schedule.unit,
                    dates = emptyList(),
                    timeOfDay = null,
                    repeatOn = null,
                    repeatOnDays = emptyList(),
                    triggerAt = Recurrence.nextOccurrence(schedule.start, schedule.every, schedule.unit, now)
                        .toInstant().toEpochMilli(),
                )
                is VoiceParser.Schedule.Once -> when (target.type) {
                    ReminderType.ONE_TIME -> {
                        // "move call mom to Saturday" keeps its 6 PM rather than the parser's 9 AM guess.
                        val oldTime = target.triggerAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() }
                        val at = if (change.timeGuessed && oldTime != null) schedule.at.with(oldTime) else schedule.at
                        if (!at.isAfter(now)) return EditOutcome.Problem("That time has already passed.")
                        base.copy(triggerAt = at.toInstant().toEpochMilli())
                    }
                    ReminderType.REPEAT -> {
                        val every = target.repeatEvery ?: return EditOutcome.Problem("That reminder's schedule is incomplete.")
                        val unit = target.repeatUnit ?: return EditOutcome.Problem("That reminder's schedule is incomplete.")
                        val oldStart = target.startAt?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: now
                        // A bare time keeps the cycle's days; a day ("on Friday") moves the cycle there.
                        val start = when {
                            change.clockOnly -> oldStart.with(schedule.at.toLocalTime()).withSecond(0).withNano(0)
                            // A day without a time keeps the cycle's time of day.
                            change.timeGuessed -> schedule.at.with(oldStart.toLocalTime())
                            else -> schedule.at
                        }
                        base.copy(
                            startAt = start.toInstant().toEpochMilli(),
                            triggerAt = Recurrence.nextOccurrence(start, every, unit, now).toInstant().toEpochMilli(),
                        )
                    }
                    ReminderType.SPECIFIC_DATES -> {
                        if (!change.clockOnly) {
                            return EditOutcome.Problem("For a list of dates, say just the new time, or edit the dates in the app.")
                        }
                        val time = schedule.at.toLocalTime().withSecond(0).withNano(0)
                        val next = Recurrence.nextDate(target.dates, time, zone, now)
                            ?: return EditOutcome.Problem("All of that reminder's dates have passed.")
                        base.copy(timeOfDay = time, triggerAt = next.toInstant().toEpochMilli())
                    }
                    ReminderType.ON_DAYS -> {
                        // "move gym to 7 am" keeps Monday and Wednesday and changes only the time.
                        if (!change.clockOnly) {
                            return EditOutcome.Problem("For a reminder on chosen days, say just the new time, or edit the days in the app.")
                        }
                        val kind = target.repeatOn ?: return EditOutcome.Problem("That reminder's schedule is incomplete.")
                        val time = schedule.at.toLocalTime().withSecond(0).withNano(0)
                        val next = RepeatOnRules.next(kind, target.repeatOnDays, time, zone, now)
                            ?: return EditOutcome.Problem("That reminder has no days chosen.")
                        base.copy(timeOfDay = time, triggerAt = next.toInstant().toEpochMilli())
                    }
                }
            }
        }
        return EditOutcome.Updated(withValidRemindBefore(updated))
    }

    /** A new repeat may not allow the old heads-up (e.g. "1 day before" on an hourly cycle). */
    private fun withValidRemindBefore(r: ReminderEntity): ReminderEntity {
        val amount = r.remindBeforeAmount ?: return r
        val unit = r.remindBeforeUnit ?: return r
        if (r.type == ReminderType.ON_DAYS) {
            val kind = r.repeatOn ?: return r
            val allowed = unit in Recurrence.DATE_REMIND_BEFORE_UNITS &&
                Recurrence.offset(amount, unit) < RepeatOnRules.shortestGap(kind, r.repeatOnDays)
            return if (allowed) r else r.copy(remindBeforeAmount = null, remindBeforeUnit = null)
        }
        if (r.type != ReminderType.REPEAT) return r
        val every = r.repeatEvery ?: return r
        val repeatUnit = r.repeatUnit ?: return r
        val allowed = unit in Recurrence.remindBeforeUnits(repeatUnit) &&
            Recurrence.offset(amount, unit) < Recurrence.shortestCycle(every, repeatUnit)
        return if (allowed) r else r.copy(remindBeforeAmount = null, remindBeforeUnit = null)
    }

    private val ALERT_ONLY = Regex("""^(?:an? )?(alarm|notification)$""")

    /**
     * Reads the "what to change it to" part: "6 pm", "7" (as a time), "tomorrow at 9",
     * "every day at 7", "an alarm", "6 pm with an alarm".
     */
    fun parseChange(remainder: String, now: ZonedDateTime): VoiceParser.Result {
        val s = remainder.trim().lowercase()
        ALERT_ONLY.find(s)?.let {
            val style = if (it.groupValues[1] == "alarm") AlertStyle.ALARM else AlertStyle.NOTIFICATION
            return VoiceParser.Result.NotUnderstood("", "", alert = style, noTime = true)
        }
        val result = VoiceParser.parse(s, now)
        if (result is VoiceParser.Result.NotUnderstood && result.noTime && Regex("""^\d{1,2}(:\d{2})?\b""").containsMatchIn(s)) {
            // A bare "7" is a time here.
            val retry = VoiceParser.parse("at $s", now)
            if (retry is VoiceParser.Result.Understood) return retry
        }
        return result
    }

    /** True when [parseChange] found something to change (a time or an alert). */
    fun isChange(result: VoiceParser.Result): Boolean =
        result is VoiceParser.Result.Understood || (result as VoiceParser.Result.NotUnderstood).let { it.noTime && it.alert != null }

    /** "rename X to Y": the new title, tidied like any spoken title. */
    fun newTitle(spoken: String): String =
        spoken.trim().trimEnd('.').replaceFirstChar { it.uppercase() }.ifBlank { "Reminder" }

    private fun editDistance(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
