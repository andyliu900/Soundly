package com.ideacode.soundly_sdk.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ideacode.soundly_sdk.R
import com.ideacode.soundly_sdk.api.Soundly
import com.ideacode.soundly_sdk.api.capability.RecordingManager
import com.ideacode.soundly_sdk.api.model.recording.RecordingState
import com.ideacode.soundly_sdk.internal.SoundlyDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Keeps an active microphone recording in the foreground when the host app is
 * backgrounded. The host app remains responsible for requesting RECORD_AUDIO
 * and, on Android 13+, POST_NOTIFICATIONS before recording starts.
 */
internal class RecordingForegroundService : Service() {

    // Serialize notification updates with the service's configuration callbacks.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stateJob: Job? = null
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val recorder = runCatching { Soundly.sdk().recorder }.getOrNull()
        if (recorder == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!foregroundStarted) {
            startInForeground(buildNotification(recorder.state.value))
            foregroundStarted = true
        }
        observe(recorder)
        val sessionId = intent?.getStringExtra(EXTRA_SESSION)
        when (intent?.action) {
            ACTION_PAUSE -> if (sessionId != null) commandScope.launch { recorder.pauseSession(sessionId) }
            ACTION_RESUME -> if (sessionId != null) commandScope.launch { recorder.resumeSession(sessionId) }
            ACTION_STOP -> if (sessionId != null) commandScope.launch { recorder.stopAndSaveSession(sessionId) }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        createNotificationChannel()
        if (foregroundStarted) {
            val state = runCatching { Soundly.sdk().recorder.state.value }.getOrNull()
            when (state) {
                is RecordingState.Recording, is RecordingState.Paused,
                is RecordingState.Interrupted, is RecordingState.Finalizing -> notify(buildNotification(state))
                else -> Unit
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun observe(recorder: RecordingManager) {
        if (stateJob != null) return
        stateJob = scope.launch {
            recorder.state.distinctUntilChangedBy { state ->
                when (state) {
                    is RecordingState.Recording -> "recording:${state.durationMs / 1000}"
                    is RecordingState.Paused -> "paused:${state.durationMs / 1000}"
                    is RecordingState.Interrupted -> "interrupted:${state.reason}:${state.durationMs / 1000}"
                    is RecordingState.Finalizing -> "finalizing"
                    else -> "inactive"
                }
            }.collectLatest { state ->
                when (state) {
                    is RecordingState.Recording,
                    is RecordingState.Paused,
                    is RecordingState.Interrupted,
                    is RecordingState.Finalizing -> notify(buildNotification(state))

                    else -> stopSelf()
                }
            }
        }
    }

    @SuppressLint("InlinedApi")
    private fun startInForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notify(notification: Notification) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(state: RecordingState): Notification {
        val resources = ContextCompat.getContextForLanguage(this).resources
        val paused = state is RecordingState.Paused || state is RecordingState.Interrupted
        val durationMs = when (state) {
            is RecordingState.Recording -> state.durationMs
            is RecordingState.Paused -> state.durationMs
            is RecordingState.Interrupted -> state.durationMs
            else -> 0L
        }
        val toggleAction = if (paused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (paused) R.string.soundly_recording_resume else
            R.string.soundly_recording_pause
        val toggleIcon = if (paused) android.R.drawable.ic_media_play else
            android.R.drawable.ic_media_pause
        val sessionId = when (state) {
            is RecordingState.Recording -> state.sessionId
            is RecordingState.Paused -> state.sessionId
            is RecordingState.Interrupted -> state.sessionId
            else -> null
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(resources.getString(when (state) {
                is RecordingState.Paused -> R.string.soundly_recording_paused
                is RecordingState.Interrupted -> R.string.soundly_recording_interrupted
                else -> R.string.soundly_recording_notification_title
            }))
            .setContentText(if (state is RecordingState.Finalizing) resources.getString(R.string.soundly_recording_finalizing) else formatDuration(durationMs))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
        if (sessionId != null) builder.addAction(
                toggleIcon,
                resources.getString(toggleLabel),
                serviceAction(toggleAction, if (paused) 2 else 1, sessionId)
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                resources.getString(R.string.soundly_recording_stop),
                serviceAction(ACTION_STOP, 3, sessionId)
            )
        return builder.build()
    }

    private fun serviceAction(action: String, requestCode: Int, sessionId: String): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, RecordingForegroundService::class.java).setAction(action)
                .setData(android.net.Uri.Builder().scheme("soundly-recording").authority("session").appendPath(sessionId).appendPath(action).build())
                .putExtra(EXTRA_SESSION, sessionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val resources = ContextCompat.getContextForLanguage(this).resources
        val channel = NotificationChannel(
            CHANNEL_ID,
            resources.getString(R.string.soundly_recording_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = resources.getString(R.string.soundly_recording_channel_description)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = durationMs / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = totalSeconds % 3_600L / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    companion object {
        private val commandScope = CoroutineScope(SupervisorJob() + SoundlyDispatchers.Default.computation)
        private const val CHANNEL_ID = "soundly_recording"
        private const val NOTIFICATION_ID = 0x534F
        private const val ACTION_START = "com.ideacode.soundly.action.RECORDING_START"
        private const val ACTION_REFRESH = "com.ideacode.soundly.action.RECORDING_REFRESH"
        private const val ACTION_PAUSE = "com.ideacode.soundly.action.RECORDING_PAUSE"
        private const val ACTION_RESUME = "com.ideacode.soundly.action.RECORDING_RESUME"
        private const val ACTION_STOP = "com.ideacode.soundly.action.RECORDING_STOP"
        private const val EXTRA_SESSION = "recording_session_id"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RecordingForegroundService::class.java)
                    .setAction(ACTION_START)
            )
        }

        fun refresh(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, RecordingForegroundService::class.java)
                        .setAction(ACTION_REFRESH)
                )
            }
        }

        fun stop(context: Context) {
            val serviceIntent = Intent(context, RecordingForegroundService::class.java)
            context.stopService(serviceIntent)
        }
    }
}
