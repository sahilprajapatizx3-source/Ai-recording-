package com.example.recorder

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.boost.DeviceOptimizerEngine
import com.example.model.AudioBitrateOption
import com.example.model.AudioSourceOption
import com.example.model.BitrateOption
import com.example.model.CountdownOption
import com.example.model.FrameRateOption
import com.example.model.RecorderSettings
import com.example.model.RecordingPhase
import com.example.model.ResolutionOption
import com.example.overlay.FloatingControlService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "com.example.recorder.ACTION_START"
        const val ACTION_PAUSE = "com.example.recorder.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.recorder.ACTION_RESUME"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"
        const val ACTION_START_OVER = "com.example.recorder.ACTION_START_OVER"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_FPS = "extra_fps"
        private const val EXTRA_RESOLUTION = "extra_resolution"
        private const val EXTRA_VIDEO_BITRATE = "extra_video_bitrate"
        private const val EXTRA_AUDIO_SOURCE = "extra_audio_source"
        private const val EXTRA_AUDIO_BITRATE = "extra_audio_bitrate"
        private const val EXTRA_COUNTDOWN = "extra_countdown"
        private const val EXTRA_AUTO_OVERLAY = "extra_auto_overlay"
        private const val EXTRA_NO_HEAT_GUARD = "extra_no_heat_guard"

        private const val CHANNEL_ID = "game_recorder_channel"
        private const val NOTIFICATION_ID = 7001

        fun createStartIntent(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            settings: RecorderSettings
        ): Intent = Intent(context, ScreenRecordService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, resultData)
            putExtra(EXTRA_FPS, settings.frameRate.fps)
            putExtra(EXTRA_RESOLUTION, settings.resolution.name)
            putExtra(EXTRA_VIDEO_BITRATE, settings.videoBitrate.mbps)
            putExtra(EXTRA_AUDIO_SOURCE, settings.audioSource.name)
            putExtra(EXTRA_AUDIO_BITRATE, settings.audioBitrate.kbps)
            putExtra(EXTRA_COUNTDOWN, settings.countdown.seconds)
            putExtra(EXTRA_AUTO_OVERLAY, settings.autoShowFloatingControls)
            putExtra(EXTRA_NO_HEAT_GUARD, settings.noHeatGuardEnabled)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var optimizerEngine: DeviceOptimizerEngine
    private var mediaProjection: MediaProjection? = null
    private var engine: ScreenRecordEngine? = null
    private var currentSettings: RecorderSettings = RecorderSettings()
    private var timerJob: Job? = null
    private var thermalJob: Job? = null
    private var startJob: Job? = null

    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            serviceScope.launch {
                handleStop(fromSystemCallback = true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        optimizerEngine = DeviceOptimizerEngine(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> handleStop(fromSystemCallback = false)
            ACTION_START_OVER -> handleStartOver()
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            RecordingStateHolder.reportError(getString(R.string.msg_permission_capture_denied))
            stopSelf()
            return
        }

        currentSettings = RecorderSettings(
            frameRate = FrameRateOption.fromFps(intent.getIntExtra(EXTRA_FPS, 60)),
            resolution = ResolutionOption.fromName(intent.getStringExtra(EXTRA_RESOLUTION)),
            videoBitrate = BitrateOption.fromMbps(intent.getIntExtra(EXTRA_VIDEO_BITRATE, 24)),
            audioSource = AudioSourceOption.fromName(intent.getStringExtra(EXTRA_AUDIO_SOURCE)),
            audioBitrate = AudioBitrateOption.fromKbps(intent.getIntExtra(EXTRA_AUDIO_BITRATE, 192)),
            countdown = CountdownOption.fromSeconds(intent.getIntExtra(EXTRA_COUNTDOWN, 3)),
            autoShowFloatingControls = intent.getBooleanExtra(EXTRA_AUTO_OVERLAY, true),
            noHeatGuardEnabled = intent.getBooleanExtra(EXTRA_NO_HEAT_GUARD, true)
        )

        // Start foreground BEFORE calling getMediaProjection (mandatory on Android 14+)
        startForegroundWithProperType(
            title = getString(R.string.notification_recording_title),
            subtitle = "${currentSettings.frameRate.label} • ${currentSettings.audioSource.shortLabel}",
            isPaused = false
        )

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, resultData)
        } catch (t: Throwable) {
            RecordingStateHolder.reportError("Could not initialize screen capture: ${t.message}")
            stopSelf()
            return
        }

        if (projection == null) {
            RecordingStateHolder.reportError(getString(R.string.msg_permission_capture_denied))
            stopSelf()
            return
        }

        mediaProjection = projection
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        if (currentSettings.autoShowFloatingControls && Settings.canDrawOverlays(this)) {
            FloatingControlService.show(this)
        }

        RecordingStateHolder.updateActiveConfig(
            fps = currentSettings.frameRate.fps,
            audioSource = currentSettings.audioSource,
            resolutionBadge = currentSettings.resolution.badge
        )

        startJob?.cancel()
        startJob = serviceScope.launch {
            val countdownSec = currentSettings.countdown.seconds
            for (remaining in countdownSec downTo 1) {
                RecordingStateHolder.updatePhase(RecordingPhase.Countdown(remaining))
                updateNotification(
                    title = getString(R.string.status_countdown, remaining),
                    subtitle = "${currentSettings.frameRate.label} • ${currentSettings.audioSource.shortLabel}",
                    isPaused = false
                )
                delay(1_000L)
            }
            beginEngineCapture(projection, isRestart = false)
        }
    }

    private fun beginEngineCapture(projection: MediaProjection, isRestart: Boolean) {
        try {
            val newEngine = ScreenRecordEngine(
                context = this,
                mediaProjection = projection,
                settings = currentSettings,
                onActualFpsResolved = { resolvedFps ->
                    RecordingStateHolder.updateActiveConfig(
                        fps = resolvedFps,
                        audioSource = currentSettings.audioSource,
                        resolutionBadge = currentSettings.resolution.badge
                    )
                }
            )
            newEngine.start()
            engine = newEngine
            accumulatedMs = 0L
            segmentStartMs = System.currentTimeMillis()
            if (isRestart) {
                RecordingStateHolder.reportRestarted()
            } else {
                RecordingStateHolder.updatePhase(RecordingPhase.Recording)
            }
            startTimerLoop()
            startThermalGuardLoop()
            updateNotification(
                title = getString(R.string.notification_recording_title),
                subtitle = "${currentSettings.frameRate.label} • ${currentSettings.audioSource.shortLabel}",
                isPaused = false
            )
        } catch (t: Throwable) {
            RecordingStateHolder.reportError("Recording failed to start: ${t.message}")
            releaseProjectionAndStop()
        }
    }

    private fun startThermalGuardLoop() {
        thermalJob?.cancel()
        thermalJob = serviceScope.launch {
            while (isActive) {
                val telemetry = optimizerEngine.readRealTelemetry()
                val throttled = engine?.applyDynamicThermalBitrate(
                    tempCelsius = telemetry.batteryTempCelsius,
                    systemThermalStatus = telemetry.systemThermalStatus
                ) ?: false
                RecordingStateHolder.updateThermal(
                    tempCelsius = telemetry.batteryTempCelsius,
                    isThrottling = throttled
                )
                delay(3_500L)
            }
        }
    }

    private fun handlePause() {
        val activeEngine = engine ?: return
        if (RecordingStateHolder.state.value.phase !is RecordingPhase.Recording) return
        activeEngine.pause()
        accumulatedMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        timerJob?.cancel()
        RecordingStateHolder.updateElapsedMs(accumulatedMs)
        RecordingStateHolder.updatePhase(RecordingPhase.Paused)
        updateNotification(
            title = getString(R.string.notification_paused_title),
            subtitle = "Paused at ${formatElapsedTime(accumulatedMs)}",
            isPaused = true
        )
    }

    private fun handleResume() {
        val activeEngine = engine ?: return
        if (RecordingStateHolder.state.value.phase !is RecordingPhase.Paused) return
        activeEngine.resume()
        segmentStartMs = System.currentTimeMillis()
        RecordingStateHolder.updatePhase(RecordingPhase.Recording)
        startTimerLoop()
        updateNotification(
            title = getString(R.string.notification_recording_title),
            subtitle = "${currentSettings.frameRate.label} • ${currentSettings.audioSource.shortLabel}",
            isPaused = false
        )
    }

    private fun handleStartOver() {
        val projection = mediaProjection ?: return
        startJob?.cancel()
        timerJob?.cancel()
        thermalJob?.cancel()

        serviceScope.launch(Dispatchers.IO) {
            engine?.abortAndDiscard()
            engine = null
            launch(Dispatchers.Main.immediate) {
                if (mediaProjection != null) {
                    beginEngineCapture(projection, isRestart = true)
                }
            }
        }
    }

    private fun handleStop(fromSystemCallback: Boolean) {
        startJob?.cancel()
        timerJob?.cancel()
        thermalJob?.cancel()

        val activeEngine = engine
        engine = null

        if (activeEngine == null) {
            RecordingStateHolder.updatePhase(RecordingPhase.Idle)
            RecordingStateHolder.updateElapsedMs(0L)
            releaseProjectionAndStop(skipProjectionStop = fromSystemCallback)
            return
        }

        RecordingStateHolder.updatePhase(RecordingPhase.Saving)
        serviceScope.launch(Dispatchers.IO) {
            val savedName = runCatching { activeEngine.stopAndSave() }.getOrNull()
            launch(Dispatchers.Main.immediate) {
                if (savedName != null) {
                    RecordingStateHolder.reportClipSaved(savedName)
                } else {
                    RecordingStateHolder.updatePhase(RecordingPhase.Idle)
                    RecordingStateHolder.updateElapsedMs(0L)
                }
                releaseProjectionAndStop(skipProjectionStop = fromSystemCallback)
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val elapsed = accumulatedMs + (now - segmentStartMs).coerceAtLeast(0L)
                RecordingStateHolder.updateElapsedMs(elapsed)
                delay(200L)
            }
        }
    }

    private fun releaseProjectionAndStop(skipProjectionStop: Boolean = false) {
        val proj = mediaProjection
        mediaProjection = null
        if (proj != null) {
            runCatching { proj.unregisterCallback(projectionCallback) }
            if (!skipProjectionStop) {
                runCatching { proj.stop() }
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundWithProperType(title: String, subtitle: String, isPaused: Boolean) {
        val notification = buildNotification(title, subtitle, isPaused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var serviceType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            val hasRecordAudio = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                currentSettings.audioSource.requiresAudioPermission &&
                hasRecordAudio
            ) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, serviceType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, subtitle: String, isPaused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, subtitle, isPaused))
    }

    private fun buildNotification(title: String, subtitle: String, isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeAction = if (isPaused) {
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_play,
                getString(R.string.action_resume),
                servicePendingIntent(ACTION_RESUME, 101)
            ).build()
        } else {
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_pause,
                getString(R.string.action_pause),
                servicePendingIntent(ACTION_PAUSE, 102)
            ).build()
        }

        val startOverAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_revert,
            getString(R.string.action_start_over),
            servicePendingIntent(ACTION_START_OVER, 103)
        ).build()

        val stopAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_delete,
            getString(R.string.action_stop),
            servicePendingIntent(ACTION_STOP, 104)
        ).build()

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(this, R.color.crimson_primary))
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(pauseOrResumeAction)
            .addAction(startOverAction)
            .addAction(stopAction)
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, ScreenRecordService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        thermalJob?.cancel()
        startJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}

fun formatElapsedTime(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}
