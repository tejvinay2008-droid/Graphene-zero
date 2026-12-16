package com.echo.musicplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echo.musicplayer.ui.theme.EchoPrimary
import com.echo.musicplayer.ui.theme.EchoSecondary
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun WaveformVisualizer(
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    barCount: Int = 32,
    isPlaying: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "WaveformPulse")

    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulsePhase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        val totalSpacing = canvasWidth * 0.25f
        val availableBarWidth = (canvasWidth - totalSpacing) / barCount
        val barSpacing = totalSpacing / (barCount - 1).coerceAtLeast(1)

        val brush = Brush.verticalGradient(
            colors = listOf(EchoPrimary, EchoSecondary),
            startY = 0f,
            endY = canvasHeight
        )

        val baseHeights = listOf(
            0.25f, 0.4f, 0.7f, 0.9f, 0.6f, 0.35f, 0.5f, 0.8f,
            0.95f, 0.75f, 0.45f, 0.6f, 0.85f, 0.55f, 0.3f, 0.65f,
            0.9f, 0.7f, 0.4f, 0.6f, 0.85f, 0.5f, 0.35f, 0.75f,
            0.9f, 0.65f, 0.45f, 0.55f, 0.75f, 0.5f, 0.35f, 0.2f
        )

        for (i in 0 until barCount) {
            val base = baseHeights[i % baseHeights.size]
            val variance = if (isPlaying) {
                val offset = (i.toFloat() / barCount)
                (sin((pulsePhase + offset) * PI * 2.0).toFloat() * 0.25f)
            } else 0f

            val normalizedHeight = (base + variance).coerceIn(0.15f, 1.0f)
            val barHeightPx = canvasHeight * normalizedHeight
            val left = i * (availableBarWidth + barSpacing)
            val top = (canvasHeight - barHeightPx) / 2f

            drawRoundRect(
                brush = brush,
                topLeft = Offset(x = left, y = top),
                size = Size(width = availableBarWidth, height = barHeightPx),
                cornerRadius = CornerRadius(x = 4f, y = 4f)
            )
        }
    }
}
