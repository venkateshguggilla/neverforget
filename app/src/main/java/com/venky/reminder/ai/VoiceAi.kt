package com.venky.reminder.ai

import com.venky.reminder.model.AiAction
import kotlinx.coroutines.flow.StateFlow
import java.time.ZonedDateTime

/**
 * The on-device model that reads voice requests the built-in parser can't. Only the
 * NeverForget AI app has one ([AiFactory] returns null in the plain app).
 */
interface VoiceAi {
    val status: StateFlow<AiStatus>

    /** True once the model is downloaded and checked. */
    val isReady: Boolean

    /** Called at app start: downloads the model (Wi-Fi only) unless the user removed it. */
    fun start()

    /** Download now even without Wi-Fi. */
    fun useMobileData()

    /** Download again after a failure or after [remove]. */
    fun download()

    /** Deletes the model to free space; it isn't downloaded again until [download]. */
    fun remove()

    /** What [text] asks for, or null when the model can't tell (or isn't ready). */
    suspend fun interpret(text: String, now: ZonedDateTime, titles: List<String>): AiAction?
}

sealed interface AiStatus {
    /** Removed by the user, or never started. */
    data object NotDownloaded : AiStatus
    data object WaitingForWifi : AiStatus
    data object WaitingForNetwork : AiStatus
    data class Downloading(val doneBytes: Long, val totalBytes: Long) : AiStatus {
        val percent: Int get() = if (totalBytes > 0) (doneBytes * 100 / totalBytes).toInt() else 0
    }

    /** Checking the downloaded file. */
    data object Verifying : AiStatus
    data class Ready(val sizeMb: Long) : AiStatus
    data class Failed(val message: String) : AiStatus
}
