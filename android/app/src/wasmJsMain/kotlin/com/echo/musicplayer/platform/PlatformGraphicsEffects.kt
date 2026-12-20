package com.echo.musicplayer.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer

actual fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    alpha = frostedAlpha.coerceIn(0f, 1f)
}

actual fun supportsTrueBackdropBlur(): Boolean = false

actual fun Modifier.echoClippedFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    alpha = frostedAlpha.coerceIn(0f, 1f)
    clip = true
}

actual suspend fun blurBitmapForBackdrop(
    bitmap: ImageBitmap,
    radiusPx: Float
): ImageBitmap? = null
