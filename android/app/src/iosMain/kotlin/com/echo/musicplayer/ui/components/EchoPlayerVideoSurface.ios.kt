package com.echo.musicplayer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.echo.musicplayer.player.IosMediaPlayerRegistry
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun EchoPlayerVideoSurface(
    modifier: Modifier,
    activeTrackId: String,
    videoInPlayer: Boolean
) {
    if (!videoInPlayer) return
    val bridge = IosMediaPlayerRegistry.bridge ?: return
    UIKitView(
        factory = {
            bridge.createVideoContainerView() as? UIView ?: UIView()
        },
        modifier = modifier,
        update = { view ->
            bridge.attachVideoContainerView(view, activeTrackId)
        }
    )
}

@Composable
actual fun rememberHasActiveVideo(): State<Boolean> =
    IosMediaPlayerRegistry.hasActiveVideo.collectAsState()

@Composable
actual fun rememberIsVideoStreamExpected(): State<Boolean> =
    IosMediaPlayerRegistry.isVideoStreamExpected.collectAsState()

@Composable
actual fun rememberVideoAspectRatio(): State<Float> =
    IosMediaPlayerRegistry.videoAspectRatio.collectAsState()
