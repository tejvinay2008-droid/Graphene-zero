package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable

@Composable
expect fun EchoBackHandler(enabled: Boolean = true, onBack: () -> Unit)
