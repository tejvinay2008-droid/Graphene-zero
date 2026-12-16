package com.echo.musicplayer.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Custom Media3 PCM audio processor delivering smooth 8D head-orbit panning
 * with dynamic interaural time/level depth (ITD/ILD), gentle far-ear head-shadowing,
 * dual stereo ambience reflections, and click-free live enable/disable ramping.
 */
@UnstableApi
class EightDAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var isEightDEnabled: Boolean = false

    private var phaseRadians: Double = 0.0
    private var phaseStepRadians: Double = 0.0
    private var wetMix: Double = 0.0
    private var wetStep: Double = 0.0006

    // Delay ring buffer (~24ms covers ITD + dual stereo ambience taps)
    private var delayLeft: FloatArray = FloatArray(0)
    private var delayRight: FloatArray = FloatArray(0)
    private var delayIndex: Int = 0
    private var maxItdSamples: Int = 12
    private var tapAmbienceShort: Int = 520
    private var tapAmbienceLong: Int = 880

    // Gentle low-pass state for realistic head-shadow coloration on the recessed ear
    private var shadowStateL: Double = 0.0
    private var shadowStateR: Double = 0.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return runCatching {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
                inputAudioFormat.channelCount != 2 ||
                inputAudioFormat.sampleRate <= 0
            ) {
                AudioFormat.NOT_SET
            } else {
                val sr = inputAudioFormat.sampleRate.toDouble()
                phaseStepRadians = (TWO_PI * ORBIT_FREQUENCY_HZ) / sr
                wetStep = 1.0 / (sr * 0.035).coerceAtLeast(64.0)
                maxItdSamples = ((sr * MAX_ITD_MS) / 1000.0).roundToInt().coerceIn(4, 32)
                tapAmbienceShort = ((sr * AMBIENCE_SHORT_MS) / 1000.0).roundToInt().coerceAtLeast(24)
                tapAmbienceLong = ((sr * AMBIENCE_LONG_MS) / 1000.0).roundToInt().coerceAtLeast(tapAmbienceShort + 16)
                val ringLen = (tapAmbienceLong + maxItdSamples + 8).coerceAtLeast(64)
                delayLeft = FloatArray(ringLen)
                delayRight = FloatArray(ringLen)
                delayIndex = 0
                shadowStateL = 0.0
                shadowStateR = 0.0
                inputAudioFormat
            }
        }.getOrDefault(AudioFormat.NOT_SET)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val outputBuffer = runCatching { replaceOutputBuffer(remaining) }.getOrNull() ?: return
        val localDelayL = delayLeft
        val localDelayR = delayRight
        val enabledNow = isEightDEnabled
        if ((!enabledNow && wetMix <= 0.0001) || localDelayL.isEmpty() || localDelayL.size != localDelayR.size) {
            if (!enabledNow) wetMix = 0.0
            runCatching {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
            }.onFailure {
                runCatching { outputBuffer.clear(); outputBuffer.flip() }
            }
            return
        }

        try {
            val step = phaseStepRadians
            val dLen = localDelayL.size
            val itdMax = maxItdSamples
            val shortOff = tapAmbienceShort.coerceIn(1, dLen - 1)
            val longOff = tapAmbienceLong.coerceIn(1, dLen - 1)
            val targetWet = if (enabledNow) 1.0 else 0.0
            val wStep = wetStep

            var phase = phaseRadians
            var mix = wetMix
            var dIdx = delayIndex.coerceIn(0, dLen - 1)
            var sL = shadowStateL
            var sR = shadowStateR

            while (inputBuffer.remaining() >= 4) {
                if (mix < targetWet) {
                    mix = (mix + wStep).coerceAtMost(1.0)
                } else if (mix > targetWet) {
                    mix = (mix - wStep).coerceAtLeast(0.0)
                }

                val dryL = inputBuffer.short.toDouble() / 32768.0
                val dryR = inputBuffer.short.toDouble() / 32768.0

                localDelayL[dIdx] = dryL.toFloat()
                localDelayR[dIdx] = dryR.toFloat()

                // Continuous pan in [-1.0, +1.0]: -1 = hard Left, +1 = hard Right
                val pan = sin(phase)
                val theta = ((pan + 1.0) * 0.5) * (PI * 0.5)

                // Constant-power ILD orbit gain + front/back elevation modulation via cos(phase)
                val depthScale = 0.90 + 0.12 * cos(phase)
                val leftGain = (0.26 + 0.82 * cos(theta)) * depthScale
                val rightGain = (0.26 + 0.82 * sin(theta)) * depthScale

                // Dynamic Interaural Time Delay (ITD): far ear lags by up to ~0.35ms
                val delaySamplesL = ((pan.coerceAtLeast(0.0)) * itdMax).roundToInt().coerceIn(0, itdMax)
                val delaySamplesR = (((-pan).coerceAtLeast(0.0)) * itdMax).roundToInt().coerceIn(0, itdMax)

                val itdL = localDelayL[(dIdx + dLen - delaySamplesL) % dLen].toDouble()
                val itdR = localDelayR[(dIdx + dLen - delaySamplesR) % dLen].toDouble()

                // Subtle head-shadow low-pass coloration when pan shifts to opposite ear
                sL += 0.22 * (itdL - sL)
                sR += 0.22 * (itdR - sR)
                val farBlendL = pan.coerceAtLeast(0.0) * 0.45
                val farBlendR = (-pan).coerceAtLeast(0.0) * 0.45
                val binauralL = itdL * (1.0 - farBlendL) + sL * farBlendL
                val binauralR = itdR * (1.0 - farBlendR) + sR * farBlendR

                // Dual stereo ambience room taps (cross-fed for wrap-around spaciousness)
                val ambL = localDelayR[(dIdx + dLen - shortOff) % dLen].toDouble() * 0.12 +
                    localDelayL[(dIdx + dLen - longOff) % dLen].toDouble() * 0.08
                val ambR = localDelayL[(dIdx + dLen - shortOff) % dLen].toDouble() * 0.12 +
                    localDelayR[(dIdx + dLen - longOff) % dLen].toDouble() * 0.08

                val wetL = tanh((binauralL * leftGain + dryR * 0.11 + ambL) * 0.95)
                val wetR = tanh((binauralR * rightGain + dryL * 0.11 + ambR) * 0.95)

                val outL = dryL + mix * (wetL - dryL)
                val outR = dryR + mix * (wetR - dryR)

                outputBuffer.putShort((outL * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
                outputBuffer.putShort((outR * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())

                dIdx = (dIdx + 1) % dLen
                phase += step
                if (phase >= TWO_PI) {
                    phase -= TWO_PI
                }
            }

            while (inputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }

            phaseRadians = phase
            wetMix = mix
            delayIndex = dIdx
            shadowStateL = sL
            shadowStateR = sR
            outputBuffer.flip()
        } catch (_: Throwable) {
            outputBuffer.clear()
            while (inputBuffer.hasRemaining() && outputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }
            outputBuffer.flip()
        }
    }

    override fun onFlush() {
        phaseRadians = 0.0
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        shadowStateL = 0.0
        shadowStateR = 0.0
        wetMix = if (isEightDEnabled) 1.0 else 0.0
    }

    override fun onReset() {
        phaseRadians = 0.0
        phaseStepRadians = 0.0
        delayLeft = FloatArray(0)
        delayRight = FloatArray(0)
        delayIndex = 0
        shadowStateL = 0.0
        shadowStateR = 0.0
        wetMix = 0.0
    }

    private companion object {
        const val ORBIT_FREQUENCY_HZ = 0.15
        const val MAX_ITD_MS = 0.35
        const val AMBIENCE_SHORT_MS = 14.0
        const val AMBIENCE_LONG_MS = 23.0
        const val TWO_PI = 2.0 * PI
    }
}
