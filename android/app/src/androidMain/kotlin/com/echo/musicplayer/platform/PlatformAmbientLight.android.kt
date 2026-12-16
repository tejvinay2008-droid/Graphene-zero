package com.echo.musicplayer.platform

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.echo.musicplayer.music.playback.GraphenePlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

internal object ActiveVideoTextureSampler {
    @Volatile
    private var textureViewRef: WeakReference<TextureView>? = null

    fun attach(view: TextureView?) {
        textureViewRef = if (view != null) WeakReference(view) else null
    }

    fun detach(view: TextureView?) {
        val current = textureViewRef?.get()
        if (current === view || view == null) {
            textureViewRef = null
        }
    }

    fun currentTextureView(): TextureView? = textureViewRef?.get()
}

actual suspend fun extractAmbientPaletteFromBitmap(bitmap: ImageBitmap): AmbientSampledPalette? {
    return withContext(Dispatchers.Default) {
        runCatching {
            val androidBmp = bitmap.asAndroidBitmap()
            if (androidBmp.isRecycled || androidBmp.width <= 0 || androidBmp.height <= 0) {
                return@runCatching null
            }
            samplePaletteFromAndroidBitmap(androidBmp)
        }.getOrNull()
    }
}

@Composable
actual fun rememberVideoAmbientSample(enabled: Boolean): State<VideoAmbientSample> {
    val sampleState = remember { mutableStateOf(VideoAmbientSample()) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            sampleState.value = VideoAmbientSample()
            return@LaunchedEffect
        }
        while (isActive) {
            val hasVideo = GraphenePlaybackService.hasActiveVideo.value
            val tv = ActiveVideoTextureSampler.currentTextureView()
            if (hasVideo && tv != null && tv.isAttachedToWindow && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                val frame = runCatching {
                    // Ultra-small 24x14 GPU readback (~336 pixels) keeps rendering completely lock-free & smooth
                    tv.getBitmap(24, 14)
                }.getOrNull()
                if (frame != null) {
                    val palette = withContext(Dispatchers.Default) {
                        runCatching { samplePaletteFromAndroidBitmap(frame) }.getOrNull()
                    }
                    sampleState.value = VideoAmbientSample(
                        frameBitmap = frame.asImageBitmap(),
                        palette = palette
                    )
                }
            }
            delay(420L)
        }
    }

    return sampleState
}

internal fun samplePaletteFromAndroidBitmap(bitmap: Bitmap): AmbientSampledPalette? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null

    // Downsample onto an integer step grid (max 24x24 points) to stay sub-millisecond
    val cols = minOf(w, 24)
    val rows = minOf(h, 24)
    val midX = w * 0.5f
    val midY = h * 0.5f

    val accum = Array(5) { FloatArray(4) } // rSum, gSum, bSum, weightSum (0..3 = quadrants, 4 = global)
    val hsv = FloatArray(3)

    for (ry in 0 until rows) {
        val py = ((ry + 0.5f) / rows * h).toInt().coerceIn(0, h - 1)
        for (rx in 0 until cols) {
            val px = ((rx + 0.5f) / cols * w).toInt().coerceIn(0, w - 1)
            val pixel = bitmap.getPixel(px, py)
            val alpha = android.graphics.Color.alpha(pixel)
            if (alpha < 40) continue

            val r = android.graphics.Color.red(pixel) / 255f
            val g = android.graphics.Color.green(pixel) / 255f
            val b = android.graphics.Color.blue(pixel) / 255f
            android.graphics.Color.RGBToHSV(
                (r * 255f).toInt(),
                (g * 255f).toInt(),
                (b * 255f).toInt(),
                hsv
            )
            val sat = hsv[1]
            val value = hsv[2]
            // Prioritize saturated pixels + outer media perimeter edges for accurate edge bleed
            val isEdgePixel = px < w * 0.22f || px > w * 0.78f || py < h * 0.22f || py > h * 0.78f
            val edgeBoost = if (isEdgePixel) 1.45f else 1.0f
            val weight = (0.25f + sat * sat * 2.4f + (if (value in 0.14f..0.92f) 0.45f else 0.05f)) * edgeBoost

            val quadIdx = when {
                px < midX && py < midY -> 0
                px >= midX && py < midY -> 1
                px < midX && py >= midY -> 2
                else -> 3
            }

            accum[quadIdx][0] += r * weight
            accum[quadIdx][1] += g * weight
            accum[quadIdx][2] += b * weight
            accum[quadIdx][3] += weight

            accum[4][0] += r * weight
            accum[4][1] += g * weight
            accum[4][2] += b * weight
            accum[4][3] += weight
        }
    }

    fun resolveColor(acc: FloatArray, fallback: Color): Color {
        val wSum = acc[3]
        if (wSum <= 0.001f) return fallback
        val r = (acc[0] / wSum).coerceIn(0f, 1f)
        val g = (acc[1] / wSum).coerceIn(0f, 1f)
        val b = (acc[2] / wSum).coerceIn(0f, 1f)
        val outHsv = FloatArray(3)
        android.graphics.Color.RGBToHSV(
            (r * 255f).toInt(),
            (g * 255f).toInt(),
            (b * 255f).toInt(),
            outHsv
        )
        // Boost saturation and luminance floors so the ambient halo blooms vividly in Audio & Video modes
        if (outHsv[1] > 0.05f) {
            outHsv[1] = (outHsv[1] * 1.32f).coerceIn(0.42f, 0.96f)
        } else {
            outHsv[1] = outHsv[1].coerceAtLeast(0.14f)
        }
        outHsv[2] = (outHsv[2] * 1.15f).coerceIn(0.44f, 0.90f)
        return Color(android.graphics.Color.HSVToColor(outHsv))
    }

    val dominant = resolveColor(accum[4], Color(0xFF4A3D45))
    return AmbientSampledPalette(
        topLeft = resolveColor(accum[0], dominant),
        topRight = resolveColor(accum[1], dominant),
        bottomLeft = resolveColor(accum[2], dominant),
        bottomRight = resolveColor(accum[3], dominant),
        dominant = dominant
    )
}
