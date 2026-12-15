package com.example.recorder

import com.example.model.AudioSourceOption
import com.example.model.CrosshairStyle
import com.example.model.LiveRecordingState
import com.example.model.RecordingPhase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface RecorderEvent {
    data object RequestStartCaptureFromOverlay : RecorderEvent
    data class ClipSaved(val fileName: String) : RecorderEvent
    data object ClipRestarted : RecorderEvent
    data class ThermalGuardTriggered(val tempCelsius: Float) : RecorderEvent
    data class Error(val message: String) : RecorderEvent
}

object RecordingStateHolder {
    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<RecorderEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RecorderEvent> = _events.asSharedFlow()

    private val _overlayOpacity = MutableStateFlow(0.94f)
    val overlayOpacity: StateFlow<Float> = _overlayOpacity.asStateFlow()

    private val _crosshairStyle = MutableStateFlow(CrosshairStyle.TACTICAL_CROSS)
    val crosshairStyle: StateFlow<CrosshairStyle> = _crosshairStyle.asStateFlow()

    fun updatePhase(phase: RecordingPhase) {
        _state.update {
            it.copy(
                phase = phase,
                errorMessage = null,
                isThermalThrottlingActive = if (phase is RecordingPhase.Idle) false else it.isThermalThrottlingActive
            )
        }
    }

    fun updateElapsedMs(elapsedMs: Long) {
        _state.update { it.copy(elapsedMs = elapsedMs) }
    }

    fun updateActiveConfig(fps: Int, audioSource: AudioSourceOption, resolutionBadge: String) {
        _state.update {
            it.copy(
                activeFps = fps,
                activeAudioSource = audioSource,
                activeResolutionBadge = resolutionBadge
            )
        }
    }

    fun updateThermal(tempCelsius: Float, isThrottling: Boolean) {
        val wasThrottling = _state.value.isThermalThrottlingActive
        _state.update {
            it.copy(
                liveTempCelsius = tempCelsius,
                isThermalThrottlingActive = isThrottling
            )
        }
        if (isThrottling && !wasThrottling) {
            _events.tryEmit(RecorderEvent.ThermalGuardTriggered(tempCelsius))
        }
    }

    fun setOverlayVisible(visible: Boolean) {
        _state.update { it.copy(isOverlayVisible = visible) }
    }

    fun setCrosshairVisible(visible: Boolean) {
        _state.update { it.copy(isCrosshairVisible = visible) }
    }

    fun setCrosshairStyle(style: CrosshairStyle) {
        _crosshairStyle.value = style
    }

    fun setOverlayOpacity(opacity: Float) {
        _overlayOpacity.value = opacity.coerceIn(0.45f, 1.0f)
    }

    fun reportError(message: String) {
        _state.update {
            it.copy(
                errorMessage = message,
                phase = RecordingPhase.Idle,
                elapsedMs = 0L,
                isThermalThrottlingActive = false
            )
        }
        _events.tryEmit(RecorderEvent.Error(message))
    }

    fun reportClipSaved(fileName: String) {
        _state.update {
            it.copy(
                phase = RecordingPhase.Idle,
                elapsedMs = 0L,
                isThermalThrottlingActive = false,
                lastSavedClipName = fileName,
                errorMessage = null
            )
        }
        _events.tryEmit(RecorderEvent.ClipSaved(fileName))
    }

    fun reportRestarted() {
        _state.update {
            it.copy(
                elapsedMs = 0L,
                phase = RecordingPhase.Recording,
                errorMessage = null
            )
        }
        _events.tryEmit(RecorderEvent.ClipRestarted)
    }
}
