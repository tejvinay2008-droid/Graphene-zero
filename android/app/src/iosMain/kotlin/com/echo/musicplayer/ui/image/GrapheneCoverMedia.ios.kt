package com.echo.musicplayer.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

@Composable
actual fun PlatformVideoCoverSurface(
    videoUri: String,
    contentScale: ContentScale,
    modifier: Modifier,
    onFirstFrameRendered: () -> Unit,
    onVideoRatioResolved: ((Float) -> Unit)?,
    onPlaybackFailed: () -> Unit
) = Unit
