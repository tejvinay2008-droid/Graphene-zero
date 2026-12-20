package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoColors
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Compact, persistent liquid-glass Mini-Player anchored above [GrapheneBottomNavBar].
 * Features unified low-latency 120fps isolated 4-way gestures:
 * - Pull Up: smoothly lifts and opens NowPlayingScreen
 * - Swipe Right / Left: horizontal glide + opposite-edge entry for Next / Previous song
 * - Pull Down: elastic shrink + fade out to dismiss Mini-Player and stop playback
 * - Tap on track info: opens NowPlayingScreen; right-side IconButtons remain independent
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
    onDismissStop: () -> Unit = {},
    isFloatingAboveBottomNav: Boolean = false,
    modifier: Modifier = Modifier
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val primaryInk = if (isLightDock) Color(0xFF2D2328) else EchoOriginalTextPrimary
    val secondaryInk = if (isLightDock) Color(0xFF6B6468) else EchoOriginalTextSecondary
    val controlInk = if (isLightDock) Color(0xFF2D2328) else EchoOriginalControlTint

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val onBarClickState = rememberUpdatedState(onBarClick)
    val onNextClickState = rememberUpdatedState(onNextClick)
    val onPreviousClickState = rememberUpdatedState(onPreviousClick)
    val onDismissStopState = rememberUpdatedState(onDismissStop)

    // Gesture state: live primitive floats during active touch (zero coroutine churn/frame),
    // handed off smoothly to Animatable springs on release.
    val isDraggingActive = remember { mutableStateOf(false) }
    val liveDragX = remember { mutableFloatStateOf(0f) }
    val liveDragY = remember { mutableFloatStateOf(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val dismissFadeAlpha = remember { Animatable(1f) }
    val dismissScale = remember { Animatable(1f) }
    var lastSwipeDirection by remember { mutableIntStateOf(1) }

    LaunchedEffect(track.id) {
        isDraggingActive.value = false
        liveDragX.floatValue = 0f
        liveDragY.floatValue = 0f
        dragOffsetX.snapTo(0f)
        dragOffsetY.snapTo(0f)
        dismissFadeAlpha.snapTo(1f)
        dismissScale.snapTo(1f)
    }

    val deadzonePx = with(density) { 8.dp.sdp.toPx() }
    val swipeThresholdPx = with(density) { 48.dp.sdp.toPx() }
    val pullUpThresholdPx = with(density) { 32.dp.sdp.toPx() }
    val pullDownThresholdPx = with(density) { 42.dp.sdp.toPx() }
    val smallGuardPx = with(density) { 14.dp.sdp.toPx() }
    val maxHorizTravelPx = with(density) { 108.dp.sdp.toPx() }
    val maxVertTravelPx = with(density) { 86.dp.sdp.toPx() }
    val dismissSlideTargetPx = with(density) { 96.dp.sdp.toPx() }
    val flingVelocityThresholdPx = with(density) { 650.dp.sdp.toPx() }
    val trackSlidePx = with(density) { 28.dp.sdp.toPx().toInt().coerceAtLeast(12) }

    val swipeSettleSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 480f) }
    val pullUpSettleSpring = remember { spring<Float>(dampingRatio = 0.82f, stiffness = 520f) }
    val cancelSettleSpring = remember { spring<Float>(dampingRatio = 0.74f, stiffness = 500f) }

    fun rubberBand(raw: Float, maxTravel: Float): Float =
        raw / (1f + abs(raw) / maxTravel * 0.45f)

    val corner = if (isFloatingAboveBottomNav) 18.dp.sdp else 22.dp.sdp
    val shape = if (isFloatingAboveBottomNav) {
        RoundedCornerShape(corner)
    } else {
        RoundedCornerShape(topStart = corner, topEnd = corner)
    }

    EchoFrostedGlassDockSurface(
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isFloatingAboveBottomNav) {
                    Modifier.padding(horizontal = 12.dp.sdp)
                } else {
                    Modifier.windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    )
                }
            )
            .graphicsLayer {
                val curX = if (isDraggingActive.value) liveDragX.floatValue else dragOffsetX.value
                val curY = if (isDraggingActive.value) liveDragY.floatValue else dragOffsetY.value
                val horizProgress = (abs(curX) / maxHorizTravelPx).coerceIn(0f, 1f)
                val upProgress = ((-curY) / maxVertTravelPx).coerceIn(0f, 1f)
                val downProgress = (curY / maxVertTravelPx).coerceIn(0f, 1f)

                translationX = curX
                translationY = curY
                scaleX = (1f - horizProgress * 0.02f + upProgress * 0.03f - downProgress * 0.06f) * dismissScale.value
                scaleY = (1f + upProgress * 0.03f - downProgress * 0.06f) * dismissScale.value
                rotationZ = (curX / maxHorizTravelPx) * 1.8f
                alpha = dismissFadeAlpha.value * (1f - downProgress * 0.55f)
            }
            .pointerInput(Unit) {
                var settleJob: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var lockedAxis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockAnchorDx = 0f
                    var lockAnchorDy = 0f
                    var cancelled = false
                    var lastUpConsumedByChild = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            tracker.addPosition(change.uptimeMillis, change.position)
                            lastUpConsumedByChild = change.isConsumed
                            if (lockedAxis != 0) {
                                change.consume()
                            }
                            break
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y

                        if (lockedAxis == 0) {
                            val absX = abs(totalDx)
                            val absY = abs(totalDy)
                            if (absX > deadzonePx || absY > deadzonePx) {
                                if (absX > absY * 1.15f) {
                                    lockedAxis = 1
                                } else if (absY > absX * 1.15f) {
                                    lockedAxis = 2
                                } else if (maxOf(absX, absY) > deadzonePx * 1.6f) {
                                    lockedAxis = if (absX >= absY) 1 else 2
                                }
                                if (lockedAxis != 0) {
                                    settleJob?.cancel()
                                    lockAnchorDx = totalDx
                                    lockAnchorDy = totalDy
                                    liveDragX.floatValue = 0f
                                    liveDragY.floatValue = 0f
                                    isDraggingActive.value = true
                                }
                            }
                        }

                        if (lockedAxis != 0) {
                            change.consume()
                            if (lockedAxis == 1) {
                                liveDragX.floatValue = rubberBand(totalDx - lockAnchorDx, maxHorizTravelPx)
                            } else {
                                liveDragY.floatValue = rubberBand(totalDy - lockAnchorDy, maxVertTravelPx)
                            }
                        }
                    }

                    if (lockedAxis == 0) {
                        if (!cancelled && !lastUpConsumedByChild) {
                            onBarClickState.value()
                        }
                        return@awaitEachGesture
                    }

                    val releaseX = liveDragX.floatValue
                    val releaseY = liveDragY.floatValue

                    if (cancelled) {
                        settleJob = coroutineScope.launch {
                            dragOffsetX.snapTo(releaseX)
                            dragOffsetY.snapTo(releaseY)
                            isDraggingActive.value = false
                            launch { dragOffsetX.animateTo(0f, cancelSettleSpring) }
                            launch { dragOffsetY.animateTo(0f, cancelSettleSpring) }
                        }
                        return@awaitEachGesture
                    }

                    val velocity = tracker.calculateVelocity()
                    if (lockedAxis == 1) {
                        val vx = velocity.x
                        when {
                            releaseX > swipeThresholdPx || (vx > flingVelocityThresholdPx && releaseX > smallGuardPx) -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastSwipeDirection = 1
                                onNextClickState.value()
                                settleJob = coroutineScope.launch {
                                    dragOffsetX.snapTo(releaseX)
                                    isDraggingActive.value = false
                                    dragOffsetX.animateTo(0f, swipeSettleSpring)
                                }
                            }
                            releaseX < -swipeThresholdPx || (vx < -flingVelocityThresholdPx && releaseX < -smallGuardPx) -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastSwipeDirection = -1
                                onPreviousClickState.value()
                                settleJob = coroutineScope.launch {
                                    dragOffsetX.snapTo(releaseX)
                                    isDraggingActive.value = false
                                    dragOffsetX.animateTo(0f, swipeSettleSpring)
                                }
                            }
                            else -> {
                                settleJob = coroutineScope.launch {
                                    dragOffsetX.snapTo(releaseX)
                                    isDraggingActive.value = false
                                    dragOffsetX.animateTo(0f, cancelSettleSpring)
                                }
                            }
                        }
                    } else {
                        val vy = velocity.y
                        when {
                            releaseY < -pullUpThresholdPx || (vy < -flingVelocityThresholdPx && releaseY < -smallGuardPx) -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBarClickState.value()
                                settleJob = coroutineScope.launch {
                                    dragOffsetY.snapTo(releaseY)
                                    isDraggingActive.value = false
                                    dragOffsetY.animateTo(0f, pullUpSettleSpring)
                                }
                            }
                            releaseY > pullDownThresholdPx || (vy > flingVelocityThresholdPx && releaseY > smallGuardPx) -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                settleJob = coroutineScope.launch {
                                    dragOffsetY.snapTo(releaseY)
                                    isDraggingActive.value = false
                                    val slideJob = launch {
                                        dragOffsetY.animateTo(
                                            targetValue = dismissSlideTargetPx,
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    val fadeJob = launch {
                                        dismissFadeAlpha.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    val scaleJob = launch {
                                        dismissScale.animateTo(
                                            targetValue = 0.92f,
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    slideJob.join()
                                    fadeJob.join()
                                    scaleJob.join()
                                    onDismissStopState.value()
                                }
                            }
                            else -> {
                                settleJob = coroutineScope.launch {
                                    dragOffsetY.snapTo(releaseY)
                                    isDraggingActive.value = false
                                    dragOffsetY.animateTo(0f, cancelSettleSpring)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isFloatingAboveBottomNav) 12.dp.sdp else 14.dp.sdp,
                        vertical = if (isFloatingAboveBottomNav) 8.dp.sdp else 10.dp.sdp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active track thumbnail & metadata with swipe-direction glide & inner parallax
                AnimatedContent(
                    targetState = track,
                    contentKey = { it.id },
                    transitionSpec = {
                        val dir = lastSwipeDirection
                        (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -dir * trackSlidePx } +
                            fadeIn(tween(220, easing = FastOutSlowInEasing)))
                            .togetherWith(
                                slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { dir * trackSlidePx } +
                                    fadeOut(tween(180, easing = FastOutSlowInEasing))
                            )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            val curX = if (isDraggingActive.value) liveDragX.floatValue else dragOffsetX.value
                            translationX = curX * 0.28f
                        }
                        .padding(end = 6.dp.sdp),
                    label = "miniPlayerTrackSwipeTransition"
                ) { activeTrack ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MusicArtwork(
                            track = activeTrack,
                            modifier = Modifier.size(if (isFloatingAboveBottomNav) 44.dp.sdp else 52.dp.sdp),
                            cornerRadius = 10.dp.sdp
                        )

                        Spacer(modifier = Modifier.width(12.dp.sdp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTrack.title,
                                fontFamily = getFontFamilyFor(activeTrack.title),
                                fontSize = 15.5.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(2.dp.sdp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeTrack.isExplicit) {
                                    ExplicitBadge(tint = secondaryInk)
                                    Spacer(modifier = Modifier.width(5.dp.sdp))
                                }
                                Text(
                                    text = activeTrack.artist,
                                    fontFamily = getFontFamilyFor(activeTrack.artist),
                                    fontSize = 13.sp.ssp,
                                    fontWeight = FontWeight.Medium,
                                    color = secondaryInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp.sdp))

                // Independent Media Playback Controls (Favorite, Previous, Play, Next)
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
                            tint = controlInk,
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
                            tint = controlInk,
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
                                tint = controlInk,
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
                            tint = controlInk,
                            modifier = Modifier.size(26.dp.sdp)
                        )
                    }
                }
            }

            // Isolated GPU-scaled progress line at the very bottom edge of the bar
            LivePersistentMiniProgressBar(
                overrideProgress = progress,
                tintColor = controlInk
            )
        }
    }
}

@Composable
private fun LivePersistentMiniProgressBar(
    overrideProgress: Float?,
    tintColor: Color = EchoOriginalControlTint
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
    val animatedBarProgress by animateFloatAsState(
        targetValue = liveProgress,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "persistentMiniProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(tintColor.copy(alpha = 0.22f))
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
                    .background(tintColor.copy(alpha = 0.42f))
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
                .background(tintColor)
        )
    }
}
