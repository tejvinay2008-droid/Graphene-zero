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
    val safeAlpha = if (frostedAlpha.isFinite()) frostedAlpha.coerceIn(0f, 1f) else 1f
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 150f) else 0f
    alpha = safeAlpha
    clip = false
    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && safeRadius >= 1f) {
        runCatching {
            RenderEffect.createBlurEffect(
                safeRadius,
                safeRadius,
                Shader.TileMode.CLAMP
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
    val safeRadius = if (blurRadiusPx.isFinite()) blurRadiusPx.coerceIn(0f, 150f) else 0f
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
