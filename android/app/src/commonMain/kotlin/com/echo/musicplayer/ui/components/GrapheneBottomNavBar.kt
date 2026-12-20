package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
    blurRadiusDp: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val backdropHolder = LocalEchoDockBackdrop.current
    val supportsBlur = remember { supportsTrueBackdropBlur() }
    val density = LocalDensity.current
    val blurRadiusPx = remember(density, blurRadiusDp) { with(density) { blurRadiusDp.toPx() } }
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME

    val pillFillColor = remember(isLightDock, glassSurface.appStyleMode) {
        if (isLightDock) {
            Color(0xFFFBFBFB).copy(alpha = 0.52f)
        } else {
            when (glassSurface.appStyleMode) {
                AppStyleMode.DEFAULT_THEME -> Color(0xFF1E181B).copy(alpha = 0.44f)
                AppStyleMode.AMBIENT_THEME -> Color(0xFF1E181B).copy(alpha = 0.42f)
                AppStyleMode.FROST_GLASS_THEME -> Color(0xFF2D2328).copy(alpha = 0.38f)
            }
        }
    }
    val sheenBrush = remember(isLightDock) {
        if (isLightDock) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.28f),
                0.5f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.Transparent
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.10f),
                0.45f to Color.White.copy(alpha = 0.02f),
                1.0f to Color.Transparent
            )
        }
    }
    val borderBrush = remember(isLightDock) {
        if (isLightDock) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.65f),
                1.0f to Color(0xFF2D2328).copy(alpha = 0.16f)
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.28f),
                1.0f to Color.White.copy(alpha = 0.08f)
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
                .border(width = 1.dp.sdp, brush = borderBrush, shape = shape)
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
    searchIconPosition: SearchIconPosition,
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
                        onClick = onSearchClick
                    )
                }
            }
        }
    }
}

/**
 * Compact Graphene Zero liquid-glass bottom pill bar with 1:1 finger-locked continuous dragging,
 * whole-bar expansion spring, velocity-aware snapping, and zero per-frame Compose recompositions.
 */
@Composable
fun GrapheneBottomNavBar(
    currentScreen: EchoScreen,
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

    val slotWidthPxState = remember { mutableFloatStateOf(0f) }
    val slotWidthDp = with(density) { slotWidthPxState.floatValue.toDp() }
    val horizontalInsetDp = if (isNarrowPhone) 2.5.dp.sdp else 4.dp.sdp
    val tabIconSize = if (isNarrowPhone) 16.5.dp.sdp else 18.dp.sdp
    val tabLabelFontSize = if (isNarrowPhone) 8.2.sp.ssp else 9.sp.ssp
    val horizontalInsetPx = with(density) { horizontalInsetDp.toPx() }

    val barExpandProgress = remember { Animatable(0f) }
    val lensOffsetPx = remember { Animatable(0f) }
    val lensExpandProgress = remember { Animatable(0f) }
    val lensAlpha = remember { Animatable(if (settledIndex >= 0) 1f else 0f) }

    val downExpandSpec = remember { spring<Float>(dampingRatio = 0.65f, stiffness = 560f) }
    val barSettleSpec = remember { spring<Float>(dampingRatio = 0.78f, stiffness = 460f) }
    val tapGlideSpec = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 620f) }
    val dragSnapSpec = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 620f) }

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

    val lensFillColor = remember(isLightDock) {
        if (isLightDock) {
            Color(0xFF2D2328).copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.14f)
        }
    }
    val lensSheenBrush = remember(isLightDock) {
        if (isLightDock) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.25f),
                0.6f to Color.Transparent
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.14f),
                0.6f to Color.Transparent
            )
        }
    }
    val lensRimColor = remember(isLightDock) {
        if (isLightDock) {
            Color(0xFF2D2328).copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.30f)
        }
    }
    val activeTint = if (isLightDock) Color(0xFF2D2328) else Color.White
    val inactiveTint = if (isLightDock) Color(0xFF6B6468) else Color(0xFFADA5A9)

    EchoFrostedGlassDockSurface(
        shape = CircleShape,
        modifier = modifier
            .graphicsLayer {
                val p = barExpandProgress.value
                scaleX = lerp(1.0f, 1.035f, p)
                scaleY = lerp(1.0f, 1.06f, p)
            }
            .onSizeChanged { sz ->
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
                        val revertIdx = visualSelectedTabIndex
                        releaseAnimJob = coroutineScope.launch {
                            lensOffsetPx.snapTo(cancelX)
                            isGestureActiveState.value = false
                            launch { barExpandProgress.animateTo(0f, barSettleSpec) }
                            launch { lensExpandProgress.animateTo(0f, barSettleSpec) }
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
                    }
                    onNavigateState.value(GRAPHENE_BOTTOM_TABS[targetIdx].screen)
                }
            }
            .padding(horizontal = horizontalInsetDp, vertical = 4.dp.sdp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterStart
        ) {
            // Persistent glossy liquid-glass rounded capsule driven strictly via GPU graphicsLayer
            if (slotWidthPxState.floatValue > 0f) {
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = if (isGestureActiveState.value) {
                                activeDragOffsetPx.floatValue
                            } else {
                                lensOffsetPx.value
                            }
                            val p = lensExpandProgress.value
                            scaleX = lerp(1.0f, 1.14f, p)
                            scaleY = lerp(1.0f, 1.14f, p)
                            alpha = lensAlpha.value
                        }
                        .clip(CircleShape)
                        .background(lensFillColor)
                        .background(lensSheenBrush)
                        .border(
                            width = 1.dp.sdp,
                            color = lensRimColor,
                            shape = CircleShape
                        )
                )
            }

            // 5 evenly spaced navigation tabs with continuous 120fps proximity swell & tint crossfade
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GRAPHENE_BOTTOM_TABS.forEachIndexed { index, tab ->
                    val isSelected = visualSelectedTabIndex == index

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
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
                                val itemScale = lerp(1.0f, 1.12f, proximity)
                                scaleX = itemScale
                                scaleY = itemScale
                            }
                            .padding(horizontal = if (isNarrowPhone) 1.dp.sdp else 2.dp.sdp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Base inactive tint layer (#ADA5A9 in dark / #6B6468 in light)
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

                        // Active bright tint layer (#FFFFFF in dark / #2D2328 in light) smoothly crossfaded via GPU alpha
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
    onClick: () -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val isLightDock = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val interaction = remember { MutableInteractionSource() }
    val iconTint = if (isLightDock) Color(0xFF2D2328) else Color.White

    EchoFrostedGlassDockSurface(
        shape = CircleShape,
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
