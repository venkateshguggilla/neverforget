package com.venky.reminder.ai

import android.content.Context
import kotlinx.coroutines.CoroutineScope

/** NeverForget AI: Gemma, downloaded once and run on the phone. */
object AiFactory {
    fun create(context: Context, scope: CoroutineScope): VoiceAi? = AiAssistant(context, scope)
}
