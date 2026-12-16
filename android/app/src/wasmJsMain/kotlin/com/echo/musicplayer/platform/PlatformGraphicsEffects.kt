package com.echo.musicplayer.platform

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

actual fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    alpha = frostedAlpha.coerceIn(0f, 1f)
}
