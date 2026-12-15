package com.example.model

import android.net.Uri

enum class FrameRateOption(val fps: Int, val label: String) {
    FPS_60(60, "60 FPS"),
    FPS_120(120, "120 FPS");

    companion object {
        fun fromFps(fps: Int): FrameRateOption =
            entries.firstOrNull { it.fps == fps } ?: FPS_60
    }
}

enum class ResolutionOption(val shortSide: Int, val label: String, val badge: String) {
    HD_720(720, "720p HD", "720p"),
    FHD_1080(1080, "1080p Full HD", "1080p"),
    NATIVE(0, "Native Display", "NATIVE");

    companion object {
        fun fromName(name: String?): ResolutionOption =
            entries.firstOrNull { it.name == name } ?: FHD_1080
    }
}

enum class BitrateOption(val mbps: Int, val label: String) {
    MBPS_12(12, "12 Mbps"),
    MBPS_24(24, "24 Mbps"),
    MBPS_36(36, "36 Mbps"),
    MBPS_50(50, "50 Mbps");

    val bitsPerSecond: Int get() = mbps * 1_000_000

    companion object {
        fun fromMbps(mbps: Int): BitrateOption =
            entries.firstOrNull { it.mbps == mbps } ?: MBPS_24
    }
}

enum class AudioSourceOption(val label: String, val shortLabel: String) {
    INTERNAL_GAME("Internal Game Audio", "Game Audio"),
    INTERNAL_AND_MIC("Game Audio + Mic", "Game + Mic"),
    MIC_ONLY("Microphone Only", "Mic Only"),
    MUTE("Muted", "Muted");

    val requiresAudioPermission: Boolean
        get() = this != MUTE

    val capturesInternalAudio: Boolean
        get() = this == INTERNAL_GAME || this == INTERNAL_AND_MIC

    val capturesMicrophone: Boolean
        get() = this == MIC_ONLY || this == INTERNAL_AND_MIC

    companion object {
        fun fromName(name: String?): AudioSourceOption =
            entries.firstOrNull { it.name == name } ?: INTERNAL_GAME
    }
}

enum class AudioBitrateOption(val kbps: Int, val label: String) {
    KBPS_128(128, "128 kbps"),
    KBPS_192(192, "192 kbps"),
    KBPS_256(256, "256 kbps");

    val bitsPerSecond: Int get() = kbps * 1_000

    companion object {
        fun fromKbps(kbps: Int): AudioBitrateOption =
            entries.firstOrNull { it.kbps == kbps } ?: KBPS_192
    }
}

enum class CountdownOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s");

    companion object {
        fun fromSeconds(seconds: Int): CountdownOption =
            entries.firstOrNull { it.seconds == seconds } ?: SEC_3
    }
}

enum class CrosshairStyle(val label: String) {
    CRIMSON_DOT("Red Dot"),
    TACTICAL_CROSS("Crosshair"),
    SCOPE_RING("Scope Ring");

    companion object {
        fun fromName(name: String?): CrosshairStyle =
            entries.firstOrNull { it.name == name } ?: TACTICAL_CROSS
    }
}

enum class ThermalLevel(val label: String) {
    COOL("COOL"),
    OPTIMAL("OPTIMAL"),
    WARM("WARM"),
    HOT("HOT • COOLING")
}

data class RecorderSettings(
    val frameRate: FrameRateOption = FrameRateOption.FPS_60,
    val resolution: ResolutionOption = ResolutionOption.FHD_1080,
    val videoBitrate: BitrateOption = BitrateOption.MBPS_24,
    val audioSource: AudioSourceOption = AudioSourceOption.INTERNAL_GAME,
    val audioBitrate: AudioBitrateOption = AudioBitrateOption.KBPS_192,
    val countdown: CountdownOption = CountdownOption.SEC_3,
    val autoShowFloatingControls: Boolean = true,
    val overlayOpacity: Float = 0.94f,
    val noHeatGuardEnabled: Boolean = true,
    val autoCloseBgAppsOnLaunch: Boolean = true,
    val autoDndOnGameLaunch: Boolean = false,
    val crosshairEnabled: Boolean = false,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.TACTICAL_CROSS,
    val pinnedGamePackages: Set<String> = emptySet()
)

sealed interface RecordingPhase {
    data object Idle : RecordingPhase
    data class Countdown(val secondsRemaining: Int) : RecordingPhase
    data object Recording : RecordingPhase
    data object Paused : RecordingPhase
    data object Saving : RecordingPhase
}

data class LiveRecordingState(
    val phase: RecordingPhase = RecordingPhase.Idle,
    val elapsedMs: Long = 0L,
    val activeFps: Int = 60,
    val activeAudioSource: AudioSourceOption = AudioSourceOption.INTERNAL_GAME,
    val activeResolutionBadge: String = "1080p",
    val isOverlayVisible: Boolean = false,
    val isCrosshairVisible: Boolean = false,
    val liveTempCelsius: Float = 33.0f,
    val isThermalThrottlingActive: Boolean = false,
    val lastSavedClipName: String? = null,
    val statusNotice: String? = null,
    val errorMessage: String? = null
) {
    val isSessionActive: Boolean
        get() = phase is RecordingPhase.Recording ||
            phase is RecordingPhase.Paused ||
            phase is RecordingPhase.Countdown ||
            phase is RecordingPhase.Saving
}

data class RecordedClip(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val width: Int,
    val height: Int,
    val filePath: String? = null
)
