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

/**
 * Returns true when the current platform supports real GPU backdrop RenderEffect blur
 * (Android API 31+).
 */
expect fun supportsTrueBackdropBlur(): Boolean

/**
 * Applies a clipped, mirror-tiled hardware blur for floating frosted glass dock surfaces
 * (Mini-Player, Bottom Nav Bar, Search button) so scrolling rows behind them stay diffused.
 */
expect fun Modifier.echoClippedFrostBlur(
    blurRadiusPx: Float,
    frostedAlpha: Float = 1f
): Modifier
