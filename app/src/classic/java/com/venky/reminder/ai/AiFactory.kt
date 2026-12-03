package com.venky.reminder.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope

/** The plain NeverForget app has no AI: voice uses the built-in parser only. */
object AiFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context, scope: CoroutineScope): VoiceAi? = null
}
