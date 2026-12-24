package com.echo.musicplayer.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer

actual fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    val safeAlpha = if (frostedAlpha.isFinite()) frostedAlpha.coerceIn(0f, 1f) else 1f
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 64f) else 0f
    alpha = safeAlpha
    clip = false
    renderEffect = if (safeRadius >= 1f) {
        BlurEffect(safeRadius, safeRadius, TileMode.Mirror)
    } else {
        null
    }
}

actual fun supportsTrueBackdropBlur(): Boolean = true

actual fun Modifier.echoClippedFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    val safeAlpha = if (frostedAlpha.isFinite()) frostedAlpha.coerceIn(0f, 1f) else 1f
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 64f) else 0f
    alpha = safeAlpha
    clip = true
    renderEffect = if (safeRadius >= 1f) {
        BlurEffect(safeRadius, safeRadius, TileMode.Mirror)
    } else {
        null
    }
}

actual suspend fun blurBitmapForBackdrop(
    bitmap: ImageBitmap,
    radiusPx: Float
): ImageBitmap? = null
