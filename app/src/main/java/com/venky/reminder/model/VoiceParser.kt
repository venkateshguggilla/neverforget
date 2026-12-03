package com.venky.reminder.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Turns a spoken sentence such as "remind me to call mom in 15 min" into a title and a
 * schedule, on the device and without any AI service. English only.
 *
 * It looks for a repeat ("every 2 hours", "every Monday"), a relative time ("in 15 minutes"),
 * a day ("tomorrow", "on Friday", "on November 20") and a time of day ("at 5 pm", "tonight");
 * whatever is left, minus lead-ins like "remind me to", becomes the title.
 */
object VoiceParser {

    sealed interface Schedule {
        data class Once(val at: ZonedDateTime) : Schedule

        /** Every [every] [unit], counted from [start] (which may be in the past). */
        data class Repeat(val every: Int, val unit: ReminderUnit, val start: ZonedDateTime) : Schedule
    }

    sealed interface Result {
        val title: String

        /** [AlertStyle.ALARM] for "set an alarm", "wake me up"; NOTIFICATION for "notify me"; else null. */
        val alert: AlertStyle?

        data class Understood(
            override val title: String,
            val schedule: Schedule,
            override val alert: AlertStyle? = null,
            /** A day was said but no time, so 9 AM was assumed. */
            val timeGuessed: Boolean = false,
            /**
             * Only a time of day was said ("at 7 am", "this evening"), no day or "in ...".
             * Editing a repeat then keeps its days and changes just the time.
             */
            val clockOnly: Boolean = false,
        ) : Result

        /** Heard a title but not a usable time; [reason] says why, for the user. */
        data class NotUnderstood(
            override val title: String,
            val reason: String,
            override val alert: AlertStyle? = null,
            /** Nothing about time was said at all (as opposed to a time that doesn't work). */
            val noTime: Boolean = false,
        ) : Result
    }

    fun parse(text: String, now: ZonedDateTime): Result = Parse(normalize(text), now).run()

    // ---------------------------------------------------------------------------------------

    private const val UNIT = "minutes?|mins?|hours?|hrs?|days?|weeks?|months?|years?"
    private val WEEKDAYS = DayOfWeek.entries.associateBy { it.name.lowercase() }
    private const val WEEKDAY = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
    private val MONTHS: Map<String, Month> = Month.entries.flatMap { month ->
        val name = month.name.lowercase()
        listOf(name to month, name.take(3) to month) + if (month == Month.SEPTEMBER) listOf("sept" to month) else emptyList()
    }.toMap()
    private val MONTH = MONTHS.keys.sortedByDescending { it.length }.joinToString("|")

    /** Default hour for a part of the day said without a time ("tomorrow morning"). */
    private enum class PartOfDay(val hour: Int, val pm: Boolean) {
        MORNING(9, false), NOON(12, true), LUNCH(13, true), AFTERNOON(14, true), EVENING(18, true),
        DINNER(19, true), AFTER_DINNER(20, true), NIGHT(21, true)
    }

    private val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

    /** Without am/pm, a reminder isn't guessed to be earlier than this hour. */
    private const val EARLIEST_GUESS_HOUR = 6
    private const val DEFAULT_TITLE = "Reminder"

    /**
     * "set an alarm", "with an alarm", or "alarm" opening the sentence. A bare "alarm" elsewhere
     * is left alone, so "check the fire alarm battery" stays a normal reminder.
     */
    private val ALARM_WORDS = Regex(
        """\b(?:set|create|add|make|give) (?:me )?(?:an |a )?(?:new )?alarm(?: clock)?\b""" +
            """|\b(?:with|as|using|by) (?:an |a )?alarm\b|^ ?(?:an )?alarm\b"""
    )

    /** "notify me", "send me a notification", "with a notification", or "notification" opening the sentence. */
    private val NOTIFICATION_WORDS = Regex(
        """\bnotify me\b|\b(?:send|give) me (?:an |a )?notification\b""" +
            """|\b(?:with|as|using|by) (?:an |a )?notification\b|^ ?(?:a )?notification\b"""
    )

    /** A unit word as said, mapped to a reminder unit and how many of it (a week is 7 days). */
    private fun unitOf(word: String): Pair<ReminderUnit, Int> = when {
        word.startsWith("mo") -> ReminderUnit.MONTHS to 1
        word.startsWith("mi") -> ReminderUnit.MINUTES to 1
        word.startsWith("h") -> ReminderUnit.HOURS to 1
        word.startsWith("d") -> ReminderUnit.DAYS to 1
        word.startsWith("w") -> ReminderUnit.DAYS to 7
        else -> ReminderUnit.YEARS to 1
    }

    private class Parse(var s: String, val now: ZonedDateTime) {
        /** Finds [regex], blanks it out of the working text (so it isn't in the title) and returns it. */
        fun take(regex: Regex): MatchResult? {
            val match = regex.find(s) ?: return null
            s = s.replaceRange(match.range, " ")
            return match
        }

        fun run(): Result {
            val alert = takeAlert()
            val repeat = takeRepeat()
            val relative = if (repeat == null) takeRelative() else null
            val day = takeDay()
            val part = take(Regex("""\b(?:in the |this |at |around |by )?(morning|afternoon|evening|night|noon|midday)\b"""))
                ?.let { if (it.groupValues[1] == "midday") PartOfDay.NOON else PartOfDay.valueOf(it.groupValues[1].uppercase()) }
                // Only "at / after lunch" or "lunchtime" is a time; "buy lunch" stays in the title.
                ?: take(Regex("""\b(?:(?:at|around|by|after) )?(?:lunch|dinner|supper) ?time\b|\b(?:at|around|by|after) (?:lunch|dinner|supper)\b"""))
                    ?.let {
                        val after = it.value.startsWith("after")
                        if ("lunch" in it.value) {
                            if (after) PartOfDay.AFTERNOON else PartOfDay.LUNCH
                        } else {
                            if (after) PartOfDay.AFTER_DINNER else PartOfDay.DINNER
                        }
                    }
            // "alarm for 6" is a time; "milk for 2 kids" isn't, so "for" only counts for alarms.
            val time = takeTime(allowFor = alert?.style == AlertStyle.ALARM)
            val title = cleanTitle(s).let { if (it == DEFAULT_TITLE && alert?.defaultTitle != null) alert.defaultTitle else it }
            fun understood(schedule: Schedule) = Result.Understood(title, schedule, alert?.style)
            fun notUnderstood(reason: String) = Result.NotUnderstood(title, reason, alert?.style)

            relative?.let { return understood(Schedule.Once(it)) }

            val pmHint = when {
                day?.tonight == true -> true
                part != null -> part.pm
                alert?.morning == true -> false // "wake me up at 6:30" is the morning
                else -> null
            }

            if (repeat != null) {
                if (repeat.unit == ReminderUnit.MINUTES && repeat.every < Recurrence.MIN_REPEAT_MINUTES) {
                    return notUnderstood("Repeats need to be at least ${Recurrence.MIN_REPEAT_MINUTES} minutes apart.")
                }
                val startDate = repeat.weekday?.let { now.toLocalDate().with(TemporalAdjusters.nextOrSame(it)) }
                    ?: day?.date
                    ?: now.toLocalDate()
                var guessed = false
                val start = if (repeat.unit == ReminderUnit.MINUTES || repeat.unit == ReminderUnit.HOURS) {
                    // No time said: start now, on the minute, so "every 2 hours" lands on whole minutes.
                    time?.let { at(startDate, it.resolve(pmHint)) } ?: now.truncatedTo(ChronoUnit.MINUTES)
                } else {
                    val partOfDay = part ?: repeat.part
                    val clock = time?.resolve(pmHint ?: partOfDay?.pm)
                        ?: partOfDay?.let { LocalTime.of(it.hour, 0) }
                    guessed = clock == null
                    at(startDate, clock ?: DEFAULT_TIME)
                }
                return understood(Schedule.Repeat(repeat.every, repeat.unit, start)).copy(timeGuessed = guessed)
            }

            if (day == null && time == null && part == null) {
                return notUnderstood("I didn't catch when. Try saying \"in 15 minutes\" or \"tomorrow at 9\".")
                    .copy(noTime = true)
            }

            if (day != null) {
                val clock = time?.resolve(pmHint) ?: part?.let { LocalTime.of(it.hour, 0) }
                val whenAt = at(day.date, clock ?: DEFAULT_TIME)
                if (!whenAt.isAfter(now)) return notUnderstood("That time has already passed.")
                return understood(Schedule.Once(whenAt)).copy(timeGuessed = clock == null)
            }

            // A time (or part of the day) with no day: the next time it comes round.
            // "at 3:15" said at 3:30 pm is tomorrow afternoon, not 3:15 tonight: the small hours only
            // count when said ("3 am") or for an alarm ("alarm for 5").
            val candidates = (time?.candidates(pmHint) ?: listOf(LocalTime.of(part!!.hour, 0))).let { all ->
                if (alert?.style == AlertStyle.ALARM) all else all.filter { it.hour >= EARLIEST_GUESS_HOUR }.ifEmpty { all }
            }
            val whenAt = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
                .flatMap { date -> candidates.map { at(date, it) } }
                .filter { it.isAfter(now) }
                .minOrNull()!!
            return understood(Schedule.Once(whenAt)).copy(clockOnly = true)
        }

        fun at(date: LocalDate, time: LocalTime): ZonedDateTime = ZonedDateTime.of(date, time, now.zone)

        // --- pieces ---

        /** How the reminder should alert, and a title to use when nothing else is left. */
        class Alert(val style: AlertStyle, val defaultTitle: String? = null, val morning: Boolean = false)

        fun takeAlert(): Alert? {
            take(Regex("""\bwake me(?: up)?\b"""))?.let {
                take(ALARM_WORDS)
                return Alert(AlertStyle.ALARM, defaultTitle = "Wake up", morning = true)
            }
            if (take(ALARM_WORDS) != null) return Alert(AlertStyle.ALARM, defaultTitle = "Alarm")
            if (take(NOTIFICATION_WORDS) != null) return Alert(AlertStyle.NOTIFICATION)
            return null
        }

        class Repeat(val every: Int, val unit: ReminderUnit, val weekday: DayOfWeek? = null, val part: PartOfDay? = null)

        fun takeRepeat(): Repeat? {
            // "every Monday" / "on Mondays" repeat; a plain "on Monday" is one day, left for takeDay().
            take(Regex("""\b(?:(?:every|each) ($WEEKDAY)s?|on ($WEEKDAY)s)\b"""))?.let {
                val name = it.groupValues[1].ifEmpty { it.groupValues[2] }
                return Repeat(7, ReminderUnit.DAYS, weekday = WEEKDAYS.getValue(name))
            }
            take(Regex("""\b(?:every|each) (morning|afternoon|evening|night)\b"""))?.let {
                return Repeat(1, ReminderUnit.DAYS, part = PartOfDay.valueOf(it.groupValues[1].uppercase()))
            }
            take(Regex("""\b(?:every ?day|each day|daily)\b"""))?.let { return Repeat(1, ReminderUnit.DAYS) }
            take(Regex("""\b(hourly|weekly|monthly|yearly|annually)\b"""))?.let {
                return when (it.groupValues[1]) {
                    "hourly" -> Repeat(1, ReminderUnit.HOURS)
                    "weekly" -> Repeat(7, ReminderUnit.DAYS)
                    "monthly" -> Repeat(1, ReminderUnit.MONTHS)
                    else -> Repeat(1, ReminderUnit.YEARS)
                }
            }
            take(Regex("""\b(?:every|each) (?:(\d+) )?($UNIT)\b"""))?.let {
                val count = it.groupValues[1].toIntOrNull() ?: 1
                val (unit, multiplier) = unitOf(it.groupValues[2])
                return Repeat(count * multiplier, unit)
            }
            return null
        }

        /** Counted from the exact current second, so "in 15 minutes" is a full 15 minutes. */
        fun takeRelative(): ZonedDateTime? {
            val match = take(Regex("""\b(?:in|after|within) (\d+) ($UNIT)(?: and (\d+) ($UNIT))?\b"""))
                ?: take(Regex("""\b(\d+) ($UNIT)(?: and (\d+) ($UNIT))? from now\b"""))
                ?: return null
            var at = now
            for ((amount, word) in listOf(match.groupValues[1] to match.groupValues[2], match.groupValues[3] to match.groupValues[4])) {
                val n = amount.toLongOrNull() ?: continue
                val (unit, multiplier) = unitOf(word)
                at = unit.addTo(at, n * multiplier)
            }
            return at
        }

        class Day(val date: LocalDate, val tonight: Boolean = false)

        fun takeDay(): Day? {
            val today = now.toLocalDate()
            take(Regex("""\b(?:the )?day after tomorrow\b"""))?.let { return Day(today.plusDays(2)) }
            take(Regex("""\btomorrow\b"""))?.let { return Day(today.plusDays(1)) }
            take(Regex("""\btonight\b"""))?.let { return Day(today, tonight = true) }
            take(Regex("""\btoday\b"""))?.let { return Day(today) }
            take(Regex("""\b(?:on )?(?:the )?(\d{1,2})(?:st|nd|rd|th)? (?:of )?($MONTH)\b"""))?.let {
                return dateOf(it.groupValues[2], it.groupValues[1])
            }
            take(Regex("""\b(?:on )?($MONTH) (?:the )?(\d{1,2})(?:st|nd|rd|th)?\b"""))?.let {
                return dateOf(it.groupValues[1], it.groupValues[2])
            }
            take(Regex("""\b(?:on |this |next |coming )?($WEEKDAY)\b"""))?.let {
                val weekday = WEEKDAYS.getValue(it.groupValues[1])
                // "Monday" said on a Monday means next week; "next Monday" always does.
                val next = today.with(TemporalAdjusters.next(weekday))
                return Day(next)
            }
            take(Regex("""\bon the (\d{1,2})(?:st|nd|rd|th)\b"""))?.let {
                val dom = it.groupValues[1].toInt()
                if (dom !in 1..31) return null
                var date = today.withDayOfMonth(minOf(dom, today.lengthOfMonth()))
                if (date.isBefore(today)) date = today.plusMonths(1).let { m -> m.withDayOfMonth(minOf(dom, m.lengthOfMonth())) }
                return Day(date)
            }
            return null
        }

        fun dateOf(monthWord: String, dayText: String): Day? {
            val month = MONTHS[monthWord] ?: return null
            val dom = dayText.toIntOrNull() ?: return null
            val today = now.toLocalDate()
            if (dom !in 1..month.length(today.isLeapYear)) return null
            var date = LocalDate.of(today.year, month, dom)
            if (date.isBefore(today)) date = date.plusYears(1)
            return Day(date)
        }

        /** A clock time as said; am/pm may be missing. */
        class Clock(val hour: Int, val minute: Int, val meridiem: String?) {
            /**
             * The one time meant. Without am/pm or a hint, go with what people usually mean:
             * 1-6 and 12 are afternoon or evening ("at 5" is 5 pm), 7-11 are morning.
             */
            fun resolve(pmHint: Boolean?): LocalTime {
                val options = candidates(pmHint)
                if (options.size == 1) return options.first()
                return if (hour in 1..6 || hour == 12) options.last() else options.first()
            }

            /** Without am/pm, "at 5" could be 5:00 or 17:00. */
            fun candidates(pmHint: Boolean?): List<LocalTime> = when {
                meridiem == "am" -> listOf(LocalTime.of(hour % 12, minute))
                meridiem == "pm" -> listOf(LocalTime.of(hour % 12 + 12, minute))
                hour == 0 || hour > 12 -> listOf(LocalTime.of(hour, minute))
                pmHint == true -> listOf(LocalTime.of(hour % 12 + 12, minute))
                pmHint == false -> listOf(LocalTime.of(hour % 12, minute))
                else -> listOf(LocalTime.of(hour % 12, minute), LocalTime.of(hour % 12 + 12, minute))
            }
        }

        fun takeTime(allowFor: Boolean = false): Clock? {
            val lead = if (allowFor) "at|by|around|for" else "at|by|around"
            val match = take(Regex("""\b(?:$lead) (\d{1,2})(?::(\d{2}))? ?(am|pm)?\b"""))
                ?: take(Regex("""\b(\d{1,2})(?::(\d{2}))? ?(am|pm)\b"""))
                ?: take(Regex("""\b(\d{1,2}):(\d{2})()\b"""))
                ?: return null
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val meridiem = match.groupValues[3].ifEmpty { null }
            if (hour > 23 || minute > 59 || (meridiem != null && hour !in 1..12)) return null
            return Clock(hour, minute, meridiem)
        }
    }

    // --- text clean-up ---

    private val ONES = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    ).withIndex().associate { (i, w) -> w to i }
    private val TENS = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
        .withIndex().associate { (i, w) -> w to (i + 2) * 10 }

    /** Lower-cases, tidies punctuation and turns spoken numbers and phrases into digits. */
    private fun normalize(text: String): String {
        var s = " " + text.lowercase() + " "
        s = s.replace("a.m.", "am").replace("p.m.", "pm").replace("o'clock", " ").replace("o clock", " ")
        s = s.replace(Regex("""[,!?;"“”]|\.(?!\d)"""), " ").replace('-', ' ')
        s = s.replace(Regex("""\s+"""), " ")
        s = numbersToDigits(s)
        s = s.replace(Regex("""\b(?:an|1) hour and a half\b|\b1 and a half hours?\b"""), "90 minutes")
        s = s.replace(Regex("""\b(?:a )?half (?:an )?hour\b"""), "30 minutes")
        s = s.replace(Regex("""\b(?:a )?quarter (?:of an )?hour\b"""), "15 minutes")
        s = s.replace(Regex("""\b(?:a|an) ($UNIT)\b"""), "1 $1")
        s = s.replace(Regex("""\bnoon\b"""), "12 pm").replace(Regex("""\bmidnight\b"""), "12 am")
        s = s.replace(Regex("""\b(\d{1,2})\.(\d{2})\b"""), "$1:$2") // "5.30 pm"
        // "quarter past 3" -> 3:15, "half past 6" -> 6:30, "quarter to 5" -> 4:45
        s = s.replace(Regex("""\bquarter past (\d{1,2})\b"""), "$1:15")
        s = s.replace(Regex("""\bhalf past (\d{1,2})\b"""), "$1:30")
        s = s.replace(Regex("""\bquarter to (\d{1,2})\b""")) { m ->
            val h = m.groupValues[1].toInt()
            "${if (h <= 1) 12 else h - 1}:45"
        }
        // "at like 3:15", "around like 5 pm": the filler isn't part of the title.
        s = s.replace(Regex("""\b(at|around|by) like\b"""), "$1").replace(Regex("""\blike (?=\d)"""), "")
        // "sometime after dinner", "sometime tomorrow": padding before a time, not part of the title.
        s = s.replace(Regex("""\bsome ?time (?=after|around|before|at|in|on|this|tomorrow|today|tonight|next)"""), "")
        return s
    }

    private fun numbersToDigits(s: String): String {
        val words = s.split(' ')
        val out = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val w = words[i]
            val tens = TENS[w]
            val next = words.getOrNull(i + 1)?.let { ONES[it] }
            when {
                tens != null && next != null && next in 1..9 -> { out += (tens + next).toString(); i += 2 }
                tens != null -> { out += tens.toString(); i++ }
                ONES[w] != null -> { out += ONES.getValue(w).toString(); i++ }
                else -> { out += w; i++ }
            }
        }
        return out.joinToString(" ")
    }

    private val LEAD_INS = listOf(
        Regex("""^(?:hey |ok |okay )?(?:please )?(?:can you |could you |would you )?(?:please )?"""),
        Regex("""^(?:set|create|add|make|give) (?:me )?(?:a |an )?(?:new )?reminder(?: for me)?\b"""),
        Regex("""^(?:remind(?:er|ers)?|remember) me\b"""),
        Regex("""^(?:remember|don'?t forget|do not forget|reminder)\b"""),
        Regex("""^(?:don'?t|do not) let me forget\b"""),
        Regex("""^i (?:need|have|want|got) to\b"""),
        Regex("""^i(?:'ve| have)? (?:gotta|got to|gotta go)\b"""),
        // "ping me about", "nudge me to", even mid-sentence ("the dentist, ping me after lunch").
        Regex("""\b(?:ping|nudge|buzz|tell|alert) me(?: about| to| when)?\b"""),
    )
    private val CONNECTIVES = setOf("to", "at", "on", "in", "for", "and", "by", "about", "that", "please", "from", "of", "me")

    private fun cleanTitle(rest: String): String {
        var t = rest.replace(Regex("""\s+"""), " ").trim()
        repeat(3) { for (lead in LEAD_INS) t = t.replace(lead, "").trim() }
        val words = t.split(' ').filter { it.isNotBlank() }.toMutableList()
        while (words.isNotEmpty() && words.first() in CONNECTIVES) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in CONNECTIVES) words.removeAt(words.lastIndex)
        val title = words.joinToString(" ")
        return if (title.isBlank()) DEFAULT_TITLE else title.replaceFirstChar { it.uppercase() }
    }
}
