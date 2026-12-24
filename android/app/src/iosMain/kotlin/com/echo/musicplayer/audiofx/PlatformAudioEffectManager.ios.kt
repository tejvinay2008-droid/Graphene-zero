package com.echo.musicplayer.audiofx

import com.echo.musicplayer.platform.PlatformStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformAudioEffectManager {
    private const val KEY_PRESET = "ios_eq_preset"
    private const val KEY_LOUDNESS = "ios_eq_loudness_mb"
    private const val KEY_SPATIAL = "ios_eq_spatial"
    private const val KEY_EIGHT_D = "ios_eq_eight_d"

    private val _activePreset = MutableStateFlow("Electronic")
    actual val activePreset: StateFlow<String> = _activePreset.asStateFlow()

    private val _bandLevels = MutableStateFlow(EchoEqualizerPresets.bandsFor("Electronic"))
    actual val bandLevels: StateFlow<List<Float>> = _bandLevels.asStateFlow()

    private val _loudnessGainMb = MutableStateFlow(0)
    actual val loudnessGainMb: StateFlow<Int> = _loudnessGainMb.asStateFlow()

    private val _spatialAudioStatus = MutableStateFlow("Off")
    actual val spatialAudioStatus: StateFlow<String> = _spatialAudioStatus.asStateFlow()

    actual val isAvailable: Boolean = true

    actual fun setBandGain(bandIndex: Int, gainDb: Float) {
        val current = _bandLevels.value.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = gainDb.coerceIn(-12f, 12f)
            _bandLevels.value = current
            _activePreset.value = "Custom"
            PlatformStorage.setString(KEY_PRESET, "Custom")
        }
    }

    actual fun selectPreset(preset: String) {
        _activePreset.value = preset
        _bandLevels.value = EchoEqualizerPresets.bandsFor(preset)
        PlatformStorage.setString(KEY_PRESET, preset)
    }

    actual fun applySoundProfile() {}

    actual fun restorePersistedSettings() {
        val savedPreset = PlatformStorage.getString(KEY_PRESET, "Electronic")
        _activePreset.value = savedPreset
        _bandLevels.value = EchoEqualizerPresets.bandsFor(savedPreset)
        _loudnessGainMb.value = PlatformStorage.getString(KEY_LOUDNESS, "0").toIntOrNull()?.coerceIn(0, 1500) ?: 0
        val spatialOn = PlatformStorage.getString(KEY_SPATIAL, "false") == "true"
        _spatialAudioStatus.value = if (spatialOn) "iOS Spatial Engine Active" else "Off"
    }

    actual fun setBassBoost(strengthPercent: Int) {}

    actual fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        _loudnessGainMb.value = clamped
        PlatformStorage.setString(KEY_LOUDNESS, clamped.toString())
    }

    actual fun setSpatialAudioEnabled(enabled: Boolean) {
        PlatformStorage.setString(KEY_SPATIAL, enabled.toString())
        _spatialAudioStatus.value = if (enabled) "iOS Spatial Engine Active" else "Off"
    }

    actual fun setEightDAudioEnabled(enabled: Boolean) {
        PlatformStorage.setString(KEY_EIGHT_D, enabled.toString())
    }
}
