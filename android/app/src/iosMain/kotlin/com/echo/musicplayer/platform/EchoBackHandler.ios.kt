package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable

@Composable
actual fun EchoBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS navigation uses native swipe-back gestures and screen header controls.
}
