package com.echo.musicplayer.platform

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

actual fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    val safeAlpha = if (frostedAlpha.isFinite()) frostedAlpha.coerceIn(0f, 1f) else 1f
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 64f) else 0f
    alpha = safeAlpha
    clip = false
    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && safeRadius >= 1f) {
        runCatching {
            RenderEffect.createBlurEffect(
                safeRadius,
                safeRadius,
                Shader.TileMode.MIRROR
            ).asComposeRenderEffect()
        }.getOrNull()
    } else {
        null
    }
}

actual fun supportsTrueBackdropBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun Modifier.echoClippedFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    val safeAlpha = if (frostedAlpha.isFinite()) frostedAlpha.coerceIn(0f, 1f) else 1f
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 64f) else 0f
    alpha = safeAlpha
    clip = true
    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && safeRadius >= 1f) {
        runCatching {
            RenderEffect.createBlurEffect(
                safeRadius,
                safeRadius,
                Shader.TileMode.MIRROR
            ).asComposeRenderEffect()
        }.getOrNull()
    } else {
        null
    }
}

actual suspend fun blurBitmapForBackdrop(
    bitmap: ImageBitmap,
    radiusPx: Float
): ImageBitmap? = withContext(Dispatchers.Default) {
    runCatching {
        val raw = bitmap.asAndroidBitmap()
        if (raw.isRecycled || raw.width <= 0 || raw.height <= 0) return@runCatching null
        val readable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && raw.config == Bitmap.Config.HARDWARE) {
            raw.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            raw
        }
        val maxDim = 112
        val aspect = readable.width.toFloat() / readable.height.coerceAtLeast(1).toFloat()
        val targetW = if (aspect >= 1f) maxDim else (maxDim * aspect).roundToInt().coerceAtLeast(32)
        val targetH = if (aspect >= 1f) (maxDim / aspect).roundToInt().coerceAtLeast(32) else maxDim
        val small = Bitmap.createScaledBitmap(readable, targetW, targetH, true)
        val blurRadius = (radiusPx / 6f).roundToInt().coerceIn(6, 22)
        val out = fastBoxBlurBitmap(small, blurRadius)
        if (readable !== raw && !readable.isRecycled) readable.recycle()
        if (small !== out && !small.isRecycled) small.recycle()
        out.asImageBitmap()
    }.getOrNull()
}

private fun fastBoxBlurBitmap(source: Bitmap, radius: Int): Bitmap {
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    val temp = IntArray(w * h)
    val r = radius.coerceIn(2, 24)
    val window = r * 2 + 1

    // 3 separable box-blur passes approximate a creamy Gaussian blur in <1.5ms on 112x112
    repeat(3) {
        // Horizontal pass
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dx in -r..r) {
                val px = pixels[rowOffset + dx.coerceIn(0, w - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                temp[rowOffset + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outX = (x - r).coerceIn(0, w - 1)
                val inX = (x + r + 1).coerceIn(0, w - 1)
                val pOut = pixels[rowOffset + outX]
                val pIn = pixels[rowOffset + inX]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dy in -r..r) {
                val py = dy.coerceIn(0, h - 1)
                val px = temp[py * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outY = (y - r).coerceIn(0, h - 1)
                val inY = (y + r + 1).coerceIn(0, h - 1)
                val pOut = temp[outY * w + x]
                val pIn = temp[inY * w + x]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}
