package com.venky.reminder.model

/**
 * What the on-device model asked for, from one of its tool calls. The model only restates
 * the request; times stay as short English phrases ("tomorrow at 9 am") that [VoiceParser]
 * turns into dates, because small models are unreliable at date math.
 */
sealed interface AiAction {
    data class Create(val title: String, val whenText: String?, val alert: AlertStyle?) : AiAction
    data class Change(val title: String, val whenText: String?, val alert: AlertStyle?) : AiAction
    data class Delete(val title: String) : AiAction
    data class Rename(val title: String, val newTitle: String) : AiAction

    companion object {
        const val CREATE = "create_reminder"
        const val CHANGE = "change_reminder"
        const val DELETE = "delete_reminder"
        const val RENAME = "rename_reminder"

        /** Null when the call is unknown or misses what it needs. */
        fun from(name: String, args: Map<String, Any?>): AiAction? {
            fun text(key: String) = (args[key] as? String)?.trim()?.trim('"', '.')?.takeIf { it.isNotBlank() }
            val alert = when (text("alert")?.lowercase()) {
                "alarm" -> AlertStyle.ALARM
                "notification" -> AlertStyle.NOTIFICATION
                else -> null
            }
            val title = text("title")?.replaceFirstChar { it.uppercase() } ?: return null
            return when (name) {
                CREATE -> Create(title, text("when"), alert)
                CHANGE -> Change(title, text("when"), alert).takeIf { it.whenText != null || it.alert != null }
                DELETE -> Delete(title)
                RENAME -> text("new_title")?.let { Rename(title, it.replaceFirstChar { c -> c.uppercase() }) }
                else -> null
            }
        }

        private fun schema(name: String, description: String, props: String, required: String) =
            """{"name":"$name","description":"$description","parameters":{"type":"object","properties":{$props},"required":[$required]}}"""

        private const val TITLE = """"title":{"type":"string","description":"Short reminder title, e.g. Call mom"}"""
        private const val WHEN =
            """"when":{"type":"string","description":"When, as a short English phrase: in 15 minutes, tomorrow at 9 am, friday at 6 pm, every day at 7 am, every 2 hours"}"""
        private const val ALERT = """"alert":{"type":"string","enum":["alarm","notification"],"description":"Only if the user asked for an alarm or a notification"}"""

        /** OpenAPI-style declarations given to the model. */
        val TOOLS: Map<String, String> = mapOf(
            CREATE to schema(CREATE, "Add a new reminder.", "$TITLE,$WHEN,$ALERT", """"title","when""""),
            CHANGE to schema(
                CHANGE,
                "Change the time or alert of an existing reminder, found by its title.",
                "$TITLE,$WHEN,$ALERT",
                """"title"""",
            ),
            DELETE to schema(DELETE, "Delete an existing reminder, found by its title.", TITLE, """"title""""),
            RENAME to schema(
                RENAME,
                "Rename an existing reminder.",
                """$TITLE,"new_title":{"type":"string","description":"The new title"}""",
                """"title","new_title"""",
            ),
        )
    }
}
