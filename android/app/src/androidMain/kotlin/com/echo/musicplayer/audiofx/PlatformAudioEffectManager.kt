package com.echo.musicplayer.audiofx

import android.content.Context
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformAudioEffectManager {
    private const val KEY_EQ_PRESET = "echo_eq_preset"
    private const val KEY_EQ_BAND_LEVELS = "echo_eq_band_levels"

    private val UI_BAND_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var appContext: Context? = null
    private var currentSessionId: Int = -1
    private var lastKnownSessionId: Int = 0
    private var settingsRestored: Boolean = false
    private var spatialAudioEnabled: Boolean = false
    private var eightDAudioEnabled: Boolean = false

    private val failedEffectsBySession = HashMap<Int, MutableSet<String>>()
    @Volatile
    private var supportedEffectTypesCache: Set<java.util.UUID>? = null

    private fun isEffectSupportedByDevice(typeUuid: java.util.UUID): Boolean {
        val cached = supportedEffectTypesCache ?: runCatching {
            AudioEffect.queryEffects()?.map { it.type }?.toSet()
        }.getOrNull()?.also { supportedEffectTypesCache = it }
        return cached == null || typeUuid in cached
    }

    private fun isSessionEffectFailed(sessionId: Int, effectKey: String): Boolean =
        failedEffectsBySession[sessionId]?.contains(effectKey) == true

    private fun markSessionEffectFailed(sessionId: Int, effectKey: String) {
        if (sessionId > 0) {
            failedEffectsBySession.getOrPut(sessionId) { mutableSetOf() }.add(effectKey)
        }
    }

    private val _activePreset = MutableStateFlow("Electronic")
    actual val activePreset: StateFlow<String> = _activePreset.asStateFlow()

    private val _bandLevels = MutableStateFlow(EchoEqualizerPresets.bandsFor("Electronic"))
    actual val bandLevels: StateFlow<List<Float>> = _bandLevels.asStateFlow()

    private val _loudnessGainMb = MutableStateFlow(0)
    actual val loudnessGainMb: StateFlow<Int> = _loudnessGainMb.asStateFlow()

    private val _spatialAudioStatus = MutableStateFlow("Off")
    actual val spatialAudioStatus: StateFlow<String> = _spatialAudioStatus.asStateFlow()

    private var _isAvailable = false
    actual val isAvailable: Boolean get() = _isAvailable

    actual fun restorePersistedSettings() {
        if (settingsRestored) return
        settingsRestored = true
        loadPersistedEqSettingsLocked()
    }

    fun reloadFromStorage() {
        settingsRestored = true
        loadPersistedEqSettingsLocked()
        if (equalizer != null) {
            applyAllBandsToHardware()
        }
    }

    private fun loadPersistedEqSettingsLocked() {
        try {
            spatialAudioEnabled = PlatformStorage.getString(
                EchoPreferencesManager.KEY_DOLBY_ATMOS_SPATIAL,
                "false"
            ) == "true"
            eightDAudioEnabled = PlatformStorage.getString(
                EchoPreferencesManager.KEY_EIGHT_D_AUDIO,
                "false"
            ) == "true"
            _spatialAudioStatus.value = if (spatialAudioEnabled) {
                "Dolby Atmos Spatial DSP Active"
            } else {
                "Off"
            }
            val savedPreset = PlatformStorage.getString(KEY_EQ_PRESET, "").trim()
            val savedBandsRaw = PlatformStorage.getString(KEY_EQ_BAND_LEVELS, "").trim()
            if (savedPreset.isNotEmpty()) {
                _activePreset.value = savedPreset
            }
            if (savedBandsRaw.isNotEmpty()) {
                val parsed = savedBandsRaw.split(",")
                    .mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
                if (parsed.size == 5) {
                    _bandLevels.value = parsed
                    return
                }
            }
            if (savedPreset.isNotEmpty() && savedPreset != "Custom") {
                _bandLevels.value = EchoEqualizerPresets.bandsFor(savedPreset)
            }
        } catch (_: Throwable) {}
    }

    private fun persistSettings() {
        try {
            PlatformStorage.setString(KEY_EQ_PRESET, _activePreset.value)
            PlatformStorage.setString(
                KEY_EQ_BAND_LEVELS,
                _bandLevels.value.joinToString(",") { it.toString() }
            )
        } catch (_: Throwable) {}
    }

    fun attachAudioSession(audioSessionId: Int, context: Context? = null) {
        if (context != null) {
            appContext = context.applicationContext
        }
        runCatching {
            restorePersistedSettings()
            if (audioSessionId <= 0) {
                _isAvailable = false
                return
            }
            lastKnownSessionId = audioSessionId
            if (currentSessionId == audioSessionId && (equalizer != null || isSessionEffectFailed(audioSessionId, "eq"))) {
                if (equalizer != null) {
                    applyAllBandsToHardware()
                }
                applySpatialAudioToHardware(audioSessionId)
                applyEightDReverbToHardware(audioSessionId)
                return
            }
            release()
            currentSessionId = audioSessionId
            if (!isSessionEffectFailed(audioSessionId, "eq") && isEffectSupportedByDevice(AudioEffect.EFFECT_TYPE_EQUALIZER)) {
                val createdEq: Equalizer? = runCatching {
                    Equalizer(0, audioSessionId).apply { enabled = true }
                }.getOrNull()
                if (createdEq == null) {
                    markSessionEffectFailed(audioSessionId, "eq")
                } else {
                    equalizer = createdEq
                }
            } else {
                markSessionEffectFailed(audioSessionId, "eq")
            }

            if (equalizer == null) {
                _isAvailable = false
            } else {
                _isAvailable = true
                applyAllBandsToHardware()
            }

            if (!isSessionEffectFailed(audioSessionId, "bass") && isEffectSupportedByDevice(AudioEffect.EFFECT_TYPE_BASS_BOOST)) {
                val createdBb = runCatching {
                    BassBoost(0, audioSessionId).apply { enabled = true }
                }.getOrNull()
                if (createdBb == null) {
                    markSessionEffectFailed(audioSessionId, "bass")
                } else {
                    bassBoost = createdBb
                    applyBassBoostFromBands(_bandLevels.value)
                }
            }

            if (!isSessionEffectFailed(audioSessionId, "loudness") && isEffectSupportedByDevice(AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER)) {
                val createdLe = runCatching {
                    LoudnessEnhancer(audioSessionId).apply {
                        val losslessOn = EchoPreferencesManager.instance.losslessAudioEnabled.value
                        val gain = if (losslessOn) 0 else _loudnessGainMb.value
                        setTargetGain(gain)
                        enabled = !losslessOn && gain > 0
                    }
                }.getOrNull()
                if (createdLe == null) {
                    markSessionEffectFailed(audioSessionId, "loudness")
                } else {
                    loudnessEnhancer = createdLe
                }
            }

            applySpatialAudioToHardware(audioSessionId)
            applyEightDReverbToHardware(audioSessionId)
        }.onFailure {
            _isAvailable = false
        }
    }

    actual fun setBandGain(bandIndex: Int, gainDb: Float) {
        restorePersistedSettings()
        val current = _bandLevels.value.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = gainDb.coerceIn(-12f, 12f)
            _bandLevels.value = current
            _activePreset.value = "Custom"
        }
        if (equalizer == null) {
            attachAudioSession(lastKnownSessionId)
        } else {
            applyAllBandsToHardware()
        }
    }

    actual fun selectPreset(preset: String) {
        restorePersistedSettings()
        _activePreset.value = preset
        _bandLevels.value = EchoEqualizerPresets.bandsFor(preset)
        if (equalizer == null) {
            attachAudioSession(lastKnownSessionId)
        } else {
            applyAllBandsToHardware()
        }
    }

    actual fun applySoundProfile() {
        restorePersistedSettings()
        persistSettings()
        if (equalizer == null) {
            attachAudioSession(lastKnownSessionId)
        } else {
            applyAllBandsToHardware()
        }
    }

    private fun applyAllBandsToHardware() {
        val eq = equalizer ?: return
        try {
            if (!eq.enabled) eq.enabled = true
            val numBands = eq.numberOfBands.toInt()
            if (numBands <= 0) return
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val levels = _bandLevels.value

            for (band in 0 until numBands) {
                val centerHz = try {
                    (eq.getCenterFreq(band.toShort()) / 1000f).coerceAtLeast(20f)
                } catch (_: Throwable) {
                    UI_BAND_FREQUENCIES_HZ.getOrElse(band.coerceIn(0, UI_BAND_FREQUENCIES_HZ.lastIndex)) { 1000f }
                }
                val interpolatedDb = interpolateUiCurveDb(centerHz, levels)
                val fraction = ((interpolatedDb + 12f) / 24f).coerceIn(0f, 1f)
                val targetMb = (minMb + fraction * (maxMb - minMb)).roundToInt()
                    .coerceIn(minMb, maxMb)
                    .toShort()
                eq.setBandLevel(band.toShort(), targetMb)
            }
            applyBassBoostFromBands(levels)
        } catch (_: Throwable) {}
    }

    /**
     * Log-frequency piecewise linear interpolation from ECHO's 5 UI bands
     * (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz) onto arbitrary device equalizer band center frequencies.
     */
    private fun interpolateUiCurveDb(freqHz: Float, levels: List<Float>): Float {
        if (levels.size < 5) return 0f
        if (freqHz <= UI_BAND_FREQUENCIES_HZ[0]) return levels[0]
        val lastIdx = UI_BAND_FREQUENCIES_HZ.lastIndex
        if (freqHz >= UI_BAND_FREQUENCIES_HZ[lastIdx]) return levels[lastIdx]
        val logTarget = ln(freqHz)
        for (i in 0 until lastIdx) {
            val f0 = UI_BAND_FREQUENCIES_HZ[i]
            val f1 = UI_BAND_FREQUENCIES_HZ[i + 1]
            if (freqHz in f0..f1) {
                val t = (logTarget - ln(f0)) / (ln(f1) - ln(f0))
                return levels[i] + t * (levels[i + 1] - levels[i])
            }
        }
        return levels[0]
    }

    private fun applyBassBoostFromBands(levels: List<Float>) {
        if (levels.size < 2) return
        try {
            val bb = bassBoost ?: return
            if (!bb.strengthSupported) return
            val bassDb = (levels[0] * 0.65f + levels[1] * 0.35f)
            val strength = ((bassDb + 12f) / 24f * 800f).roundToInt().coerceIn(0, 1000).toShort()
            bb.setStrength(strength)
        } catch (_: Throwable) {}
    }

    actual fun setBassBoost(strengthPercent: Int) {
        try {
            val strength = (strengthPercent * 10).coerceIn(0, 1000).toShort()
            bassBoost?.setStrength(strength)
        } catch (_: Throwable) {}
    }

    actual fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        _loudnessGainMb.value = clamped
        val losslessOn = EchoPreferencesManager.instance.losslessAudioEnabled.value
        val effectiveGain = if (losslessOn) 0 else clamped
        val le = loudnessEnhancer
        if (le == null) {
            if (effectiveGain > 0 && currentSessionId > 0 &&
                !isSessionEffectFailed(currentSessionId, "loudness") &&
                isEffectSupportedByDevice(AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER)
            ) {
                try {
                    loudnessEnhancer = LoudnessEnhancer(currentSessionId).apply {
                        setTargetGain(effectiveGain)
                        enabled = true
                    }
                } catch (_: Throwable) {
                    markSessionEffectFailed(currentSessionId, "loudness")
                }
            }
            return
        }
        try {
            le.setTargetGain(effectiveGain)
            le.enabled = effectiveGain > 0
        } catch (_: Throwable) {}
    }

    fun setLosslessCompressionBypass(bypass: Boolean) {
        val le = loudnessEnhancer
        val effectiveGain = if (bypass) 0 else _loudnessGainMb.value
        if (le != null) {
            runCatching {
                le.setTargetGain(effectiveGain)
                le.enabled = effectiveGain > 0
            }
        } else if (!bypass && effectiveGain > 0) {
            setLoudnessGain(effectiveGain)
        }
    }

    actual fun setSpatialAudioEnabled(enabled: Boolean) {
        spatialAudioEnabled = enabled
        val sessionId = currentSessionId.takeIf { it >= 0 } ?: lastKnownSessionId
        applySpatialAudioToHardware(sessionId)
    }

    actual fun setEightDAudioEnabled(enabled: Boolean) {
        eightDAudioEnabled = enabled
        val sessionId = currentSessionId.takeIf { it >= 0 } ?: lastKnownSessionId
        applyEightDReverbToHardware(sessionId)
    }

    private fun applySpatialAudioToHardware(sessionId: Int) {
        _spatialAudioStatus.value = if (spatialAudioEnabled) {
            "Dolby Atmos Spatial DSP Active"
        } else {
            "Off"
        }
    }

    private fun applyEightDReverbToHardware(sessionId: Int) {
        // 8D Audio orbits & stereo ambience run cleanly via EightDAudioProcessor in Media3 AudioSink.
    }

    fun release() {
        try {
            equalizer?.release()
            bassBoost?.release()
            loudnessEnhancer?.release()
        } catch (_: Throwable) {}
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        currentSessionId = -1
    }
}
