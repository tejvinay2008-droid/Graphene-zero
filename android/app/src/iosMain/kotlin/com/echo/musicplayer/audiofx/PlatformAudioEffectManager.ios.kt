package com.echo.musicplayer.audiofx

import com.echo.musicplayer.platform.PlatformStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional native iOS DSP bridge (e.g., future `AVAudioEngine` / `AVAudioUnitEQ` pipeline).
 * Note: `IosAudioEngine` currently uses `AVPlayer` for remote HTTP/HLS + local playback,
 * so hardware EQ/BassBoost/8D remain unavailable until an `AVAudioEngine` PCM tap is wired.
 */
interface IosAudioEffectBridge {
    val isHardwareDspSupported: Boolean
    fun applyAudioEffects(
        band0Db: Float,
        band1Db: Float,
        band2Db: Float,
        band3Db: Float,
        band4Db: Float,
        bassBoostPercent: Int,
        loudnessGainMb: Int,
        spatialEnabled: Boolean,
        eightDEnabled: Boolean
    )
}

actual object PlatformAudioEffectManager {
    private const val KEY_PRESET = "ios_eq_preset"
    private const val KEY_BANDS = "ios_eq_bands_csv"
    private const val KEY_BASS = "ios_eq_bass_percent"
    private const val KEY_LOUDNESS = "ios_eq_loudness_mb"
    private const val KEY_SPATIAL = "ios_eq_spatial"
    private const val KEY_EIGHT_D = "ios_eq_eight_d"

    private var nativeBridge: IosAudioEffectBridge? = null
    private var lastBassBoostPercent: Int = 0
    private var lastSpatialEnabled: Boolean = false
    private var lastEightDEnabled: Boolean = false

    private val _activePreset = MutableStateFlow("Electronic")
    actual val activePreset: StateFlow<String> = _activePreset.asStateFlow()

    private val _bandLevels = MutableStateFlow(EchoEqualizerPresets.bandsFor("Electronic"))
    actual val bandLevels: StateFlow<List<Float>> = _bandLevels.asStateFlow()

    private val _loudnessGainMb = MutableStateFlow(0)
    actual val loudnessGainMb: StateFlow<Int> = _loudnessGainMb.asStateFlow()

    private val _spatialAudioStatus = MutableStateFlow("Off (iOS AVPlayer DSP unavailable)")
    actual val spatialAudioStatus: StateFlow<String> = _spatialAudioStatus.asStateFlow()

    /**
     * Explicit capability flag: false until `IosAudioEngine` attaches an `AVAudioEngine` +
     * `AVAudioUnitEQ` PCM graph (`isHardwareDspSupported == true`). Presets and sliders still persist cleanly.
     */
    actual val isAvailable: Boolean
        get() = nativeBridge?.isHardwareDspSupported == true

    fun attachBridge(bridge: IosAudioEffectBridge?) {
        nativeBridge = bridge
        restorePersistedSettings()
        applySoundProfile()
    }

    actual fun setBandGain(bandIndex: Int, gainDb: Float) {
        val current = _bandLevels.value.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = gainDb.coerceIn(-12f, 12f)
            _bandLevels.value = current
            _activePreset.value = "Custom"
            PlatformStorage.setString(KEY_PRESET, "Custom")
            PlatformStorage.setString(KEY_BANDS, current.joinToString(","))
            applySoundProfile()
        }
    }

    actual fun selectPreset(preset: String) {
        val bands = EchoEqualizerPresets.bandsFor(preset)
        _activePreset.value = preset
        _bandLevels.value = bands
        PlatformStorage.setString(KEY_PRESET, preset)
        PlatformStorage.setString(KEY_BANDS, bands.joinToString(","))
        applySoundProfile()
    }

    actual fun applySoundProfile() {
        val bands = _bandLevels.value
        nativeBridge?.applyAudioEffects(
            band0Db = bands.getOrElse(0) { 0f },
            band1Db = bands.getOrElse(1) { 0f },
            band2Db = bands.getOrElse(2) { 0f },
            band3Db = bands.getOrElse(3) { 0f },
            band4Db = bands.getOrElse(4) { 0f },
            bassBoostPercent = lastBassBoostPercent,
            loudnessGainMb = _loudnessGainMb.value,
            spatialEnabled = lastSpatialEnabled,
            eightDEnabled = lastEightDEnabled
        )
    }

    actual fun restorePersistedSettings() {
        val savedPreset = PlatformStorage.getString(KEY_PRESET, "Electronic")
        _activePreset.value = savedPreset
        val savedBandsRaw = PlatformStorage.getString(KEY_BANDS, "")
        val parsedBands = savedBandsRaw.split(",")
            .mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
        _bandLevels.value = if (parsedBands.size == 5) {
            parsedBands
        } else {
            EchoEqualizerPresets.bandsFor(savedPreset)
        }
        lastBassBoostPercent = PlatformStorage.getString(KEY_BASS, "0").toIntOrNull()?.coerceIn(0, 100) ?: 0
        _loudnessGainMb.value = PlatformStorage.getString(KEY_LOUDNESS, "0").toIntOrNull()?.coerceIn(0, 1500) ?: 0
        lastSpatialEnabled = PlatformStorage.getString(KEY_SPATIAL, "false") == "true"
        lastEightDEnabled = PlatformStorage.getString(KEY_EIGHT_D, "false") == "true"
        updateSpatialStatusText()
    }

    actual fun setBassBoost(strengthPercent: Int) {
        lastBassBoostPercent = strengthPercent.coerceIn(0, 100)
        PlatformStorage.setString(KEY_BASS, lastBassBoostPercent.toString())
        applySoundProfile()
    }

    actual fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        _loudnessGainMb.value = clamped
        PlatformStorage.setString(KEY_LOUDNESS, clamped.toString())
        applySoundProfile()
    }

    actual fun setSpatialAudioEnabled(enabled: Boolean) {
        lastSpatialEnabled = enabled
        PlatformStorage.setString(KEY_SPATIAL, enabled.toString())
        updateSpatialStatusText()
        applySoundProfile()
    }

    actual fun setEightDAudioEnabled(enabled: Boolean) {
        lastEightDEnabled = enabled
        PlatformStorage.setString(KEY_EIGHT_D, enabled.toString())
        applySoundProfile()
    }

    private fun updateSpatialStatusText() {
        _spatialAudioStatus.value = when {
            nativeBridge?.isHardwareDspSupported == true && lastSpatialEnabled -> "iOS Spatial Engine Active"
            nativeBridge?.isHardwareDspSupported == true -> "Off"
            lastSpatialEnabled -> "Saved (AVAudioEngine DSP pending)"
            else -> "Off (iOS AVPlayer DSP unavailable)"
        }
    }
}
