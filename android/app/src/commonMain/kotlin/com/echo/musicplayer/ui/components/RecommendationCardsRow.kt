package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface

/**
 * Recommendation Section: Two cards side by side matching Figma home.png:
 * - Left card: Square album artwork of the user's #1 most-played song (136dp, rounded corners 22dp).
 * - Right card: Active Interactive Equalizer with full-card fine grid overlay, draggable circular
 *   control points (60HZ–14KHZ), and crisp frequency labels along the bottom.
 */
@Composable
fun RecommendationCardsRow(
    topPlayedTrack: Track,
    topPlayedCount: Int = 0,
    customCoverUri: String = "",
    enableCoverVideoPlayback: Boolean = true,
    onTrackClick: () -> Unit,
    isPlaying: Boolean = false,
    onEqualizerClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val topPlayedInteraction = remember { MutableInteractionSource() }
    val windowInfo = LocalGrapheneWindowInfo.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val baseCardSize = when {
            windowInfo.isCompactHeight -> 118.dp.sdp
            windowInfo.isTablet -> 146.dp.sdp
            else -> 136.dp.sdp
        }
        val cardSize = baseCardSize.coerceAtMost(maxWidth * 0.42f)
        val rowGap = if (windowInfo.isCompactHeight) 10.dp.sdp else 14.dp.sdp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            // Left: Square Most Listened card (cover artwork + "MOST LISTENED" title only)
            Box(
                modifier = Modifier
                    .size(cardSize)
                    .echoPressScale(topPlayedInteraction, 0.96f)
                    .clip(RoundedCornerShape(22.dp.sdp))
                    .clickable(
                        interactionSource = topPlayedInteraction,
                        indication = ripple(),
                        onClick = onTrackClick
                    )
            ) {
                EchoTrackSwapContent(
                    targetKey = Pair(topPlayedTrack, customCoverUri),
                    contentKey = { Pair(it.first.id, it.second) },
                    modifier = Modifier.fillMaxSize()
                ) { (activeTrack, coverUri) ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (coverUri.isNotBlank()) {
                            GrapheneCoverMedia(
                                coverUri = coverUri,
                                mediaType = detectCoverMediaType(coverUri),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp.sdp)),
                                contentDescription = "Most Listened Cover",
                                contentScale = ContentScale.Crop,
                                enableVideoPlayback = enableCoverVideoPlayback,
                                fallback = {
                                    MusicArtwork(
                                        track = activeTrack,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 22.dp.sdp
                                    )
                                }
                            )
                        } else {
                            MusicArtwork(
                                track = activeTrack,
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 22.dp.sdp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp.sdp)
                                .clip(RoundedCornerShape(8.dp.sdp))
                                .background(Color(0xCC2D2328))
                                .padding(horizontal = 6.dp.sdp, vertical = 2.dp.sdp)
                        ) {
                            Text(
                                text = "MOST LISTENED",
                                fontSize = 8.sp.ssp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp.ssp,
                                color = Color(0xFFADA5A9),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Right: Active Real Interactive Equalizer Card matching home.png
            EqualizerVisualizerCard(
                isPlaying = isPlaying,
                onClick = onEqualizerClick,
                modifier = Modifier
                    .weight(1f)
                    .height(cardSize)
            )
        }
    }
}

/**
 * Equalizer Visualizer Card with real interactive touch-draggable control points matching home.png.
 */
@Composable
fun EqualizerVisualizerCard(
    isPlaying: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    EchoInteractiveEqualizerGraph(
        modifier = modifier,
        onCardTap = onClick
    )
}

/**
 * Shared 5-band interactive Graphic Equalizer graph matching image_e8bc9f.png
 * (#2D2328 rounded box, #ADA5A9 grid lines, solid #ADA5A9 circular nodes,
 * connecting segments, and 60HZ–14KHZ labels) with live preset morph & touch drag.
 */
@Composable
fun EchoInteractiveEqualizerGraph(
    modifier: Modifier = Modifier,
    onCardTap: (() -> Unit)? = null
) {
    val bandLevels by PlatformAudioEffectManager.bandLevels.collectAsState()
    var draggingBand by remember { mutableStateOf<Int?>(null) }
    val eqAccent = Color(0xFFADA5A9)
    val haptics = LocalHapticFeedback.current
    val xFractions = remember { listOf(0.09f, 0.295f, 0.50f, 0.705f, 0.91f) }

    // Smoothly animate EQ band nodes when presets change while staying 1:1 responsive during finger drag
    val animatedBands = List(5) { idx ->
        val animated by animateFloatAsState(
            targetValue = bandLevels.getOrNull(idx) ?: 0f,
            animationSpec = tween(durationMillis = if (draggingBand == idx) 0 else 165, easing = FastOutSlowInEasing),
            label = "eqBandAnim_$idx"
        )
        animated
    }
    val animatedNodeScales = List(5) { idx ->
        val animated by animateFloatAsState(
            targetValue = if (draggingBand == idx) 1.32f else 1f,
            animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
            label = "eqScale_$idx"
        )
        animated
    }

    val gestureModifier = if (onCardTap != null) {
        Modifier
            .pointerInput(onCardTap) {
                detectTapGestures(onTap = { onCardTap() })
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val closestIndex = xFractions.indices.minByOrNull { idx ->
                            kotlin.math.abs(offset.x - xFractions[idx] * w)
                        } ?: 0
                        draggingBand = closestIndex
                    },
                    onDragEnd = { draggingBand = null },
                    onDragCancel = { draggingBand = null },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val band = draggingBand ?: return@detectVerticalDragGestures
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val topY = h * 0.14f
                        val bottomY = h * 0.74f
                        val usableH = (bottomY - topY).coerceAtLeast(1f)
                        val y = change.position.y.coerceIn(topY, bottomY)
                        val fraction = (y - topY) / usableH
                        val newGainDb = 12f - fraction * 24f
                        PlatformAudioEffectManager.setBandGain(band, newGainDb)
                    }
                )
            }
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val topY = h * 0.14f
                val bottomY = h * 0.74f
                val usableH = (bottomY - topY).coerceAtLeast(1f)

                val closestBand = xFractions.indices.minByOrNull { idx ->
                    kotlin.math.abs(down.position.x - xFractions[idx] * w)
                } ?: 0
                draggingBand = closestBand
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                val initY = down.position.y.coerceIn(topY, bottomY)
                val initDb = 12f - ((initY - topY) / usableH) * 24f
                PlatformAudioEffectManager.setBandGain(closestBand, initDb)
                down.consume()

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    change.consume()
                    val curH = size.height.toFloat().coerceAtLeast(1f)
                    val curTop = curH * 0.14f
                    val curBottom = curH * 0.74f
                    val curUsable = (curBottom - curTop).coerceAtLeast(1f)
                    val y = change.position.y.coerceIn(curTop, curBottom)
                    val db = 12f - ((y - curTop) / curUsable) * 24f
                    PlatformAudioEffectManager.setBandGain(closestBand, db)
                }
                draggingBand = null
            }
        }
    }

    val glassSurface = LocalAppGlassSurface.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(glassSurface.resolveSurfaceColor(EchoOriginalSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoOriginalBorder.copy(alpha = 0.5f)), RoundedCornerShape(22.dp))
            .then(gestureModifier)
    ) {
        // Cached fine grid overlay matching image_e8bc9f.png
        val eqGridColor = eqAccent.copy(alpha = 0.42f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val stepPx = 13.dp.toPx()
                    val gridStroke = Stroke(width = 1.dp.toPx())
                    val gridPath = Path().apply {
                        var x = stepPx
                        while (x < size.width) {
                            moveTo(x, 0f)
                            lineTo(x, size.height)
                            x += stepPx
                        }
                        var y = stepPx
                        while (y < size.height) {
                            moveTo(0f, y)
                            lineTo(size.width, y)
                            y += stepPx
                        }
                    }
                    onDrawBehind {
                        drawPath(path = gridPath, color = eqGridColor, style = gridStroke)
                    }
                }
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topY = h * 0.16f
            val bottomY = h * 0.72f
            val points = xFractions.mapIndexed { idx, xf ->
                val gain = animatedBands[idx]
                val gainFraction = ((12f - gain) / 24f).coerceIn(0f, 1f)
                val py = topY + gainFraction * (bottomY - topY)
                Offset(w * xf, py)
            }

            // Connecting segments between solid #ADA5A9 nodes
            val linePath = Path().apply {
                if (points.isNotEmpty()) {
                    moveTo(points[0].x, points[0].y)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x, points[i].y)
                    }
                }
            }
            drawPath(
                path = linePath,
                color = eqAccent.copy(alpha = 0.52f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // Solid #ADA5A9 circular nodes matching image_e8bc9f.png
            val nodeRadius = 6.dp.toPx()
            points.forEachIndexed { idx, pt ->
                val isNodeActive = draggingBand == idx
                val scale = animatedNodeScales[idx]
                if (scale > 1.05f) {
                    drawCircle(
                        color = eqAccent.copy(alpha = 0.25f),
                        radius = nodeRadius * (scale * 1.45f),
                        center = pt
                    )
                }
                drawCircle(
                    color = if (isNodeActive) Color.White else eqAccent,
                    radius = nodeRadius * scale,
                    center = pt
                )
            }
        }

        // Bold uppercase frequency labels matching image_e8bc9f.png
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "60HZ", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = eqAccent)
            Text(text = "230HZ", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = eqAccent)
            Text(text = "910HZ", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = eqAccent)
            Text(text = "3.6KHZ", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = eqAccent)
            Text(text = "14KHZ", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = eqAccent)
        }
    }
}
