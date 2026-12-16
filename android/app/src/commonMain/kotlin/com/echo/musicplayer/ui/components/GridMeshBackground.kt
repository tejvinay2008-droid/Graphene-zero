package com.echo.musicplayer.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echo.musicplayer.ui.theme.EchoGridLineAlpha
import com.echo.musicplayer.ui.theme.EchoGridLineColor

/**
 * Reusable Grid/Mesh Background component matching echo_grid_texture.png.
 * Caches grid Path geometry inside drawWithCache so recompositions and animations
 * incur zero line-path allocations or redundant geometry loops.
 */
@Composable
fun GridMeshBackground(
    modifier: Modifier = Modifier,
    lineColor: Color = EchoGridLineColor,
    cellSpacing: Dp = 44.dp,
    strokeWidth: Dp = 1.35.dp,
    alpha: Float = EchoGridLineAlpha
) {
    val strokeColor = lineColor.copy(alpha = alpha)
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val spacingPx = cellSpacing.toPx()
                val strokePx = strokeWidth.toPx()
                val strokeStyle = Stroke(width = strokePx)
                val gridPath = Path().apply {
                    var x = 0f
                    while (x <= size.width) {
                        moveTo(x, 0f)
                        lineTo(x, size.height)
                        x += spacingPx
                    }
                    var y = 0f
                    while (y <= size.height) {
                        moveTo(0f, y)
                        lineTo(size.width, y)
                        y += spacingPx
                    }
                }
                onDrawBehind {
                    drawPath(
                        path = gridPath,
                        color = strokeColor,
                        style = strokeStyle
                    )
                }
            }
    )
}

