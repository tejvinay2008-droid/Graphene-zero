package com.echo.musicplayer.platform

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

actual fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    alpha = frostedAlpha.coerceIn(0f, 1f)
    clip = false
    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadiusPx > 0.5f) {
        RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
    } else {
        null
    }
}

actual fun supportsTrueBackdropBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun Modifier.echoClippedFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier = this.graphicsLayer {
    alpha = frostedAlpha.coerceIn(0f, 1f)
    clip = true
    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadiusPx > 0.5f) {
        RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.MIRROR
        ).asComposeRenderEffect()
    } else {
        null
    }
}
