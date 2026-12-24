package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.LocalEchoColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Shared snappy Compose animation timings used consistently across ECHO screens and components.
 */
object EchoAnimSpecs {
    const val PRESS_MS = 75
    const val PICK_UP_DIP_MS = 45
    const val PICK_UP_PULSE_MS = 165
    const val ICON_MS = 160
    const val TRACK_SWAP_MS = 240
    const val MODE_MORPH_MS = 240
    const val SHEET_MS = 240
    const val OPEN_MS = 260
    const val CROSSFADE_MS = 250

    val fluidFadeEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    val snappyFloatSpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 480f
    )

    val snappyMicroSpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 500f
    )

    val pressBounceSpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 700f
    )

    val snappyOffsetSpring = spring<IntOffset>(
        dampingRatio = 0.88f,
        stiffness = 480f
    )
}

/**
 * Shared transition-busy flag provided by [EchoApp] while non-adjacent tabs,
 * pager glides, or fullscreen sheets settle (~180ms), pausing background prefetch/samplers.
 */
val LocalEchoTransitionBusy = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Non-blocking, velocity-preserving tactile pick-up animation controller for song list and queue rows.
 * Single unified spring drives press-down -> release -> fluid pick-up settle with zero snap resets
 * or competing scale animations, running purely inside Modifier.graphicsLayer at 60/120fps.
 */
@Stable
class EchoSongPickUpState(private val scope: CoroutineScope) {
    val scaleAnim = Animatable(1f)
    val artworkScaleAnim = Animatable(1f)
    val highlightAlphaAnim = Animatable(0f)

    private val fluidSpring = EchoAnimSpecs.snappyMicroSpring

    fun onPressDown() {
        scope.launch {
            scaleAnim.animateTo(targetValue = 0.968f, animationSpec = fluidSpring)
        }
        scope.launch {
            artworkScaleAnim.animateTo(targetValue = 0.975f, animationSpec = fluidSpring)
        }
        scope.launch {
            highlightAlphaAnim.animateTo(targetValue = 0.45f, animationSpec = tween(70, easing = LinearOutSlowInEasing))
        }
    }

    fun onPressCancel() {
        scope.launch {
            scaleAnim.animateTo(targetValue = 1f, animationSpec = fluidSpring)
        }
        scope.launch {
            artworkScaleAnim.animateTo(targetValue = 1f, animationSpec = fluidSpring)
        }
        scope.launch {
            highlightAlphaAnim.animateTo(targetValue = 0f, animationSpec = tween(130, easing = FastOutSlowInEasing))
        }
    }

    fun triggerPickUp() {
        scope.launch {
            // Instant momentum-preserving release without multi-step tween stall
            if (scaleAnim.value > 0.988f) {
                scaleAnim.snapTo(0.976f)
            }
            scaleAnim.animateTo(targetValue = 1f, animationSpec = fluidSpring)
        }
        scope.launch {
            artworkScaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = fluidSpring,
                initialVelocity = 1.6f
            )
        }
        scope.launch {
            highlightAlphaAnim.snapTo(maxOf(highlightAlphaAnim.value, 0.85f))
            highlightAlphaAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = EchoAnimSpecs.PICK_UP_PULSE_MS, easing = FastOutSlowInEasing)
            )
        }
    }
}

@Composable
fun rememberSongPickUpState(interactionSource: MutableInteractionSource): EchoSongPickUpState {
    val scope = rememberCoroutineScope()
    val state = remember(scope) { EchoSongPickUpState(scope) }
    LaunchedEffect(interactionSource, state) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> state.onPressDown()
                is PressInteraction.Cancel -> state.onPressCancel()
                is PressInteraction.Release -> Unit
            }
        }
    }
    return state
}

/**
 * Applies single-spring GPU tactile press + tap pick-up scale, subtle lift, and pulse highlight to any song row.
 */
fun Modifier.echoSongPickUpContainer(
    pickUpState: EchoSongPickUpState,
    highlightColor: Color = Color(0xFFADA5A9)
): Modifier = this
    .graphicsLayer {
        val s = pickUpState.scaleAnim.value
        scaleX = s
        scaleY = s
        translationY = -(1f - s).coerceAtLeast(0f) * 26f
    }
    .drawWithContent {
        drawContent()
        val pulseAlpha = pickUpState.highlightAlphaAnim.value
        if (pulseAlpha > 0.005f) {
            drawRoundRect(
                color = highlightColor.copy(alpha = pulseAlpha * 0.14f),
                cornerRadius = CornerRadius(24f, 24f)
            )
        }
    }

/**
 * Applies a subtle GPU spring pop to the row's album artwork when picked up.
 */
fun Modifier.echoSongPickUpArtwork(
    pickUpState: EchoSongPickUpState
): Modifier = this.graphicsLayer {
    val s = pickUpState.artworkScaleAnim.value
    scaleX = s
    scaleY = s
}

/**
 * Applies lightweight GPU scale feedback when the given [interactionSource] is pressed.
 */
fun Modifier.echoPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = EchoAnimSpecs.pressBounceSpring,
        label = "echoPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Smoothly crossfades and subtly scales Play/Pause button content when [isPlaying] toggles.
 */
@Composable
fun EchoPlayPauseTransition(
    isPlaying: Boolean,
    content: @Composable (Boolean) -> Unit
) {
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            (fadeIn(tween(EchoAnimSpecs.ICON_MS, easing = LinearOutSlowInEasing)) +
                scaleIn(
                    initialScale = 0.84f,
                    animationSpec = EchoAnimSpecs.snappyMicroSpring
                ))
                .togetherWith(
                    fadeOut(tween(95, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.84f, animationSpec = tween(95, easing = FastOutSlowInEasing))
                )
        },
        label = "EchoPlayPauseTransition"
    ) { playing ->
        content(playing)
    }
}

/**
 * Crossfades and gently slides track metadata/artwork only when [contentKey] changes,
 * preserving in-place updates for the active track's non-key properties (like favorite state).
 */
@Composable
fun <T> EchoTrackSwapContent(
    targetKey: T,
    contentKey: (T) -> Any? = { it },
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = targetKey,
        contentKey = contentKey,
        transitionSpec = {
            (fadeIn(tween(EchoAnimSpecs.TRACK_SWAP_MS, easing = LinearOutSlowInEasing)) +
                slideInVertically(EchoAnimSpecs.snappyOffsetSpring) { it / 12 } +
                scaleIn(
                    initialScale = 0.965f,
                    animationSpec = EchoAnimSpecs.snappyFloatSpring
                ))
                .togetherWith(
                    fadeOut(tween(115, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(135, easing = FastOutSlowInEasing)) { -it / 12 } +
                        scaleOut(
                            targetScale = 0.975f,
                            animationSpec = tween(135, easing = FastOutSlowInEasing)
                        )
                )
        },
        modifier = modifier,
        label = "EchoTrackSwapContent"
    ) { state ->
        content(state)
    }
}

/**
 * Subtle fade + scale-in + rise entrance modifier for floating modal dialogs.
 */
fun Modifier.echoDialogEntrance(): Modifier = composed {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        entered = true
    }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = EchoAnimSpecs.snappyFloatSpring,
        label = "echoDialogEntrance"
    )
    this.graphicsLayer {
        alpha = progress.coerceIn(0f, 1f)
        val scale = 0.94f + 0.06f * progress
        scaleX = scale
        scaleY = scale
        translationY = (1f - progress) * 16f
    }
}

/**
 * Full-screen 60/120fps launch loading overlay displayed immediately while library state hydrates,
 * keeping all animations on Modifier.graphicsLayer with zero layout passes or placeholder leaks.
 */
@Composable
fun EchoLaunchLoadingOverlay(
    modifier: Modifier = Modifier
) {
    val wordmarkColor = Color(0xFFEAE6DF)
    val infiniteTransition = rememberInfiniteTransition(label = "echoLaunchLoader")
    val wordmarkAlpha by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "launchWordmarkAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GrapheneSplashBackground),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            GrapheneAppIcon(
                modifier = Modifier.size(116.dp)
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = com.echo.musicplayer.platform.AppBranding.appNameUpper,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 4.sp,
                color = wordmarkColor,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            GrapheneLoadingAnimation(
                size = 34.dp,
                cornerRadius = 0.dp
            )
        }
    }
}
