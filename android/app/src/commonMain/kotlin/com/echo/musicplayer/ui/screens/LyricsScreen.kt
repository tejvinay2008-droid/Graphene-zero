package com.echo.musicplayer.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.model.formatSeconds
import com.echo.musicplayer.platform.echoFrostBlur
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.ManualLyricsSheet
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoHeaderSurface
import com.echo.musicplayer.ui.theme.EchoHeaderText
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Screen 15 matching Figma reference ('LYRICS' Synced Lyrics View).
 * Top bar, compact track preview card, synced lyrics lines,
 * and exclusive top menu trigger navigation.
 */
@Composable
fun LyricsScreen(
    currentTrack: Track,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    val lyricsRepo = remember { LyricsRepository.instance }
    val cacheVersion by lyricsRepo.cacheUpdateVersion.collectAsState()
    val trackLyrics = remember(currentTrack.id, currentTrack.title, currentTrack.artist, cacheVersion) {
        lyricsRepo.getLyricsForTrack(currentTrack)
    }
    val lyricList: List<com.echo.musicplayer.model.LyricLine> = remember(trackLyrics) {
        trackLyrics?.lines?.map { com.echo.musicplayer.model.LyricLine(it.timestampSeconds, it.text) } ?: emptyList()
    }
    val rawLines = trackLyrics?.lines ?: emptyList()
    val isSynced = trackLyrics?.isSynchronized == true
    var revealAll by remember(currentTrack.id) { mutableStateOf(false) }
    val playbackManager = remember { com.echo.musicplayer.playback.EchoPlaybackManager.instance }
    val livePosState = playbackManager.currentPositionMs.collectAsState()
    val activeIndex by remember(rawLines, isSynced) {
        derivedStateOf {
            if (!isSynced || rawLines.isEmpty()) -1
            else rawLines.indexOfLast { it.timestampMs <= livePosState.value }.coerceAtLeast(0)
        }
    }
    val lyricsScope = rememberCoroutineScope()
    var showManualLyrics by remember { mutableStateOf(false) }

    LaunchedEffect(currentTrack.id, currentTrack.title, currentTrack.artist) {
        val cached = lyricsRepo.getLyricsForTrack(currentTrack)
        val shouldFetch = cached == null ||
            (cached.completeness == com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL &&
                !cached.source.contains("Custom", ignoreCase = true))
        if (shouldFetch) {
            lyricsRepo.fetchLyricsForTrack(currentTrack)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        GridMeshBackground(modifier = Modifier.fillMaxSize())

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar with 'LYRICS' Menu Trigger & Search
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                    .background(EchoHeaderSurface)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.lyricsHeader,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoHeaderText,
                        letterSpacing = 1.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleMenu() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showManualLyrics = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit Lyrics",
                                tint = EchoHeaderText,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        IconButton(
                            onClick = { lyricsScope.launch { lyricsRepo.fetchLyricsForTrack(currentTrack, forceRefresh = true) } },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Lyrics",
                                tint = EchoHeaderText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            val lyricsBoxInteraction = remember { MutableInteractionSource() }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = lyricsBoxInteraction,
                        indication = null,
                        onClick = { revealAll = !revealAll }
                    )
                    .padding(horizontal = 14.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(14.dp))

                    // Compact Player Card preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(EchoSurface)
                            .border(1.dp, EchoBorder, RoundedCornerShape(16.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MusicArtwork(
                                track = currentTrack,
                                modifier = Modifier.size(52.dp),
                                cornerRadius = 10.dp
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentTrack.title,
                                    fontFamily = getFontFamilyFor(currentTrack.title),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextPrimary
                                )
                                Text(
                                    text = currentTrack.artist,
                                    fontFamily = getFontFamilyFor(currentTrack.artist),
                                    fontSize = 12.sp,
                                    color = EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (trackLyrics?.isSynchronized == true) s.syncedTimeTags else s.plainLyrics,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextSecondary,
                            letterSpacing = 0.5.sp
                        )

                        val completeness = trackLyrics?.completeness ?: com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE
                        val compText = when (completeness) {
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE -> "✓ ${s.completeLyrics}"
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL -> "⚠️ ${s.partialLyrics}"
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.UNAVAILABLE -> "✕ ${s.unavailable}"
                        }
                        val compColor = when (completeness) {
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE -> Color(0xFF4ADE80)
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL -> Color(0xFFFBBF24)
                            com.echo.musicplayer.lyrics.model.LyricsCompleteness.UNAVAILABLE -> Color(0xFFEF4444)
                        }

                        Text(
                            text = compText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = compColor
                        )
                    }
                }

                if (lyricList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = s.noLyricsForSong,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = s.tapEditAddLyrics,
                                    fontSize = 13.sp,
                                    color = EchoTextSecondary
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = lyricList,
                        key = { index, line -> "screen_lyric_${index}_${line.timestampSeconds}" }
                    ) { index, line ->
                        val isActive by remember(index) { derivedStateOf { isSynced && index == activeIndex } }
                        val dist = if (isSynced && activeIndex >= 0) kotlin.math.abs(index - activeIndex) else 0
                        val shouldFrost = isSynced && activeIndex >= 0 && !revealAll && !isActive
                        val frostSpring = remember {
                            spring<Float>(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        }
                        val blurPx by animateFloatAsState(
                            targetValue = when {
                                !shouldFrost -> 0f
                                dist <= 1 -> 5.5f
                                dist == 2 -> 9.0f
                                else -> 12.0f
                            },
                            animationSpec = frostSpring,
                            label = "screenLyricBlurPx"
                        )
                        val frostAlpha by animateFloatAsState(
                            targetValue = when {
                                !shouldFrost -> 1f
                                dist <= 1 -> 0.72f
                                dist == 2 -> 0.56f
                                else -> 0.44f
                            },
                            animationSpec = frostSpring,
                            label = "screenLyricFrostAlpha"
                        )
                        val rowInteraction = remember { MutableInteractionSource() }

                        @OptIn(ExperimentalFoundationApi::class)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .echoFrostBlur(
                                    blurRadiusPx = blurPx,
                                    frostedAlpha = frostAlpha
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.5f))
                                .combinedClickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    onClick = { revealAll = !revealAll },
                                    onLongClick = {
                                        val ms = rawLines.getOrNull(index)?.timestampMs
                                        if (ms != null) playbackManager.seekTo(ms)
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Text(
                            text = formatSeconds(line.timestampSeconds),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) EchoTextPrimary else EchoTextMuted,
                            modifier = Modifier.width(42.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = line.text,
                            fontFamily = getFontFamilyFor(line.text),
                            fontSize = if (isActive) 16.sp else 14.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = if (isActive) EchoTextPrimary else EchoTextMuted,
                            lineHeight = 22.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
                }

                item {
                    Spacer(modifier = Modifier.height(76.dp))
                }
            }
        }

        if (showManualLyrics) {
            ManualLyricsSheet(
                track = currentTrack,
                onDismiss = { showManualLyrics = false }
            )
        }
    }
}
