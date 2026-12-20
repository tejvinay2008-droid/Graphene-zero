package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Reusable Home Mini-Player fixed near the bottom of the screen
 * matching Figma home.png:
 * - Rounded dark surface (#2D2328, 24dp top rounded corners).
 * - Album artwork thumbnail (56dp, rounded corners 12dp).
 * - Song title (18sp Bold) & ExplicitBadge + Artist name in #ADA5A9.
 * - Chunky playback controls: Previous, Play/Pause, Next in #ADA5A9.
 * - Thin horizontal progress scrubber line at the bottom.
 */
@Composable
fun HomeMiniPlayer(
    track: Track,
    isPlaying: Boolean,
    progress: Float? = null,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onBarClick: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val miniAccent = Color(0xFFADA5A9)
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    val glassSurface = LocalAppGlassSurface.current
    val containerInteraction = remember { MutableInteractionSource() }
    val bottomNavReserved = LocalEchoBottomBarPadding.current
    val isFloatingAboveBottomNav = bottomNavReserved > 0.dp
    val corner = if (isFloatingAboveBottomNav) 18.dp.sdp else 24.dp.sdp
    val shape = if (isFloatingAboveBottomNav) {
        RoundedCornerShape(corner)
    } else {
        RoundedCornerShape(topStart = corner, topEnd = corner)
    }
    EchoFrostedGlassDockSurface(
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .then(
                if (isFloatingAboveBottomNav) {
                    Modifier.padding(start = 12.dp.sdp, end = 12.dp.sdp, bottom = bottomNavReserved)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = containerInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val miniInfoInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isFloatingAboveBottomNav) 12.dp.sdp else 16.dp.sdp,
                        vertical = if (isFloatingAboveBottomNav) 8.dp.sdp else 10.dp.sdp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active track cover + title/artist area: tapping opens Full Player cleanly
                EchoTrackSwapContent(
                    targetKey = track,
                    contentKey = { it.id },
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp.sdp))
                        .echoPressScale(miniInfoInteraction, 0.985f)
                        .clickable(
                            interactionSource = miniInfoInteraction,
                            indication = ripple(),
                            onClick = onBarClick
                        )
                ) { activeTrack ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MusicArtwork(
                            track = activeTrack,
                            modifier = Modifier.size(if (isFloatingAboveBottomNav) 46.dp.sdp else 56.dp.sdp),
                            cornerRadius = 10.dp.sdp
                        )

                        Spacer(modifier = Modifier.width(12.dp.sdp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTrack.title,
                                fontFamily = getFontFamilyFor(activeTrack.title),
                                fontSize = 18.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = miniAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(3.dp.sdp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeTrack.isExplicit) {
                                    ExplicitBadge(tint = miniAccent)
                                    Spacer(modifier = Modifier.width(6.dp.sdp))
                                }
                                Text(
                                    text = activeTrack.artist,
                                    fontFamily = getFontFamilyFor(activeTrack.artist),
                                    fontSize = 14.sp.ssp,
                                    fontWeight = FontWeight.Medium,
                                    color = miniAccent.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp.sdp))

                // Media Playback Controls matching home.png (Previous, Play/Pause, Next)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp.sdp)
                ) {
                    IconButton(
                        onClick = onPreviousClick,
                        interactionSource = prevInteraction,
                        modifier = Modifier
                            .size(38.dp.sdp)
                            .echoPressScale(prevInteraction, 0.85f)
                    ) {
                        EchoSkipPreviousIcon(
                            tint = miniAccent,
                            size = 26.dp.sdp
                        )
                    }

                    IconButton(
                        onClick = onPlayPauseClick,
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .size(42.dp.sdp)
                            .echoPressScale(playInteraction, 0.85f)
                    ) {
                        EchoPlayPauseTransition(isPlaying = isPlaying) { playing ->
                            if (playing) {
                                EchoPauseIcon(
                                    tint = miniAccent,
                                    size = 28.dp.sdp
                                )
                            } else {
                                EchoPlayIcon(
                                    tint = miniAccent,
                                    size = 28.dp.sdp
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onNextClick,
                        interactionSource = nextInteraction,
                        modifier = Modifier
                            .size(38.dp.sdp)
                            .echoPressScale(nextInteraction, 0.85f)
                    ) {
                        EchoSkipNextIcon(
                            tint = miniAccent,
                            size = 26.dp.sdp
                        )
                    }
                }
            }

            // Isolated GPU-scaled progress line so position ticks do not recompose the mini-player row
            LiveHomeMiniProgressBar(
                overrideProgress = progress,
                accentColor = miniAccent
            )
        }
    }
}

@Composable
private fun LiveHomeMiniProgressBar(
    overrideProgress: Float?,
    accentColor: Color
) {
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val uiState by playbackController.playbackUiState.collectAsState()
    val liveProgress = if (overrideProgress != null) {
        overrideProgress.coerceIn(0f, 1f)
    } else {
        if (uiState.durationMs > 0L) (uiState.currentPositionMs.toFloat() / uiState.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val bufferedProgress = if (overrideProgress == null && uiState.durationMs > 0L) {
        (uiState.bufferedPositionMs.toFloat() / uiState.durationMs.toFloat()).coerceIn(liveProgress, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = liveProgress,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "homeMiniProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(accentColor.copy(alpha = 0.22f))
    ) {
        if (bufferedProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = bufferedProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(accentColor.copy(alpha = 0.42f))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = animatedProgress
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(accentColor)
        )
    }
}

