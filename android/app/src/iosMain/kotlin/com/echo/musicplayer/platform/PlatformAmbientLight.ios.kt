package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual suspend fun extractAmbientPaletteFromBitmap(bitmap: ImageBitmap): AmbientSampledPalette? =
    withContext(Dispatchers.Default) {
        runCatching {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return@runCatching null

            val pixelMap = bitmap.toPixelMap()
            val cols = minOf(w, 24)
            val rows = minOf(h, 24)
            val midX = w * 0.5f
            val midY = h * 0.5f
            val accum = Array(5) { FloatArray(4) } // rSum, gSum, bSum, weightSum

            for (ry in 0 until rows) {
                val py = ((ry + 0.5f) / rows * h).toInt().coerceIn(0, h - 1)
                val isTop = py < midY
                for (rx in 0 until cols) {
                    val px = ((rx + 0.5f) / cols * w).toInt().coerceIn(0, w - 1)
                    val isLeft = px < midX
                    val c = pixelMap[px, py]
                    if (c.alpha < 0.15f) continue

                    val maxC = maxOf(c.red, c.green, c.blue)
                    val minC = minOf(c.red, c.green, c.blue)
                    val sat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f
                    val valB = maxC
                    if (valB < 0.08f) continue

                    val weight = (0.35f + sat * 1.45f) * (0.4f + valB * 0.6f)
                    val q = when {
                        isTop && isLeft -> 0
                        isTop && !isLeft -> 1
                        !isTop && isLeft -> 2
                        else -> 3
                    }
                    accum[q][0] += c.red * weight
                    accum[q][1] += c.green * weight
                    accum[q][2] += c.blue * weight
                    accum[q][3] += weight

                    accum[4][0] += c.red * weight
                    accum[4][1] += c.green * weight
                    accum[4][2] += c.blue * weight
                    accum[4][3] += weight
                }
            }

            fun colorFromBucket(bucket: FloatArray, fallback: Color): Color {
                val totalW = bucket[3]
                if (totalW <= 0.001f) return fallback
                return Color(
                    red = (bucket[0] / totalW).coerceIn(0f, 1f),
                    green = (bucket[1] / totalW).coerceIn(0f, 1f),
                    blue = (bucket[2] / totalW).coerceIn(0f, 1f),
                    alpha = 1f
                )
            }

            val defaultGlow = Color(0xFF4A3D44)
            val dominant = colorFromBucket(accum[4], defaultGlow)
            AmbientSampledPalette(
                topLeft = colorFromBucket(accum[0], dominant),
                topRight = colorFromBucket(accum[1], dominant),
                bottomLeft = colorFromBucket(accum[2], dominant),
                bottomRight = colorFromBucket(accum[3], dominant),
                dominant = dominant
            )
        }.getOrNull()
    }

@Composable
actual fun rememberVideoAmbientSample(enabled: Boolean): State<VideoAmbientSample> {
    return remember { mutableStateOf(VideoAmbientSample()) }
}
