package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Animated loading emblem backed by `res/raw/cd_loading_anim.mp4` on Android
 * (muted looping cracked-CD animation with floating musical notes) blended cleanly into `#000000`.
 */
@Composable
fun GrapheneLoadingAnimation(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 0.dp,
    tintFallback: Color = Color(0xFFADA5A9)
) {
    val shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RectangleShape
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        PlatformLoadingVideoAnimation(
            tintFallback = tintFallback,
            modifier = Modifier.fillMaxSize()
        )
        // Smooth radial + edge fade into #000000 black so the CD and notes sit cleanly without a boxy seam
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val dim = this.size.minDimension.coerceAtLeast(1f)
                    drawContent()
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.48f to Color.Transparent,
                                0.74f to Color.Black.copy(alpha = 0.42f),
                                0.90f to Color.Black.copy(alpha = 0.88f),
                                1.0f to Color.Black
                            ),
                            radius = dim * 0.56f
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.12f to Color.Transparent,
                            0.88f to Color.Transparent,
                            1.0f to Color.Black
                        )
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Black,
                            0.12f to Color.Transparent,
                            0.88f to Color.Transparent,
                            1.0f to Color.Black
                        )
                    )
                }
        )
    }
}

@Composable
expect fun PlatformLoadingVideoAnimation(
    tintFallback: Color,
    modifier: Modifier = Modifier
)

/**
 * Full-screen `#000000` cold-start intro video (`res/raw/graphene_intro_video.mp4`) pre-warmed
 * immediately at 0ms, starting playback after a 100ms (`0.1s`) delay while app state initializes
 * underneath, and crossfading out once both the video and app initialization complete.
 */
@Composable
expect fun GrapheneIntroVideoOverlay(
    isAppInitialized: Boolean,
    modifier: Modifier = Modifier,
    onStartExit: () -> Unit = {},
    onFinished: () -> Unit = {}
)
