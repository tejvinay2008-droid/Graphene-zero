package com.echo.musicplayer.audiofx

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformAudioEffectManager {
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
        }
    }

    actual fun selectPreset(preset: String) {
        _activePreset.value = preset
        _bandLevels.value = EchoEqualizerPresets.bandsFor(preset)
    }

    actual fun applySoundProfile() {}

    actual fun restorePersistedSettings() {}

    actual fun setBassBoost(strengthPercent: Int) {}

    actual fun setLoudnessGain(gainMb: Int) {
        _loudnessGainMb.value = gainMb.coerceIn(0, 1500)
    }

    actual fun setSpatialAudioEnabled(enabled: Boolean) {
        _spatialAudioStatus.value = if (enabled) "Spatial Virtualizer Active" else "Off"
    }

    actual fun setEightDAudioEnabled(enabled: Boolean) {}
}
