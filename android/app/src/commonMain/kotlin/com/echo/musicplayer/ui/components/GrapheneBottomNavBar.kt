package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.echo.musicplayer.platform.echoClippedFrostBlur
import com.echo.musicplayer.platform.supportsTrueBackdropBlur
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.SearchIconPosition
import com.echo.musicplayer.ui.navigation.EchoScreen
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shared backdrop layer recorded by [EchoApp] behind floating bottom dock chrome so
 * [EchoFrostedGlassDockSurface] renders true GPU-blurred liquid glass across Android API 31+
 * with semi-transparent tinting and luminous glass rims.
 */
class EchoDockBackdropHolder(val layer: GraphicsLayer) {
    var rootOriginInRoot: Offset = Offset.Zero
    var hasValidFrame: Boolean = false
    var isRecording: Boolean = false

    fun canDraw(): Boolean =
        !isRecording &&
            hasValidFrame &&
            !layer.isReleased &&
            layer.size.width > 0 &&
            layer.size.height > 0
}

val LocalEchoDockBackdrop = staticCompositionLocalOf<EchoDockBackdropHolder?> { null }

/**
 * Semi-transparent liquid glass container shared by the floating Mini-Player, [GrapheneBottomNavBar],
 * and [BottomFrostedSearchButton]. Combines strong (~24dp) mirror-tiled GPU backdrop diffusion with
 * semi-transparent glass tinting, top inner highlight, and a luminous gradient rim.
 */
@Composable
fun EchoFrostedGlassDockSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    blurRadiusDp: Dp = 14.dp,
    isLiquidTrack: Boolean = false,
    enableBackdropBlur: Boolean = true,
    ambientEdgeColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val backdropHolder = LocalEchoDockBackdrop.current
    val supportsBlur = remember(enableBackdropBlur) { enableBackdropBlur && supportsTrueBackdropBlur() }
    val density = LocalDensity.current
    val blurRadiusPx = remember(density, blurRadiusDp) { with(density) { blurRadiusDp.toPx() } }
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val showAmbientEdge = ambientEdgeColor != null &&
        (glassSurface.appStyleMode == AppStyleMode.AMBIENT_THEME || glassSurface.appStyleMode == AppStyleMode.FROST_GLASS_THEME)

    val pillFillColor = remember(isLightDock, glassSurface.appStyleMode, isLiquidTrack, enableBackdropBlur) {
        if (isLightDock) {
            if (isLiquidTrack) Color(0xFFF6F5F7).copy(alpha = 0.42f) else Color(0xFFFBFBFB).copy(alpha = 0.72f)
        } else if (isLiquidTrack) {
            when (glassSurface.appStyleMode) {
                AppStyleMode.DEFAULT_THEME -> Color(0xFF161318).copy(alpha = 0.28f)
                AppStyleMode.AMBIENT_THEME -> Color(0xFF161318).copy(alpha = 0.26f)
                AppStyleMode.FROST_GLASS_THEME -> Color(0xFF1E1922).copy(alpha = 0.24f)
            }
        } else if (!enableBackdropBlur) {
            Color(0xFF2D2328).copy(alpha = 0.94f)
        } else {
            when (glassSurface.appStyleMode) {
                AppStyleMode.DEFAULT_THEME -> Color(0xFF1E181B).copy(alpha = 0.34f)
                AppStyleMode.AMBIENT_THEME -> Color(0xFF1E181B).copy(alpha = 0.32f)
                AppStyleMode.FROST_GLASS_THEME -> Color(0xFF2D2328).copy(alpha = 0.30f)
            }
        }
    }
    val sheenBrush = remember(isLightDock, isLiquidTrack) {
        if (isLightDock) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.36f),
                0.45f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.Transparent
            )
        } else if (isLiquidTrack) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.20f),
                0.36f to Color.White.copy(alpha = 0.03f),
                0.80f to Color.Transparent,
                1.0f to Color.White.copy(alpha = 0.09f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.12f),
                0.45f to Color.White.copy(alpha = 0.02f),
                1.0f to Color.Transparent
            )
        }
    }
    val borderBrush = remember(isLightDock, isLiquidTrack) {
        if (isLightDock) {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.88f),
                0.48f to Color(0xFF2D2328).copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.58f)
            )
        } else if (isLiquidTrack) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.54f),
                0.28f to Color.White.copy(alpha = 0.20f),
                0.52f to Color.White.copy(alpha = 0.12f),
                0.80f to Color.White.copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.36f)
            )
        } else {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.38f),
                0.48f to Color.White.copy(alpha = 0.10f),
                1.0f to Color.White.copy(alpha = 0.24f)
            )
        }
    }
    val pillOriginHolder = remember {
        object {
            var origin: Offset = Offset.Zero
        }
    }

    Box(
        modifier = modifier
            .then(
                if (showAmbientEdge && ambientEdgeColor != null) {
                    Modifier.drawBehind {
                        // Subtle bottom under-glow bleed matching liquid-glass dock ambient reflection
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ambientEdgeColor.copy(alpha = 0.16f),
                                    ambientEdgeColor.copy(alpha = 0.06f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 1.15f),
                                radius = (size.width * 0.52f).coerceAtLeast(size.height * 1.4f)
                            ),
                            topLeft = Offset(-size.width * 0.08f, size.height * 0.42f),
                            size = Size(size.width * 1.16f, size.height * 0.95f)
                        )
                    }
                } else {
                    Modifier
                }
            )
            .shadow(
                elevation = 10.dp.sdp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.26f),
                spotColor = Color.Black.copy(alpha = 0.34f)
            )
            .onGloballyPositioned { coords ->
                pillOriginHolder.origin = coords.positionInRoot()
            }
            .clip(shape)
    ) {
        if (supportsBlur && backdropHolder != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .echoClippedFrostBlur(blurRadiusPx = blurRadiusPx, frostedAlpha = 1f)
                    .drawBehind {
                        if (backdropHolder.canDraw()) {
                            val dx = backdropHolder.rootOriginInRoot.x - pillOriginHolder.origin.x
                            val dy = backdropHolder.rootOriginInRoot.y - pillOriginHolder.origin.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropHolder.layer)
                            }
                        }
                    }
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(pillFillColor)
                .background(sheenBrush)
                .then(
                    if (showAmbientEdge && ambientEdgeColor != null) {
                        Modifier.background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.68f to Color.Transparent,
                                1.0f to ambientEdgeColor.copy(alpha = 0.14f)
                            )
                        )
                    } else {
                        Modifier
                    }
                )
                .border(width = if (isLiquidTrack) 1.15.dp.sdp else 1.15.dp.sdp, brush = borderBrush, shape = shape)
                .then(
                    if (showAmbientEdge && ambientEdgeColor != null) {
                        Modifier.border(
                            width = 1.dp.sdp,
                            brush = Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1.0f to ambientEdgeColor.copy(alpha = 0.22f)
                            ),
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
        )

        content()
    }
}

private data class BottomNavTabSpec(
    val label: String,
    val icon: ImageVector,
    val screen: EchoScreen
)

private val GRAPHENE_BOTTOM_TABS = listOf(
    BottomNavTabSpec("Home", Icons.Rounded.Home, EchoScreen.Home),
    BottomNavTabSpec("Playlist", Icons.AutoMirrored.Rounded.QueueMusic, EchoScreen.Playlist),
    BottomNavTabSpec("Artist", Icons.Rounded.People, EchoScreen.Artists),
    BottomNavTabSpec("History", Icons.Rounded.History, EchoScreen.History),
    BottomNavTabSpec("Settings", Icons.Rounded.Settings, EchoScreen.Settings)
)

/**
 * Floating bottom navigation row housing Graphene Zero's compact swipeable pill bar
 * and optional matching circular Search button when [SearchIconPosition.BOTTOM] is active.
 */
@Composable
fun GrapheneBottomNavBarWithSearch(
    currentScreen: EchoScreen,
    pagerProgress: Float? = null,
    searchIconPosition: SearchIconPosition,
    ambientEdgeColor: Color? = null,
    onNavigate: (EchoScreen) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val windowInfo = LocalGrapheneWindowInfo.current
    val isNarrowPhone = windowInfo.isNarrowPhone
    val barHeight = if (isNarrowPhone) 48.dp.sdp else 52.dp.sdp
    val outerHorizontalPad = if (isNarrowPhone) 8.dp.sdp else 14.dp.sdp
    val searchGap = if (isNarrowPhone) 6.dp.sdp else 10.dp.sdp
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (windowInfo.isTablet) {
                        Modifier.widthIn(max = 440.dp).fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .padding(horizontal = outerHorizontalPad),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GrapheneBottomNavBar(
                currentScreen = currentScreen,
                pagerProgress = pagerProgress,
                ambientEdgeColor = ambientEdgeColor,
                onNavigate = onNavigate,
                modifier = if (searchIconPosition == SearchIconPosition.BOTTOM) {
                    Modifier
                        .weight(1f)
                        .height(barHeight)
                } else {
                    Modifier
                        .widthIn(max = 368.dp.sdp)
                        .fillMaxWidth()
                        .height(barHeight)
                }
            )

            AnimatedVisibility(
                visible = searchIconPosition == SearchIconPosition.BOTTOM,
                enter = fadeIn(tween(160)) + scaleIn(
                    initialScale = 0.84f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 560f)
                ),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.84f, animationSpec = tween(120))
            ) {
                Row {
                    Box(modifier = Modifier.width(searchGap))
                    BottomFrostedSearchButton(
                        size = barHeight,
                        ambientEdgeColor = ambientEdgeColor,
                        onClick = onSearchClick
                    )
                }
            }
        }
    }
}

/**
 * Compact Graphene Zero optical liquid-glass bottom pill bar with 1:1 finger-locked dragging,
 * raised refractive lens capsule, per-tab magnification & glow, and velocity-aware snapping.
 */
@Composable
fun GrapheneBottomNavBar(
    currentScreen: EchoScreen,
    pagerProgress: Float? = null,
    ambientEdgeColor: Color? = null,
    onNavigate: (EchoScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val isNarrowPhone = windowInfo.isNarrowPhone
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val onNavigateState = rememberUpdatedState(onNavigate)

    val settledIndex = remember(currentScreen) {
        GRAPHENE_BOTTOM_TABS.indexOfFirst { it.screen == currentScreen }
    }
    var visualSelectedTabIndex by remember {
        mutableStateOf(settledIndex.takeIf { it >= 0 })
    }
    val isGestureActiveState = remember { mutableStateOf(false) }
    val activeDragOffsetPx = remember { mutableFloatStateOf(0f) }
    val activeVelocityStretch = remember { mutableFloatStateOf(0f) }

    val slotWidthPxState = remember { mutableFloatStateOf(0f) }
    val trackHeightPxState = remember { mutableFloatStateOf(0f) }
    val slotWidthDp = with(density) { slotWidthPxState.floatValue.toDp() }
    val trackHeightDp = with(density) { trackHeightPxState.floatValue.toDp() }
    val horizontalInsetDp = if (isNarrowPhone) 2.5.dp.sdp else 4.dp.sdp
    val lensHorizontalBleedDp = if (isNarrowPhone) 1.5.dp.sdp else 2.5.dp.sdp
    val lensVerticalPopDp = if (isNarrowPhone) 5.dp.sdp else 6.dp.sdp
    val tabIconSize = if (isNarrowPhone) 16.5.dp.sdp else 18.dp.sdp
    val tabLabelFontSize = if (isNarrowPhone) 8.2.sp.ssp else 9.sp.ssp
    val horizontalInsetPx = with(density) { horizontalInsetDp.toPx() }
    val lensHorizontalBleedPx = with(density) { lensHorizontalBleedDp.toPx() }
    val maxLiftPx = with(density) { 1.dp.sdp.toPx() }

    val barExpandProgress = remember { Animatable(0f) }
    val lensOffsetPx = remember { Animatable(0f) }
    val lensExpandProgress = remember { Animatable(0f) }
    val lensVelocityStretch = remember { Animatable(0f) }
    val lensAlpha = remember { Animatable(if (settledIndex >= 0) 1f else 0f) }

    val downExpandSpec = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 520f) }
    val barSettleSpec = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 520f) }
    val tapGlideSpec = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 520f) }
    val dragSnapSpec = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 520f) }

    LaunchedEffect(settledIndex) {
        if (!isGestureActiveState.value) {
            val externalTarget = settledIndex.takeIf { it >= 0 }
            if (visualSelectedTabIndex != externalTarget) {
                visualSelectedTabIndex = externalTarget
            }
        }
    }

    LaunchedEffect(slotWidthPxState.floatValue) {
        val slotW = slotWidthPxState.floatValue
        if (slotW > 0f && !isGestureActiveState.value) {
            val targetIdx = visualSelectedTabIndex
            if (targetIdx != null) {
                lensOffsetPx.snapTo(targetIdx * slotW)
                lensAlpha.snapTo(1f)
            } else {
                lensAlpha.snapTo(0f)
            }
        }
    }

    LaunchedEffect(visualSelectedTabIndex) {
        if (!isGestureActiveState.value) {
            val targetIdx = visualSelectedTabIndex
            val slotW = slotWidthPxState.floatValue
            if (targetIdx != null && slotW > 0f) {
                launch { lensAlpha.animateTo(1f, tween(90)) }
                launch { lensOffsetPx.animateTo(targetIdx * slotW, tapGlideSpec) }
            } else if (targetIdx == null) {
                launch { lensAlpha.animateTo(0f, tween(110)) }
            }
        }
    }

    val activeTint = if (isLightDock) Color(0xFF2D2328) else Color.White
    val inactiveTint = if (isLightDock) Color(0xFF6B6468).copy(alpha = 0.78f) else Color(0xFFADA5A9).copy(alpha = 0.78f)
    val trackShape = RoundedCornerShape(32.dp.sdp)
    val lensShape = RoundedCornerShape(27.dp.sdp)
    val lensCornerRadiusPx = with(density) { 27.dp.sdp.toPx() }
    val outerRimStrokePx = with(density) { 1.05.dp.sdp.toPx() }
    val innerBevelStrokePx = with(density) { 0.85.dp.sdp.toPx() }
    val innerBevelInsetPx = with(density) { 1.2.dp.sdp.toPx() }

    Box(
        modifier = modifier
            .graphicsLayer {
                val p = barExpandProgress.value
                scaleX = lerp(1.0f, 1.028f, p)
                scaleY = lerp(1.0f, 1.045f, p)
            }
            .onSizeChanged { sz ->
                trackHeightPxState.floatValue = sz.height.toFloat()
                val usableW = (sz.width.toFloat() - horizontalInsetPx * 2f).coerceAtLeast(0f)
                slotWidthPxState.floatValue = if (usableW > 0f) usableW / GRAPHENE_BOTTOM_TABS.size else 0f
            }
            .pointerInput(horizontalInsetPx) {
                var expandAnimJob: Job? = null
                var releaseAnimJob: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slotW = slotWidthPxState.floatValue
                    if (slotW <= 0f) return@awaitEachGesture
                    val maxOffset = slotW * (GRAPHENE_BOTTOM_TABS.size - 1)
                    fun xToSlotIdx(x: Float): Int {
                        val relX = (x - horizontalInsetPx).coerceIn(0f, slotW * GRAPHENE_BOTTOM_TABS.size - 1f)
                        return (relX / slotW).toInt().coerceIn(0, GRAPHENE_BOTTOM_TABS.lastIndex)
                    }
                    fun xToClampedOffsetPx(x: Float): Float {
                        return (x - horizontalInsetPx - slotW * 0.5f).coerceIn(0f, maxOffset)
                    }

                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    releaseAnimJob?.cancel()
                    expandAnimJob?.cancel()

                    // Set active drag starting offset cleanly from current lens position
                    activeDragOffsetPx.floatValue = lensOffsetPx.value
                    activeVelocityStretch.floatValue = 0f
                    isGestureActiveState.value = true

                    var dragged = false
                    var totalAbsDragX = 0f
                    var lastHapticIdx = xToSlotIdx(down.position.x)
                    var latestX = down.position.x

                    // Immediate ACTION_DOWN bar + lens expansion
                    expandAnimJob = coroutineScope.launch {
                        launch { barExpandProgress.animateTo(1f, downExpandSpec) }
                        launch { lensExpandProgress.animateTo(1f, downExpandSpec) }
                        if (lensAlpha.value < 0.99f) {
                            launch { lensAlpha.animateTo(1f, tween(80)) }
                        }
                    }

                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            tracker.addPosition(change.uptimeMillis, change.position)
                            latestX = change.position.x
                            change.consume()
                            break
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.positionChange().x
                        totalAbsDragX += abs(dx)
                        latestX = change.position.x
                        if (totalAbsDragX > viewConfiguration.touchSlop * 0.35f) {
                            dragged = true
                            change.consume()
                            val clampedOffset = xToClampedOffsetPx(latestX)
                            // Direct primitive float write -> 1:1 GPU tracking at 120fps with zero allocations
                            activeDragOffsetPx.floatValue = clampedOffset
                            val instVelocity = abs(tracker.calculateVelocity().x)
                            val targetStretch = (instVelocity / 2200f).coerceIn(0f, 1f)
                            activeVelocityStretch.floatValue =
                                activeVelocityStretch.floatValue * 0.65f + targetStretch * 0.35f
                            val hoveredIdx = (clampedOffset / slotW).roundToInt()
                                .coerceIn(0, GRAPHENE_BOTTOM_TABS.lastIndex)
                            if (hoveredIdx != lastHapticIdx) {
                                lastHapticIdx = hoveredIdx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }

                    if (cancelled) {
                        expandAnimJob?.cancel()
                        val cancelX = activeDragOffsetPx.floatValue
                        val cancelStretch = activeVelocityStretch.floatValue
                        val revertIdx = visualSelectedTabIndex
                        releaseAnimJob = coroutineScope.launch {
                            lensOffsetPx.snapTo(cancelX)
                            lensVelocityStretch.snapTo(cancelStretch)
                            isGestureActiveState.value = false
                            launch { barExpandProgress.animateTo(0f, barSettleSpec) }
                            launch { lensExpandProgress.animateTo(0f, barSettleSpec) }
                            launch { lensVelocityStretch.animateTo(0f, barSettleSpec) }
                            if (revertIdx != null) {
                                launch { lensOffsetPx.animateTo(revertIdx * slotW, dragSnapSpec) }
                            } else {
                                launch { lensAlpha.animateTo(0f, tween(110)) }
                            }
                        }
                        return@awaitEachGesture
                    }

                    val velocityX = tracker.calculateVelocity().x
                    val releaseOffsetX = if (dragged) activeDragOffsetPx.floatValue else lensOffsetPx.value
                    val releaseStretch = if (dragged) {
                        maxOf(activeVelocityStretch.floatValue, (abs(velocityX) / 2400f).coerceIn(0f, 1f))
                    } else {
                        0.32f
                    }
                    val targetIdx = if (dragged) {
                        val projectedOffset = (releaseOffsetX + velocityX * 0.045f).coerceIn(0f, maxOffset)
                        (projectedOffset / slotW).roundToInt().coerceIn(0, GRAPHENE_BOTTOM_TABS.lastIndex)
                    } else {
                        xToSlotIdx(latestX)
                    }

                    // Instant Frame-1 selection commit + smooth velocity-aware snap & release pulse
                    visualSelectedTabIndex = targetIdx
                    if (!dragged) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    val offsetSpec = if (dragged) dragSnapSpec else tapGlideSpec
                    releaseAnimJob = coroutineScope.launch {
                        lensOffsetPx.snapTo(releaseOffsetX)
                        lensVelocityStretch.snapTo(releaseStretch)
                        isGestureActiveState.value = false
                        launch {
                            lensOffsetPx.animateTo(
                                targetValue = targetIdx * slotW,
                                animationSpec = offsetSpec
                            )
                        }
                        if (!dragged && barExpandProgress.value < 0.72f) {
                            val pulseA = launch { barExpandProgress.animateTo(1f, downExpandSpec) }
                            val pulseB = launch { lensExpandProgress.animateTo(1f, downExpandSpec) }
                            pulseA.join()
                            pulseB.join()
                        } else {
                            expandAnimJob?.cancel()
                        }
                        launch { barExpandProgress.animateTo(0f, barSettleSpec) }
                        launch { lensExpandProgress.animateTo(0f, barSettleSpec) }
                        launch { lensVelocityStretch.animateTo(0f, barSettleSpec) }
                    }
            onNavigateState.value(GRAPHENE_BOTTOM_TABS[targetIdx].screen)
                }
            }
    ) {
        // Clipped recessed liquid-glass track pill beneath the floating lens
        EchoFrostedGlassDockSurface(
            shape = trackShape,
            isLiquidTrack = true,
            ambientEdgeColor = ambientEdgeColor,
            modifier = Modifier.matchParentSize()
        ) {}

        // Unclipped foreground stage so the optical liquid-glass lens rises visibly above/below the track
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterStart
        ) {
            if (slotWidthPxState.floatValue > 0f && trackHeightPxState.floatValue > 0f) {
                val lensWidthDp = slotWidthDp + lensHorizontalBleedDp * 2f
                val lensHeightDp = trackHeightDp + lensVerticalPopDp

                Box(
                    modifier = Modifier
                        .width(lensWidthDp)
                        .requiredHeight(lensHeightDp)
                        .graphicsLayer {
                            val rawOffset = if (isGestureActiveState.value) {
                                activeDragOffsetPx.floatValue
                            } else {
                                lensOffsetPx.value
                            }
                            translationX = rawOffset + horizontalInsetPx - lensHorizontalBleedPx
                            val p = lensExpandProgress.value
                            val stretch = if (isGestureActiveState.value) {
                                activeVelocityStretch.floatValue
                            } else {
                                lensVelocityStretch.value
                            }
                            // Stretch horizontally up to 1.14f & pop vertically on touch, compressing smoothly on fast flicks
                            scaleX = (lerp(1.0f, 1.045f, p) * lerp(1.0f, 1.09f, stretch)).coerceAtMost(1.14f)
                            scaleY = lerp(1.0f, 1.06f, p) * lerp(1.0f, 0.94f, stretch)
                            alpha = lensAlpha.value
                        }
                        .shadow(
                            elevation = 8.dp.sdp,
                            shape = lensShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.34f),
                            spotColor = Color.Black.copy(alpha = 0.44f)
                        )
                        .clip(lensShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val cr = CornerRadius(lensCornerRadiusPx, lensCornerRadiusPx)

                        // 1. Translucent luminous glass core tint (lets blurred page scroll softly beneath)
                        drawRoundRect(
                            color = if (isLightDock) {
                                Color.White.copy(alpha = 0.38f)
                            } else {
                                Color(0xFF18151C).copy(alpha = 0.26f)
                            },
                            cornerRadius = cr
                        )

                        // 2. Subtle horizontal edge darkening for curved domed glass feel
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.Black.copy(alpha = if (isLightDock) 0.10f else 0.16f),
                                0.22f to Color.White.copy(alpha = 0.04f),
                                0.50f to Color.White.copy(alpha = 0.08f),
                                0.78f to Color.White.copy(alpha = 0.04f),
                                1.0f to Color.Black.copy(alpha = if (isLightDock) 0.10f else 0.16f)
                            ),
                            cornerRadius = cr
                        )

                        // 3. Soft curved top inner specular crescent (refraction meniscus)
                        val topCrescentH = h * 0.28f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = if (isLightDock) 0.62f else 0.38f),
                                0.55f to Color.White.copy(alpha = if (isLightDock) 0.26f else 0.14f),
                                1.0f to Color.Transparent,
                                startY = 0f,
                                endY = topCrescentH
                            ),
                            topLeft = Offset(0f, 0f),
                            size = Size(w, topCrescentH),
                            cornerRadius = cr
                        )

                        // 4. Matching softer bottom inner bounce reflection
                        val botCrescentTop = h * 0.76f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color.White.copy(alpha = if (isLightDock) 0.18f else 0.08f),
                                1.0f to Color.White.copy(alpha = if (isLightDock) 0.48f else 0.24f),
                                startY = botCrescentTop,
                                endY = h
                            ),
                            topLeft = Offset(0f, botCrescentTop),
                            size = Size(w, h - botCrescentTop),
                            cornerRadius = cr
                        )

                        // 5. Crisp double-rim inner bevel: inset dark shadow + bright outer specular stroke
                        val insetHalf = innerBevelInsetPx
                        drawRoundRect(
                            color = Color.Black.copy(alpha = if (isLightDock) 0.16f else 0.38f),
                            topLeft = Offset(insetHalf, insetHalf),
                            size = Size((w - insetHalf * 2f).coerceAtLeast(0f), (h - insetHalf * 2f).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(
                                (lensCornerRadiusPx - insetHalf).coerceAtLeast(0f),
                                (lensCornerRadiusPx - insetHalf).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = innerBevelStrokePx)
                        )
                        val strokeHalf = outerRimStrokePx * 0.5f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = if (isLightDock) 0.92f else 0.72f),
                                0.42f to Color.White.copy(alpha = if (isLightDock) 0.32f else 0.18f),
                                0.64f to Color.White.copy(alpha = if (isLightDock) 0.28f else 0.15f),
                                1.0f to Color.White.copy(alpha = if (isLightDock) 0.80f else 0.54f)
                            ),
                            topLeft = Offset(strokeHalf, strokeHalf),
                            size = Size((w - outerRimStrokePx).coerceAtLeast(0f), (h - outerRimStrokePx).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(
                                (lensCornerRadiusPx - strokeHalf).coerceAtLeast(0f),
                                (lensCornerRadiusPx - strokeHalf).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = outerRimStrokePx)
                        )
                    }
                }
            }

            // 5 evenly spaced navigation tabs with continuous 120fps proximity swell, lift & soft active glow
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalInsetDp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GRAPHENE_BOTTOM_TABS.forEachIndexed { index, tab ->
                    val isSelected = visualSelectedTabIndex == index

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val slotW = slotWidthPxState.floatValue
                                val curOffset = if (isGestureActiveState.value) {
                                    activeDragOffsetPx.floatValue
                                } else {
                                    lensOffsetPx.value
                                }
                                val activeSlot = if (slotW > 0f && lensAlpha.value > 0.05f) {
                                    curOffset / slotW
                                } else {
                                    -10f
                                }
                                val proximity = (1f - abs(activeSlot - index)).coerceIn(0f, 1f)
                                val itemScale = lerp(1.0f, 1.14f, proximity)
                                scaleX = itemScale
                                scaleY = itemScale
                                translationY = lerp(0f, -maxLiftPx, proximity)
                            }
                            .padding(horizontal = if (isNarrowPhone) 1.dp.sdp else 2.dp.sdp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Subtle radial white icon glow inside lens
                        if (!isLightDock) {
                            Box(
                                modifier = Modifier
                                    .size(tabIconSize * 1.9f)
                                    .graphicsLayer {
                                        val slotW = slotWidthPxState.floatValue
                                        val curOffset = if (isGestureActiveState.value) {
                                            activeDragOffsetPx.floatValue
                                        } else {
                                            lensOffsetPx.value
                                        }
                                        val activeSlot = if (slotW > 0f && lensAlpha.value > 0.05f) {
                                            curOffset / slotW
                                        } else {
                                            -10f
                                        }
                                        val proximity = (1f - abs(activeSlot - index)).coerceIn(0f, 1f)
                                        alpha = proximity
                                        translationY = -maxLiftPx * 2.5f
                                    }
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.24f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        // Base inactive tint layer (#ADA5A9 at 78% alpha)
                        Column(
                            modifier = Modifier.graphicsLayer {
                                val slotW = slotWidthPxState.floatValue
                                val curOffset = if (isGestureActiveState.value) {
                                    activeDragOffsetPx.floatValue
                                } else {
                                    lensOffsetPx.value
                                }
                                val activeSlot = if (slotW > 0f && lensAlpha.value > 0.05f) {
                                    curOffset / slotW
                                } else {
                                    -10f
                                }
                                val proximity = (1f - abs(activeSlot - index)).coerceIn(0f, 1f)
                                alpha = 1f - proximity
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = inactiveTint,
                                modifier = Modifier.size(tabIconSize)
                            )
                            Text(
                                text = tab.label,
                                fontSize = tabLabelFontSize,
                                fontWeight = FontWeight.Medium,
                                color = inactiveTint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                lineHeight = 10.sp.ssp
                            )
                        }

                        // Active crisp luminous tint layer (#FFFFFF) inside optical lens
                        Column(
                            modifier = Modifier.graphicsLayer {
                                val slotW = slotWidthPxState.floatValue
                                val curOffset = if (isGestureActiveState.value) {
                                    activeDragOffsetPx.floatValue
                                } else {
                                    lensOffsetPx.value
                                }
                                val activeSlot = if (slotW > 0f && lensAlpha.value > 0.05f) {
                                    curOffset / slotW
                                } else {
                                    -10f
                                }
                                val proximity = (1f - abs(activeSlot - index)).coerceIn(0f, 1f)
                                alpha = proximity
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = activeTint,
                                modifier = Modifier.size(tabIconSize)
                            )
                            Text(
                                text = tab.label,
                                fontSize = tabLabelFontSize,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = activeTint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                                lineHeight = 10.sp.ssp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomFrostedSearchButton(
    size: Dp,
    ambientEdgeColor: Color? = null,
    onClick: () -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val interaction = remember { MutableInteractionSource() }
    val iconTint = if (isLightDock) Color(0xFF2D2328) else Color.White

    EchoFrostedGlassDockSurface(
        shape = CircleShape,
        isLiquidTrack = true,
        ambientEdgeColor = ambientEdgeColor,
        modifier = Modifier
            .size(size)
            .echoPressScale(interaction, 0.90f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EchoSearchLensIcon(
                tint = iconTint,
                size = 21.dp.sdp
            )
        }
    }
}
