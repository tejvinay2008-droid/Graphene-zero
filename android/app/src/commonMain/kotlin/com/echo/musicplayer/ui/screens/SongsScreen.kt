package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.download.deleteDownloadedTrack
import com.echo.musicplayer.music.download.rememberDownloadedTracks
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.EchoInPageSearchBar
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoDragReorderItem
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.rememberEchoDragReorderState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.EchoStrings
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

enum class SongSortMode(val label: String) {
    NEWEST("Newest"),
    CUSTOM("Custom"),
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration"),
    FAVORITES("Liked");

    fun localizedLabel(s: EchoStrings): String = when (this) {
        NEWEST -> "Newest"
        CUSTOM -> "Custom Order"
        TITLE -> s.sortTitle
        ARTIST -> s.sortArtist
        DURATION -> s.sortDuration
        FAVORITES -> s.sortLiked
    }
}

/**
 * Dedicated Songs Page preserving the original Graphene visual layout, showing downloaded songs only.
 */
@Composable
fun SongsScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    onPlayDownloadedQueue: (Track, List<Track>) -> Unit = { track, _ -> onTrackSelect(track) },
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    isSearchActive: Boolean = false,
    onCloseSearch: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    showBackgroundGrid: Boolean = false,
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val downloadedTracks = rememberDownloadedTracks(repository)
    val songsOrderIds by repository.songsOrderIds.collectAsState()
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val downloadManager = remember(servicesReady) { GrapheneServices.musicDownloadManager }
    val completedRecords by (downloadManager?.completedDownloads ?: remember { flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    LaunchedEffect(downloadManager) {
        downloadManager?.syncSafFolderDownloads()
        GrapheneServices.grapheneUnifiedLibraryRepository?.refreshLibrary(false)
    }
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var hasUserChosenSort by remember { mutableStateOf(false) }
    var sortMode by remember {
        mutableStateOf(
            if (repository.songsOrderIds.value.isNotEmpty()) SongSortMode.CUSTOM else SongSortMode.NEWEST
        )
    }
    LaunchedEffect(songsOrderIds) {
        if (!hasUserChosenSort && songsOrderIds.isNotEmpty()) {
            sortMode = SongSortMode.CUSTOM
        }
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val isSearchFiltering = isSearchActive && searchQuery.isNotBlank()
    val sortedTracks = remember(downloadedTracks, sortMode, songsOrderIds, searchQuery, isSearchActive) {
        val trimmed = if (isSearchActive) searchQuery.trim() else ""
        val filtered = if (trimmed.isBlank()) {
            downloadedTracks
        } else {
            downloadedTracks.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true) ||
                    it.album.contains(trimmed, ignoreCase = true)
            }
        }
        val sorted = when (sortMode) {
            SongSortMode.NEWEST -> filtered
            SongSortMode.CUSTOM -> repository.applyCustomOrder(filtered, songsOrderIds)
            SongSortMode.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SongSortMode.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            SongSortMode.DURATION -> filtered.sortedByDescending { it.durationSeconds }
            SongSortMode.FAVORITES -> filtered.filter { it.isFavorite } + filtered.filter { !it.isFavorite }
        }
        sorted.distinctBy { it.id }
    }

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

        if (isSearchActive) {
            com.echo.musicplayer.ui.components.EchoSearchFrostBlurBackdrop(
                currentTrack = currentTrack,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .echoHorizontalCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))

            if (isSearchActive) {
                EchoInPageSearchBar(
                    query = searchQuery,
                    placeholder = "Search downloaded songs...",
                    onQueryChange = { searchQuery = it },
                    onSubmit = {},
                    onClose = {
                        searchQuery = ""
                        onCloseSearch()
                    }
                )
            }

            // Scrollable List of Songs matching Player Queue / Playlist Box row scale (proportional sdp/ssp)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val estimatedQueueRowHeight = ((maxHeight - 250.dp.sdp) / 6f).coerceIn(66.dp.sdp, 98.dp.sdp)
                val matchedThumbSize = (estimatedQueueRowHeight - 16.dp.sdp).coerceIn(52.dp.sdp, 78.dp.sdp)
                val workingTracks = remember { mutableStateListOf<Track>() }
                val songsListState = rememberEchoLazyListState(
                    scrollKey = "songs_${sortMode.name}",
                    itemCount = if (workingTracks.isEmpty()) 1 else 2 + workingTracks.size
                )
                val dragReorderState = rememberEchoDragReorderState(
                    listState = songsListState,
                    headerItemsCount = 1,
                    movableItemsCount = workingTracks.size,
                    onSwap = { from, to ->
                        if (from in workingTracks.indices && to in workingTracks.indices && from != to) {
                            workingTracks.add(to, workingTracks.removeAt(from))
                        }
                    },
                    onDragComplete = {
                        hasUserChosenSort = true
                        sortMode = SongSortMode.CUSTOM
                        repository.reorderSongs(workingTracks.toList())
                    }
                )
                LaunchedEffect(sortedTracks, dragReorderState.draggedItemKey) {
                    if (dragReorderState.draggedItemKey == null) {
                        workingTracks.clear()
                        workingTracks.addAll(sortedTracks)
                    }
                }
                LaunchedTrackScrollPrefetch(
                    listState = songsListState,
                    tracks = workingTracks,
                    headerItemsCount = 1
                )
                val glassSurface = LocalAppGlassSurface.current
                val songsCardFill = glassSurface.resolveSurfaceColor(EchoSurface)
                val songsCardVariantFill = glassSurface.resolveVariantColor(EchoSurfaceVariant)
                val cardBorderColor = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.4f))

                val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
                LazyColumn(
                    state = songsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp.sdp, bottom = maxOf(128.dp.sdp, extraBottomBar + 56.dp.sdp) + navBottomPadding)
                ) {
                    if (workingTracks.isEmpty()) {
                        item(key = "songs_empty", contentType = "songs_empty") {
                            EmptyLibraryState(
                                title = if (isSearchActive && searchQuery.isNotBlank()) "No Matching Downloads" else "No Downloaded Songs",
                                description = if (isSearchActive && searchQuery.isNotBlank()) {
                                    "No downloaded songs matched \"${searchQuery.trim()}\"."
                                } else {
                                    "Download songs or videos from Home or Search to play them offline here."
                                },
                                actionLabel = null,
                                modifier = Modifier.padding(top = 20.dp)
                            )
                        }
                    } else {
                        item(key = "songs_cap_top", contentType = "song_container_cap") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = adaptive.horizontalPadding)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                    .background(songsCardFill)
                            )
                        }
                        itemsIndexed(
                            items = workingTracks,
                            key = { _, track -> "song_${track.id}" },
                            contentType = { _, _ -> "song_container_row" }
                        ) { index, track ->
                            val itemKey = "song_${track.id}"
                            val isDragging = dragReorderState.draggedItemKey == itemKey
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = adaptive.horizontalPadding)
                                    .echoDragReorderItem(
                                        state = dragReorderState,
                                        itemKey = itemKey,
                                        enabled = !isSearchFiltering && workingTracks.size > 1
                                    )
                                    .then(if (isDragging) Modifier else Modifier.animateItem())
                                    .background(songsCardFill)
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
                                val rowOnClick = remember(track.id, workingTracks.size, onPlayDownloadedQueue) {
                                    { onPlayDownloadedQueue(track, workingTracks.toList()) }
                                }
                                val rowOnMoreClick = remember(track.id) { { selectedMoreTrack = track } }
                                val rowOnDeleteClick: () -> Unit = remember(track.id, completedRecords) {
                                    {
                                        coroutineScope.launch {
                                            deleteDownloadedTrack(
                                                track = track,
                                                completedRecords = completedRecords,
                                                downloadManager = downloadManager,
                                                repository = repository
                                            )
                                            com.echo.musicplayer.platform.PlatformStorage.showToast("Deleted \"${track.title}\"")
                                        }
                                    }
                                }
                                SongRow(
                                    track = track,
                                    isPlaying = track.id == currentTrack.id,
                                    showAlbum = true,
                                    onClick = rowOnClick,
                                    onMoreClick = rowOnMoreClick,
                                    onDeleteClick = rowOnDeleteClick,
                                    showDivider = index < workingTracks.lastIndex,
                                    thumbnailSize = matchedThumbSize,
                                    thumbnailCornerRadius = 12.dp.sdp,
                                    horizontalPadding = 12.dp.sdp,
                                    verticalPadding = 9.dp.sdp,
                                    titleFontSize = 20.sp.ssp,
                                    artistFontSize = 15.sp.ssp,
                                    durationFontSize = 14.5.sp.ssp,
                                    moreIconSize = 26.dp.sdp,
                                    alignToThumbnail = true,
                                    titleColor = EchoTextPrimary,
                                    subtitleColor = EchoTextPrimary.copy(alpha = 0.82f),
                                    controlTint = EchoTextPrimary
                                )
                            }
                        }
                        item(key = "songs_cap_bottom", contentType = "song_container_cap") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = adaptive.horizontalPadding)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                                    .background(songsCardFill)
                            )
                        }
                    }
                }
            }
        }

        // Horizontal Three-Dots Menu Button positioned just above the bottom mini-player
        val fabGlassSurface = LocalAppGlassSurface.current
        val sortButtonInteraction = remember { MutableInteractionSource() }
        val fabBottomOffset = maxOf(96.dp.sdp, com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current + 14.dp.sdp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp.sdp, bottom = fabBottomOffset)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp.sdp)
                    .echoPressScale(sortButtonInteraction, 0.90f)
                    .clip(CircleShape)
                    .background(fabGlassSurface.resolveVariantColor(EchoSurfaceVariant))
                    .border(1.dp, fabGlassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.5f)), CircleShape)
                    .clickable(
                        interactionSource = sortButtonInteraction,
                        indication = ripple(),
                        onClick = { showSortMenu = true }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "Song sorting and randomize options",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Sort & Randomize Options Sheet
        if (showSortMenu) {
            MobileBottomSheet(
                onDismiss = { showSortMenu = false },
                maxHeightFraction = 0.55f
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.sortAndRandomize,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        IconButton(
                            onClick = { showSortMenu = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = EchoTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
                    Spacer(modifier = Modifier.height(10.dp))

                    SongSortMode.values().forEach { mode ->
                        val isSelected = sortMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) EchoSurfaceVariant else Color.Transparent)
                                .clickable {
                                    hasUserChosenSort = true
                                    sortMode = mode
                                    showSortMenu = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${s.sortByPrefix} ${mode.localizedLabel(s)}",
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) EchoTextPrimary else EchoTextSecondary
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val shuffled = sortedTracks.shuffled()
                                if (shuffled.isNotEmpty()) {
                                    onPlayDownloadedQueue(shuffled.first(), shuffled)
                                }
                                showSortMenu = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Randomize",
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = s.randomizeShuffleSongs,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextPrimary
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
                onPlayNext = { onPlayDownloadedQueue(track, sortedTracks) },
                onAddToPlaylist = {
                    val target = track
                    selectedMoreTrack = null
                    selectedTrackForPlaylist = target
                    showAddToPlaylist = true
                },
                onWatchVideo = onOpenNowPlaying,
                onAudioWithCover = onOpenNowPlaying,
                onToggleFavorite = { repository.toggleFavorite(track.id) }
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

