package com.echo.musicplayer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier

/**
 * Renders the active Media3 video stream surface inside the Player screen when
 * "Video in Player" mode is enabled and an online video stream is active.
 */
@Composable
expect fun EchoPlayerVideoSurface(
    modifier: Modifier = Modifier,
    activeTrackId: String = "",
    videoInPlayer: Boolean = true
)

/**
 * Emits whether the active ExoPlayer instance currently decodes a video stream.
 */
@Composable
expect fun rememberHasActiveVideo(): State<Boolean>

/**
 * Emits whether the currently resolving/playing track resolved a video stream.
 */
@Composable
expect fun rememberIsVideoStreamExpected(): State<Boolean>

/**
 * Emits the clamped display aspect ratio of the active video stream (defaulting to 16:9).
 */
@Composable
expect fun rememberVideoAspectRatio(): State<Float>
