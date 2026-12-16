package com.echo.musicplayer.audiofx

import kotlinx.coroutines.flow.StateFlow

/**
 * Shared 5-band EQ preset definitions (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz).
 */
object EchoEqualizerPresets {
    val names: List<String> = listOf("Electronic", "Bass Boost", "Rock", "Vocal", "Flat")

    fun bandsFor(preset: String): List<Float> = when (preset) {
        "Bass Boost" -> listOf(12f, 10f, 0f, 1f, 2f)
        "Rock" -> listOf(6f, 2f, -4f, 4f, 7f)
        "Vocal" -> listOf(-2f, 0f, 8f, 10f, 4f)
        "Flat" -> listOf(0f, 0f, 0f, 0f, 0f)
        else -> listOf(4f, 8f, 2f, 5f, 9f) // Electronic
    }
}

/**
 * Multiplatform contract for hardware/platform audio effects:
 * 5-Band Equalizer (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz) and BassBoost.
 */
expect object PlatformAudioEffectManager {
    val isAvailable: Boolean
    val activePreset: StateFlow<String>
    val bandLevels: StateFlow<List<Float>>
    val loudnessGainMb: StateFlow<Int>
    val spatialAudioStatus: StateFlow<String>
    fun setBandGain(bandIndex: Int, gainDb: Float)
    fun selectPreset(preset: String)
    fun applySoundProfile()
    fun restorePersistedSettings()
    fun setBassBoost(strengthPercent: Int)
    fun setLoudnessGain(gainMb: Int)
    fun setSpatialAudioEnabled(enabled: Boolean)
    fun setEightDAudioEnabled(enabled: Boolean)
}
