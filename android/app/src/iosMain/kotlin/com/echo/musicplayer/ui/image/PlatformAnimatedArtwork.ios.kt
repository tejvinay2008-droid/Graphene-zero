package com.echo.musicplayer.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

@Composable
actual fun AnimatedGifArtwork(
    artworkKey: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)?
): Boolean = false

@Composable
actual fun PlatformBundledImageAsset(
    assetUri: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)?
): Boolean = false
