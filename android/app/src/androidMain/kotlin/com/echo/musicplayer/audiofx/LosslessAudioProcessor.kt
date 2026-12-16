package com.echo.musicplayer.audiofx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Custom Media3 PCM audio processor for Graphene Zero's Software Lossless Engine:
 * - Accepts both 16-bit integer PCM and 32-bit float PCM input, performing all DSP
 *   processing internally in 64-bit precision and outputting `C.ENCODING_PCM_16BIT`
 *   so Media3's downstream `SilenceSkippingAudioProcessor`, `SonicAudioProcessor`,
 *   and spatial processors never fail with `UnhandledAudioFormatException: encoding=4`.
 * - Passes native 16-bit lossless formats (FLAC / WAV / ALAC / AIFF) through bit-transparently.
 * - On compressed streams when enabled, applies phase-linear TPDF micro-dither plus gentle
 *   upper-harmonic air restoration with click-free wet/dry crossfading and peak limiting.
 */
@UnstableApi
class LosslessAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var isLosslessEnabled: Boolean = false

    @Volatile
    var isNativeLosslessPassthrough: Boolean = false

    private var wetMix: Double = 0.0
    private var wetStep: Double = 0.0007
    private var inputEncoding: Int = C.ENCODING_PCM_16BIT
    private var channels: Int = 2

    // Phase-linear high-shelf air restoration state (~7.2 kHz)
    private var airAlpha: Double = 0.35
    private var prevIn: DoubleArray = DoubleArray(8)
    private var prevOut: DoubleArray = DoubleArray(8)

    // Fast Xorshift PRNG state for zero-allocation TPDF dither
    private var prngState: Int = 0x5A17C93B

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return runCatching {
            val enc = inputAudioFormat.encoding
            val ch = inputAudioFormat.channelCount
            val sr = inputAudioFormat.sampleRate
            if ((enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) ||
                ch !in 1..8 ||
                sr <= 0
            ) {
                AudioFormat.NOT_SET
            } else {
                inputEncoding = enc
                channels = ch
                val srD = sr.toDouble()
                wetStep = 1.0 / (srD * 0.030).coerceAtLeast(64.0)
                val rcAir = 1.0 / (2.0 * PI * AIR_RESTORE_HZ)
                val dt = 1.0 / srD
                airAlpha = rcAir / (rcAir + dt)
                if (prevIn.size < ch) {
                    prevIn = DoubleArray(ch)
                    prevOut = DoubleArray(ch)
                } else {
                    prevIn.fill(0.0)
                    prevOut.fill(0.0)
                }
                AudioFormat(sr, ch, C.ENCODING_PCM_16BIT)
            }
        }.getOrDefault(AudioFormat.NOT_SET)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val sampleCount = if (inputEncoding == C.ENCODING_PCM_FLOAT) {
            remaining / 4
        } else {
            remaining / 2
        }
        if (sampleCount <= 0) return

        val outBytes = sampleCount * 2
        val outputBuffer = runCatching { replaceOutputBuffer(outBytes) }.getOrNull() ?: return

        val enabledNow = isLosslessEnabled
        val passthroughNow = isNativeLosslessPassthrough
        val activeProcessing = enabledNow && !passthroughNow

        // Bit-transparent fast path when already 16-bit PCM and no DSP coloration is active
        if (inputEncoding == C.ENCODING_PCM_16BIT && (!activeProcessing && wetMix <= 0.0001)) {
            wetMix = 0.0
            runCatching {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
            }.onFailure {
                runCatching { outputBuffer.clear(); outputBuffer.flip() }
            }
            return
        }

        try {
            val chCount = channels.coerceIn(1, prevIn.size)
            val targetWet = if (activeProcessing) 1.0 else 0.0
            val wStep = wetStep
            val alpha = airAlpha
            var mix = wetMix
            var ch = 0

            val bytesPerSample = if (inputEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
            while (inputBuffer.remaining() >= bytesPerSample) {
                if (ch == 0) {
                    if (mix < targetWet) {
                        mix = (mix + wStep).coerceAtMost(1.0)
                    } else if (mix > targetWet) {
                        mix = (mix - wStep).coerceAtLeast(0.0)
                    }
                }

                val dry = if (inputEncoding == C.ENCODING_PCM_FLOAT) {
                    inputBuffer.float.toDouble()
                } else {
                    inputBuffer.short.toDouble() * INV_INT16
                }

                val outSample = if (mix <= 0.0001 || passthroughNow) {
                    if (inputEncoding == C.ENCODING_PCM_FLOAT) {
                        dry + (nextTpdfDither() * TPDF_16BIT_LSB)
                    } else {
                        dry
                    }
                } else {
                    // Single-pole high-pass extraction to gently restore upper-air micro-detail
                    val hp = alpha * (prevOut[ch] + dry - prevIn[ch])
                    prevIn[ch] = dry
                    prevOut[ch] = hp

                    // Triangular TPDF dither at 16-bit quantization floor + air restoration
                    val dither = nextTpdfDither() * TPDF_16BIT_LSB
                    val enhanced = dry + (hp * 0.095) + dither
                    val blended = dry + mix * (enhanced - dry)
                    if (blended > 0.992 || blended < -0.992) {
                        tanh(blended * 0.985)
                    } else {
                        blended
                    }
                }

                val pcm16 = (outSample.coerceIn(-1.0, 1.0) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
                outputBuffer.putShort(pcm16)
                ch = (ch + 1) % chCount
            }

            wetMix = mix
            outputBuffer.flip()
        } catch (_: Throwable) {
            runCatching {
                outputBuffer.clear()
                outputBuffer.flip()
            }
        }
    }

    private fun nextTpdfDither(): Double {
        val u1 = nextUniformUnit()
        val u2 = nextUniformUnit()
        return u1 - u2
    }

    private fun nextUniformUnit(): Double {
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        prngState = x
        return ((x ushr 8).toDouble() * INV_24BIT_RANGE)
    }

    override fun onReset() {
        wetMix = 0.0
        prevIn.fill(0.0)
        prevOut.fill(0.0)
    }

    companion object {
        private const val AIR_RESTORE_HZ = 7_200.0
        private const val INV_INT16 = 1.0 / 32768.0
        private const val INV_24BIT_RANGE = 1.0 / 16777216.0
        private const val TPDF_16BIT_LSB = 1.0 / 32768.0
    }
}
