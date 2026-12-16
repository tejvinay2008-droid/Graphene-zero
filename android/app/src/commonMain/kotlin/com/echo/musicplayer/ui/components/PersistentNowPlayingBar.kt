package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.components.ExplicitBadge
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Compact, persistent 'Now Playing' bar fixed at the bottom of the screen
 * matching the Figma reference (ECHO_2.jpg).
 * Shows track artwork, title, [E] explicit badge, artist, Previous/Play/Next,
 * and a thin progress line at the bottom.
 */
@Composable
fun PersistentNowPlayingBar(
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
    val glassSurface = LocalAppGlassSurface.current
    val containerInteraction = remember { MutableInteractionSource() }
    val corner = 22.dp.sdp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            .background(glassSurface.resolveSurfaceColor(EchoOriginalSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoOriginalBorder), RoundedCornerShape(topStart = corner, topEnd = corner))
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .clickable(
                interactionSource = containerInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp.sdp, vertical = 10.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Cover art + song title/artist area: tapping opens Full Player; buttons on right stay independent
                val trackInfoInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp.sdp))
                        .echoPressScale(trackInfoInteraction, 0.985f)
                        .clickable(
                            interactionSource = trackInfoInteraction,
                            indication = ripple(),
                            onClick = onBarClick
                        )
                        .padding(end = 6.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Active track thumbnail & metadata with smooth track-swap crossfade
                    EchoTrackSwapContent(
                        targetKey = track,
                        contentKey = { it.id },
                        modifier = Modifier.weight(1f)
                    ) { activeTrack ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MusicArtwork(
                                track = activeTrack,
                                modifier = Modifier.size(52.dp.sdp),
                                cornerRadius = 10.dp.sdp
                            )

                            Spacer(modifier = Modifier.width(12.dp.sdp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTrack.title,
                                    fontFamily = getFontFamilyFor(activeTrack.title),
                                    fontSize = 15.5.sp.ssp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoOriginalTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(2.dp.sdp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (activeTrack.isExplicit) {
                                        ExplicitBadge()
                                        Spacer(modifier = Modifier.width(5.dp.sdp))
                                    }
                                    Text(
                                        text = activeTrack.artist,
                                        fontFamily = getFontFamilyFor(activeTrack.artist),
                                        fontSize = 13.sp.ssp,
                                        fontWeight = FontWeight.Medium,
                                        color = EchoOriginalTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp.sdp))

                // Media Playback Controls on the right (Favorite, Previous, Play, Next)
                val favInteraction = remember { MutableInteractionSource() }
                val prevInteraction = remember { MutableInteractionSource() }
                val playInteraction = remember { MutableInteractionSource() }
                val nextInteraction = remember { MutableInteractionSource() }
                val favScale by animateFloatAsState(
                    targetValue = if (track.isFavorite) 1.15f else 1f,
                    animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh),
                    label = "persistentMiniFavScale"
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp.sdp)
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        interactionSource = favInteraction,
                        modifier = Modifier
                            .size(34.dp.sdp)
                            .echoPressScale(favInteraction, 0.85f)
                            .graphicsLayer {
                                scaleX = favScale
                                scaleY = favScale
                            }
                    ) {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorite",
                            tint = EchoOriginalControlTint,
                            modifier = Modifier.size(22.dp.sdp)
                        )
                    }

                    IconButton(
                        onClick = onPreviousClick,
                        interactionSource = prevInteraction,
                        modifier = Modifier
                            .size(36.dp.sdp)
                            .echoPressScale(prevInteraction, 0.85f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = EchoOriginalControlTint,
                            modifier = Modifier.size(26.dp.sdp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPauseClick,
                        interactionSource = playInteraction,
                        modifier = Modifier
                            .size(40.dp.sdp)
                            .echoPressScale(playInteraction, 0.85f)
                    ) {
                        EchoPlayPauseTransition(isPlaying = isPlaying) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = EchoOriginalControlTint,
                                modifier = Modifier.size(32.dp.sdp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onNextClick,
                        interactionSource = nextInteraction,
                        modifier = Modifier
                            .size(36.dp.sdp)
                            .echoPressScale(nextInteraction, 0.85f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = EchoOriginalControlTint,
                            modifier = Modifier.size(26.dp.sdp)
                        )
                    }
                }
            }

            // Isolated GPU-scaled progress line at the very bottom edge of the bar
            LivePersistentMiniProgressBar(overrideProgress = progress)
        }
    }
}

@Composable
private fun LivePersistentMiniProgressBar(overrideProgress: Float?) {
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
    val animatedBarProgress by animateFloatAsState(
        targetValue = liveProgress,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "persistentMiniProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(EchoOriginalControlTint.copy(alpha = 0.22f))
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
                    .background(EchoOriginalControlTint.copy(alpha = 0.42f))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = animatedBarProgress
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(EchoOriginalControlTint)
        )
    }
}
