package com.venky.reminder.model

enum class ReminderType {
    /** Simple tab: fires once. */
    ONE_TIME,

    /** Advanced tab: every N units from a start time. */
    REPEAT,

    /** Advanced tab: on each picked calendar date at a time of day. */
    SPECIFIC_DATES,
}

enum class AlertStyle {
    NOTIFICATION,
    ALARM,
}
