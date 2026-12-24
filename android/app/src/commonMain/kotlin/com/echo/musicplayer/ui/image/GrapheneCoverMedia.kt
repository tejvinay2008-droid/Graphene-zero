package com.echo.musicplayer.ui.image

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

@Composable
fun GrapheneCoverMedia(
    coverUri: String,
    mediaType: CoverMediaType = detectCoverMediaType(coverUri),
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    showBottomFade: Boolean = false,
    enableVideoPlayback: Boolean = true,
    trackId: String = "",
    albumId: Long = 0L,
    artistName: String = "",
    targetSizePx: Int = ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX,
    onIntrinsicRatioResolved: ((Float) -> Unit)? = null,
    fallback: @Composable () -> Unit = {}
) {
    val cleanUri = coverUri.trim()
    val artworkGen by ArtworkCache.cacheGeneration.collectAsState()
    var posterBitmap by remember(cleanUri, trackId, albumId, artistName, targetSizePx) {
        mutableStateOf<ImageBitmap?>(
            if (cleanUri.isNotEmpty() || trackId.isNotEmpty()) {
                ArtworkCache.getImmediate(
                    uriOrKey = cleanUri,
                    trackId = trackId,
                    albumId = albumId,
                    artistName = artistName,
                    targetSizePx = targetSizePx
                )
            } else {
                null
            }
        )
    }
    val hadImmediateRamHit = remember(cleanUri, trackId, albumId, artistName, targetSizePx) {
        posterBitmap != null
    }

    LaunchedEffect(cleanUri, trackId, albumId, artistName, targetSizePx, artworkGen) {
        val immediate = if (cleanUri.isNotEmpty() || trackId.isNotEmpty()) {
            ArtworkCache.getImmediate(
                uriOrKey = cleanUri,
                trackId = trackId,
                albumId = albumId,
                artistName = artistName,
                targetSizePx = targetSizePx
            )
        } else {
            null
        }
        if (immediate != null) {
            if (posterBitmap !== immediate) {
                posterBitmap = immediate
            }
        } else if (cleanUri.isNotEmpty() && !cleanUri.startsWith("artwork/") && !cleanUri.startsWith("graphene-asset://")) {
            val loaded = ArtworkCache.loadArtwork(
                uri = cleanUri,
                trackId = trackId,
                albumId = albumId,
                artistName = artistName,
                targetSizePx = targetSizePx
            )
            if (loaded != null) {
                posterBitmap = loaded
            }
        }
    }

    LaunchedEffect(posterBitmap) {
        val bmp = posterBitmap ?: return@LaunchedEffect
        if (bmp.width > 0 && bmp.height > 0) {
            onIntrinsicRatioResolved?.invoke(bmp.width.toFloat() / bmp.height.toFloat())
        }
    }

    val effectiveType = remember(cleanUri, mediaType) {
        if (cleanUri.isBlank()) CoverMediaType.IMAGE else detectCoverMediaType(cleanUri)
            .let { detected -> if (detected != CoverMediaType.IMAGE) detected else mediaType }
    }

    val isTranslucentShell = LocalAppGlassSurface.current.isTranslucentShell
    // Never wrap hardware-backed AndroidView (TextureView) video covers in an offscreen DstIn layer;
    // keep the full hero edge crisp and apply soft bottom feathering only to image/GIF surfaces near the bottom edge.
    val fadeContainerModifier = if (showBottomFade && isTranslucentShell && effectiveType != CoverMediaType.VIDEO) {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White,
                        0.86f to Color.White,
                        0.92f to Color.White.copy(alpha = 0.62f),
                        0.97f to Color.White.copy(alpha = 0.20f),
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        modifier
    }

    Box(modifier = fadeContainerModifier, contentAlignment = Alignment.Center) {
        var videoPlaybackFailed by remember(cleanUri) { mutableStateOf(false) }
        when {
            cleanUri.isNotEmpty() && effectiveType == CoverMediaType.VIDEO && enableVideoPlayback && !videoPlaybackFailed -> {
                var videoFrameReady by remember(cleanUri) { mutableStateOf(false) }
                if (!videoFrameReady) {
                    val bmp = posterBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = contentDescription,
                            contentScale = contentScale,
                            alignment = alignment,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        fallback()
                    }
                }
                PlatformVideoCoverSurface(
                    videoUri = cleanUri,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                    onFirstFrameRendered = { videoFrameReady = true },
                    onVideoRatioResolved = onIntrinsicRatioResolved,
                    onPlaybackFailed = { videoPlaybackFailed = true }
                )
            }

            cleanUri.isNotEmpty() -> {
                val renderedBundledImage = if (!isGifArtworkKey(cleanUri) && cleanUri.startsWith("graphene-asset://")) {
                    PlatformBundledImageAsset(
                        assetUri = cleanUri,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        alignment = alignment,
                        modifier = Modifier.fillMaxSize(),
                        onIntrinsicRatioResolved = onIntrinsicRatioResolved
                    )
                } else {
                    false
                }
                val renderedGif = if (!renderedBundledImage) {
                    AnimatedGifArtwork(
                        artworkKey = cleanUri,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        alignment = alignment,
                        modifier = Modifier.fillMaxSize(),
                        onIntrinsicRatioResolved = onIntrinsicRatioResolved
                    )
                } else {
                    false
                }
                if (!renderedBundledImage && !renderedGif) {
                    val bmp = posterBitmap
                    if (hadImmediateRamHit && bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = contentDescription,
                            contentScale = contentScale,
                            alignment = alignment,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val decodedAlpha by animateFloatAsState(
                            targetValue = if (bmp != null) 1f else 0f,
                            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                            label = "coverCrossfade"
                        )
                        if (bmp == null || decodedAlpha < 0.99f) {
                            fallback()
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = contentDescription,
                                contentScale = contentScale,
                                alignment = alignment,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = decodedAlpha }
                            )
                        }
                    }
                }
            }

            else -> fallback()
        }

        if (showBottomFade && !isTranslucentShell) {
            val screenBg = echoScreenBackgroundColor()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.78f to Color.Transparent,
                            0.85f to screenBg.copy(alpha = 0.28f),
                            0.92f to screenBg.copy(alpha = 0.68f),
                            0.97f to screenBg.copy(alpha = 0.92f),
                            1.0f to screenBg
                        )
                    )
            )
        }
    }
}

@Composable
expect fun PlatformVideoCoverSurface(
    videoUri: String,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    onFirstFrameRendered: () -> Unit = {},
    onVideoRatioResolved: ((Float) -> Unit)? = null,
    onPlaybackFailed: () -> Unit = {}
)
