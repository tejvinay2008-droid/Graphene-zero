package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.HistoryItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoDragReorderItem
import com.echo.musicplayer.ui.components.rememberEchoDragReorderState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

/**
 * Screen 9 matching Figma reference ('HISTORY').
 * Large dark rounded container with list of recently played tracks in chronological order.
 */
@Composable
fun HistoryScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    showBackgroundGrid: Boolean = false,
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val historyItems by repository.history.collectAsState()
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val adaptive = LocalEchoAdaptiveMetrics.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        if (showBackgroundGrid) {
            GridMeshBackground(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .echoHorizontalCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))

            val workingHistory = remember { mutableStateListOf<HistoryItem>() }
            val historyListState = rememberEchoLazyListState(
                scrollKey = "history_feed",
                itemCount = if (workingHistory.isEmpty()) 1 else workingHistory.size + 2
            )
            val historyDragState = rememberEchoDragReorderState(
                listState = historyListState,
                headerItemsCount = 1,
                movableItemsCount = workingHistory.size,
                onSwap = { from, to ->
                    if (from in workingHistory.indices && to in workingHistory.indices && from != to) {
                        workingHistory.add(to, workingHistory.removeAt(from))
                    }
                },
                onDragComplete = {
                    repository.reorderHistory(workingHistory.toList())
                }
            )
            LaunchedEffect(historyItems, historyDragState.draggedItemKey) {
                if (historyDragState.draggedItemKey == null) {
                    workingHistory.clear()
                    workingHistory.addAll(historyItems)
                }
            }
            LaunchedTrackScrollPrefetch(
                listState = historyListState,
                tracks = workingHistory.map { it.track },
                headerItemsCount = 1
            )
            val glassSurface = LocalAppGlassSurface.current
            val historyCardFill = glassSurface.resolveSurfaceColor(EchoSurface)
            val cardBorderColor = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.4f))

            val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
            val windowInfo = LocalGrapheneWindowInfo.current
            LazyColumn(
                state = historyListState,
                modifier = Modifier
                    .then(
                        if (windowInfo.isTablet) {
                            Modifier.widthIn(max = if (windowInfo.isExpanded) 860.dp else 720.dp)
                        } else {
                            Modifier
                        }
                    )
                    .fillMaxSize()
                    .padding(horizontal = adaptive.horizontalPadding),
                contentPadding = PaddingValues(top = 8.dp.sdp, bottom = maxOf(84.dp.sdp, extraBottomBar) + navBottomPadding)
            ) {
                if (workingHistory.isEmpty()) {
                    item(key = "history_empty", contentType = "history_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(historyCardFill)
                                .border(1.dp, cardBorderColor, RoundedCornerShape(22.dp))
                                .padding(vertical = 10.dp)
                        ) {
                            EmptyLibraryState(
                                title = s.noListeningHistory,
                                description = s.noListeningHistorySubtitle,
                                actionLabel = null,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    item(key = "history_cap_top", contentType = "history_cap") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                .background(historyCardFill)
                        )
                    }
                    itemsIndexed(
                        items = workingHistory,
                        key = { _, item -> "hist_row_${item.id}" },
                        contentType = { _, _ -> "history_song" }
                    ) { index, item ->
                        val itemKey = "hist_row_${item.id}"
                        val isDragging = historyDragState.draggedItemKey == itemKey
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .echoDragReorderItem(
                                    state = historyDragState,
                                    itemKey = itemKey,
                                    enabled = workingHistory.size > 1
                                )
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .background(historyCardFill)
                                .drawBehind {
                                    val strokePx = 1.dp.toPx()
                                    drawLine(
                                        color = cardBorderColor,
                                        start = Offset(0f, 0f),
                                        end = Offset(0f, size.height),
                                        strokeWidth = strokePx
                                    )
                                    drawLine(
                                        color = cardBorderColor,
                                        start = Offset(size.width, 0f),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = strokePx
                                    )
                                }
                        ) {
                            val rowOnClick = remember(item.track.id, workingHistory.size, onOpenNowPlaying) {
                                {
                                    GrapheneServices.activePlaybackController().playTrack(
                                        item.track.toTrackItem(),
                                        workingHistory.map { it.track.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                }
                            }
                            val rowOnMoreClick = remember(item.track.id) { { selectedMoreTrack = item.track } }
                            SongRow(
                                track = item.track,
                                isPlaying = item.track.id == currentTrack.id,
                                onClick = rowOnClick,
                                onMoreClick = rowOnMoreClick,
                                showDivider = index < workingHistory.lastIndex,
                                horizontalPadding = 12.dp
                            )
                        }
                    }
                    item(key = "history_cap_bottom", contentType = "history_cap") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                                .background(historyCardFill)
                        )
                    }
                }
            }
        }

        // More Options Menu
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = {
                    val scoped = historyItems.map { it.track }.ifEmpty { listOf(track) }
                    GrapheneServices.activePlaybackController().playTrack(
                        track.toTrackItem(),
                        scoped.map { it.toTrackItem() }
                    )
                    onOpenNowPlaying()
                },
                onAddToPlaylist = {
                    val target = track
                    selectedMoreTrack = null
                    selectedTrackForPlaylist = target
                    showAddToPlaylist = true
                },
                onWatchVideo = onOpenNowPlaying,
                onAudioWithCover = onOpenNowPlaying,
                onToggleFavorite = { repository.toggleFavorite(track.id, track) }
            )
        }

        // Add to Playlist Sheet
        if (showAddToPlaylist && selectedTrackForPlaylist != null) {
            AddToPlaylistSheet(
                track = selectedTrackForPlaylist!!,
                onDismiss = {
                    showAddToPlaylist = false
                    selectedTrackForPlaylist = null
                }
            )
        }
    }
}
