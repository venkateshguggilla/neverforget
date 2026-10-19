package com.venky.reminder.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.venky.reminder.ReminderApp
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.ui.alarm.AlarmActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Rings an alarm-style reminder: loops its sound on the alarm volume (so it plays in silent
 * mode, like an alarm clock), vibrates, and shows the full-screen alarm. Stops on Snooze or
 * Done, or after [RING_MILLIS] with no answer, which auto-snoozes.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var current: ReminderEntity? = null


    private val timeout = Runnable {
        val ringing = current ?: return@Runnable
        stopRinging()
        val app = application as ReminderApp
        app.scope.launch { app.engine.autoSnooze(ringing.id) }
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val reminder = pending.remove(intent.getLongExtra(EXTRA_ID, -1L))
                if (reminder == null) {
                    if (current == null) stopSelf()
                    return START_NOT_STICKY
                }
                // A second alarm while one is ringing: the older one becomes a normal notification.
                current?.let { ReminderNotifier.show(this, it) }
                stopRinging()
                ring(reminder)
            }
            ACTION_STOP -> if (current?.id == intent.getLongExtra(EXTRA_ID, -1L)) {
                stopRinging()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ring(reminder: ReminderEntity) {
        current = reminder
        _ringingId.value = reminder.id

        val alarmScreen = PendingIntent.getActivity(
            this,
            AlarmKind.MAIN.requestCode(reminder.id),
            AlarmActivity.intent(this, reminder.id, reminder.title),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        ServiceCompat.startForeground(
            this,
            AlarmKind.MAIN.requestCode(reminder.id),
            ReminderNotifier.alarmNotification(this, reminder, alarmScreen),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            },
        )

        startSound(reminder)
        if (reminder.vibrate) startVibration()
        handler.postDelayed(timeout, RING_MILLIS)
    }

    private fun startSound(reminder: ReminderEntity) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // A picked sound may have been deleted since; fall back to the phone's alarm sound.
        val candidates = listOfNotNull(
            Sounds.playableAlarmUri(this, reminder.soundUri),
            Sounds.playableAlarmUri(this, null),
        ).distinct()
        for (uri in candidates) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    setWakeMode(this@AlarmService, PowerManager.PARTIAL_WAKE_LOCK)
                    prepare()
                    start()
                }
                return
            } catch (e: Exception) {
                Log.w(TAG, "Can't play $uri", e)
                player?.release()
                player = null
            }
        }
    }

    private fun startVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        val pattern = longArrayOf(0, 800, 600)
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
        this.vibrator = vibrator
    }

    private fun stopRinging() {
        handler.removeCallbacks(timeout)
        player?.run {
            runCatching { stop() }
            release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        current = null
        _ringingId.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmService"
        private const val ACTION_RING = "com.venky.reminder.action.RING"
        private const val ACTION_STOP = "com.venky.reminder.action.STOP_RING"
        private const val EXTRA_ID = "reminder_id"

        /** How long an unanswered alarm rings before it auto-snoozes. */
        const val RING_MILLIS = 60_000L

        /** How many times an unanswered alarm auto-snoozes before giving up. */
        const val MAX_AUTO_SNOOZES = 3

        private val _ringingId = MutableStateFlow<Long?>(null)

        /** The reminder ringing right now, if any; the alarm screen closes when this changes. */
        val ringingId: StateFlow<Long?> = _ringingId.asStateFlow()

        /** Hand-off from the engine; the service is in the same process, so no need to parcel. */
        private val pending = java.util.concurrent.ConcurrentHashMap<Long, ReminderEntity>()

        /** Returns false if Android refused to start the service, so the caller can fall back. */
        fun start(context: Context, reminder: ReminderEntity): Boolean {
            pending[reminder.id] = reminder
            return try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AlarmService::class.java)
                        .setAction(ACTION_RING)
                        .putExtra(EXTRA_ID, reminder.id),
                )
                true
            } catch (e: Exception) {
                // e.g. ForegroundServiceStartNotAllowedException when not started from an exact alarm.
                Log.w(TAG, "Couldn't start ringing", e)
                pending.remove(reminder.id)
                false
            }
        }

        /** Stops ringing if [reminderId] is the one ringing. Safe to call when nothing is. */
        fun stopIfRinging(context: Context, reminderId: Long) {
            if (_ringingId.value != reminderId) return
            context.startService(
                Intent(context, AlarmService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, reminderId)
            )
        }
    }
}
