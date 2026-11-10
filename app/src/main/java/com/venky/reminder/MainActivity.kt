package com.venky.reminder

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.venky.reminder.ui.MainScreen
import com.venky.reminder.ui.VoiceRequest
import com.venky.reminder.ui.theme.ReminderTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : ComponentActivity() {
    /** Requests from outside the UI, e.g. the "Voice reminder" launcher shortcut. */
    private val voiceRequests = Channel<VoiceRequest>(Channel.CONFLATED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The blue navbar sits under the status bar, so its icons are always light.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        // Only on first launch: a rotation shouldn't start listening again.
        if (savedInstanceState == null) handle(intent)
        setContent {
            ReminderTheme {
                MainScreen(voiceRequests = voiceRequests.receiveAsFlow())
            }
        }
    }

    // singleTop: the shortcut reaches an already-open app here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action != ACTION_VOICE_REMINDER) return
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val testText = intent.getStringExtra(EXTRA_TEST_SPEECH)
        voiceRequests.trySend(
            // Debug builds can be handed a sentence, since emulators have no microphone input.
            if (debuggable && testText != null) VoiceRequest.Heard(testText) else VoiceRequest.Listen
        )
    }

    companion object {
        const val ACTION_VOICE_REMINDER = "com.venky.reminder.action.VOICE_REMINDER"
        private const val EXTRA_TEST_SPEECH = "test_speech"
    }
}
