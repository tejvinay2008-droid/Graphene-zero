package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.platform.AppBranding
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

val GrapheneSplashBackground = Color(0xFF121214)

/**
 * Lightweight, pure-Compose procedural circular + audio-waveform loading indicator.
 */
@Composable
fun GrapheneLoadingAnimation(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 0.dp,
    tintFallback: Color = Color(0xFFDAD4D7)
) {
    val shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RectangleShape
    val bgColor = if (cornerRadius > 0.dp) GrapheneSplashBackground.copy(alpha = 0.85f) else Color.Transparent
    val infiniteTransition = rememberInfiniteTransition(label = "grapheneProceduralLoader")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loaderRingRotation"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loaderWavePhase"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = this.size.minDimension
            val strokePx = (minDim * 0.065f).coerceIn(1.5.dp.toPx(), 3.2.dp.toPx())
            val inset = strokePx * 1.4f
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)

            // Subtle track ring
            drawArc(
                color = tintFallback.copy(alpha = 0.16f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx)
            )
            // Smooth rotating progress arc
            drawArc(
                color = tintFallback.copy(alpha = 0.88f),
                startAngle = sweepAngle,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Centered 3-bar soft equalizer waveform
            val barCount = 3
            val barWidth = (minDim * 0.075f).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val barGap = barWidth * 0.9f
            val totalWidth = barCount * barWidth + (barCount - 1) * barGap
            val startX = (this.size.width - totalWidth) / 2f
            val maxBarHeight = minDim * 0.36f
            val minBarHeight = minDim * 0.14f

            for (i in 0 until barCount) {
                val wave = (sin(wavePhase + i * 1.15f) + 1f) * 0.5f
                val barH = minBarHeight + (maxBarHeight - minBarHeight) * wave
                val x = startX + i * (barWidth + barGap)
                val y = (this.size.height - barH) / 2f
                val barColor = if (i == 2) Color(0xFFEF4444).copy(alpha = 0.9f) else tintFallback.copy(alpha = 0.86f)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

/**
 * Renders the new tactile audio-hardware app icon cleanly on each platform.
 */
@Composable
expect fun GrapheneAppIcon(modifier: Modifier = Modifier)

/**
 * Lightweight, instant-render dark charcoal (`#121214`) splash overlay displaying the centered
 * hardware app icon, `"GRAPHENE-0"` title, and a soft procedural Compose loading indicator
 * without video decoder overhead.
 */
@Composable
fun GrapheneSplashOverlay(
    isAppInitialized: Boolean,
    modifier: Modifier = Modifier,
    onStartExit: () -> Unit = {},
    onFinished: () -> Unit = {}
) {
    var safetyCeilingReached by remember { mutableStateOf(false) }
    var entranceSettled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entranceSettled = true
        delay(8_500L)
        safetyCeilingReached = true
    }

    val readyToExit = isAppInitialized || safetyCeilingReached
    LaunchedEffect(readyToExit) {
        if (readyToExit) {
            onStartExit()
        }
    }

    val exitEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val entranceScale by animateFloatAsState(
        targetValue = if (entranceSettled) 1.0f else 0.96f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "grapheneSplashEntranceScale"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (readyToExit) 0f else 1f,
        animationSpec = tween(durationMillis = 220, easing = exitEasing),
        label = "grapheneSplashExitAlpha"
    )

    LaunchedEffect(readyToExit, overlayAlpha) {
        if (readyToExit && overlayAlpha <= 0.01f) {
            onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(GrapheneSplashBackground),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = entranceScale
                scaleY = entranceScale
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            GrapheneAppIcon(
                modifier = Modifier.size(116.dp)
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = AppBranding.appNameUpper,
                color = Color(0xFFEAE6DF),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 4.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            GrapheneLoadingAnimation(
                size = 34.dp,
                cornerRadius = 0.dp,
                tintFallback = Color(0xFFDAD4D7)
            )
        }
    }
}
