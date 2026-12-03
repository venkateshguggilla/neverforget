package com.venky.reminder.model

enum class ReminderType {
    /** Simple tab: fires once. */
    ONE_TIME,

    /** Advanced tab: every N units from a start time. */
    REPEAT,

    /** Advanced tab: on each picked calendar date at a time of day. */
    SPECIFIC_DATES,

    /** Advanced tab: weekly on some weekdays, monthly on some days, or yearly on some dates, at a time of day. */
    ON_DAYS,
}

enum class AlertStyle {
    NOTIFICATION,
    ALARM,
}
