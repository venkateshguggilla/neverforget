package com.venky.reminder.model

/**
 * Combines the built-in parser's reading with the on-device model's. The parser is exact
 * about what it found; the model is better with loose wording but can invent dates
 * ("mom's birthday on the 20th" -> "tomorrow"). So the model never overrides a day the
 * parser read; it can only fill in the time of day the parser had to guess.
 */
object AiMerge {
    fun schedule(parser: VoiceParser.Schedule?, ai: VoiceParser.Schedule?): VoiceParser.Schedule? = when {
        parser == null -> ai
        ai == null -> parser
        // The parser read a day but guessed 9 AM; take the model's time if it agrees on the day.
        parser is VoiceParser.Schedule.Once && ai is VoiceParser.Schedule.Once &&
            parser.at.toLocalDate() == ai.at.toLocalDate() -> ai
        else -> parser
    }
}
