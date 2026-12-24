package com.echo.musicplayer.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

fun isGifArtworkKey(artworkKey: String): Boolean {
    val lower = artworkKey.trim().lowercase().substringBefore('?').substringBefore('#')
    return lower.endsWith(".gif")
}

@Composable
expect fun AnimatedGifArtwork(
    artworkKey: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier = Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)? = null
): Boolean

@Composable
expect fun PlatformBundledImageAsset(
    assetUri: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier = Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)? = null
): Boolean
