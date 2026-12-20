package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.EchoOriginalSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Top Live Current-Song Mini-Player Card matching Figma reference & real-time playback:
 * - Displays active currently playing track synced directly with active Media3 playback.
 * - Large square album artwork (122dp, rounded corners 18dp).
 * - Title in bold/black typography with adaptive scaling.
 * - Explicit badge and artist name.
 * - Favorite Star icon & options button.
 * - Working playback controls (Previous, Play/Pause, Next).
 * - Real-time progress scrubber bar with elapsed time & duration.
 */
@Composable
fun FeaturedSongCard(
    track: Track,
    isPlaying: Boolean,
    currentPositionMs: Long? = null,
    durationMs: Long? = null,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onTrackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFavoriteClick: () -> Unit = {},
    onMoreClick: () -> Unit = {}
) {
    val homeAccent = Color(0xFFADA5A9)
    val cardInteraction = remember { MutableInteractionSource() }
    val favInteraction = remember { MutableInteractionSource() }
    val moreInteraction = remember { MutableInteractionSource() }
    val favScale by animateFloatAsState(
        targetValue = if (track.isFavorite) 1.14f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh),
        label = "featuredFavScale"
    )

    val glassSurface = LocalAppGlassSurface.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val isCompactHeight = windowInfo.isCompactHeight
    val cardRadius = if (isCompactHeight) 24.dp.sdp else 28.dp.sdp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .echoPressScale(cardInteraction, 0.97f)
            .clip(RoundedCornerShape(cardRadius))
            .background(glassSurface.resolveSurfaceColor(EchoOriginalSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoOriginalBorder.copy(alpha = 0.5f)), RoundedCornerShape(cardRadius))
            .clickable(
                interactionSource = cardInteraction,
                indication = ripple(),
                onClick = onTrackClick
            )
    ) {
        val baseArt = if (isCompactHeight) 124.dp.sdp else 156.dp.sdp
        val artSize = baseArt.coerceAtMost(maxWidth * 0.42f)
        val horizGap = if (isCompactHeight) 12.dp.sdp else 16.dp.sdp
        val cardPadH = if (isCompactHeight) 14.dp.sdp else 18.dp.sdp
        val cardPadTop = if (isCompactHeight) 12.dp.sdp else 18.dp.sdp
        val cardPadBottom = if (isCompactHeight) 12.dp.sdp else 16.dp.sdp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = cardPadH, end = cardPadH, top = cardPadTop, bottom = cardPadBottom)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                EchoTrackSwapContent(
                    targetKey = track,
                    contentKey = { it.id }
                ) { activeTrack ->
                    MusicArtwork(
                        track = activeTrack,
                        modifier = Modifier.size(artSize),
                        cornerRadius = 16.dp.sdp
                    )
                }

                Spacer(modifier = Modifier.width(horizGap))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(artSize),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    EchoTrackSwapContent(
                        targetKey = track,
                        contentKey = { it.id }
                    ) { activeTrack ->
                        Column {
                            val displayFeaturedTitle = activeTrack.title
                            val titleFontSize = when {
                                displayFeaturedTitle.length > 26 -> 24.sp.ssp
                                displayFeaturedTitle.length > 15 -> 30.sp.ssp
                                else -> 36.sp.ssp
                            }
                            val titleLineHeight = when {
                                displayFeaturedTitle.length > 26 -> 27.sp.ssp
                                displayFeaturedTitle.length > 15 -> 33.sp.ssp
                                else -> 38.sp.ssp
                            }

                            Text(
                                text = displayFeaturedTitle,
                                fontFamily = getFontFamilyFor(displayFeaturedTitle),
                                fontSize = titleFontSize,
                                fontWeight = FontWeight.Black,
                                lineHeight = titleLineHeight,
                                letterSpacing = (-0.8).sp.ssp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = homeAccent
                            )

                            Spacer(modifier = Modifier.height(9.dp.sdp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeTrack.isExplicit) {
                                    ExplicitBadge(tint = homeAccent)
                                    Spacer(modifier = Modifier.width(7.dp.sdp))
                                }
                                Text(
                                    text = activeTrack.artist,
                                    fontFamily = getFontFamilyFor(activeTrack.artist),
                                    fontSize = 15.5.sp.ssp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = homeAccent
                                )
                            }
                        }
                    }

                    // Bottom-right actions matching image_8cc4f0.png: larger Favorite star & Circled more options
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onFavoriteClick,
                            interactionSource = favInteraction,
                            modifier = Modifier
                                .size(38.dp.sdp)
                                .echoPressScale(favInteraction, 0.85f)
                                .graphicsLayer {
                                    scaleX = favScale
                                    scaleY = favScale
                                }
                        ) {
                            Icon(
                                imageVector = if (track.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "Favorite",
                                tint = homeAccent,
                                modifier = Modifier.size(30.dp.sdp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp.sdp))

                        IconButton(
                            onClick = onMoreClick,
                            interactionSource = moreInteraction,
                            modifier = Modifier
                                .size(38.dp.sdp)
                                .echoPressScale(moreInteraction, 0.85f)
                        ) {
                            EchoCircledMoreIcon(
                                tint = homeAccent,
                                size = 28.dp.sdp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp.sdp else 14.dp.sdp))

            // Isolated live playback timestamps and GPU-scaled scrubber so card art/title never recompose on ticks
            FeaturedCardProgressSection(
                trackDurationSeconds = track.durationSeconds,
                overridePositionMs = currentPositionMs,
                overrideDurationMs = durationMs,
                accentColor = homeAccent,
                onSeek = onSeek
            )
        }
    }
}

@Composable
private fun FeaturedCardProgressSection(
    trackDurationSeconds: Int,
    overridePositionMs: Long?,
    overrideDurationMs: Long?,
    accentColor: Color,
    onSeek: (Float) -> Unit
) {
    val playbackManager = remember { EchoPlaybackManager.instance }
    val livePos by playbackManager.currentPositionMs.collectAsState()
    val liveDur by playbackManager.durationMs.collectAsState()

    val posMs = overridePositionMs ?: livePos
    val rawDurMs = overrideDurationMs ?: liveDur
    val effectiveDuration = if (rawDurMs > 0L) rawDurMs else (trackDurationSeconds * 1000L).coerceAtLeast(1000L)
    val progressFraction = (posMs.toFloat() / effectiveDuration).coerceIn(0.015f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "featuredCardProgress"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatMs(posMs),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = formatMs(effectiveDuration),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragged = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp()) {
                                val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeek(fraction)
                                if (dragged) change.consume()
                                break
                            } else if (change.pressed) {
                                if (kotlin.math.abs(change.position.x - down.position.x) > 4f) {
                                    dragged = true
                                }
                                // Consume horizontal scrubber drags cleanly so parent HorizontalPager never intercepts
                                change.consume()
                                val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeek(fraction)
                            } else {
                                break
                            }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(accentColor.copy(alpha = 0.25f))
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .graphicsLayer {
                        scaleX = animatedProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(accentColor)
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
