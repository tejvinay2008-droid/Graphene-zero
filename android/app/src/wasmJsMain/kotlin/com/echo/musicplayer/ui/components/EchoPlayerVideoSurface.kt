package com.echo.musicplayer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
actual fun EchoPlayerVideoSurface(
    modifier: Modifier,
    activeTrackId: String,
    videoInPlayer: Boolean
) {
    // Web preview fallback renders artwork only.
}

@Composable
actual fun rememberHasActiveVideo(): State<Boolean> = remember { mutableStateOf(false) }

@Composable
actual fun rememberIsVideoStreamExpected(): State<Boolean> = remember { mutableStateOf(false) }

@Composable
actual fun rememberVideoAspectRatio(): State<Float> = remember { mutableStateOf(16f / 9f) }
