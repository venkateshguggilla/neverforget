package com.venky.reminder.model

/** Input limits shared by the forms. */
object Limits {
    const val MAX_TITLE_LENGTH = 100

    /** Keeps "remind me in 9999 years" from being accepted. */
    const val MAX_YEARS_AHEAD = 100L
}
