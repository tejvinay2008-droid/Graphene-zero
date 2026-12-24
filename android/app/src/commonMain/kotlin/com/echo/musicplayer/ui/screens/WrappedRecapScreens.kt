package com.echo.musicplayer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.platform.PlatformRecapExport
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.RecapPosterPayload
import com.echo.musicplayer.recap.MonthlyRecapSummary
import com.echo.musicplayer.recap.RecapTrackRank
import com.echo.musicplayer.recap.WrappedRecapSummary
import com.echo.musicplayer.ui.components.ArtistArtwork
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.theme.EchoFontFamily
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.image.GrapheneCoverMedia
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun RecapHubContent(
    summary: WrappedRecapSummary,
    onLaunchStory: () -> Unit,
    onOpenMonthRecap: (MonthlyRecapSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val glassSurface = LocalAppGlassSurface.current
    val cardFill = glassSurface.resolveSurfaceColor(EchoSurface)
    val variantFill = glassSurface.resolveVariantColor(EchoSurfaceVariant)
    val cardBorder = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.50f))
    val dividerColor = glassSurface.resolveBorderColor(Color(0xFF3F353A))

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val extraBottomBar = LocalEchoBottomBarPadding.current
    val columns = if (windowInfo.isExpanded) 3 else 2
    val monthRows = remember(summary.monthlyRecaps, columns) {
        summary.monthlyRecaps.chunked(columns)
    }
    val listState = rememberEchoLazyListState(
        scrollKey = "history_recap_hub_gz_${summary.year}",
        itemCount = monthRows.size + 4
    )

    LazyColumn(
        state = listState,
        modifier = modifier
            .then(if (windowInfo.isTablet) Modifier.widthIn(max = if (windowInfo.isExpanded) 920.dp else 740.dp) else Modifier)
            .fillMaxSize()
            .padding(horizontal = adaptive.horizontalPadding),
        contentPadding = PaddingValues(top = 6.dp.sdp, bottom = maxOf(88.dp.sdp, extraBottomBar) + navBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
    ) {
        // Graphene Zero Editorial Audio Telemetry Card
        item(key = "recap_hero_card") {
            val heroInteraction = remember { MutableInteractionSource() }
            val heroShape = RoundedCornerShape(22.dp.sdp)
            val heroSheenBrush = remember(cardFill, variantFill) {
                Brush.linearGradient(
                    colors = listOf(
                        cardFill,
                        variantFill.copy(alpha = 0.92f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 420f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .echoPressScale(heroInteraction, 0.985f)
                    .clip(heroShape)
                    .background(heroSheenBrush)
                    .border(1.dp, cardBorder, heroShape)
                    .clickable(
                        interactionSource = heroInteraction,
                        indication = null
                    ) {
                        if (summary.hasListeningData) {
                            onLaunchStory()
                        } else {
                            PlatformStorage.showToast("Play a few tracks first to unlock your audio report!")
                        }
                    }
            ) {
                // Soft right-anchored cover mosaic watermark (no bright rainbow fills)
                if (summary.collageArtUris.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxWidth(0.55f)
                            .matchParentSize()
                            .alpha(0.24f)
                    ) {
                        summary.collageArtUris.take(2).forEach { uri ->
                            GrapheneCoverMedia(
                                coverUri = uri,
                                contentScale = ContentScale.Crop,
                                enableVideoPlayback = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to cardFill.copy(alpha = 0.96f),
                                    0.48f to cardFill.copy(alpha = 0.86f),
                                    1.0f to Color(0x88141216)
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp.sdp, vertical = 16.dp.sdp),
                    verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp.sdp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = Color(0xFFADA5A9),
                                modifier = Modifier.size(14.dp.sdp)
                            )
                            Text(
                                text = "${summary.year} WRAPPED",
                                fontSize = 10.5.sp.ssp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                color = Color(0xFFADA5A9)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .padding(horizontal = 9.dp.sdp, vertical = 3.dp.sdp)
                        ) {
                            Text(
                                text = summary.archetype.title,
                                fontSize = 9.5.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 1
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp.sdp)) {
                        Text(
                            text = "${summary.year} Listening Recap",
                            fontSize = 21.sp.ssp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val leadTrack = summary.topTracks.firstOrNull()?.track?.title
                        Text(
                            text = if (summary.hasListeningData) {
                                if (!leadTrack.isNullOrBlank()) {
                                    "Most replayed: \"$leadTrack\""
                                } else {
                                    "${summary.totalPlays} tracks played"
                                }
                            } else {
                                "Play tracks across the app to populate your personal report."
                            },
                            fontSize = 12.5.sp.ssp,
                            color = Color(0xFFD4CCD0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    // Hairline-ruled 3-column telemetry row + sleek Launch Story CTA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp.sdp)
                        ) {
                            RecapTelemetryStat(
                                value = summary.totalMinutes.toString(),
                                label = "MIN"
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(24.dp.sdp)
                                    .background(dividerColor)
                            )
                            RecapTelemetryStat(
                                value = summary.uniqueArtistsCount.toString(),
                                label = "ARTISTS"
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(24.dp.sdp)
                                    .background(dividerColor)
                            )
                            RecapTelemetryStat(
                                value = summary.activeDaysCount.toString(),
                                label = "DAYS"
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White)
                                .padding(horizontal = 13.dp.sdp, vertical = 8.dp.sdp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp.sdp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Open Story",
                                tint = Color(0xFF1A1418),
                                modifier = Modifier.size(16.dp.sdp)
                            )
                            Text(
                                text = "Story",
                                fontSize = 12.sp.ssp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1A1418)
                            )
                        }
                    }
                }
            }
        }

        // Monthly Archive Section Header
        item(key = "recap_monthly_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp.sdp, vertical = 2.dp.sdp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MONTHLY ARCHIVE",
                    fontSize = 11.5.sp.ssp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.9.sp,
                    color = EchoTextPrimary
                )
                Text(
                    text = "${summary.monthlyRecaps.size} months",
                    fontSize = 11.5.sp.ssp,
                    color = EchoTextSecondary
                )
            }
        }

        itemsIndexed(
            items = monthRows,
            key = { rowIdx, row -> "recap_month_row_${rowIdx}_${row.firstOrNull()?.month ?: 0}" }
        ) { _, rowMonths ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
            ) {
                rowMonths.forEach { monthSummary ->
                    MonthlyRecapCard(
                        monthSummary = monthSummary,
                        cardFill = cardFill,
                        variantFill = variantFill,
                        cardBorder = cardBorder,
                        dividerColor = dividerColor,
                        onClick = { onOpenMonthRecap(monthSummary) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat((columns - rowMonths.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        item(key = "recap_hub_footer") {
            Spacer(modifier = Modifier.height(6.dp.sdp))
        }
    }
}

@Composable
private fun RecapTelemetryStat(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
            fontSize = 16.sp.ssp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 1
        )
        Text(
            text = label,
            fontSize = 9.5.sp.ssp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = Color(0xFFADA5A9),
            maxLines = 1
        )
    }
}

@Composable
private fun MonthlyRecapCard(
    monthSummary: MonthlyRecapSummary,
    cardFill: Color,
    variantFill: Color,
    cardBorder: Color,
    dividerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp.sdp)
    val topArtUri = monthSummary.rankedTracks.firstOrNull()?.track?.artworkUri.orEmpty()
    val hasActivity = monthSummary.trackCount > 0
    val monthTag = remember(monthSummary.monthName, monthSummary.year) {
        "${monthSummary.monthName.take(3).uppercase()} ${monthSummary.year % 100}"
    }

    Column(
        modifier = modifier
            .echoPressScale(interaction, 0.965f)
            .clip(shape)
            .background(if (hasActivity) cardFill else cardFill.copy(alpha = 0.78f))
            .border(
                width = 1.dp,
                color = if (hasActivity) Color.White.copy(alpha = 0.18f) else cardBorder,
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(13.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(10.dp.sdp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp.sdp)
                    .clip(RoundedCornerShape(10.dp.sdp))
                    .background(variantFill)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp.sdp)),
                contentAlignment = Alignment.Center
            ) {
                if (topArtUri.isNotBlank()) {
                    GrapheneCoverMedia(
                        coverUri = topArtUri,
                        contentScale = ContentScale.Crop,
                        enableVideoPlayback = false,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = monthSummary.monthName.take(3).uppercase(),
                        fontSize = 10.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFADA5A9)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp.sdp)
            ) {
                Text(
                    text = monthTag,
                    fontSize = 9.5.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = if (hasActivity) Color.White.copy(alpha = 0.80f) else Color(0xFFADA5A9)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color(0xFFADA5A9),
                    modifier = Modifier.size(15.dp.sdp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp.sdp)) {
            Text(
                text = monthSummary.monthName,
                fontSize = 15.5.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = dividerColor)

            Text(
                text = if (hasActivity) {
                    "${monthSummary.trackCount} tracks • ${monthSummary.totalMinutes}m"
                } else {
                    "No plays yet"
                },
                fontSize = 11.sp.ssp,
                fontWeight = FontWeight.Medium,
                color = if (hasActivity) Color(0xFFD4CCD0) else Color(0xFF8C8488),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun MonthlyRecapDetailView(
    monthSummary: MonthlyRecapSummary,
    currentTrack: Track,
    onBackClick: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier
) {
    EchoBackHandler(enabled = true) { onBackClick() }

    val glassSurface = LocalAppGlassSurface.current
    val cardFill = glassSurface.resolveSurfaceColor(EchoSurface)
    val cardBorder = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.42f))
    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val extraBottomBar = LocalEchoBottomBarPadding.current

    val scopedQueue = remember(monthSummary.rankedTracks) {
        monthSummary.rankedTracks.map { it.track.toTrackItem() }
    }
    val listState = rememberEchoLazyListState(
        scrollKey = "monthly_recap_${monthSummary.year}_${monthSummary.month}",
        itemCount = monthSummary.rankedTracks.size + 4
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
            .echoHorizontalCutoutPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.statusBarsPadding().height(72.dp.sdp))

        // Monthly Recap Header Bar
        Row(
            modifier = Modifier
                .then(if (windowInfo.isTablet) Modifier.widthIn(max = if (windowInfo.isExpanded) 920.dp else 740.dp) else Modifier)
                .fillMaxWidth()
                .padding(horizontal = adaptive.horizontalPadding, vertical = 6.dp.sdp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
        ) {
            val backInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(40.dp.sdp)
                    .echoPressScale(backInteraction, 0.92f)
                    .clip(CircleShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, CircleShape)
                    .clickable(
                        interactionSource = backInteraction,
                        indication = null,
                        onClick = onBackClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(20.dp.sdp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recap ${monthSummary.monthName}",
                    fontSize = 20.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (monthSummary.trackCount > 0) {
                        "${monthSummary.totalPlays} plays • ${monthSummary.totalMinutes} min"
                    } else {
                        "Your top songs that month"
                    },
                    fontSize = 12.sp.ssp,
                    color = EchoTextSecondary,
                    maxLines = 1
                )
            }

            if (scopedQueue.isNotEmpty()) {
                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(40.dp.sdp)
                        .echoPressScale(playInteraction, 0.92f)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null
                        ) {
                            GrapheneServices.activePlaybackController().playTrack(scopedQueue.first(), scopedQueue)
                            onOpenNowPlaying()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play Month",
                        tint = Color(0xFF141216),
                        modifier = Modifier.size(22.dp.sdp)
                    )
                }

                val shuffleInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(40.dp.sdp)
                        .echoPressScale(shuffleInteraction, 0.92f)
                        .clip(CircleShape)
                        .background(cardFill)
                        .border(1.dp, cardBorder, CircleShape)
                        .clickable(
                            interactionSource = shuffleInteraction,
                            indication = null
                        ) {
                            val shuffled = scopedQueue.shuffled()
                            GrapheneServices.activePlaybackController().playTrack(shuffled.first(), shuffled)
                            onOpenNowPlaying()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle Month",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(19.dp.sdp)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .then(if (windowInfo.isTablet) Modifier.widthIn(max = if (windowInfo.isExpanded) 920.dp else 740.dp) else Modifier)
                .fillMaxSize()
                .padding(horizontal = adaptive.horizontalPadding),
            contentPadding = PaddingValues(top = 6.dp.sdp, bottom = maxOf(88.dp.sdp, extraBottomBar) + navBottomPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp.sdp)
        ) {
            if (monthSummary.rankedTracks.isEmpty()) {
                item(key = "month_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp.sdp))
                            .background(cardFill)
                            .border(1.dp, cardBorder, RoundedCornerShape(22.dp.sdp))
                            .padding(18.dp.sdp)
                    ) {
                        EmptyLibraryState(
                            title = "No plays in ${monthSummary.monthName}",
                            description = "Tracks listened to during ${monthSummary.monthName} will show up here automatically.",
                            icon = Icons.Rounded.PlayArrow,
                            actionLabel = "Back to Recap",
                            onActionClick = onBackClick
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = monthSummary.rankedTracks,
                    key = { idx, item -> "mrecap_${monthSummary.month}_${idx}_${item.track.id}" }
                ) { idx, rankItem ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp.sdp))
                            .background(cardFill)
                            .border(1.dp, cardBorder, RoundedCornerShape(18.dp.sdp))
                            .padding(bottom = 6.dp.sdp)
                    ) {
                        SongRow(
                            track = rankItem.track,
                            isPlaying = rankItem.track.id == currentTrack.id,
                            onClick = {
                                val target = rankItem.track.toTrackItem()
                                GrapheneServices.activePlaybackController().playTrack(
                                    target,
                                    scopedQueue.ifEmpty { listOf(target) }
                                )
                                onOpenNowPlaying()
                            },
                            onMoreClick = {},
                            showDivider = false,
                            horizontalPadding = 12.dp
                        )
                        Text(
                            text = "#${idx + 1} in ${monthSummary.monthName} • ${rankItem.playCount} ${if (rankItem.playCount == 1) "play" else "plays"}",
                            fontSize = 11.sp.ssp,
                            fontWeight = FontWeight.Medium,
                            color = EchoTextMuted,
                            modifier = Modifier.padding(start = 104.dp.sdp, end = 16.dp.sdp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WrappedStoryOverlay(
    summary: WrappedRecapSummary,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    EchoBackHandler(enabled = true) { onClose() }

    val totalSlides = 7
    var slideIndex by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var saveFeedbackText by remember { mutableStateOf<String?>(null) }
    val progressAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val posterPayload = remember(summary) {
        RecapPosterPayload(
            year = summary.year,
            topTrackTitles = summary.topTracks.map { it.track.title },
            topArtistNames = summary.topArtists.map { it.artistName },
            totalMinutes = summary.totalMinutes,
            artistCount = summary.uniqueArtistsCount,
            activeDays = summary.activeDaysCount,
            topAlbumTitle = summary.topAlbums.firstOrNull()?.albumTitle ?: "Top Rotation",
            archetypeTitle = summary.archetype.title,
            collageArtPaths = summary.collageArtUris
        )
    }

    LaunchedEffect(saveFeedbackText) {
        if (saveFeedbackText != null) {
            delay(2200)
            saveFeedbackText = null
        }
    }

    // Smooth auto-progress bar for slides 0..5 (slide 6 remains steady for Save / Share)
    LaunchedEffect(slideIndex) {
        progressAnim.snapTo(if (slideIndex == totalSlides - 1) 1f else 0f)
    }

    LaunchedEffect(slideIndex, isPaused) {
        if (slideIndex >= totalSlides - 1 || isPaused) return@LaunchedEffect
        val remaining = (1f - progressAnim.value).coerceIn(0f, 1f)
        val durationMs = (remaining * 6_500f).toInt().coerceAtLeast(120)
        val result = progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
        )
        if (result.endReason == androidx.compose.animation.core.AnimationEndReason.Finished && !isPaused) {
            slideIndex = (slideIndex + 1).coerceAtMost(totalSlides - 1)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1017))
            .pointerInput(slideIndex) {
                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (offset.x < widthPx * 0.34f) {
                            if (slideIndex > 0) slideIndex-- else {
                                scope.launch { progressAnim.snapTo(0f) }
                            }
                        } else {
                            if (slideIndex < totalSlides - 1) {
                                slideIndex++
                            }
                        }
                    }
                )
            }
    ) {
        val storyWidthModifier = if (maxWidth > 620.dp) {
            Modifier.widthIn(max = 520.dp)
        } else {
            Modifier.fillMaxWidth()
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .then(storyWidthModifier)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp.sdp, vertical = 10.dp.sdp)
        ) {
            // Segmented Story Progress Bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp.sdp)
            ) {
                for (i in 0 until totalSlides) {
                    val fillFraction = when {
                        i < slideIndex -> 1f
                        i == slideIndex -> progressAnim.value
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp.sdp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fillFraction)
                                .height(3.dp.sdp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp.sdp))

            // Eyebrow + Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${summary.year} RECAP",
                    fontSize = 11.5.sp.ssp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFFADA5A9)
                )
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(38.dp.sdp)
                        .echoPressScale(closeInteraction, 0.90f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onClose
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Wrapped",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp.sdp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp.sdp))

            // Main Slide Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (slideIndex) {
                    0 -> WrappedIntroCollageSlide(summary)
                    1 -> WrappedTopTracksSlide(summary)
                    2 -> WrappedTopArtistSlide(summary)
                    3 -> WrappedTopAlbumsSlide(summary)
                    4 -> WrappedPeakHourSlide(summary)
                    5 -> WrappedRadarArchetypeSlide(summary)
                    else -> WrappedSummaryPosterSlide(summary)
                }

                // Floating feedback toast inside overlay ("Saved to your photos")
                androidx.compose.animation.AnimatedVisibility(
                    visible = saveFeedbackText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp.sdp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF232734).copy(alpha = 0.94f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 18.dp.sdp, vertical = 9.dp.sdp)
                    ) {
                        Text(
                            text = saveFeedbackText.orEmpty(),
                            fontSize = 12.5.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp.sdp))

            // Bottom Story Action Footer
            if (slideIndex < totalSlides - 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (slideIndex == 0) "Tap to begin" else "Tap to continue",
                        fontSize = 12.5.sp.ssp,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                    WrappedPillButton(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        filledWhite = false,
                        onClick = {
                            scope.launch {
                                val caption = "My ${summary.year} Graphene Zero Wrapped: " +
                                    "${summary.totalMinutes} min • ${summary.uniqueArtistsCount} artists" +
                                    (summary.topTracks.firstOrNull()?.let { " • Top song: ${it.track.title}" } ?: "")
                                if (!PlatformRecapExport.sharePoster(posterPayload)) {
                                    PlatformRecapExport.shareSummaryText(caption)
                                }
                            }
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp.sdp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WrappedPillButton(
                        icon = Icons.Rounded.Download,
                        label = "Save",
                        filledWhite = true,
                        onClick = {
                            scope.launch {
                                val saved = PlatformRecapExport.savePosterToGallery(posterPayload)
                                saveFeedbackText = if (saved) {
                                    "Saved to your photos"
                                } else {
                                    "Unable to save image on this platform"
                                }
                            }
                        }
                    )
                    WrappedPillButton(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        filledWhite = false,
                        onClick = {
                            scope.launch {
                                val shared = PlatformRecapExport.sharePoster(posterPayload)
                                if (!shared) {
                                    PlatformRecapExport.shareSummaryText(
                                        "My ${summary.year} Graphene Zero Wrapped • ${summary.totalMinutes} minutes"
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    filledWhite: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .echoPressScale(interaction, 0.94f)
            .clip(CircleShape)
            .background(if (filledWhite) Color.White else Color.White.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                color = if (filledWhite) Color.White else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp.sdp, vertical = 10.dp.sdp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp.sdp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (filledWhite) Color(0xFF11131A) else Color.White,
            modifier = Modifier.size(17.dp.sdp)
        )
        Text(
            text = label,
            fontSize = 13.5.sp.ssp,
            fontWeight = FontWeight.Bold,
            color = if (filledWhite) Color(0xFF11131A) else Color.White
        )
    }
}

@Composable
private fun WrappedIntroCollageSlide(summary: WrappedRecapSummary) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp.sdp))
            .background(Color(0xFF131622))
    ) {
        // 3x4 Collage mosaic
        val uris = summary.collageArtUris
        if (uris.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
                for (r in 0 until 4) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        for (c in 0 until 3) {
                            val idx = r * 3 + c
                            GrapheneCoverMedia(
                                coverUri = uris[idx % uris.size],
                                contentScale = ContentScale.Crop,
                                enableVideoPlayback = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Smooth dark vignette scrim so bottom typography is sharp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x880E1017),
                        0.42f to Color(0x440E1017),
                        0.68f to Color(0xD60E1017),
                        1.0f to Color(0xF50E1017)
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp.sdp, vertical = 22.dp.sdp)
        ) {
            Text(
                text = "YOUR YEAR IN MUSIC",
                fontSize = 12.sp.ssp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = Color.White.copy(alpha = 0.78f)
            )
            Text(
                text = summary.year.toString(),
                fontSize = 72.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp.sdp))
            Text(
                text = "You opened Graphene Zero on ${summary.activeDaysCount} of ${summary.daysInYear} days. ${summary.totalPlays} tracks went past.",
                fontSize = 15.sp.ssp,
                lineHeight = 21.sp.ssp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
private fun WrappedTopTracksSlide(summary: WrappedRecapSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
    ) {
        Text(
            text = "THE FIVE YOU COULD NOT LEAVE ALONE",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        val top1 = summary.topTracks.firstOrNull()
        if (top1 != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp.sdp)
                    .clip(RoundedCornerShape(20.dp.sdp))
                    .background(Color(0xFF1D2030))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp.sdp))
            ) {
                MusicArtwork(
                    track = top1.track,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.50f to Color(0x880E1017),
                                1.0f to Color(0xEE0E1017)
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp.sdp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp.sdp)
                ) {
                    Text(
                        text = "1",
                        fontSize = 44.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = top1.track.title,
                            fontFamily = getFontFamilyFor(top1.track.title),
                            fontSize = 20.sp.ssp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp.sdp))
                        Text(
                            text = "${top1.track.artist} • ${top1.playCount} plays",
                            fontSize = 12.5.sp.ssp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp.sdp)) {
            summary.topTracks.drop(1).forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp.sdp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp.sdp, vertical = 9.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
                ) {
                    Text(
                        text = "${idx + 2}",
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.width(18.dp.sdp)
                    )
                    MusicArtwork(
                        track = entry.track,
                        cornerRadius = 8.dp.sdp,
                        modifier = Modifier.size(44.dp.sdp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.track.title,
                            fontFamily = getFontFamilyFor(entry.track.title),
                            fontSize = 14.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${entry.track.artist} • ${entry.playCount} plays",
                            fontSize = 11.5.sp.ssp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedTopArtistSlide(summary: WrappedRecapSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
    ) {
        Text(
            text = "YOUR NUMBER ONE, BY A DISTANCE",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        val top1 = summary.topArtists.firstOrNull()
        if (top1 != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp.sdp)
                    .clip(RoundedCornerShape(22.dp.sdp))
                    .background(Color(0xFF1A1D28))
            ) {
                ArtistArtwork(
                    name = top1.artistName,
                    photoUri = top1.artworkUri,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color(0x700E1017),
                                1.0f to Color(0xF00E1017)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp.sdp)
                ) {
                    Text(
                        text = top1.artistName,
                        fontSize = 32.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp.sdp))
                    Text(
                        text = "${top1.playCount} plays • ${top1.durationLabel}",
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.80f)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(9.dp.sdp)) {
            summary.topArtists.drop(1).forEachIndexed { idx, artist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp.sdp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp.sdp, vertical = 9.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
                ) {
                    Text(
                        text = "${idx + 2}",
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.width(18.dp.sdp)
                    )
                    ArtistArtwork(
                        name = artist.artistName,
                        photoUri = artist.artworkUri,
                        cornerRadius = 18.dp.sdp,
                        modifier = Modifier.size(36.dp.sdp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.artistName,
                            fontSize = 14.5.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${artist.playCount} plays",
                        fontSize = 12.sp.ssp,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedTopAlbumsSlide(summary: WrappedRecapSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
    ) {
        Text(
            text = "THE RECORDS YOU KEPT GOING BACK TO",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        val top1 = summary.topAlbums.firstOrNull()
        if (top1 != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(195.dp.sdp)
                    .clip(RoundedCornerShape(20.dp.sdp))
                    .background(Color(0xFF1D2030))
            ) {
                GrapheneCoverMedia(
                    coverUri = top1.artworkUri,
                    contentScale = ContentScale.Crop,
                    enableVideoPlayback = false,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color(0x880E1017),
                                1.0f to Color(0xEE0E1017)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp.sdp)
                ) {
                    Text(
                        text = top1.albumTitle,
                        fontSize = 19.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${top1.artistName} • ${top1.playCount} plays",
                        fontSize = 12.5.sp.ssp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val gridItems = summary.topAlbums.drop(1).take(4).chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp.sdp)) {
            gridItems.forEachIndexed { rIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp.sdp)
                ) {
                    pair.forEachIndexed { cIdx, album ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp.sdp)
                                .clip(RoundedCornerShape(16.dp.sdp))
                                .background(Color(0xFF1B1E2B))
                        ) {
                            GrapheneCoverMedia(
                                coverUri = album.artworkUri,
                                contentScale = ContentScale.Crop,
                                enableVideoPlayback = false,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color.Transparent,
                                            0.45f to Color(0x700E1017),
                                            1.0f to Color(0xEB0E1017)
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp.sdp)
                            ) {
                                Text(
                                    text = "#${rIdx * 2 + cIdx + 2} • ${album.playCount} plays",
                                    fontSize = 10.5.sp.ssp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = album.albumTitle,
                                    fontSize = 12.5.sp.ssp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedPeakHourSlide(summary: WrappedRecapSummary) {
    val peakHour12 = when {
        summary.peakHour == 0 -> "12"
        summary.peakHour > 12 -> (summary.peakHour - 12).toString()
        else -> summary.peakHour.toString()
    }
    val amPm = if (summary.peakHour < 12) "AM" else "PM"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "WHEN THE MUSIC ACTUALLY HAPPENED",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val counts = summary.hourlyCounts
            val maxCount = (counts.maxOrNull() ?: 1).coerceAtLeast(1)

            Canvas(modifier = Modifier.size(276.dp.sdp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                val innerR = maxR * 0.40f
                val gapSweep = 2.6f
                val sectorSweep = (360f / 24f) - gapSweep

                for (h in 0 until 24) {
                    val norm = if (counts.getOrElse(h) { 0 } > 0) {
                        (counts[h].toFloat() / maxCount.toFloat()).coerceIn(0.18f, 1f)
                    } else {
                        0.16f
                    }
                    val outerR = innerR + (maxR - innerR) * norm
                    val startAngle = -90f + h * (360f / 24f) + gapSweep / 2f
                    val color = when {
                        h == summary.peakHour -> Color(0xFFC4CDFF)
                        counts.getOrElse(h) { 0 } > 0 -> Color(0xFF7B85AB).copy(alpha = 0.45f + norm * 0.45f)
                        else -> Color(0xFF232736)
                    }
                    val ringThickness = outerR - innerR
                    val midR = innerR + ringThickness / 2f
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sectorSweep,
                        useCenter = false,
                        topLeft = Offset(center.x - midR, center.y - midR),
                        size = Size(midR * 2f, midR * 2f),
                        style = Stroke(width = ringThickness, cap = StrokeCap.Butt)
                    )
                }

                drawCircle(
                    color = Color(0xFF0E1017),
                    radius = innerR * 0.94f,
                    center = center
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = peakHour12,
                        fontSize = 38.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(3.dp.sdp))
                    Text(
                        text = amPm,
                        fontSize = 14.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.padding(bottom = 7.dp.sdp)
                    )
                }
                Text(
                    text = "PEAK HOUR",
                    fontSize = 10.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = Color.White.copy(alpha = 0.62f)
                )
            }
        }

        Column(modifier = Modifier.padding(bottom = 8.dp.sdp)) {
            Text(
                text = "You are ${summary.peakWindowPersona}",
                fontSize = 26.sp.ssp,
                lineHeight = 31.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp.sdp))
            Text(
                text = "${summary.peakWindowPercent}% of everything you played landed between ${summary.peakWindowLabel}.",
                fontSize = 14.sp.ssp,
                lineHeight = 20.sp.ssp,
                color = Color.White.copy(alpha = 0.76f)
            )
        }
    }
}

@Composable
private fun WrappedRadarArchetypeSlide(summary: WrappedRecapSummary) {
    val axes = listOf(
        "Consistency" to summary.radarConsistency,
        "Discovery" to summary.radarDiscovery,
        "Diversity" to summary.radarDiversity,
        "Concentration" to summary.radarConcentration,
        "Replay" to summary.radarReplay
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "FIVE READINGS OF HOW YOU LISTEN",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier.size(292.dp.sdp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val boxSizePx = with(density) { minOf(maxWidth, maxHeight).toPx() }
                val chartRadius = boxSizePx * 0.34f
                val cx = boxSizePx / 2f
                val cy = boxSizePx / 2f

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val rMax = size.minDimension * 0.34f
                    val ringLevels = listOf(0.36f, 0.68f, 1.0f)

                    ringLevels.forEach { level ->
                        val ringPath = Path()
                        for (i in 0 until 5) {
                            val angle = (-90.0 + i * 72.0) * PI / 180.0
                            val px = center.x + (rMax * level * cos(angle)).toFloat()
                            val py = center.y + (rMax * level * sin(angle)).toFloat()
                            if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                        }
                        ringPath.close()
                        drawPath(
                            path = ringPath,
                            color = Color.White.copy(alpha = 0.16f),
                            style = Stroke(width = 1.3f)
                        )
                    }

                    for (i in 0 until 5) {
                        val angle = (-90.0 + i * 72.0) * PI / 180.0
                        val px = center.x + (rMax * cos(angle)).toFloat()
                        val py = center.y + (rMax * sin(angle)).toFloat()
                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = center,
                            end = Offset(px, py),
                            strokeWidth = 1.2f
                        )
                    }

                    val valuePath = Path()
                    val points = axes.mapIndexed { idx, (_, score) ->
                        val angle = (-90.0 + idx * 72.0) * PI / 180.0
                        val r = rMax * score.coerceIn(0.15f, 1f)
                        Offset(
                            center.x + (r * cos(angle)).toFloat(),
                            center.y + (r * sin(angle)).toFloat()
                        )
                    }
                    points.forEachIndexed { idx, pt ->
                        if (idx == 0) valuePath.moveTo(pt.x, pt.y) else valuePath.lineTo(pt.x, pt.y)
                    }
                    valuePath.close()
                    drawPath(
                        path = valuePath,
                        color = Color(0xFF7B8BFF).copy(alpha = 0.34f)
                    )
                    drawPath(
                        path = valuePath,
                        color = Color(0xFFC8D0FF),
                        style = Stroke(width = 3f)
                    )
                    points.forEach { pt ->
                        drawCircle(color = Color.White, radius = 5f, center = pt)
                    }
                }

                // Labels placed neatly around pentagon vertices
                val labelRadiusPx = chartRadius * 1.32f
                axes.forEachIndexed { idx, (label, _) ->
                    val angle = (-90.0 + idx * 72.0) * PI / 180.0
                    val xOffDp = with(density) { (labelRadiusPx * cos(angle)).toFloat().toDp() }
                    val yOffDp = with(density) { (labelRadiusPx * sin(angle)).toFloat().toDp() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(
                                start = if (xOffDp > 0.dp) xOffDp * 2 else 0.dp,
                                end = if (xOffDp < 0.dp) -xOffDp * 2 else 0.dp,
                                top = if (yOffDp > 0.dp) yOffDp * 2 else 0.dp,
                                bottom = if (yOffDp < 0.dp) -yOffDp * 2 else 0.dp
                            )
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(bottom = 8.dp.sdp)) {
            Text(
                text = "— ${summary.year} LISTENING PROFILE",
                fontSize = 11.sp.ssp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.62f)
            )
            Spacer(modifier = Modifier.height(4.dp.sdp))
            Text(
                text = summary.archetype.title,
                fontSize = 30.sp.ssp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(5.dp.sdp))
            Text(
                text = summary.archetype.headlineInsight,
                fontSize = 13.5.sp.ssp,
                lineHeight = 19.sp.ssp,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun WrappedSummaryPosterSlide(summary: WrappedRecapSummary) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 6.dp.sdp),
        verticalArrangement = Arrangement.spacedBy(10.dp.sdp)
    ) {
        Text(
            text = "THE WHOLE YEAR, ONE IMAGE",
            fontSize = 11.5.sp.ssp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = Color.White.copy(alpha = 0.68f)
        )

        val posterShape = RoundedCornerShape(22.dp.sdp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(posterShape)
                .background(Color(0xFF151824))
                .border(1.dp, Color.White.copy(alpha = 0.22f), posterShape)
        ) {
            val uris = summary.collageArtUris
            if (uris.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.26f)
                ) {
                    for (r in 0 until 3) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            for (c in 0 until 3) {
                                GrapheneCoverMedia(
                                    coverUri = uris[(r * 3 + c) % uris.size],
                                    contentScale = ContentScale.Crop,
                                    enableVideoPlayback = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xBB0E1017),
                                0.55f to Color(0xD80E1017),
                                1.0f to Color(0xEE0E1017)
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp.sdp, vertical = 18.dp.sdp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "MY YEAR IN MUSIC",
                        fontSize = 11.5.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = summary.year.toString(),
                        fontSize = 44.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                }

                // 2 Columns: TOP TRACKS & TOP ARTISTS
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp.sdp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp.sdp)
                    ) {
                        Text(
                            text = "TOP TRACKS",
                            fontSize = 10.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                        for (i in 0 until 5) {
                            val title = summary.topTracks.getOrNull(i)?.track?.title ?: "—"
                            Text(
                                text = "${i + 1}  $title",
                                fontSize = 12.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp.sdp)
                    ) {
                        Text(
                            text = "TOP ARTISTS",
                            fontSize = 10.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                        for (i in 0 until 5) {
                            val name = summary.topArtists.getOrNull(i)?.artistName ?: "—"
                            Text(
                                text = "${i + 1}  $name",
                                fontSize = 12.sp.ssp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Stats Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PosterMetricCol(value = summary.totalMinutes.toString(), label = "MINUTES")
                    PosterMetricCol(value = summary.uniqueArtistsCount.toString(), label = "ARTISTS")
                    PosterMetricCol(value = summary.activeDaysCount.toString(), label = "DAYS")
                }

                // Top Album
                Column {
                    Text(
                        text = "TOP ALBUM",
                        fontSize = 10.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                    Text(
                        text = summary.topAlbums.firstOrNull()?.albumTitle ?: "Top Rotation",
                        fontSize = 16.sp.ssp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Footer row
                Column(verticalArrangement = Arrangement.spacedBy(10.dp.sdp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.16f))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = summary.archetype.title,
                            fontSize = 12.sp.ssp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Text(
                            text = "Graphene Zero",
                            fontSize = 12.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterMetricCol(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
            fontSize = 26.sp.ssp,
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        Text(
            text = label,
            fontSize = 10.sp.ssp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = Color.White.copy(alpha = 0.62f)
        )
    }
}
