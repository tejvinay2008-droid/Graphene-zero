package com.echo.musicplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ai.artist.ArtistImageRetrievalEngine
import com.echo.musicplayer.ai.artwork.ArtworkRetrievalEngine
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.image.AnimatedGifArtwork
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface

@Composable
fun MusicArtwork(
    track: Track,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    enableVideoPlayback: Boolean = false,
    showBorder: Boolean = true,
    targetSizePx: Int = if (cornerRadius == 0.dp || cornerRadius >= 20.dp) {
        ArtworkCache.HERO_ARTWORK_SIZE_PX
    } else {
        ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX
    }
) {
    val shape = RoundedCornerShape(cornerRadius)
    val artworkKey = track.artworkUri.trim()

    Box(
        modifier = modifier
            .clip(shape)
            .then(if (showBorder) Modifier.border(1.dp, Color(0x22FFFFFF), shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (artworkKey.isNotEmpty() && !artworkKey.startsWith("artwork/")) {
            GrapheneCoverMedia(
                coverUri = artworkKey,
                mediaType = detectCoverMediaType(artworkKey),
                modifier = Modifier.fillMaxSize(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                showBottomFade = false,
                enableVideoPlayback = enableVideoPlayback,
                trackId = track.id,
                albumId = track.albumId,
                artistName = track.artist,
                targetSizePx = targetSizePx,
                fallback = {
                    AlbumArtwork(
                        primaryColor = Color(0xFF382E33),
                        secondaryColor = Color(0xFF2D2328),
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = cornerRadius,
                        showBorder = showBorder,
                        label = null
                    )
                }
            )
        } else {
            // Styled #382E33 tonal cover card with crisp centered music-note emblem
            AlbumArtwork(
                primaryColor = Color(0xFF382E33),
                secondaryColor = Color(0xFF2D2328),
                modifier = Modifier.fillMaxSize(),
                cornerRadius = cornerRadius,
                showBorder = showBorder,
                label = null
            )
        }
    }
}

@Composable
fun ViewsArtwork(modifier: Modifier = Modifier) {
    // Drake - Views (Iconic CN Tower observation deck with cloudy overcast sky and silhouette)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Overcast sky vertical gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF88959E),
                    Color(0xFF6B7A85),
                    Color(0xFF4C5862),
                    Color(0xFF333D45)
                )
            ),
            size = size
        )

        // Soft overcast clouds
        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = w * 0.5f,
            center = Offset(w * 0.8f, h * 0.28f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = w * 0.4f,
            center = Offset(w * 0.65f, h * 0.55f)
        )

        // Concrete Tower Shaft below pod
        val shaftLeft = w * 0.14f
        val shaftWidth = w * 0.24f
        drawRect(
            color = Color(0xFF262E34),
            topLeft = Offset(shaftLeft, h * 0.62f),
            size = Size(shaftWidth, h * 0.38f)
        )
        // Fluted concrete lines on shaft
        for (i in 0..3) {
            val lx = shaftLeft + shaftWidth * (0.2f + i * 0.25f)
            drawLine(
                color = Color(0xFF3B464E),
                start = Offset(lx, h * 0.64f),
                end = Offset(lx, h),
                strokeWidth = 2f
            )
        }

        // Lower conical underside sloping outward up to observation deck
        val conePath = Path().apply {
            moveTo(shaftLeft, h * 0.65f)
            lineTo(w * 0.05f, h * 0.52f)
            lineTo(w * 0.56f, h * 0.52f)
            lineTo(shaftLeft + shaftWidth, h * 0.65f)
            close()
        }
        drawPath(
            conePath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF7A8892), Color(0xFF434E57), Color(0xFF232A30)),
                startY = h * 0.52f,
                endY = h * 0.65f
            )
        )

        // Main cylindrical observation deck (Lower level)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFE4EAEE), Color(0xFFBCC6CC), Color(0xFF86929A)),
                startY = h * 0.38f,
                endY = h * 0.52f
            ),
            topLeft = Offset(w * 0.04f, h * 0.38f),
            size = Size(w * 0.54f, h * 0.14f),
            cornerRadius = CornerRadius(6f)
        )

        // Main observation window band
        drawRect(
            color = Color(0xFF181F24),
            topLeft = Offset(w * 0.04f, h * 0.43f),
            size = Size(w * 0.54f, h * 0.055f)
        )
        // Vertical mullions / window panes
        for (i in 0..10) {
            val wx = w * (0.05f + i * 0.05f)
            drawLine(
                color = Color(0xFF909BA2),
                start = Offset(wx, h * 0.43f),
                end = Offset(wx, h * 0.485f),
                strokeWidth = 1.8f
            )
        }

        // Upper deck tier
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFD6DEE3), Color(0xFFA2ADB5)),
                startY = h * 0.28f,
                endY = h * 0.38f
            ),
            topLeft = Offset(w * 0.08f, h * 0.28f),
            size = Size(w * 0.45f, h * 0.10f),
            cornerRadius = CornerRadius(4f)
        )

        // Upper window band
        drawRect(
            color = Color(0xFF1E262C),
            topLeft = Offset(w * 0.08f, h * 0.315f),
            size = Size(w * 0.45f, h * 0.04f)
        )
        for (i in 0..8) {
            val wx = w * (0.09f + i * 0.05f)
            drawLine(
                color = Color(0xFF808B92),
                start = Offset(wx, h * 0.315f),
                end = Offset(wx, h * 0.355f),
                strokeWidth = 1.5f
            )
        }

        // Roof railing and platform
        drawRect(
            color = Color(0xFF2A343C),
            topLeft = Offset(w * 0.10f, h * 0.26f),
            size = Size(w * 0.40f, h * 0.02f)
        )

        // Tiny Drake sitting on the roof edge (silhouette)
        val drakeX = w * 0.42f
        val drakeY = h * 0.23f
        // Head
        drawCircle(
            color = Color(0xFF12161A),
            radius = w * 0.016f,
            center = Offset(drakeX, drakeY)
        )
        // Torso & jacket
        drawRoundRect(
            color = Color(0xFF161C20),
            topLeft = Offset(drakeX - w * 0.016f, drakeY + h * 0.007f),
            size = Size(w * 0.032f, h * 0.024f),
            cornerRadius = CornerRadius(2f)
        )
        // Dangling legs over roof edge
        drawLine(
            color = Color(0xFF0F1316),
            start = Offset(drakeX, drakeY + h * 0.031f),
            end = Offset(drakeX + w * 0.004f, drakeY + h * 0.052f),
            strokeWidth = 2.5f
        )
    }
}

@Composable
fun MontagemCoralArtwork(modifier: Modifier = Modifier) {
    // Montagem Coral - dark floral gothic with white frame and text
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF2A2422), Color(0xFF141110), Color(0xFF0A0909))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                color = Color(0xFF8B2500).copy(alpha = 0.25f),
                radius = w * 0.28f,
                center = Offset(w * 0.25f, h * 0.75f)
            )
            drawCircle(
                color = Color(0xFFD97706).copy(alpha = 0.2f),
                radius = w * 0.22f,
                center = Offset(w * 0.75f, h * 0.35f)
            )
            drawCircle(
                color = Color(0xFF451A03).copy(alpha = 0.3f),
                radius = w * 0.3f,
                center = Offset(w * 0.65f, h * 0.8f)
            )

            drawRect(
                color = Color.White.copy(alpha = 0.8f),
                topLeft = Offset(w * 0.12f, h * 0.12f),
                size = Size(w * 0.76f, h * 0.76f),
                style = Stroke(width = 1.8f)
            )

            drawRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.16f, h * 0.16f),
                size = Size(w * 0.68f, h * 0.68f),
                style = Stroke(width = 0.8f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = "MONTAGEM",
                color = Color(0xFFE2E8F0),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )
            Text(
                text = "CORAL",
                color = Color(0xFFFFFFFF),
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            )
        }
    }
}

@Composable
fun MurderInMyMindArtwork(modifier: Modifier = Modifier) {
    // Kordhell - Murder In My Mind (Cyber / Neon Blue & Magenta Skull)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF040306)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.46f

            drawCircle(
                color = Color(0xFF00B4D8).copy(alpha = 0.35f),
                radius = w * 0.36f,
                center = Offset(cx - w * 0.12f, cy)
            )
            drawCircle(
                color = Color(0xFFD8007E).copy(alpha = 0.35f),
                radius = w * 0.36f,
                center = Offset(cx + w * 0.12f, cy)
            )

            val craniumRadius = w * 0.26f
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF00E5FF), Color(0xFF0077B6), Color(0xFF8338EC), Color(0xFFFF007F)),
                    start = Offset(cx - craniumRadius, cy - craniumRadius),
                    end = Offset(cx + craniumRadius, cy + craniumRadius)
                ),
                radius = craniumRadius,
                center = Offset(cx, cy - h * 0.05f)
            )

            val cheekPath = Path().apply {
                moveTo(cx - craniumRadius * 0.85f, cy)
                lineTo(cx - craniumRadius * 0.55f, cy + h * 0.2f)
                lineTo(cx + craniumRadius * 0.55f, cy + h * 0.2f)
                lineTo(cx + craniumRadius * 0.85f, cy)
                close()
            }
            drawPath(
                cheekPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF7209B7), Color(0xFFF72585), Color(0xFF240046)),
                    startY = cy,
                    endY = cy + h * 0.2f
                )
            )

            for (i in -3..3) {
                drawRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(cx + i * (w * 0.038f) - w * 0.012f, cy + h * 0.16f),
                    size = Size(w * 0.024f, h * 0.055f)
                )
            }

            val eyeRadius = w * 0.08f
            drawCircle(
                color = Color(0xFF05030A),
                radius = eyeRadius,
                center = Offset(cx - w * 0.12f, cy - h * 0.04f)
            )
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = 0.8f),
                radius = eyeRadius,
                center = Offset(cx - w * 0.12f, cy - h * 0.04f),
                style = Stroke(width = 1.8f)
            )

            drawCircle(
                color = Color(0xFF05030A),
                radius = eyeRadius,
                center = Offset(cx + w * 0.12f, cy - h * 0.04f)
            )
            drawCircle(
                color = Color(0xFFFF007F).copy(alpha = 0.8f),
                radius = eyeRadius,
                center = Offset(cx + w * 0.12f, cy - h * 0.04f),
                style = Stroke(width = 1.8f)
            )

            val nosePath = Path().apply {
                moveTo(cx, cy + h * 0.04f)
                lineTo(cx - w * 0.035f, cy + h * 0.1f)
                lineTo(cx + w * 0.035f, cy + h * 0.1f)
                close()
            }
            drawPath(nosePath, color = Color(0xFF05030A))
        }

        Text(
            text = "KORDHELL",
            color = Color(0xFFE2E8F0).copy(alpha = 0.85f),
            fontSize = 6.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
        )
    }
}

@Composable
fun ScopinArtwork(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09070B))
    ) {
        val w = size.width
        val h = size.height
        val lightSource = Offset(w * 0.78f, h * 0.28f)

        val conePath = Path().apply {
            moveTo(lightSource.x, lightSource.y)
            lineTo(0f, h * 0.55f)
            lineTo(0f, h)
            lineTo(w * 0.6f, h)
            close()
        }

        drawPath(
            conePath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFF1744),
                    Color(0xFFD50000).copy(alpha = 0.75f),
                    Color(0xFF880E4F).copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = lightSource,
                radius = w * 1.1f
            )
        )

        drawCircle(
            color = Color(0xFFFF8A80),
            radius = w * 0.05f,
            center = lightSource
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.025f,
            center = lightSource
        )
    }
}

@Composable
fun ScopinSlowedArtwork(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF19062E), Color(0xFF2E0854), Color(0xFF4C1D95))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            drawOval(
                color = Color(0xFF7C3AED),
                topLeft = Offset(cx - w * 0.42f, h * 0.22f),
                size = Size(w * 0.84f, h * 0.18f)
            )
            drawRoundRect(
                color = Color(0xFF5B21B6),
                topLeft = Offset(cx - w * 0.26f, h * 0.12f),
                size = Size(w * 0.52f, h * 0.2f),
                cornerRadius = CornerRadius(w * 0.08f)
            )
            drawRect(
                color = Color(0xFFC084FC),
                topLeft = Offset(cx - w * 0.26f, h * 0.27f),
                size = Size(w * 0.52f, h * 0.035f)
            )

            drawOval(
                color = Color(0xFF2E1065),
                topLeft = Offset(cx - w * 0.24f, h * 0.35f),
                size = Size(w * 0.48f, h * 0.4f)
            )

            drawLine(
                color = Color(0xFFE9D5FF),
                start = Offset(cx - w * 0.2f, h * 0.45f),
                end = Offset(cx + w * 0.2f, h * 0.45f),
                strokeWidth = 2.5f
            )

            val coatPath = Path().apply {
                moveTo(cx - w * 0.45f, h)
                lineTo(cx - w * 0.22f, h * 0.65f)
                lineTo(cx, h * 0.78f)
                lineTo(cx + w * 0.22f, h * 0.65f)
                lineTo(cx + w * 0.45f, h)
                close()
            }
            drawPath(coatPath, color = Color(0xFF1E0B38))
        }
    }
}

@Composable
fun MetamorphosisArtwork(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF050810)),
                    startY = 0f,
                    endY = h
                ),
                size = size
            )

            drawCircle(color = Color(0xFFFBBF24).copy(alpha = 0.5f), radius = w * 0.06f, center = Offset(w * 0.2f, h * 0.28f))
            drawCircle(color = Color(0xFFF87171).copy(alpha = 0.4f), radius = w * 0.045f, center = Offset(w * 0.35f, h * 0.32f))
            drawCircle(color = Color(0xFF60A5FA).copy(alpha = 0.45f), radius = w * 0.05f, center = Offset(w * 0.78f, h * 0.25f))

            val carPath = Path().apply {
                moveTo(w * 0.1f, h * 0.78f)
                lineTo(w * 0.22f, h * 0.62f)
                lineTo(w * 0.48f, h * 0.52f)
                lineTo(w * 0.78f, h * 0.58f)
                lineTo(w * 0.94f, h * 0.75f)
                lineTo(w * 0.94f, h * 0.85f)
                lineTo(w * 0.1f, h * 0.85f)
                close()
            }
            drawPath(
                carPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF334155)),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.85f)
                )
            )

            drawCircle(color = Color(0xFF020617), radius = w * 0.11f, center = Offset(w * 0.3f, h * 0.82f))
            drawCircle(color = Color(0xFF94A3B8), radius = w * 0.05f, center = Offset(w * 0.3f, h * 0.82f), style = Stroke(width = 2f))
            drawCircle(color = Color(0xFF020617), radius = w * 0.11f, center = Offset(w * 0.76f, h * 0.82f))
            drawCircle(color = Color(0xFF94A3B8), radius = w * 0.05f, center = Offset(w * 0.76f, h * 0.82f), style = Stroke(width = 2f))

            drawLine(
                color = Color(0xFFEF4444),
                start = Offset(w * 0.88f, h * 0.72f),
                end = Offset(w * 0.96f, h * 0.75f),
                strokeWidth = 3f
            )
        }
    }
}

@Composable
fun RaveArtwork(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFB91C1C), Color(0xFF7F1D1D), Color(0xFF450A0A), Color(0xFF150202))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            for (i in 0..6) {
                val startX = w * (0.15f + i * 0.12f)
                drawLine(
                    color = Color(0xFFDC2626).copy(alpha = 0.35f),
                    start = Offset(startX, h * 0.1f),
                    end = Offset(startX + (if (i % 2 == 0) 15f else -15f), h * 0.9f),
                    strokeWidth = 3.5f
                )
            }
        }

        Text(
            text = "RAVE",
            color = Color(0xFF150202),
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
    }
}

@Composable
fun ShootoutArtwork(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF141517))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Foggy atmospheric vertical gradient background
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4A4E53),
                        Color(0xFF2E3236),
                        Color(0xFF1B1D1F),
                        Color(0xFF101112),
                        Color(0xFF0C0D0E)
                    )
                ),
                size = size
            )

            // Misty clouds / fog bank in the top half
            drawCircle(
                color = Color.White.copy(alpha = 0.09f),
                radius = w * 0.55f,
                center = Offset(w * 0.4f, h * 0.25f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = w * 0.75f,
                center = Offset(w * 0.75f, h * 0.2f)
            )

            // Silhouetted misty pine trees / forest layer
            val treeColorFar = Color(0xFF1E2124).copy(alpha = 0.7f)
            val treeColorNear = Color(0xFF0D0E10)

            // Far trees
            val farTrees = listOf(
                Pair(0.08f, 0.42f),
                Pair(0.18f, 0.48f),
                Pair(0.32f, 0.40f),
                Pair(0.48f, 0.45f),
                Pair(0.62f, 0.38f),
                Pair(0.78f, 0.44f),
                Pair(0.92f, 0.41f)
            )
            for ((tx, ty) in farTrees) {
                val p = Path().apply {
                    moveTo(w * tx, h * (ty - 0.22f))
                    lineTo(w * (tx + 0.08f), h * ty)
                    lineTo(w * (tx - 0.08f), h * ty)
                    close()
                }
                drawPath(p, treeColorFar)
            }

            // Near trees (taller, darker, spanning the center)
            val nearTrees = listOf(
                Triple(0.02f, 0.52f, 0.35f),
                Triple(0.14f, 0.55f, 0.40f),
                Triple(0.25f, 0.50f, 0.32f),
                Triple(0.42f, 0.54f, 0.36f),
                Triple(0.55f, 0.48f, 0.30f),
                Triple(0.70f, 0.56f, 0.42f),
                Triple(0.85f, 0.52f, 0.38f),
                Triple(0.98f, 0.54f, 0.35f)
            )
            for ((tx, baseH, treeH) in nearTrees) {
                val p = Path().apply {
                    moveTo(w * tx, h * (baseH - treeH))
                    lineTo(w * (tx + 0.07f), h * (baseH - treeH * 0.6f))
                    lineTo(w * (tx + 0.05f), h * (baseH - treeH * 0.6f))
                    lineTo(w * (tx + 0.10f), h * (baseH - treeH * 0.25f))
                    lineTo(w * (tx + 0.07f), h * (baseH - treeH * 0.25f))
                    lineTo(w * (tx + 0.12f), h * baseH)
                    lineTo(w * (tx - 0.12f), h * baseH)
                    lineTo(w * (tx - 0.07f), h * (baseH - treeH * 0.25f))
                    lineTo(w * (tx - 0.10f), h * (baseH - treeH * 0.25f))
                    lineTo(w * (tx - 0.05f), h * (baseH - treeH * 0.6f))
                    lineTo(w * (tx - 0.07f), h * (baseH - treeH * 0.6f))
                    close()
                }
                drawPath(p, treeColorNear)
            }

            // Lower half dark fade
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFF0C0D0E).copy(alpha = 0.85f),
                        Color(0xFF0C0D0E)
                    ),
                    startY = h * 0.45f,
                    endY = h * 0.85f
                ),
                topLeft = Offset(0f, h * 0.45f),
                size = Size(w, h * 0.55f)
            )
        }

        // Bottom left text: "shootout" / "Julien Marchal & Izzamuzzic"
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            Text(
                text = "shootout",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF6B7280)
            )
            Text(
                text = "Julien Marchal & Izzamuzzic",
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF4B5563)
            )
        }
    }
}

@Composable
fun PlaylistArtwork(
    artworkType: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    showBorder: Boolean = true,
    useNaturalAspectRatio: Boolean = false,
    showBottomFade: Boolean = false,
    enableVideoPlayback: Boolean = false,
    onIntrinsicRatioResolved: ((Float) -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    val builtInPresets = remember { listOf("manu_chao", "chill", "metal", "phonk", "liked", "user", "downloaded") }
    val isBuiltInPreset = artworkType in builtInPresets || artworkType.isEmpty()

    var imageBitmap by remember(artworkType) {
        mutableStateOf(if (!isBuiltInPreset) ArtworkCache.getBitmap(artworkType) else null)
    }
    var mediaIntrinsicRatio by remember(artworkType) {
        mutableStateOf<Float?>(null)
    }

    LaunchedEffect(artworkType) {
        if (!isBuiltInPreset && imageBitmap == null) {
            imageBitmap = ArtworkCache.loadArtwork(artworkType)
        }
    }

    val aspectModifier = if (useNaturalAspectRatio) {
        val rawRatio = mediaIntrinsicRatio ?: imageBitmap?.let {
            it.width.toFloat() / it.height.coerceAtLeast(1).toFloat()
        }
        val ratio = rawRatio?.coerceIn(0.56f, 0.85f) ?: 0.76f
        Modifier.aspectRatio(ratio)
    } else {
        Modifier
    }

    val isTranslucentShell = LocalAppGlassSurface.current.isTranslucentShell
    val fadeModifier = if (isBuiltInPreset && showBottomFade && isTranslucentShell) {
        modifier
            .then(aspectModifier)
            .clip(shape)
            .then(if (showBorder) Modifier.border(1.dp, Color(0x22FFFFFF), shape) else Modifier)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White,
                        0.46f to Color.White,
                        0.66f to Color.White.copy(alpha = 0.66f),
                        0.82f to Color.White.copy(alpha = 0.28f),
                        0.93f to Color.White.copy(alpha = 0.08f),
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        modifier
            .then(aspectModifier)
            .clip(shape)
            .then(if (showBorder) Modifier.border(1.dp, Color(0x22FFFFFF), shape) else Modifier)
    }

    Box(
        modifier = fadeModifier,
        contentAlignment = Alignment.Center
    ) {
        if (!isBuiltInPreset) {
            GrapheneCoverMedia(
                coverUri = artworkType,
                mediaType = detectCoverMediaType(artworkType),
                modifier = Modifier.fillMaxSize(),
                contentDescription = "Playlist Cover",
                contentScale = contentScale,
                alignment = alignment,
                showBottomFade = showBottomFade,
                enableVideoPlayback = enableVideoPlayback,
                onIntrinsicRatioResolved = { ratio ->
                    mediaIntrinsicRatio = ratio
                    onIntrinsicRatioResolved?.invoke(ratio)
                },
                targetSizePx = if (cornerRadius == 0.dp || cornerRadius >= 20.dp) {
                    ArtworkCache.HERO_ARTWORK_SIZE_PX
                } else {
                    ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX
                },
                fallback = {
                    AlbumArtwork(
                        primaryColor = Color(0xFF382E33),
                        secondaryColor = Color(0xFF2D2328),
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = cornerRadius,
                        label = null
                    )
                }
            )
        } else {
            when (artworkType) {
                "manu_chao" -> ManuChaoArtwork()
                "chill" -> ChillArtwork()
                "metal" -> MetalArtwork()
                "phonk" -> PhonkArtwork()
                "downloaded" -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2D2328), Color(0xFF4C4B4D))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download Sub-Playlist",
                        tint = Color(0xFFADA5A9),
                        modifier = Modifier.size(44.dp)
                    )
                }
                else -> AlbumArtwork(
                    primaryColor = Color(0xFF2D2328),
                    secondaryColor = Color(0xFF4C4B4D),
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = cornerRadius
                )
            }
            if (showBottomFade && !isTranslucentShell) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.46f to Color.Transparent,
                                0.66f to EchoBackground.copy(alpha = 0.34f),
                                0.82f to EchoBackground.copy(alpha = 0.72f),
                                0.93f to EchoBackground.copy(alpha = 0.92f),
                                1.0f to EchoBackground
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun ArtistArtwork(
    name: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    photoUri: String = "",
    imageType: String = ""
) {
    val shape = RoundedCornerShape(cornerRadius)
    val photoKey = photoUri.ifEmpty {
        ArtistImageRetrievalEngine.getKnownArtistPhoto(name)
    }

    var imageBitmap by remember(photoKey, name) {
        mutableStateOf(
            ArtworkCache.getImmediate(
                uriOrKey = photoKey,
                artistName = name,
                targetSizePx = ArtworkCache.HERO_ARTWORK_SIZE_PX
            )
        )
    }

    LaunchedEffect(photoKey, name) {
        if (photoKey.isNotEmpty() && imageBitmap == null) {
            imageBitmap = ArtworkCache.loadArtwork(
                uri = photoKey,
                artistName = name,
                targetSizePx = ArtworkCache.HERO_ARTWORK_SIZE_PX
            )
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, Color(0x22FFFFFF), shape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = imageBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            ArtistAvatar(
                name = name,
                primaryColor = Color(0xFF831843),
                secondaryColor = Color(0xFF1E293B),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// Overload for legacy signature: (imageType, name, modifier, cornerRadius)
@Composable
fun ArtistArtwork(
    imageType: String,
    name: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp
) {
    ArtistArtwork(
        name = name,
        photoUri = "",
        modifier = modifier,
        cornerRadius = cornerRadius,
        imageType = imageType
    )
}

@Composable
fun ManuChaoArtwork(modifier: Modifier = Modifier) {
    // Manu Chao - Esperanza cover: bright yellow, beach/sky top, red text MANU CHAO, green ESPERANZA
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Vibrant yellow background
            drawRect(color = Color(0xFFECC94B), size = size)

            // Top coastal beach & sea strip
            drawRect(
                color = Color(0xFF38BDF8),
                topLeft = Offset(0f, 0f),
                size = Size(w, h * 0.18f)
            )
            drawRect(
                color = Color(0xFFCBD5E1),
                topLeft = Offset(0f, h * 0.16f),
                size = Size(w, h * 0.08f)
            )

            // Wooden pier / boardwalk vertical perspective slats
            val plankColor = Color(0xFFB45309).copy(alpha = 0.45f)
            for (i in 0..12) {
                val x = w * (i / 12f)
                drawLine(
                    color = plankColor,
                    start = Offset(x, h * 0.65f),
                    end = Offset(x, h),
                    strokeWidth = 2.5f
                )
            }

            // Silhouette of man with guitar (brown jacket, green pants)
            val centerManX = w * 0.72f
            // Head with red beanie
            drawCircle(
                color = Color(0xFFDC2626),
                radius = w * 0.07f,
                center = Offset(centerManX, h * 0.18f)
            )
            // Jacket (tan/brown)
            drawRect(
                color = Color(0xFFB45309),
                topLeft = Offset(centerManX - w * 0.12f, h * 0.25f),
                size = Size(w * 0.24f, h * 0.32f)
            )
            // Guitar (red/wood)
            drawCircle(
                color = Color(0xFF991B1B),
                radius = w * 0.09f,
                center = Offset(centerManX - w * 0.06f, h * 0.35f)
            )
            // Green track pants
            drawRect(
                color = Color(0xFF15803D),
                topLeft = Offset(centerManX - w * 0.10f, h * 0.57f),
                size = Size(w * 0.20f, h * 0.30f)
            )
        }

        // Overlay text: "MANU CHAO" and "ESPERANZA"
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp, top = 22.dp)
        ) {
            Text(
                text = "MANU\nCHAO",
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFDC2626),
                letterSpacing = 1.sp,
                lineHeight = 24.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "★",
                fontSize = 14.sp,
                color = Color(0xFFDC2626)
            )
            Text(
                text = "...proxima estacion...",
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B)
            )
            Text(
                text = "ESPERANZA",
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF15803D),
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
fun ChillArtwork(modifier: Modifier = Modifier) {
    // Pastel anime portrait with butterfly
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Dreamy pastel background
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE0E7FF),
                    Color(0xFFFBCFE8),
                    Color(0xFFDDD6FE),
                    Color(0xFFBAE6FD)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            size = size
        )

        // Face silhouette
        drawCircle(
            color = Color(0xFFFFF1F2),
            radius = w * 0.38f,
            center = Offset(w * 0.5f, h * 0.52f)
        )

        // Dark hair sweeps
        val hairPath = Path().apply {
            moveTo(w * 0.1f, h * 0.2f)
            cubicTo(w * 0.2f, 0f, w * 0.8f, 0f, w * 0.9f, h * 0.3f)
            cubicTo(w * 0.95f, h * 0.6f, w * 0.8f, h * 0.8f, w * 0.7f, h * 0.9f)
            lineTo(w * 0.3f, h * 0.9f)
            close()
        }
        drawPath(hairPath, Color(0xFF1E1B4B).copy(alpha = 0.85f))

        // Vibrant blue butterfly over eye
        val bfCenter = Offset(w * 0.38f, h * 0.42f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color.Transparent)
            ),
            radius = w * 0.22f,
            center = bfCenter
        )
        // Butterfly wing strokes
        val wing1 = Path().apply {
            moveTo(bfCenter.x, bfCenter.y)
            lineTo(bfCenter.x - w * 0.2f, bfCenter.y - h * 0.2f)
            lineTo(bfCenter.x - w * 0.05f, bfCenter.y - h * 0.25f)
            close()
        }
        drawPath(wing1, Color(0xFF0284C7))
    }
}

@Composable
fun MetalArtwork(modifier: Modifier = Modifier) {
    // Batman Who Laughs / red lightning dark storm
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Dark charcoal background
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF09090B), Color(0xFF18181B), Color(0xFF27272A))
            ),
            size = size
        )

        // Jagged Red Lightning
        val lightning = Path().apply {
            moveTo(w * 0.85f, 0f)
            lineTo(w * 0.65f, h * 0.3f)
            lineTo(w * 0.72f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.58f, h * 0.67f)
            lineTo(w * 0.40f, h)
        }
        drawPath(lightning, Color(0xFFDC2626), style = Stroke(width = 3.5f))
        drawPath(lightning, Color(0xFFFCA5A5), style = Stroke(width = 1.5f))

        // Dark character silhouette with spike visor & evil grin
        val headCenter = Offset(w * 0.7f, h * 0.42f)
        drawCircle(color = Color(0xFF18181B), radius = w * 0.25f, center = headCenter)

        // Spikes on visor
        for (i in -3..3) {
            val sx = headCenter.x + i * (w * 0.06f)
            val sy = headCenter.y - h * 0.04f
            drawLine(
                color = Color(0xFFE4E4E7),
                start = Offset(sx, sy),
                end = Offset(sx, sy - h * 0.08f),
                strokeWidth = 3f
            )
        }

        // Wicked wide grin
        val grin = Path().apply {
            moveTo(headCenter.x - w * 0.12f, headCenter.y + h * 0.06f)
            quadraticTo(headCenter.x, headCenter.y + h * 0.16f, headCenter.x + w * 0.12f, headCenter.y + h * 0.06f)
        }
        drawPath(grin, Color.White, style = Stroke(width = 3f))
    }
}

@Composable
fun PhonkArtwork(modifier: Modifier = Modifier) {
    // Megumi shadow hand sign dark manga
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Dark indigo / black background
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF020617), Color(0xFF0F172A), Color(0xFF1E1B4B))
            ),
            size = size
        )

        // Spiky anime hair
        val hairPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w * 0.3f, 0f)
            lineTo(w * 0.5f, h * 0.25f)
            lineTo(w * 0.7f, 0f)
            lineTo(w, h * 0.15f)
            lineTo(w * 0.9f, h * 0.4f)
            lineTo(w, h * 0.6f)
            lineTo(w * 0.8f, h * 0.5f)
            lineTo(w * 0.5f, h * 0.8f)
            lineTo(w * 0.2f, h * 0.5f)
            close()
        }
        drawPath(hairPath, Color(0xFF0F172A))

        // Glowing white eye
        drawCircle(
            color = Color.White,
            radius = w * 0.045f,
            center = Offset(w * 0.62f, h * 0.42f)
        )
        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = 0.6f),
            radius = w * 0.08f,
            center = Offset(w * 0.62f, h * 0.42f)
        )

        // Hand reaching forward
        val hand = Path().apply {
            moveTo(w * 0.2f, h)
            lineTo(w * 0.35f, h * 0.6f)
            lineTo(w * 0.5f, h * 0.55f)
            lineTo(w * 0.45f, h * 0.7f)
            lineTo(w * 0.55f, h * 0.65f)
            lineTo(w * 0.5f, h * 0.8f)
            lineTo(w * 0.4f, h)
            close()
        }
        drawPath(hand, Color(0xFF334155))
        drawPath(hand, Color(0xFF94A3B8), style = Stroke(width = 2f))
    }
}

@Composable
fun DuaLipaArtwork(modifier: Modifier = Modifier) {
    // Dua Lipa - Future Nostalgia night convertible with moon
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Night sky
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0B192C), Color(0xFF1E3E62), Color(0xFF1E1B4B))
            ),
            size = size
        )

        // Full Moon in top left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFBAE6FD), Color(0xFF38BDF8), Color.Transparent)
            ),
            radius = w * 0.22f,
            center = Offset(w * 0.22f, h * 0.22f)
        )
        drawCircle(
            color = Color(0xFFE0F2FE),
            radius = w * 0.14f,
            center = Offset(w * 0.22f, h * 0.22f)
        )

        // Red convertible car frame
        val carPath = Path().apply {
            moveTo(0f, h * 0.7f)
            quadraticTo(w * 0.5f, h * 0.58f, w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(carPath, Color(0xFF991B1B))

        // Figure in pink shirt holding steering wheel
        drawCircle(
            color = Color(0xFFFDE047), // Blonde / hair
            radius = w * 0.14f,
            center = Offset(w * 0.58f, h * 0.45f)
        )
        drawRect(
            color = Color(0xFFF472B6), // Pink shirt
            topLeft = Offset(w * 0.42f, h * 0.55f),
            size = Size(w * 0.35f, h * 0.30f)
        )
    }
}

@Composable
fun FujiiKazeArtwork(modifier: Modifier = Modifier) {
    // Fujii Kaze iconic black and white curly hair portrait
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Monochrome studio backdrop
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF27272A), Color(0xFF18181B), Color(0xFF09090B))
            ),
            size = size
        )

        // Soft center lighting
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF52525B).copy(alpha = 0.5f), Color.Transparent)
            ),
            radius = w * 0.45f,
            center = Offset(w * 0.5f, h * 0.45f)
        )

        // Curly voluminous hair outline
        val hairPath = Path().apply {
            moveTo(w * 0.2f, h * 0.6f)
            cubicTo(w * 0.05f, h * 0.4f, w * 0.1f, h * 0.15f, w * 0.35f, h * 0.1f)
            cubicTo(w * 0.5f, h * 0.05f, w * 0.65f, h * 0.08f, w * 0.8f, h * 0.15f)
            cubicTo(w * 0.95f, h * 0.3f, w * 0.95f, h * 0.55f, w * 0.8f, h * 0.65f)
            cubicTo(w * 0.75f, h * 0.5f, w * 0.65f, h * 0.45f, w * 0.5f, h * 0.45f)
            cubicTo(w * 0.35f, h * 0.45f, w * 0.25f, h * 0.5f, w * 0.2f, h * 0.6f)
            close()
        }
        drawPath(hairPath, Color(0xFF09090B))

        // Serene face tone
        drawCircle(
            color = Color(0xFFD4D4D8),
            radius = w * 0.22f,
            center = Offset(w * 0.5f, h * 0.52f)
        )

        // Closed gentle eyes
        drawLine(
            color = Color(0xFF27272A),
            start = Offset(w * 0.38f, h * 0.50f),
            end = Offset(w * 0.46f, h * 0.52f),
            strokeWidth = 2.5f
        )
        drawLine(
            color = Color(0xFF27272A),
            start = Offset(w * 0.54f, h * 0.52f),
            end = Offset(w * 0.62f, h * 0.50f),
            strokeWidth = 2.5f
        )

        // Black collar
        drawRect(
            color = Color(0xFF09090B),
            topLeft = Offset(w * 0.35f, h * 0.76f),
            size = Size(w * 0.30f, h * 0.24f)
        )
    }
}

@Composable
fun EminemArtwork(modifier: Modifier = Modifier) {
    // Eminem Curtain Call: Dark teal velvet curtains, roses, spotlight
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Dark teal theater curtain
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF064E3B), Color(0xFF022C22), Color(0xFF0F172A))
                ),
                size = size
            )

            // Vertical curtain folds
            for (i in 0..8) {
                val x = w * (i / 8f)
                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = Offset(x, 0f),
                    end = Offset(x, h * 0.75f),
                    strokeWidth = 6f
                )
            }

            // Spotlight from above
            val spotLight = Path().apply {
                moveTo(w * 0.5f, 0f)
                lineTo(w * 0.85f, h * 0.8f)
                lineTo(w * 0.15f, h * 0.8f)
                close()
            }
            drawPath(spotLight, Color.White.copy(alpha = 0.08f))

            // Stage floor with red rose petals
            drawRect(
                color = Color(0xFF1C1917),
                topLeft = Offset(0f, h * 0.75f),
                size = Size(w, h * 0.25f)
            )
            for (i in 0..7) {
                drawCircle(
                    color = Color(0xFFDC2626),
                    radius = w * 0.03f,
                    center = Offset(w * (0.15f + i * 0.1f), h * 0.85f + (i % 2) * 8f)
                )
            }
        }

        // Title
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "EMINEM",
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 1.sp
            )
            Text(
                text = "CURTAIN CALL",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF34D399),
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
fun AriAbdulArtwork(modifier: Modifier = Modifier) {
    // Ari Abdul - Snowy night street with glowing green/cyan streetlight
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Dark winter street
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF134E4A), Color(0xFF022C22))
            ),
            size = size
        )

        // Glowing green streetlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF5EEAD4), Color(0xFF0D9488), Color.Transparent)
            ),
            radius = w * 0.35f,
            center = Offset(w * 0.75f, h * 0.35f)
        )

        // Distant city buildings
        drawRect(
            color = Color(0xFF020617).copy(alpha = 0.8f),
            topLeft = Offset(0f, h * 0.2f),
            size = Size(w * 0.4f, h * 0.8f)
        )

        // Silhouette of figure in winter coat
        drawCircle(
            color = Color(0xFF0F172A),
            radius = w * 0.12f,
            center = Offset(w * 0.5f, h * 0.55f)
        )
        drawRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(w * 0.38f, h * 0.65f),
            size = Size(w * 0.25f, h * 0.35f)
        )

        // Falling snowflakes
        val flakes = listOf(
            Offset(w * 0.2f, h * 0.3f), Offset(w * 0.4f, h * 0.15f),
            Offset(w * 0.6f, h * 0.45f), Offset(w * 0.8f, h * 0.25f),
            Offset(w * 0.3f, h * 0.7f), Offset(w * 0.7f, h * 0.8f)
        )
        for (f in flakes) {
            drawCircle(color = Color.White.copy(alpha = 0.7f), radius = 2.5f, center = f)
        }
    }
}

@Composable
fun FujiiHanaArtwork(modifier: Modifier = Modifier) {
    // Fujii Kaze - Hana cover (golden blanket / scarf over head)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF78350F), Color(0xFFB45309), Color(0xFF451A03))
            ),
            size = size
        )

        // Head with warm patterned cloth
        val cloth = Path().apply {
            moveTo(w * 0.2f, h * 0.8f)
            quadraticTo(w * 0.5f, h * 0.1f, w * 0.8f, h * 0.8f)
            close()
        }
        drawPath(cloth, Color(0xFFD97706))
        drawCircle(color = Color(0xFFFDE68A), radius = w * 0.18f, center = Offset(w * 0.5f, h * 0.5f))
    }
}

@Composable
fun FujiiMatsuriArtwork(modifier: Modifier = Modifier) {
    // Fujii Kaze - Matsuri cover (pink/orange sunset festival glow)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF43F5E), Color(0xFFFB923C), Color(0xFFFDE047))
            ),
            size = size
        )

        // Portrait silhouette with red eye makeup
        drawCircle(color = Color(0xFFFFF1F2), radius = w * 0.3f, center = Offset(w * 0.5f, h * 0.5f))
        drawCircle(color = Color(0xFFE11D48), radius = w * 0.08f, center = Offset(w * 0.58f, h * 0.48f))
    }
}

@Composable
fun FujiiKirariArtwork(modifier: Modifier = Modifier) {
    // Fujii Kaze - Kirari cover (motorcycle helmet / digital slit reflection)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(color = Color(0xFF09090B), size = size)

        // Motorcycle helmet silhouette
        drawCircle(color = Color(0xFF27272A), radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.48f))

        // Visor reflection with vertical scan lines
        for (i in 0..15) {
            val x = w * (0.3f + i * 0.026f)
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(x, h * 0.42f),
                end = Offset(x, h * 0.65f),
                strokeWidth = 2f
            )
        }
    }
}

@Composable
fun StarboyArtwork(modifier: Modifier = Modifier) {
    // The Weeknd - Starboy (Iconic neon pink glowing cross on saturated ruby red)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF991B1B), Color(0xFF450A0A), Color(0xFF18181B))
            ),
            size = size
        )

        // Glowing cross neon aura
        drawLine(
            color = Color(0xFFF43F5E).copy(alpha = 0.4f),
            start = Offset(w * 0.5f, h * 0.15f),
            end = Offset(w * 0.5f, h * 0.85f),
            strokeWidth = w * 0.16f
        )
        drawLine(
            color = Color(0xFFF43F5E).copy(alpha = 0.4f),
            start = Offset(w * 0.22f, h * 0.38f),
            end = Offset(w * 0.78f, h * 0.38f),
            strokeWidth = w * 0.16f
        )

        // Core white-pink cross
        drawLine(
            color = Color(0xFFFFF1F2),
            start = Offset(w * 0.5f, h * 0.16f),
            end = Offset(w * 0.5f, h * 0.84f),
            strokeWidth = w * 0.07f
        )
        drawLine(
            color = Color(0xFFFFF1F2),
            start = Offset(w * 0.24f, h * 0.38f),
            end = Offset(w * 0.76f, h * 0.38f),
            strokeWidth = w * 0.07f
        )
    }
}

@Composable
fun AfterDarkArtwork(modifier: Modifier = Modifier) {
    // Mr.Kitty - After Dark (Retro dark green synthwave night horizon with glowing grid)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF022C22), Color(0xFF064E3B), Color(0xFF0F172A))
            ),
            size = size
        )

        // Glowing emerald crescent moon
        drawCircle(
            color = Color(0xFF34D399),
            radius = w * 0.22f,
            center = Offset(w * 0.5f, h * 0.38f)
        )
        drawCircle(
            color = Color(0xFF022C22),
            radius = w * 0.18f,
            center = Offset(w * 0.54f, h * 0.35f)
        )

        // Wireframe grid lines
        for (i in 1..6) {
            val y = h * (0.6f + i * 0.065f)
            drawLine(
                color = Color(0xFF10B981).copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.5f
            )
        }
    }
}

@Composable
fun MidnightCityArtwork(modifier: Modifier = Modifier) {
    // M83 - Midnight City (Night skyline with beacon lights and starry twilight)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF0284C7))
            ),
            size = size
        )

        // Sky stars
        val stars = listOf(
            Offset(w * 0.15f, h * 0.15f), Offset(w * 0.45f, h * 0.2f),
            Offset(w * 0.75f, h * 0.12f), Offset(w * 0.88f, h * 0.28f),
            Offset(w * 0.3f, h * 0.32f), Offset(w * 0.6f, h * 0.25f)
        )
        for (s in stars) {
            drawCircle(color = Color.White.copy(alpha = 0.8f), radius = 2f, center = s)
        }

        // City skyline silhouettes
        drawRect(
            color = Color(0xFF020617),
            topLeft = Offset(w * 0.1f, h * 0.55f),
            size = Size(w * 0.2f, h * 0.45f)
        )
        drawRect(
            color = Color(0xFF090D1A),
            topLeft = Offset(w * 0.35f, h * 0.45f),
            size = Size(w * 0.25f, h * 0.55f)
        )
        drawRect(
            color = Color(0xFF020617),
            topLeft = Offset(w * 0.65f, h * 0.58f),
            size = Size(w * 0.25f, h * 0.42f)
        )

        // Skyscraper red beacon dot
        drawCircle(color = Color(0xFFEF4444), radius = 3f, center = Offset(w * 0.47f, h * 0.44f))
    }
}

@Composable
fun ResonanceArtwork(modifier: Modifier = Modifier) {
    // HOME - Odyssey / Resonance (Retro 80s gradient sun with horizontal slice bars)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF042F2E), Color(0xFF134E4A), Color(0xFF111827))
            ),
            size = size
        )

        // Sunset circle in center
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFBBF24), Color(0xFFF97316), Color(0xFFEC4899)),
                startY = h * 0.25f,
                endY = h * 0.75f
            ),
            radius = w * 0.32f,
            center = Offset(w * 0.5f, h * 0.48f)
        )

        // Horizontal slices cutting through lower half of sun
        for (i in 1..5) {
            val y = h * (0.46f + i * 0.05f)
            val thickness = (i * 2.5f)
            drawLine(
                color = Color(0xFF111827),
                start = Offset(w * 0.18f, y),
                end = Offset(w * 0.82f, y),
                strokeWidth = thickness
            )
        }
    }
}


