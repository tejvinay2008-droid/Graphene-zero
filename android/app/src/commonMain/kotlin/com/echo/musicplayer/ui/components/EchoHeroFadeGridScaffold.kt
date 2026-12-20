package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

/**
 * Shared 3-layer Hero Cover + Smooth Fade + Grid Overlay scaffold used across all sub-playlists
 * ("Download", "Favorite", custom & imported playlists) and the Most Listened Songs page:
 * - Layer 0 (z = 0): Flush-top Cover (IMAGE / GIF / muted looping VIDEO) + downward fade gradient + subtle top contrast vignette.
 * - Layer 1 (z = 1): Continuous full-screen GridMeshBackground passing across the fading hero cover and behind all song rows.
 * - Layer 2 (z = 2): Transparent foreground LazyColumn holding hero buttons/text, sort bar, and track rows.
 */
@Composable
fun EchoHeroFadeGridScaffold(
    coverArtworkKey: String,
    isScreenActive: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    heroForeground: @Composable BoxScope.() -> Unit,
    listContent: LazyListScope.() -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        val density = LocalDensity.current
        val containerWidth = maxWidth
        val windowInfo = LocalGrapheneWindowInfo.current
        var resolvedRatio by remember(coverArtworkKey) {
            mutableStateOf(
                if (coverArtworkKey.isNotBlank()) {
                    ArtworkCache.getBitmap(coverArtworkKey)?.let { bmp ->
                        bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                    }
                } else null
            )
        }
        val effectiveRatio = if (coverArtworkKey.isNotBlank()) {
            (resolvedRatio ?: 0.76f).coerceIn(0.56f, 0.85f)
        } else {
            0.85f
        }
        val proportionalHeroCap = (windowInfo.windowHeightDp * if (windowInfo.isTablet) 0.40f else 0.38f)
            .coerceIn(210.dp, if (windowInfo.isTablet) 400.dp else 360.dp)
        val heroHeightDp = if (coverArtworkKey.isNotBlank()) {
            minOf(containerWidth / effectiveRatio, proportionalHeroCap)
        } else {
            minOf(320.dp.sdp, proportionalHeroCap)
        }
        val heroHeightPx = with(density) { heroHeightDp.toPx() }
        val isHeroVisible by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex == 0 }
        }

        // Layer 0: Base Hero Artwork (IMAGE, GIF, or muted looping VIDEO) + Smooth Bottom Fade
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeightDp)
                .zIndex(0f)
                .graphicsLayer {
                    val firstIdx = listState.firstVisibleItemIndex
                    val scrollOffset = if (firstIdx == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        heroHeightPx + 120f
                    }
                    translationY = -scrollOffset
                    alpha = if (firstIdx == 0) 1f else 0f
                }
        ) {
            PlaylistArtwork(
                artworkType = coverArtworkKey,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                showBorder = false,
                useNaturalAspectRatio = false,
                cornerRadius = 0.dp,
                showBottomFade = true,
                enableVideoPlayback = isScreenActive && isHeroVisible,
                onIntrinsicRatioResolved = { ratio -> resolvedRatio = ratio },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle top dark contrast vignette under Grid layer so floating Back/Search/Menu buttons stay crisp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        val showBackgroundGrid by EchoPreferencesManager.instance.showBackgroundGrid.collectAsState()

        // Layer 1: Continuous Grid Overlay hidden over upper ~85% of cover, revealing smoothly over bottom ~15%
        if (showBackgroundGrid) {
            GridMeshBackground(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        val h = size.height.coerceAtLeast(1f)
                        val heroOffsetPx = if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset.toFloat()
                        } else {
                            heroHeightPx + 120f
                        }
                        val heroBottomPx = heroHeightPx - heroOffsetPx
                        drawContent()
                        if (heroBottomPx > 0f) {
                            val revealSpan = (heroHeightPx * 0.15f).coerceAtLeast(1f)
                            val revealStartY = heroBottomPx - revealSpan
                            val endFrac = (heroBottomPx / h).coerceIn(0f, 1f)
                            val maskBrush = if (revealStartY >= 0f) {
                                val startFrac = (revealStartY / h).coerceIn(0f, endFrac)
                                val midFrac = ((startFrac + endFrac) * 0.5f).coerceIn(startFrac, endFrac)
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    startFrac to Color.Transparent,
                                    midFrac to Color.White.copy(alpha = 0.45f),
                                    endFrac to Color.White,
                                    1.0f to Color.White
                                )
                            } else {
                                val topAlpha = ((0f - revealStartY) / revealSpan).coerceIn(0f, 1f)
                                val midFrac = (endFrac * 0.5f).coerceIn(0f, endFrac)
                                Brush.verticalGradient(
                                    0.0f to Color.White.copy(alpha = topAlpha),
                                    midFrac to Color.White.copy(alpha = (topAlpha + 1f) * 0.5f),
                                    endFrac to Color.White,
                                    1.0f to Color.White
                                )
                            }
                            drawRect(
                                brush = maskBrush,
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            )
        }

        // Layer 2: Foreground Content (Controls, Title, Play/Shuffle, Sort Controls, and Song Rows)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2f),
            contentPadding = contentPadding
        ) {
            item(key = "hero_foreground_spacer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeightDp),
                    content = heroForeground
                )
            }
            listContent()
        }
    }
}
