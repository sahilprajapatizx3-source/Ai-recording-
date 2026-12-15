package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioBitrateOption
import com.example.model.AudioSourceOption
import com.example.model.BitrateOption
import com.example.model.CountdownOption
import com.example.model.CrosshairStyle
import com.example.model.FrameRateOption
import com.example.model.RecorderSettings
import com.example.model.ResolutionOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.recorderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "game_recorder_preferences"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FRAME_RATE = intPreferencesKey("frame_rate")
        val RESOLUTION = stringPreferencesKey("resolution")
        val VIDEO_BITRATE = intPreferencesKey("video_bitrate")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val AUDIO_BITRATE = intPreferencesKey("audio_bitrate")
        val COUNTDOWN = intPreferencesKey("countdown")
        val AUTO_SHOW_OVERLAY = booleanPreferencesKey("auto_show_overlay")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val NO_HEAT_GUARD = booleanPreferencesKey("no_heat_guard")
        val AUTO_CLOSE_BG_APPS = booleanPreferencesKey("auto_close_bg_apps")
        val AUTO_DND_LAUNCH = booleanPreferencesKey("auto_dnd_launch")
        val CROSSHAIR_ENABLED = booleanPreferencesKey("crosshair_enabled")
        val CROSSHAIR_STYLE = stringPreferencesKey("crosshair_style")
        val PINNED_GAMES = stringSetPreferencesKey("pinned_games")
    }

    val settingsFlow: Flow<RecorderSettings> = context.recorderDataStore.data.map { prefs ->
        RecorderSettings(
            frameRate = FrameRateOption.fromFps(prefs[Keys.FRAME_RATE] ?: 60),
            resolution = ResolutionOption.fromName(prefs[Keys.RESOLUTION]),
            videoBitrate = BitrateOption.fromMbps(prefs[Keys.VIDEO_BITRATE] ?: 24),
            audioSource = AudioSourceOption.fromName(prefs[Keys.AUDIO_SOURCE]),
            audioBitrate = AudioBitrateOption.fromKbps(prefs[Keys.AUDIO_BITRATE] ?: 192),
            countdown = CountdownOption.fromSeconds(prefs[Keys.COUNTDOWN] ?: 3),
            autoShowFloatingControls = prefs[Keys.AUTO_SHOW_OVERLAY] ?: true,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.45f, 1.0f),
            noHeatGuardEnabled = prefs[Keys.NO_HEAT_GUARD] ?: true,
            autoCloseBgAppsOnLaunch = prefs[Keys.AUTO_CLOSE_BG_APPS] ?: true,
            autoDndOnGameLaunch = prefs[Keys.AUTO_DND_LAUNCH] ?: false,
            crosshairEnabled = prefs[Keys.CROSSHAIR_ENABLED] ?: false,
            crosshairStyle = CrosshairStyle.fromName(prefs[Keys.CROSSHAIR_STYLE]),
            pinnedGamePackages = prefs[Keys.PINNED_GAMES] ?: emptySet()
        )
    }

    suspend fun setFrameRate(option: FrameRateOption) {
        context.recorderDataStore.edit { it[Keys.FRAME_RATE] = option.fps }
    }

    suspend fun setResolution(option: ResolutionOption) {
        context.recorderDataStore.edit { it[Keys.RESOLUTION] = option.name }
    }

    suspend fun setVideoBitrate(option: BitrateOption) {
        context.recorderDataStore.edit { it[Keys.VIDEO_BITRATE] = option.mbps }
    }

    suspend fun setAudioSource(option: AudioSourceOption) {
        context.recorderDataStore.edit { it[Keys.AUDIO_SOURCE] = option.name }
    }

    suspend fun setAudioBitrate(option: AudioBitrateOption) {
        context.recorderDataStore.edit { it[Keys.AUDIO_BITRATE] = option.kbps }
    }

    suspend fun setCountdown(option: CountdownOption) {
        context.recorderDataStore.edit { it[Keys.COUNTDOWN] = option.seconds }
    }

    suspend fun setAutoShowFloatingControls(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.AUTO_SHOW_OVERLAY] = enabled }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        context.recorderDataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setNoHeatGuardEnabled(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.NO_HEAT_GUARD] = enabled }
    }

    suspend fun setAutoCloseBgAppsOnLaunch(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.AUTO_CLOSE_BG_APPS] = enabled }
    }

    suspend fun setAutoDndOnGameLaunch(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.AUTO_DND_LAUNCH] = enabled }
    }

    suspend fun setCrosshairEnabled(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.CROSSHAIR_ENABLED] = enabled }
    }

    suspend fun setCrosshairStyle(style: CrosshairStyle) {
        context.recorderDataStore.edit { it[Keys.CROSSHAIR_STYLE] = style.name }
    }

    suspend fun togglePinnedGame(packageName: String) {
        context.recorderDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_GAMES] ?: emptySet()
            prefs[Keys.PINNED_GAMES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun resetToDefaults() {
        context.recorderDataStore.edit { it.clear() }
    }
}
