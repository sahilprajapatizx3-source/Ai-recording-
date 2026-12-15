package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import android.view.Display
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.boost.CleanReport
import com.example.boost.DeviceOptimizerEngine
import com.example.boost.DeviceTelemetry
import com.example.boost.InstalledAppInfo
import com.example.data.ClipsRepository
import com.example.data.SettingsRepository
import com.example.model.AudioBitrateOption
import com.example.model.AudioSourceOption
import com.example.model.BitrateOption
import com.example.model.CountdownOption
import com.example.model.CrosshairStyle
import com.example.model.FrameRateOption
import com.example.model.LiveRecordingState
import com.example.model.RecordedClip
import com.example.model.RecorderSettings
import com.example.model.ResolutionOption
import com.example.overlay.FloatingControlService
import com.example.recorder.RecorderEvent
import com.example.recorder.RecordingStateHolder
import com.example.recorder.ScreenRecordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class AppDestination(val route: String) {
    RECORDER("recorder"),
    BOOSTER("booster"),
    CLIPS("clips"),
    SETTINGS("settings")
}

data class ClipsUiState(
    val isLoading: Boolean = false,
    val clips: List<RecordedClip> = emptyList(),
    val thumbnails: Map<Long, Bitmap> = emptyMap()
)

data class BoosterUiState(
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val isCleaning: Boolean = false,
    val lastCleanReport: CleanReport? = null,
    val allLaunchableApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = false,
    val hasDndAccess: Boolean = false
)

class RecorderViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val clipsRepository = ClipsRepository(application)
    private val optimizerEngine = DeviceOptimizerEngine(application)

    val settings: StateFlow<RecorderSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RecorderSettings()
        )

    val liveState: StateFlow<LiveRecordingState> = RecordingStateHolder.state

    private val _clipsState = MutableStateFlow(ClipsUiState(isLoading = true))
    val clipsState: StateFlow<ClipsUiState> = _clipsState.asStateFlow()

    private val _boosterState = MutableStateFlow(
        BoosterUiState(
            telemetry = optimizerEngine.readRealTelemetry(),
            hasDndAccess = optimizerEngine.isDndAccessGranted()
        )
    )
    val boosterState: StateFlow<BoosterUiState> = _boosterState.asStateFlow()

    private val _hasOverlayPermission = MutableStateFlow(checkOverlayPermission())
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _deviceMaxRefreshHz = MutableStateFlow(detectMaxRefreshRateHz(application))
    val deviceMaxRefreshHz: StateFlow<Int> = _deviceMaxRefreshHz.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    init {
        refreshClips()
        refreshInstalledApps()
        startTelemetryPolling()

        viewModelScope.launch {
            settings.collect { current ->
                RecordingStateHolder.setOverlayOpacity(current.overlayOpacity)
                RecordingStateHolder.setCrosshairStyle(current.crosshairStyle)
                if (!RecordingStateHolder.state.value.isSessionActive) {
                    RecordingStateHolder.updateActiveConfig(
                        fps = current.frameRate.fps,
                        audioSource = current.audioSource,
                        resolutionBadge = current.resolution.badge
                    )
                }
            }
        }

        viewModelScope.launch {
            RecordingStateHolder.events.collect { event ->
                val app = getApplication<Application>()
                when (event) {
                    is RecorderEvent.ClipSaved -> {
                        _snackbarMessages.tryEmit(app.getString(R.string.msg_clip_saved, event.fileName))
                        refreshClips()
                    }
                    is RecorderEvent.ClipRestarted -> {
                        _snackbarMessages.tryEmit(app.getString(R.string.msg_restarted))
                    }
                    is RecorderEvent.ThermalGuardTriggered -> {
                        _snackbarMessages.tryEmit(app.getString(R.string.msg_thermal_cooled, event.tempCelsius))
                    }
                    is RecorderEvent.Error -> {
                        _snackbarMessages.tryEmit(event.message)
                    }
                    is RecorderEvent.RequestStartCaptureFromOverlay -> Unit
                }
            }
        }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch {
            while (isActive) {
                val telemetry = optimizerEngine.readRealTelemetry()
                _boosterState.update {
                    it.copy(
                        telemetry = telemetry,
                        hasDndAccess = optimizerEngine.isDndAccessGranted()
                    )
                }
                RecordingStateHolder.updateThermal(
                    tempCelsius = telemetry.batteryTempCelsius,
                    isThrottling = RecordingStateHolder.state.value.isThermalThrottlingActive
                )
                delay(3_500L)
            }
        }
    }

    fun refreshSystemStatus() {
        _hasOverlayPermission.value = checkOverlayPermission()
        val telemetry = optimizerEngine.readRealTelemetry()
        _boosterState.update {
            it.copy(
                telemetry = telemetry,
                hasDndAccess = optimizerEngine.isDndAccessGranted()
            )
        }
    }

    private fun checkOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(getApplication())
    }

    fun startRecordingSession(resultCode: Int, resultData: Intent, audioPermissionGranted: Boolean) {
        val app = getApplication<Application>()
        val baseSettings = settings.value
        val effectiveAudio = if (baseSettings.audioSource.requiresAudioPermission && !audioPermissionGranted) {
            _snackbarMessages.tryEmit(app.getString(R.string.msg_permission_audio_denied))
            AudioSourceOption.MUTE
        } else {
            if (baseSettings.audioSource.capturesInternalAudio && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                _snackbarMessages.tryEmit(app.getString(R.string.msg_internal_audio_api_note))
            }
            baseSettings.audioSource
        }

        val effectiveSettings = baseSettings.copy(audioSource = effectiveAudio)
        val intent = ScreenRecordService.createStartIntent(
            context = app,
            resultCode = resultCode,
            resultData = resultData,
            settings = effectiveSettings
        )
        ContextCompat.startForegroundService(app, intent)
    }

    fun pauseRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_PAUSE)
    }

    fun resumeRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_RESUME)
    }

    fun stopRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_STOP)
    }

    fun startOverRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_START_OVER)
    }

    fun toggleFloatingOverlay() {
        val app = getApplication<Application>()
        refreshSystemStatus()
        if (!_hasOverlayPermission.value) return
        if (liveState.value.isOverlayVisible) {
            FloatingControlService.hide(app)
        } else {
            FloatingControlService.show(app)
        }
    }

    fun setCrosshairEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch { settingsRepository.setCrosshairEnabled(enabled) }
        if (enabled) {
            refreshSystemStatus()
            if (_hasOverlayPermission.value) {
                FloatingControlService.showCrosshair(app)
            }
        } else {
            FloatingControlService.hideCrosshair(app)
        }
    }

    fun setCrosshairStyle(style: CrosshairStyle) {
        viewModelScope.launch { settingsRepository.setCrosshairStyle(style) }
        RecordingStateHolder.setCrosshairStyle(style)
    }

    fun cleanPhoneNow() {
        if (_boosterState.value.isCleaning) return
        viewModelScope.launch {
            _boosterState.update { it.copy(isCleaning = true) }
            val report = optimizerEngine.cleanPhoneNow()
            val refreshed = optimizerEngine.readRealTelemetry()
            _boosterState.update {
                it.copy(
                    isCleaning = false,
                    telemetry = refreshed,
                    lastCleanReport = report
                )
            }
            val app = getApplication<Application>()
            val formattedBytes = Formatter.formatShortFileSize(app, report.cacheBytesFreed)
            _snackbarMessages.tryEmit(
                app.getString(R.string.msg_cleaned_phone, formattedBytes, report.backgroundAppsTrimmed)
            )
        }
    }

    fun boostAndLaunchGame(targetApp: InstalledAppInfo) {
        val appContext = getApplication<Application>()
        val currentSettings = settings.value
        viewModelScope.launch {
            _boosterState.update { it.copy(isCleaning = true) }
            val result = optimizerEngine.boostAndLaunchGame(
                app = targetApp,
                closeBackgroundApps = currentSettings.autoCloseBgAppsOnLaunch,
                enableDnd = currentSettings.autoDndOnGameLaunch
            )
            if (currentSettings.autoShowFloatingControls && Settings.canDrawOverlays(appContext)) {
                FloatingControlService.show(appContext)
            }
            if (currentSettings.crosshairEnabled && Settings.canDrawOverlays(appContext)) {
                FloatingControlService.showCrosshair(appContext)
            }
            val refreshed = optimizerEngine.readRealTelemetry()
            _boosterState.update { it.copy(isCleaning = false, telemetry = refreshed) }
            if (result.launched) {
                _snackbarMessages.tryEmit(
                    appContext.getString(R.string.msg_boost_launched, result.appName, result.trimmedCount)
                )
            } else {
                _snackbarMessages.tryEmit("Unable to launch ${targetApp.appName}")
            }
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _boosterState.update { it.copy(isLoadingApps = true) }
            val apps = optimizerEngine.loadLaunchableApps(settings.value.pinnedGamePackages)
            _boosterState.update { it.copy(isLoadingApps = false, allLaunchableApps = apps) }
        }
    }

    fun togglePinnedGame(packageName: String) {
        viewModelScope.launch {
            settingsRepository.togglePinnedGame(packageName)
            delay(80L)
            refreshInstalledApps()
        }
    }

    fun setFrameRate(option: FrameRateOption) {
        viewModelScope.launch { settingsRepository.setFrameRate(option) }
    }

    fun setResolution(option: ResolutionOption) {
        viewModelScope.launch { settingsRepository.setResolution(option) }
    }

    fun setVideoBitrate(option: BitrateOption) {
        viewModelScope.launch { settingsRepository.setVideoBitrate(option) }
    }

    fun setAudioSource(option: AudioSourceOption) {
        viewModelScope.launch { settingsRepository.setAudioSource(option) }
    }

    fun setAudioBitrate(option: AudioBitrateOption) {
        viewModelScope.launch { settingsRepository.setAudioBitrate(option) }
    }

    fun setCountdown(option: CountdownOption) {
        viewModelScope.launch { settingsRepository.setCountdown(option) }
    }

    fun setAutoShowFloatingControls(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoShowFloatingControls(enabled) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.setOverlayOpacity(opacity) }
    }

    fun setNoHeatGuardEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNoHeatGuardEnabled(enabled) }
    }

    fun setAutoCloseBgAppsOnLaunch(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoCloseBgAppsOnLaunch(enabled) }
    }

    fun setAutoDndOnGameLaunch(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoDndOnGameLaunch(enabled) }
    }

    fun resetSettingsToDefaults() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            settingsRepository.resetToDefaults()
            FloatingControlService.hideCrosshair(app)
            _snackbarMessages.tryEmit(app.getString(R.string.msg_settings_reset))
        }
    }

    fun refreshClips() {
        viewModelScope.launch {
            _clipsState.update { it.copy(isLoading = true) }
            val loaded = clipsRepository.loadClips()
            _clipsState.update { state ->
                state.copy(isLoading = false, clips = loaded)
            }
            loaded.forEach { clip ->
                if (_clipsState.value.thumbnails[clip.id] == null) {
                    launch {
                        val bmp = clipsRepository.loadThumbnail(clip.uri)
                        if (bmp != null) {
                            _clipsState.update { current ->
                                current.copy(thumbnails = current.thumbnails + (clip.id to bmp))
                            }
                        }
                    }
                }
            }
        }
    }

    fun deleteClip(clip: RecordedClip) {
        viewModelScope.launch {
            val deleted = clipsRepository.deleteClip(clip)
            if (deleted) {
                _clipsState.update { current ->
                    current.copy(
                        clips = current.clips.filterNot { it.id == clip.id },
                        thumbnails = current.thumbnails - clip.id
                    )
                }
                _snackbarMessages.tryEmit(getApplication<Application>().getString(R.string.msg_clip_deleted))
            }
        }
    }

    fun showTransientMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    private fun detectMaxRefreshRateHz(context: Context): Int {
        return runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
            val maxRate = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f
            maxRate.roundToInt().coerceAtLeast(60)
        }.getOrDefault(60)
    }
}
