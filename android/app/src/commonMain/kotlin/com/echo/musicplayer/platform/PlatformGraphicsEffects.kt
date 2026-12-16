package com.echo.musicplayer.platform

import androidx.compose.ui.Modifier

/**
 * Applies a hardware-accelerated frost/blur effect inside Modifier.graphicsLayer
 * (using android.graphics.RenderEffect.createBlurEffect on Android API 31+ with
 * smooth frosted alpha fallback on older OS versions) without altering colors.
 */
expect fun Modifier.echoFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float
): Modifier
