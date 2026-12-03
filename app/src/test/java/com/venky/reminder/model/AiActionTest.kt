package com.venky.reminder.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiActionTest {
    @Test fun create_with_alert() {
        assertEquals(
            AiAction.Create("Call mom", "tomorrow at 9 am", AlertStyle.ALARM),
            AiAction.from(AiAction.CREATE, mapOf("title" to "call mom", "when" to "tomorrow at 9 am", "alert" to "Alarm")),
        )
    }

    @Test fun change_needs_time_or_alert() {
        assertNull(AiAction.from(AiAction.CHANGE, mapOf("title" to "gym")))
        assertEquals(
            AiAction.Change("Gym", null, AlertStyle.NOTIFICATION),
            AiAction.from(AiAction.CHANGE, mapOf("title" to "gym", "alert" to "notification")),
        )
    }

    @Test fun missing_or_unknown() {
        assertNull(AiAction.from(AiAction.DELETE, mapOf("title" to " ")))
        assertNull(AiAction.from(AiAction.RENAME, mapOf("title" to "a")))
        assertNull(AiAction.from("send_email", mapOf("title" to "a")))
        assertEquals(AiAction.Rename("Water", "Drink water"), AiAction.from(AiAction.RENAME, mapOf("title" to "water", "new_title" to "drink water")))
    }

    @Test fun tool_schemas_are_json() {
        // Cheap structural check: balanced braces and every tool named.
        AiAction.TOOLS.forEach { (name, json) ->
            assertEquals(json.count { it == '{' }, json.count { it == '}' })
            assertEquals(true, json.contains("\"name\":\"$name\""))
        }
    }
}
