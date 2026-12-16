package com.echo.musicplayer.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Custom Media3 PCM spatializer delivering a cinema-like Dolby Atmos surround soundstage
 * purely in software DSP (no system AudioEffect dependencies):
 * - Mid-Side (M/S) stereo width expansion with subtle cross-decorrelated room reflections
 * - Smooth psychoacoustic bass warmth low-shelf (~115 Hz)
 * - Crisp upper-air presence high-shelf (~5.8 kHz)
 * - Gentle soft-knee loudness enhancement + peak-safe soft limiting
 * - Click-free ~35 ms wet/dry crossfade on live toggles
 */
@UnstableApi
class AtmosSpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var isAtmosEnabled: Boolean = false

    private var wetMix: Double = 0.0
    private var wetStep: Double = 0.0006

    // Low-shelf (~115 Hz) and high-pass (~5.8 kHz) single-pole IIR states per channel
    private var lpAlpha: Double = 0.015
    private var hpAlpha: Double = 0.45
    private var lpL: Double = 0.0
    private var lpR: Double = 0.0
    private var airPrevInL: Double = 0.0
    private var airPrevOutL: Double = 0.0
    private var airPrevInR: Double = 0.0
    private var airPrevOutR: Double = 0.0

    // Short decorrelated side reflections (~11 ms & ~17 ms) for spacious height/surround feel
    private var roomBufL: FloatArray = FloatArray(0)
    private var roomBufR: FloatArray = FloatArray(0)
    private var roomIdx: Int = 0
    private var tapOffsetShort: Int = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return runCatching {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
                inputAudioFormat.channelCount != 2 ||
                inputAudioFormat.sampleRate <= 0
            ) {
                AudioFormat.NOT_SET
            } else {
                val sr = inputAudioFormat.sampleRate.toDouble()
                wetStep = 1.0 / (sr * 0.035).coerceAtLeast(64.0)
                lpAlpha = 1.0 - exp(-2.0 * PI * BASS_SHELF_HZ / sr)
                // Discrete high-pass alpha: dt = 1/sr, RC = 1/(2*pi*fc)
                val rcAir = 1.0 / (2.0 * PI * AIR_PRESENCE_HZ)
                val dt = 1.0 / sr
                hpAlpha = rcAir / (rcAir + dt)

                val longDelaySamples = ((sr * ROOM_DELAY_LONG_MS) / 1000.0).roundToInt().coerceAtLeast(32)
                tapOffsetShort = ((sr * ROOM_DELAY_SHORT_MS) / 1000.0).roundToInt().coerceIn(8, longDelaySamples - 1)
                roomBufL = FloatArray(longDelaySamples)
                roomBufR = FloatArray(longDelaySamples)
                roomIdx = 0
                lpL = 0.0
                lpR = 0.0
                airPrevInL = 0.0
                airPrevOutL = 0.0
                airPrevInR = 0.0
                airPrevOutR = 0.0
                inputAudioFormat
            }
        }.getOrDefault(AudioFormat.NOT_SET)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val outputBuffer = runCatching { replaceOutputBuffer(remaining) }.getOrNull() ?: return
        val enabledNow = isAtmosEnabled
        if (!enabledNow && wetMix <= 0.0001) {
            wetMix = 0.0
            runCatching {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
            }.onFailure {
                runCatching { outputBuffer.clear(); outputBuffer.flip() }
            }
            return
        }

        val bufL = roomBufL
        val bufR = roomBufR
        if (bufL.isEmpty() || bufL.size != bufR.size) {
            runCatching {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
            }
            return
        }

        try {
            val dLen = bufL.size
            val shortOff = tapOffsetShort.coerceIn(1, dLen - 1)
            val targetWet = if (enabledNow) 1.0 else 0.0
            val wStep = wetStep
            var mix = wetMix
            var idx = roomIdx.coerceIn(0, dLen - 1)

            while (inputBuffer.remaining() >= 4) {
                if (mix < targetWet) {
                    mix = (mix + wStep).coerceAtMost(1.0)
                } else if (mix > targetWet) {
                    mix = (mix - wStep).coerceAtLeast(0.0)
                }

                val dryL = inputBuffer.short.toDouble() / 32768.0
                val dryR = inputBuffer.short.toDouble() / 32768.0

                // Low-shelf bass warmth (~115 Hz)
                lpL += lpAlpha * (dryL - lpL)
                lpR += lpAlpha * (dryR - lpR)
                val warmL = dryL + lpL * 0.24
                val warmR = dryR + lpR * 0.24

                // Upper-air presence shelf (~5.8 kHz)
                val airL = hpAlpha * (airPrevOutL + warmL - airPrevInL)
                airPrevInL = warmL
                airPrevOutL = airL
                val airR = hpAlpha * (airPrevOutR + warmR - airPrevInR)
                airPrevInR = warmR
                airPrevOutR = airR

                val tonedL = warmL + airL * 0.16
                val tonedR = warmR + airR * 0.16

                // Mid-Side spatial matrix + subtle room early reflections
                val mid = 0.5 * (tonedL + tonedR)
                val side = 0.5 * (tonedL - tonedR)

                val longR = bufR[idx].toDouble()
                val longL = bufL[idx].toDouble()
                val shortIdx = (idx + dLen - shortOff) % dLen
                val shortSide = 0.5 * (bufL[shortIdx].toDouble() - bufR[shortIdx].toDouble())

                bufL[idx] = dryL.toFloat()
                bufR[idx] = dryR.toFloat()
                idx = (idx + 1) % dLen

                // Expand surround side energy while preserving firm centered vocal clarity
                val expandedSide = side * 1.46 + (longR - longL) * 0.09 + shortSide * 0.07
                val spatialL = mid * 1.03 + expandedSide
                val spatialR = mid * 1.03 - expandedSide

                // Gentle soft-knee loudness fullness & limiter against digital clipping
                val wetL = tanh(spatialL * 1.12) * 0.96
                val wetR = tanh(spatialR * 1.12) * 0.96

                val outL = dryL + mix * (wetL - dryL)
                val outR = dryR + mix * (wetR - dryR)

                outputBuffer.putShort((outL * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
                outputBuffer.putShort((outR * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort())
            }

            while (inputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }

            wetMix = mix
            roomIdx = idx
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
        lpL = 0.0
        lpR = 0.0
        airPrevInL = 0.0
        airPrevOutL = 0.0
        airPrevInR = 0.0
        airPrevOutR = 0.0
        roomBufL.fill(0f)
        roomBufR.fill(0f)
        roomIdx = 0
        wetMix = if (isAtmosEnabled) 1.0 else 0.0
    }

    override fun onReset() {
        onFlush()
        roomBufL = FloatArray(0)
        roomBufR = FloatArray(0)
        tapOffsetShort = 0
        wetMix = 0.0
    }

    private companion object {
        const val BASS_SHELF_HZ = 115.0
        const val AIR_PRESENCE_HZ = 5800.0
        const val ROOM_DELAY_SHORT_MS = 11.0
        const val ROOM_DELAY_LONG_MS = 17.5
    }
}
