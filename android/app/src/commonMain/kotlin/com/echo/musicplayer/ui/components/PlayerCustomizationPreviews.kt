package com.echo.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.platform.AmbientSampledPalette
import com.echo.musicplayer.platform.blurBitmapForBackdrop
import com.echo.musicplayer.platform.echoFrostBlur
import com.echo.musicplayer.platform.extractAmbientPaletteFromBitmap
import com.echo.musicplayer.platform.rememberVideoAmbientSample
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.PlayerStyleMode
import com.echo.musicplayer.settings.SearchIconPosition
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary

private val havanaFallbackBitmap: ImageBitmap? by lazy {
    runCatching {
        ArtworkImageDecoder.decode(decodeHavanaBase64(HavanaCoverAsset.fallbackBase64))
    }.getOrNull()
}

private fun decodeHavanaBase64(base64: String): ByteArray {
    val clean = base64.replace("\n", "").replace("\r", "").trim()
    val table = IntArray(128) { -1 }
    for (i in 'A'..'Z') table[i.code] = i.code - 'A'.code
    for (i in 'a'..'z') table[i.code] = i.code - 'a'.code + 26
    for (i in '0'..'9') table[i.code] = i.code - '0'.code + 52
    table['+'.code] = 62
    table['/'.code] = 63

    val len = clean.length
    var pad = 0
    if (len > 0 && clean[len - 1] == '=') pad++
    if (len > 1 && clean[len - 2] == '=') pad++
    val outLen = ((len * 6) / 8) - pad
    val out = ByteArray(kotlin.math.max(0, outLen))
    var bIdx = 0
    var buf = 0
    var bits = 0
    for (i in 0 until len) {
        val c = clean[i]
        if (c == '=') break
        val v = if (c.code < 128) table[c.code] else -1
        if (v < 0) continue
        buf = (buf shl 6) or v
        bits += 6
        if (bits >= 8) {
            bits -= 8
            if (bIdx < outLen) {
                out[bIdx++] = ((buf shr bits) and 0xFF).toByte()
            }
        }
    }
    return out
}

@Composable
fun rememberHavanaPreviewBitmap(): ImageBitmap? = remember { havanaFallbackBitmap }

@Composable
private fun rememberResolvedStageBitmap(
    artworkUri: String,
    preloadedBitmap: ImageBitmap?
): ImageBitmap? {
    val cleanUri = artworkUri.trim()
    val artworkGen by ArtworkCache.cacheGeneration.collectAsState()
    var artworkBitmap by remember(cleanUri, artworkGen, preloadedBitmap) {
        mutableStateOf<ImageBitmap?>(
            preloadedBitmap ?: if (cleanUri.isNotEmpty()) ArtworkCache.getBitmap(cleanUri) else null
        )
    }

    LaunchedEffect(cleanUri, artworkGen, preloadedBitmap) {
        if (preloadedBitmap != null) {
            artworkBitmap = preloadedBitmap
            return@LaunchedEffect
        }
        if (cleanUri.isNotEmpty() && !cleanUri.startsWith("artwork/")) {
            val loaded = ArtworkCache.loadArtwork(cleanUri)
            if (loaded != null) {
                artworkBitmap = loaded
            }
        }
    }
    return artworkBitmap
}

@Immutable
data class ResolvedMediaAmbientColors(
    val topLeft: Color,
    val topRight: Color,
    val bottomLeft: Color,
    val bottomRight: Color,
    val dominant: Color,
    val mediaBitmap: ImageBitmap?
)

@Composable
fun rememberAnimatedMediaAmbientColors(
    artworkUri: String,
    fallbackPrimary: Color,
    fallbackSecondary: Color,
    isVideoActive: Boolean,
    enableLiveVideoSampling: Boolean,
    preloadedBitmap: ImageBitmap? = null
): ResolvedMediaAmbientColors {
    val cleanUri = artworkUri.trim()
    val artworkBitmap = rememberResolvedStageBitmap(cleanUri, preloadedBitmap)

    var extractedArtworkPalette by remember(cleanUri, preloadedBitmap) {
        mutableStateOf<AmbientSampledPalette?>(null)
    }
    LaunchedEffect(artworkBitmap) {
        val bmp = artworkBitmap
        extractedArtworkPalette = if (bmp != null) {
            extractAmbientPaletteFromBitmap(bmp)
        } else {
            null
        }
    }

    val videoSample by rememberVideoAmbientSample(
        enabled = enableLiveVideoSampling && isVideoActive
    )

    val fallbackPalette = remember(fallbackPrimary, fallbackSecondary) {
        val base1 = if (fallbackPrimary.alpha > 0.1f) fallbackPrimary else Color(0xFF7B4E56)
        val base2 = if (fallbackSecondary.alpha > 0.1f) fallbackSecondary else Color(0xFF3A4F63)
        AmbientSampledPalette(
            topLeft = base1,
            topRight = base2,
            bottomLeft = base2,
            bottomRight = base1,
            dominant = base1
        )
    }

    val activePalette = when {
        isVideoActive && videoSample.palette != null -> videoSample.palette!!
        extractedArtworkPalette != null -> extractedArtworkPalette!!
        else -> fallbackPalette
    }

    val animDuration = if (isVideoActive && videoSample.palette != null) 440 else 760
    val topLeftColor by animateColorAsState(
        targetValue = activePalette.topLeft,
        animationSpec = tween(durationMillis = animDuration, easing = LinearOutSlowInEasing),
        label = "ambientTopLeft"
    )
    val topRightColor by animateColorAsState(
        targetValue = activePalette.topRight,
        animationSpec = tween(durationMillis = animDuration, easing = LinearOutSlowInEasing),
        label = "ambientTopRight"
    )
    val bottomLeftColor by animateColorAsState(
        targetValue = activePalette.bottomLeft,
        animationSpec = tween(durationMillis = animDuration, easing = LinearOutSlowInEasing),
        label = "ambientBottomLeft"
    )
    val bottomRightColor by animateColorAsState(
        targetValue = activePalette.bottomRight,
        animationSpec = tween(durationMillis = animDuration, easing = LinearOutSlowInEasing),
        label = "ambientBottomRight"
    )
    val dominantColor by animateColorAsState(
        targetValue = activePalette.dominant,
        animationSpec = tween(durationMillis = animDuration, easing = LinearOutSlowInEasing),
        label = "ambientDominant"
    )
    val glowBitmap = if (isVideoActive && videoSample.frameBitmap != null) {
        videoSample.frameBitmap
    } else {
        artworkBitmap
    }

    return ResolvedMediaAmbientColors(
        topLeft = topLeftColor,
        topRight = topRightColor,
        bottomLeft = bottomLeftColor,
        bottomRight = bottomRightColor,
        dominant = dominantColor,
        mediaBitmap = glowBitmap
    )
}

/**
 * Diffused YouTube-style Ambient Light backdrop bleeding active artwork or video frame
 * colors softly into the surrounding dark background.
 */
@Composable
fun AmbientLightStageBackdrop(
    artworkUri: String,
    fallbackPrimary: Color,
    fallbackSecondary: Color,
    isVideoActive: Boolean,
    enableLiveVideoSampling: Boolean,
    preloadedBitmap: ImageBitmap? = null,
    mediaCenterYFraction: Float = 0.35f,
    resolvedColors: ResolvedMediaAmbientColors? = null,
    modifier: Modifier = Modifier
) {
    val sampledColors = resolvedColors ?: rememberAnimatedMediaAmbientColors(
        artworkUri = artworkUri,
        fallbackPrimary = fallbackPrimary,
        fallbackSecondary = fallbackSecondary,
        isVideoActive = isVideoActive,
        enableLiveVideoSampling = enableLiveVideoSampling,
        preloadedBitmap = preloadedBitmap
    )
    val topLeftColor = sampledColors.topLeft
    val topRightColor = sampledColors.topRight
    val bottomLeftColor = sampledColors.bottomLeft
    val bottomRightColor = sampledColors.bottomRight
    val dominantColor = sampledColors.dominant
    val ambientBaseColor = Color(0xFF121114)
    val glowBitmap = sampledColors.mediaBitmap

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ambientBaseColor)
    ) {
        // Scaled ultra-blurred artwork/video layer centered behind media for multi-hue bleed
        // Blur before scale so RenderEffect edge clamps stay far offscreen with zero mid-screen seam.
        if (glowBitmap != null) {
            Image(
                bitmap = glowBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .echoFrostBlur(blurRadiusPx = 115f, frostedAlpha = 0.52f)
                    .graphicsLayer {
                        scaleX = 1.65f
                        scaleY = 1.65f
                    }
            )
        }

        // Smooth multi-quadrant radial bloom fading seamlessly into dark surround
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerY = h * mediaCenterYFraction.coerceIn(0.18f, 0.72f)
            val spreadRadius = maxOf(w, h) * 1.98f

            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to ambientBaseColor.copy(alpha = 0.16f),
                    mediaCenterYFraction to ambientBaseColor.copy(alpha = 0.08f),
                    1.0f to ambientBaseColor.copy(alpha = 0.62f)
                )
            )

            // Center core diffuse aura
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to dominantColor.copy(alpha = 0.76f),
                    0.48f to dominantColor.copy(alpha = 0.38f),
                    0.80f to dominantColor.copy(alpha = 0.14f),
                    1.0f to Color.Transparent,
                    center = Offset(w * 0.50f, centerY),
                    radius = spreadRadius * 0.90f
                ),
                center = Offset(w * 0.50f, centerY),
                radius = spreadRadius * 0.90f
            )

            // Top-Left corner edge bleed
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to topLeftColor.copy(alpha = 0.74f),
                    0.48f to topLeftColor.copy(alpha = 0.38f),
                    0.78f to topLeftColor.copy(alpha = 0.13f),
                    1.0f to Color.Transparent,
                    center = Offset(w * 0.16f, centerY - h * 0.14f),
                    radius = spreadRadius * 0.78f
                ),
                center = Offset(w * 0.16f, centerY - h * 0.14f),
                radius = spreadRadius * 0.78f
            )

            // Top-Right corner edge bleed
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to topRightColor.copy(alpha = 0.72f),
                    0.48f to topRightColor.copy(alpha = 0.36f),
                    0.78f to topRightColor.copy(alpha = 0.12f),
                    1.0f to Color.Transparent,
                    center = Offset(w * 0.84f, centerY - h * 0.13f),
                    radius = spreadRadius * 0.78f
                ),
                center = Offset(w * 0.84f, centerY - h * 0.13f),
                radius = spreadRadius * 0.78f
            )

            // Bottom-Left edge bleed
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to bottomLeftColor.copy(alpha = 0.64f),
                    0.48f to bottomLeftColor.copy(alpha = 0.34f),
                    0.80f to bottomLeftColor.copy(alpha = 0.11f),
                    1.0f to Color.Transparent,
                    center = Offset(w * 0.20f, centerY + h * 0.18f),
                    radius = spreadRadius * 0.74f
                ),
                center = Offset(w * 0.20f, centerY + h * 0.18f),
                radius = spreadRadius * 0.74f
            )

            // Bottom-Right edge bleed
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to bottomRightColor.copy(alpha = 0.64f),
                    0.48f to bottomRightColor.copy(alpha = 0.34f),
                    0.80f to bottomRightColor.copy(alpha = 0.11f),
                    1.0f to Color.Transparent,
                    center = Offset(w * 0.80f, centerY + h * 0.18f),
                    radius = spreadRadius * 0.74f
                ),
                center = Offset(w * 0.80f, centerY + h * 0.18f),
                radius = spreadRadius * 0.74f
            )

            // Subtle dark contrast scrim behind #2D2328 control cards & outer edges so foreground text/icons remain crisp
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF0E0D10).copy(alpha = 0.18f),
                    0.22f to Color.Transparent,
                    0.56f to Color.Transparent,
                    0.76f to Color(0xFF0E0D10).copy(alpha = 0.38f),
                    1.0f to Color(0xFF0E0D10).copy(alpha = 0.72f)
                )
            )
        }
    }
}

/**
 * Soft frosted glass backdrop rendering blurred artwork / live video behind
 * semi-transparent `#2D2328` frosted glass cards without heavy radial spotlight halos.
 */
@Composable
fun FrostBlurStageBackdrop(
    artworkUri: String,
    fallbackPrimary: Color,
    fallbackSecondary: Color,
    isVideoActive: Boolean,
    enableLiveVideoSampling: Boolean,
    preloadedBitmap: ImageBitmap? = null,
    blurRadiusPx: Float = 72f,
    frostedVeilAlpha: Float = 0.34f,
    amplifyAmbientDiffusion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanUri = artworkUri.trim()
    val artworkBitmap = rememberResolvedStageBitmap(cleanUri, preloadedBitmap)
    val videoSample by rememberVideoAmbientSample(
        enabled = enableLiveVideoSampling && isVideoActive
    )
    val backdropBitmap = if (isVideoActive && videoSample.frameBitmap != null) {
        videoSample.frameBitmap
    } else {
        artworkBitmap
    }

    val targetPrimary = if (fallbackPrimary.alpha > 0.1f) fallbackPrimary else Color(0xFF4C4B4D)
    val targetSecondary = if (fallbackSecondary.alpha > 0.1f) fallbackSecondary else Color(0xFF2D2328)
    val animatedPrimary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 620, easing = LinearOutSlowInEasing),
        label = "frostFallbackPrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 620, easing = LinearOutSlowInEasing),
        label = "frostFallbackSecondary"
    )

    val frostBaseColor = Color(0xFF19161B)
    val safeBlurRadius = blurRadiusPx.coerceAtLeast(1f)
    val preBlurredBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        backdropBitmap,
        safeBlurRadius
    ) {
        value = if (backdropBitmap != null) {
            blurBitmapForBackdrop(backdropBitmap, safeBlurRadius)
        } else {
            null
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(frostBaseColor)
    ) {
        val displayBitmap = preBlurredBitmap ?: backdropBitmap
        if (displayBitmap != null) {
            val activeBlurRadius = if (preBlurredBitmap != null) {
                (safeBlurRadius * 0.22f).coerceIn(4f, 12f)
            } else {
                safeBlurRadius.coerceIn(10f, 24f)
            }
            Image(
                bitmap = displayBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .echoFrostBlur(
                        blurRadiusPx = activeBlurRadius,
                        frostedAlpha = if (amplifyAmbientDiffusion) 0.94f else 0.90f
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                animatedPrimary.copy(alpha = 0.72f),
                                animatedSecondary.copy(alpha = 0.80f),
                                frostBaseColor
                            )
                        )
                    )
            )
        }

        // Subtle cool frosted glass mist + legibility contrast scrim without washing out artwork
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.05f),
                        0.38f to Color(0xFF19161B).copy(alpha = frostedVeilAlpha.coerceAtMost(0.32f)),
                        1.0f to Color(0xFF121015).copy(alpha = (frostedVeilAlpha + 0.12f).coerceAtMost(0.46f))
                    )
                )
        )
    }
}

/**
 * 3-card Player Page Style selector inside Settings -> Customization,
 * rendering live mini-player previews using Camila Cabello's "Havana" album artwork.
 */
@Composable
fun PlayerCustomizationSelector(
    selectedMode: PlayerStyleMode,
    onSelectMode: (PlayerStyleMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val havanaBitmap = rememberHavanaPreviewBitmap()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp.sdp)
    ) {
        PlayerStyleMode.values().forEach { mode ->
            val isSelected = selectedMode == mode
            CustomizationOptionPreviewTile(
                title = mode.displayName,
                subtitle = mode.subtitle,
                isSelected = isSelected,
                onClick = { onSelectMode(mode) },
                modifier = Modifier.weight(1f)
            ) {
                MiniPlayerStylePreviewCard(
                    mode = mode,
                    havanaBitmap = havanaBitmap,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * 3-card App Theme selector inside Settings -> Customization,
 * previewing Home/Library styling with Havana artwork for Default Theme, Frost Blur, and Ambient Theme.
 */
@Composable
fun AppThemeCustomizationSelector(
    selectedMode: AppStyleMode,
    onSelectMode: (AppStyleMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val havanaBitmap = rememberHavanaPreviewBitmap()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp.sdp)
    ) {
        AppStyleMode.values().forEach { mode ->
            val isSelected = selectedMode == mode
            CustomizationOptionPreviewTile(
                title = mode.displayName,
                subtitle = mode.subtitle,
                isSelected = isSelected,
                onClick = { onSelectMode(mode) },
                modifier = Modifier.weight(1f)
            ) {
                MiniAppThemePreviewCard(
                    mode = mode,
                    havanaBitmap = havanaBitmap,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * 2-card Search Icon Position selector inside Settings -> Customization,
 * previewing top-header placement vs floating bottom button placement alongside the nav pill.
 */
@Composable
fun SearchIconPositionSelector(
    selectedPosition: SearchIconPosition,
    onSelectPosition: (SearchIconPosition) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
    ) {
        SearchIconPosition.values().forEach { position ->
            val isSelected = selectedPosition == position
            CustomizationOptionPreviewTile(
                title = position.displayName,
                subtitle = position.subtitle,
                isSelected = isSelected,
                onClick = { onSelectPosition(position) },
                modifier = Modifier.weight(1f)
            ) {
                MiniSearchPositionPreviewCard(
                    position = position,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun CustomizationOptionPreviewTile(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    previewContent: @Composable () -> Unit
) {
    val tileInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = modifier
            .echoPressScale(tileInteraction, 0.96f)
            .clip(RoundedCornerShape(14.dp.sdp))
            .background(
                if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.62f)
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) EchoTextPrimary else EchoBorder.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp.sdp)
            )
            .clickable(
                interactionSource = tileInteraction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(6.dp.sdp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.64f)
                .clip(RoundedCornerShape(10.dp.sdp))
        ) {
            previewContent()

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp.sdp)
                        .size(18.dp.sdp)
                        .clip(CircleShape)
                        .background(Color(0xFFEFEEED))
                        .border(1.dp, Color(0xFF2D2328), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF2D2328),
                        modifier = Modifier.size(12.dp.sdp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp.sdp))

        Text(
            text = title,
            fontSize = 11.sp.ssp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isSelected) Color.White else EchoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = subtitle,
            fontSize = 9.sp.ssp,
            color = EchoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniPlayerStylePreviewCard(
    mode: PlayerStyleMode,
    havanaBitmap: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val isFrost = mode == PlayerStyleMode.FROST_BLUR
    val isAmbient = mode == PlayerStyleMode.AMBIENT_LIGHT
    Box(
        modifier = modifier
            .background(
                when (mode) {
                    PlayerStyleMode.AMBIENT_LIGHT -> Color(0xFF121114)
                    PlayerStyleMode.FROST_BLUR -> Color(0xFF19161B)
                    PlayerStyleMode.CLASSIC_GRID -> Color(0xFF4C4B4D)
                }
            )
    ) {
        when (mode) {
            PlayerStyleMode.CLASSIC_GRID -> {
                GridMeshBackground(
                    cellSpacing = 13.dp.sdp,
                    strokeWidth = 0.75.dp,
                    lineColor = Color(0xFFADA5A9),
                    alpha = 0.50f,
                    modifier = Modifier.fillMaxSize()
                )
            }
            PlayerStyleMode.FROST_BLUR -> {
                FrostBlurStageBackdrop(
                    artworkUri = "",
                    fallbackPrimary = Color(0xFFB54C3F),
                    fallbackSecondary = Color(0xFF3E2F36),
                    isVideoActive = false,
                    enableLiveVideoSampling = false,
                    preloadedBitmap = havanaBitmap,
                    blurRadiusPx = 28f,
                    frostedVeilAlpha = 0.32f,
                    modifier = Modifier.fillMaxSize()
                )
            }
            PlayerStyleMode.AMBIENT_LIGHT -> {
                AmbientLightStageBackdrop(
                    artworkUri = "",
                    fallbackPrimary = Color(0xFFB54C3F),
                    fallbackSecondary = Color(0xFF6B5347),
                    isVideoActive = false,
                    enableLiveVideoSampling = false,
                    preloadedBitmap = havanaBitmap,
                    mediaCenterYFraction = 0.40f,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp.sdp, vertical = 7.dp.sdp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Mini AUDIO | VIDEO toggle pill matching Player layout
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            isFrost -> Color(0xFF2D2328).copy(alpha = 0.58f)
                            isAmbient -> EchoOriginalSurface
                            else -> EchoOriginalSurface.copy(alpha = 0.90f)
                        }
                    )
                    .border(
                        0.7.dp,
                        if (isFrost) Color.White.copy(alpha = 0.22f) else EchoOriginalBorder.copy(alpha = 0.6f),
                        CircleShape
                    )
                    .padding(horizontal = 3.dp.sdp, vertical = 2.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isFrost) Color.White.copy(alpha = 0.20f) else Color(0xFF4C4B4D))
                        .padding(horizontal = 5.dp.sdp, vertical = 1.5.dp.sdp)
                ) {
                    Text(
                        text = "AUDIO",
                        fontSize = 5.5.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEFEEED)
                    )
                }
                Text(
                    text = "VIDEO",
                    fontSize = 5.5.sp.ssp,
                    fontWeight = FontWeight.SemiBold,
                    color = EchoOriginalTextSecondary,
                    modifier = Modifier.padding(horizontal = 5.dp.sdp, vertical = 1.5.dp.sdp)
                )
            }

            // Sample Havana Cover Artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(Color(0xFF2D2328))
                    .border(0.6.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp.sdp)),
                contentAlignment = Alignment.Center
            ) {
                if (havanaBitmap != null) {
                    Image(
                        bitmap = havanaBitmap,
                        contentDescription = "Graphene Zero preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFB54C3F), Color(0xFF423036))
                                )
                            )
                    )
                }
            }

            // Mini Song Title + Artist
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp.sdp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "Graphene Zero",
                    fontSize = 8.5.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = EchoOriginalTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Original Soundtrack",
                    fontSize = 6.5.sp.ssp,
                    fontWeight = FontWeight.Medium,
                    color = EchoOriginalTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Mini Player Control Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(
                        when {
                            isFrost -> Color(0xFF2D2328).copy(alpha = 0.58f)
                            isAmbient -> EchoOriginalSurface
                            else -> EchoOriginalSurface.copy(alpha = 0.96f)
                        }
                    )
                    .border(
                        width = if (isFrost) 0.9.dp else 0.6.dp,
                        color = if (isFrost) Color.White.copy(alpha = 0.18f) else EchoOriginalBorder.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp.sdp)
                    )
                    .padding(horizontal = 7.dp.sdp, vertical = 5.dp.sdp),
                verticalArrangement = Arrangement.spacedBy(4.dp.sdp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp.sdp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(2.dp.sdp)
                            .clip(CircleShape)
                            .background(EchoOriginalTextPrimary)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = null,
                        tint = EchoOriginalTextSecondary,
                        modifier = Modifier.size(10.dp.sdp).alpha(0.9f)
                    )
                    Box(
                        modifier = Modifier
                            .size(15.dp.sdp)
                            .clip(CircleShape)
                            .background(Color(0x28FFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = null,
                            tint = EchoOriginalTextPrimary,
                            modifier = Modifier.size(9.dp.sdp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = EchoOriginalTextSecondary,
                        modifier = Modifier.size(10.dp.sdp).alpha(0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniAppThemePreviewCard(
    mode: AppStyleMode,
    havanaBitmap: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val isFrost = mode == AppStyleMode.FROST_GLASS_THEME
    val miniCardFill = when (mode) {
        AppStyleMode.DEFAULT_THEME -> Color(0xFF2D2328)
        AppStyleMode.AMBIENT_THEME -> Color(0xFF2D2328)
        AppStyleMode.FROST_GLASS_THEME -> Color(0xFF2D2328).copy(alpha = 0.56f)
    }
    val miniCardBorder = when (mode) {
        AppStyleMode.DEFAULT_THEME -> EchoOriginalBorder.copy(alpha = 0.55f)
        AppStyleMode.AMBIENT_THEME -> EchoOriginalBorder.copy(alpha = 0.55f)
        AppStyleMode.FROST_GLASS_THEME -> Color.White.copy(alpha = 0.22f)
    }

    Box(
        modifier = modifier.background(
            when (mode) {
                AppStyleMode.DEFAULT_THEME -> Color(0xFF4C4B4D)
                AppStyleMode.AMBIENT_THEME -> Color(0xFF121114)
                AppStyleMode.FROST_GLASS_THEME -> Color(0xFF19161B)
            }
        )
    ) {
        when (mode) {
            AppStyleMode.DEFAULT_THEME -> Unit
            AppStyleMode.AMBIENT_THEME -> {
                AmbientLightStageBackdrop(
                    artworkUri = "",
                    fallbackPrimary = Color(0xFFB54C3F),
                    fallbackSecondary = Color(0xFF6B5347),
                    isVideoActive = false,
                    enableLiveVideoSampling = false,
                    preloadedBitmap = havanaBitmap,
                    mediaCenterYFraction = 0.34f,
                    modifier = Modifier.fillMaxSize()
                )
            }
            AppStyleMode.FROST_GLASS_THEME -> {
                FrostBlurStageBackdrop(
                    artworkUri = "",
                    fallbackPrimary = Color(0xFFB54C3F),
                    fallbackSecondary = Color(0xFF3E2F36),
                    isVideoActive = false,
                    enableLiveVideoSampling = false,
                    preloadedBitmap = havanaBitmap,
                    blurRadiusPx = 28f,
                    frostedVeilAlpha = 0.30f,
                    amplifyAmbientDiffusion = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp.sdp, vertical = 7.dp.sdp),
            verticalArrangement = Arrangement.spacedBy(5.dp.sdp)
        ) {
            // Miniature EchoExpandingHeader bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(miniCardFill)
                        .border(0.7.dp, miniCardBorder, CircleShape)
                        .padding(horizontal = 6.dp.sdp, vertical = 2.dp.sdp)
                ) {
                    Text(
                        text = "HOME",
                        fontSize = 5.5.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFEFEEED)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(12.dp.sdp)
                        .clip(CircleShape)
                        .background(miniCardFill)
                        .border(0.7.dp, miniCardBorder, CircleShape)
                )
            }

            // Miniature FeaturedSongCard with Havana artwork
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(miniCardFill)
                    .border(if (isFrost) 0.9.dp else 0.7.dp, miniCardBorder, RoundedCornerShape(8.dp.sdp))
                    .padding(5.dp.sdp),
                verticalArrangement = Arrangement.spacedBy(4.dp.sdp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp.sdp)
                            .clip(RoundedCornerShape(5.dp.sdp))
                            .background(Color(0xFF2D2328))
                    ) {
                        if (havanaBitmap != null) {
                            Image(
                                bitmap = havanaBitmap,
                                contentDescription = "Graphene Zero cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(5.dp.sdp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Graphene Zero",
                            fontSize = 7.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Original Soundtrack",
                            fontSize = 5.2.sp.ssp,
                            color = EchoOriginalTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp.sdp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(2.dp.sdp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            // Miniature Recommendation / Library song rows inside translucent container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(
                        if (mode == AppStyleMode.DEFAULT_THEME) Color.Transparent else miniCardFill
                    )
                    .then(
                        if (mode != AppStyleMode.DEFAULT_THEME) {
                            Modifier.border(0.7.dp, miniCardBorder, RoundedCornerShape(8.dp.sdp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 5.dp.sdp, vertical = 4.dp.sdp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp.sdp)
                                .clip(RoundedCornerShape(3.dp.sdp))
                                .background(
                                    if (isFrost) Color.White.copy(alpha = 0.20f) else Color(0xFF382E33)
                                )
                        )
                        Spacer(modifier = Modifier.width(4.dp.sdp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp.sdp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx == 0) 0.78f else if (idx == 1) 0.62f else 0.70f)
                                    .height(3.dp.sdp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isFrost) 0.78f else 0.68f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(2.dp.sdp)
                                    .clip(CircleShape)
                                    .background(EchoOriginalTextSecondary.copy(alpha = 0.7f))
                            )
                        }
                    }
                }
            }

            // Miniature bottom mini-player pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp.sdp)
                    .clip(RoundedCornerShape(5.dp.sdp))
                    .background(miniCardFill)
                    .border(if (isFrost) 0.8.dp else 0.6.dp, miniCardBorder, RoundedCornerShape(5.dp.sdp))
            )
        }
    }
}

@Composable
private fun MiniSearchPositionPreviewCard(
    position: SearchIconPosition,
    modifier: Modifier = Modifier
) {
    val showInHeader = position == SearchIconPosition.HEADER
    val showInBottom = position == SearchIconPosition.BOTTOM
    val miniCardFill = Color(0xFF2D2328)
    val miniCardBorder = EchoOriginalBorder.copy(alpha = 0.58f)

    Box(
        modifier = modifier.background(Color(0xFF4C4B4D))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp.sdp, vertical = 8.dp.sdp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Miniature Top Header Bar (with or without highlighted Search icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp.sdp))
                    .background(miniCardFill)
                    .border(0.7.dp, miniCardBorder, RoundedCornerShape(9.dp.sdp))
                    .padding(horizontal = 7.dp.sdp, vertical = 4.dp.sdp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HOME",
                    fontSize = 6.5.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFEFEEED)
                )
                if (showInHeader) {
                    Box(
                        modifier = Modifier
                            .size(14.dp.sdp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Header Search preview",
                            tint = Color.White,
                            modifier = Modifier.size(9.dp.sdp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(14.dp.sdp))
                }
            }

            // Miniature middle body card + rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 6.dp.sdp)
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(miniCardFill.copy(alpha = 0.88f))
                    .border(0.6.dp, miniCardBorder, RoundedCornerShape(8.dp.sdp))
                    .padding(horizontal = 7.dp.sdp, vertical = 6.dp.sdp),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(4) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp.sdp)
                                .clip(RoundedCornerShape(3.dp.sdp))
                                .background(Color(0xFF382E33))
                        )
                        Spacer(modifier = Modifier.width(5.dp.sdp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp.sdp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (idx % 2 == 0) 0.76f else 0.58f)
                                    .height(3.dp.sdp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.72f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(2.dp.sdp)
                                    .clip(CircleShape)
                                    .background(EchoOriginalTextSecondary.copy(alpha = 0.7f))
                            )
                        }
                    }
                }
            }

            // Miniature floating mini-player + bottom pill nav (with or without side Search button)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp.sdp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp.sdp)
                        .clip(RoundedCornerShape(6.dp.sdp))
                        .background(miniCardFill)
                        .border(0.6.dp, miniCardBorder, RoundedCornerShape(6.dp.sdp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp.sdp)
                            .clip(CircleShape)
                            .background(miniCardFill.copy(alpha = 0.90f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 5.dp.sdp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(5) { idx ->
                            Box(
                                modifier = Modifier
                                    .size(if (idx == 0) 5.5.dp.sdp else 3.5.dp.sdp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == 0) Color.White else EchoOriginalTextSecondary.copy(alpha = 0.65f)
                                    )
                            )
                        }
                    }
                    if (showInBottom) {
                        Box(
                            modifier = Modifier
                                .size(14.dp.sdp)
                                .clip(CircleShape)
                                .background(miniCardFill.copy(alpha = 0.95f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Bottom Search preview",
                                tint = Color.White,
                                modifier = Modifier.size(8.5.dp.sdp)
                            )
                        }
                    }
                }
            }
        }
    }
}
