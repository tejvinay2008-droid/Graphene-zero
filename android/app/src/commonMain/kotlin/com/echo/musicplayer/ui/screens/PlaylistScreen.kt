package com.echo.musicplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.PLAYLIST_DOWNLOAD_ID
import com.echo.musicplayer.music.download.deleteDownloadedTrack
import com.echo.musicplayer.music.download.rememberDownloadedTracks
import com.echo.musicplayer.music.search.SearchContextScope
import com.echo.musicplayer.music.search.rememberScopedOnlineSearchController
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.platform.PlatformImagePicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.PickedCoverMedia
import com.echo.musicplayer.ui.image.isGifCoverBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.CreatePlaylistCard
import com.echo.musicplayer.ui.components.EchoContextTrackDetailView
import com.echo.musicplayer.ui.components.EchoHeroFadeGridScaffold
import com.echo.musicplayer.ui.components.EchoInPageSearchBar
import com.echo.musicplayer.ui.components.EchoLoadMoreButton
import com.echo.musicplayer.ui.components.EchoOnlineActionDialogs
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.components.PlaylistArtwork
import com.echo.musicplayer.ui.components.PlaylistCard
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoDragReorderItem
import com.echo.musicplayer.ui.components.echoGridDragReorderItem
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.rememberEchoDragReorderState
import com.echo.musicplayer.ui.components.rememberEchoGridDragReorderState
import com.echo.musicplayer.ui.components.rememberEchoOnlineActionState
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import com.echo.musicplayer.ui.image.LaunchedUriGridScrollPrefetch
import com.echo.musicplayer.ui.navigation.rememberEchoLazyGridState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.EchoOriginalSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.EchoPrimary
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.ex

/**
 * Playlist Screen matching Figma Screen 7 (Overview Grid) & Screen 8 (Playlist Detail).
 */
@Composable
fun PlaylistScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    isScreenActive: Boolean = true,
    initialSelectedPlaylist: Playlist? = null,
    isSearchActive: Boolean = false,
    onCloseSearch: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val playlists by repository.playlists.collectAsState()
    val allTracks by repository.tracks.collectAsState()
    val downloadedTracks = rememberDownloadedTracks(repository)
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val playlistDownloadManager = remember(servicesReady) { GrapheneServices.musicDownloadManager }
    val activePlaylistDetailId by repository.activePlaylistDetailId.collectAsState()
    LaunchedEffect(isScreenActive, activePlaylistDetailId, playlistDownloadManager) {
        if (isScreenActive || activePlaylistDetailId == PLAYLIST_DOWNLOAD_ID) {
            playlistDownloadManager?.syncSafFolderDownloads()
            GrapheneServices.grapheneUnifiedLibraryRepository?.refreshLibrary(false)
        }
    }
    val downloadPlaylistCover by repository.downloadPlaylistCover.collectAsState()
    val downloadOrderIds by repository.downloadOrderIds.collectAsState()
    val orderedDownloadedTracks = remember(downloadedTracks, downloadOrderIds) {
        repository.applyCustomOrder(downloadedTracks, downloadOrderIds)
    }
    val downloadPlaylist = remember(orderedDownloadedTracks, downloadPlaylistCover) {
        Playlist(
            id = PLAYLIST_DOWNLOAD_ID,
            title = "Download",
            trackCount = orderedDownloadedTracks.size,
            description = "Offline downloaded songs & videos",
            coverArtworkType = downloadPlaylistCover.takeIf { it.isNotBlank() }
                ?: orderedDownloadedTracks.firstOrNull()?.artworkUri?.takeIf { it.isNotBlank() }
                ?: "downloaded",
            tracks = orderedDownloadedTracks,
            isLikedSongs = false,
            isUserCreated = false
        )
    }
    val playlistSearchController = rememberScopedOnlineSearchController(SearchContextScope.PLAYLISTS_ONLY)
    val onlineActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = repository
    )
    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            playlistSearchController.clear()
        }
    }
    val likedPlaylist = playlists.firstOrNull { it.isLikedSongs } ?: Playlist(
        id = "pl_liked",
        title = "Favorite",
        trackCount = 0,
        coverArtworkType = "liked",
        tracks = emptyList(),
        isLikedSongs = true,
        isUserCreated = false
    )
    val gridPlaylists = playlists.filter { !it.isLikedSongs && it.id != PLAYLIST_DOWNLOAD_ID }

    val activePlaylist = remember(playlists, downloadPlaylist, activePlaylistDetailId) {
        when (activePlaylistDetailId) {
            null -> null
            PLAYLIST_DOWNLOAD_ID -> downloadPlaylist
            else -> playlists.firstOrNull { it.id == activePlaylistDetailId }
        }
    }

    // Intercept system back only when Playlist detail is the active foreground layer
    EchoBackHandler(enabled = isScreenActive && activePlaylist != null) {
        repository.setActivePlaylistDetailId(null)
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var gridMenuPlaylistId by remember { mutableStateOf<String?>(null) }
    var renameDialogPlaylistId by remember { mutableStateOf<String?>(null) }
    var gridRenameInput by remember { mutableStateOf("") }
    var gridAddSongsPlaylistId by remember { mutableStateOf<String?>(null) }
    var gridRemoveSongsPlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val adaptive = LocalEchoAdaptiveMetrics.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showBackgroundGrid by com.echo.musicplayer.settings.EchoPreferencesManager.instance
        .showBackgroundGrid.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        if (showBackgroundGrid) {
            GridMeshBackground(modifier = Modifier.fillMaxSize())
        }

        AnimatedContent(
            targetState = activePlaylist,
            contentKey = { it?.id },
            transitionSpec = {
                if (targetState != null) {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = spring(0.88f, 420f)) +
                        slideInVertically(spring(0.88f, 420f)) { it / 20 })
                        .togetherWith(
                            fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.975f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                        )
                } else {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.975f, animationSpec = spring(0.88f, 420f)))
                        .togetherWith(
                            fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing))
                        )
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "PlaylistDetailTransition"
        ) { targetPlaylist ->
            if (targetPlaylist != null) {
                // Screen 8: Playlist Detail View (Hero artwork bleeds full-screen from top edge y=0)
                PlaylistDetailView(
                    playlist = targetPlaylist,
                    currentTrack = currentTrack,
                    onBackClick = { repository.setActivePlaylistDetailId(null) },
                    onTrackSelect = onTrackSelect,
                    onOpenNowPlaying = onOpenNowPlaying,
                    onMoreClick = { selectedMoreTrack = it },
                    isScreenActive = isScreenActive,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .echoHorizontalCutoutPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))

                    if (isSearchActive) {
                        val searchState = playlistSearchController.uiState
                        val trimmed = playlistSearchController.query.trim()

                        EchoInPageSearchBar(
                            query = playlistSearchController.query,
                            placeholder = "Search playlists...",
                            onQueryChange = { playlistSearchController.updateQuery(it) },
                            onSubmit = { playlistSearchController.updateQuery(playlistSearchController.query, immediate = true) },
                            onClose = {
                                playlistSearchController.clear()
                                onCloseSearch()
                            }
                        )

                        if (searchState.contextDetailTitle != null) {
                            EchoContextTrackDetailView(
                                title = searchState.contextDetailTitle,
                                subtitle = searchState.contextDetailSubtitle.orEmpty(),
                                isLoading = searchState.isContextDetailLoading,
                                errorMessage = searchState.contextDetailError,
                                tracks = searchState.contextDetailTracks,
                                currentTrackId = currentTrack.id,
                                actionState = onlineActionState,
                                onBack = { playlistSearchController.closeContextTracks() },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            val matchingLocalPlaylists = remember(likedPlaylist, downloadPlaylist, gridPlaylists, trimmed) {
                                val allLocal = listOf(likedPlaylist, downloadPlaylist) + gridPlaylists
                                if (trimmed.isBlank()) allLocal
                                else allLocal.filter {
                                    it.title.contains(trimmed, ignoreCase = true) ||
                                        it.description.contains(trimmed, ignoreCase = true)
                                }
                            }
                            val plSearchListState = rememberEchoLazyListState(
                                scrollKey = "playlists_inline_search_$trimmed",
                                itemCount = matchingLocalPlaylists.size + searchState.playlists.size + 4
                            )
                            LazyColumn(
                                state = plSearchListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (matchingLocalPlaylists.isNotEmpty()) {
                                    item {
                                        SearchSectionHeader(title = "YOUR PLAYLISTS (${matchingLocalPlaylists.size})")
                                    }
                                    items(
                                        items = matchingLocalPlaylists,
                                        key = { pl -> "pl_loc_s_${pl.id}" },
                                        contentType = { _ -> "local_playlist_search_row" }
                                    ) { localPl ->
                                        LocalPlaylistPreviewRow(
                                            playlist = localPl,
                                            enableVideoPlayback = isScreenActive && activePlaylist == null && isSearchActive,
                                            onClick = {
                                                repository.setActivePlaylistDetailId(localPl.id)
                                                onCloseSearch()
                                            }
                                        )
                                    }
                                }

                                when {
                                    trimmed.length < 2 && matchingLocalPlaylists.isEmpty() -> {
                                        item {
                                            OnlineSearchStatusCard(
                                                isLoading = false,
                                                isOffline = false,
                                                message = "Type at least 2 characters to search online playlists.",
                                                onRetry = null
                                            )
                                        }
                                    }
                                    trimmed.length >= 2 && searchState.isLoading && searchState.playlists.isEmpty() -> {
                                        item {
                                            OnlineSearchStatusCard(
                                                isLoading = true,
                                                isOffline = false,
                                                message = "Searching playlists for \"$trimmed\"...",
                                                onRetry = null
                                            )
                                        }
                                    }
                                    trimmed.length >= 2 && searchState.errorMessage != null && searchState.playlists.isEmpty() -> {
                                        item {
                                            OnlineSearchStatusCard(
                                                isLoading = false,
                                                isOffline = searchState.errorMessage.contains("offline", ignoreCase = true),
                                                message = searchState.errorMessage,
                                                onRetry = { playlistSearchController.updateQuery(trimmed, immediate = true) }
                                            )
                                        }
                                    }
                                    searchState.playlists.isNotEmpty() -> {
                                        item {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            SearchSectionHeader(title = "ONLINE PLAYLISTS (${searchState.playlists.size})")
                                        }
                                        items(
                                            items = searchState.playlists,
                                            key = { pl -> "pl_onl_s_${pl.stableCompositeId}" },
                                            contentType = { _ -> "online_playlist_search_row" }
                                        ) { pl ->
                                            val model = Playlist(
                                                id = pl.stableCompositeId,
                                                title = pl.title,
                                                trackCount = pl.trackCount,
                                                description = pl.creatorName ?: pl.provider.displayName
                                            )
                                            SearchPlaylistRow(
                                                playlist = model,
                                                artworkUrl = pl.artworkUrl.orEmpty(),
                                                onClick = {
                                                    playlistSearchController.openContextTracks(
                                                        title = pl.title,
                                                        subtitle = pl.creatorName ?: pl.provider.displayName,
                                                        artworkUrl = pl.artworkUrl.orEmpty(),
                                                        searchQueryForTracks = pl.title
                                                    )
                                                }
                                            )
                                        }
                                        if (searchState.hasMore) {
                                            item {
                                                EchoLoadMoreButton(
                                                    isLoadingMore = searchState.isLoadingMore,
                                                    onClick = { playlistSearchController.loadMore() }
                                                )
                                            }
                                        }
                                    }
                                    trimmed.length >= 2 && matchingLocalPlaylists.isEmpty() -> {
                                        item {
                                            OnlineSearchStatusCard(
                                                isLoading = false,
                                                isOffline = false,
                                                message = "No playlists matched \"$trimmed\"",
                                                onRetry = null
                                            )
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(84.dp)) }
                            }
                        }
                    } else {
                    val playlistGridState = rememberEchoLazyGridState(
                        scrollKey = "playlists_grid",
                        itemCount = 3 + gridPlaylists.size
                    )
                    val workingGridPlaylists = remember { mutableStateListOf<Playlist>() }
                    val gridDragState = rememberEchoGridDragReorderState(
                        gridState = playlistGridState,
                        headerItemsCount = 2,
                        movableItemsCount = workingGridPlaylists.size,
                        onSwap = { from, to ->
                            if (from in workingGridPlaylists.indices && to in workingGridPlaylists.indices && from != to) {
                                workingGridPlaylists.add(to, workingGridPlaylists.removeAt(from))
                            }
                        },
                        onDragComplete = {
                            repository.reorderUserPlaylists(workingGridPlaylists.toList())
                        }
                    )
                    LaunchedEffect(gridPlaylists, gridDragState.draggedItemKey) {
                        if (gridDragState.draggedItemKey == null) {
                            workingGridPlaylists.clear()
                            workingGridPlaylists.addAll(gridPlaylists)
                        }
                    }
                    LaunchedUriGridScrollPrefetch(
                        gridState = playlistGridState,
                        uris = workingGridPlaylists.map { it.coverArtworkType },
                        headerItemsCount = 2
                    )

                    val isGridPreviewActive = isScreenActive && activePlaylist == null && !isSearchActive && !showCreateDialog

                    // Screen 7: Adaptive Tablet / 2-Column Mobile Playlist Grid & Liked Songs Banner Card
                    val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
                    val gridWindowInfo = LocalGrapheneWindowInfo.current
                    LazyVerticalGrid(
                        state = playlistGridState,
                        columns = if (gridWindowInfo.isTablet) {
                            GridCells.Adaptive(minSize = 170.dp.sdp)
                        } else {
                            GridCells.Fixed(2)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = adaptive.horizontalPadding),
                        contentPadding = PaddingValues(top = 8.dp.sdp, bottom = maxOf(84.dp.sdp, extraBottomBar) + navBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(adaptive.gridSpacing),
                        verticalArrangement = Arrangement.spacedBy(adaptive.gridSpacing)
                    ) {
                        // Featured 'Favorite' Horizontal Banner Card (Spans all columns)
                        item(
                            key = "pl_liked_card",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "playlist_featured_card"
                        ) {
                            FeaturedLikedCard(
                                playlist = likedPlaylist,
                                enableVideoPlayback = isGridPreviewActive,
                                onClick = { repository.setActivePlaylistDetailId(likedPlaylist.id) },
                                onMoreClick = { gridMenuPlaylistId = likedPlaylist.id }
                            )
                        }

                        // Built-in 'Download' sub-playlist card in 2-column grid
                        item(key = "pl_download_card", contentType = "playlist_grid_card") {
                            PlaylistCard(
                                playlist = downloadPlaylist,
                                enableVideoPlayback = isGridPreviewActive,
                                onClick = { repository.setActivePlaylistDetailId(PLAYLIST_DOWNLOAD_ID) },
                                onMoreClick = { gridMenuPlaylistId = PLAYLIST_DOWNLOAD_ID }
                            )
                        }

                        // 2-Column Grid: User Created Playlists (long-press drag to reorder)
                        items(
                            items = workingGridPlaylists,
                            key = { pl -> "pl_${pl.id}" },
                            contentType = { _ -> "playlist_grid_card" }
                        ) { pl ->
                            val plKey = "pl_${pl.id}"
                            PlaylistCard(
                                playlist = pl,
                                enableVideoPlayback = isGridPreviewActive,
                                onClick = { repository.setActivePlaylistDetailId(pl.id) },
                                onMoreClick = { gridMenuPlaylistId = pl.id },
                                modifier = Modifier.echoGridDragReorderItem(
                                    state = gridDragState,
                                    itemKey = plKey
                                )
                            )
                        }

                        // 'CREATE PLAYLIST' action card
                        item(key = "pl_create_card", contentType = "playlist_create_card") {
                            CreatePlaylistCard(
                                onClick = { showCreateDialog = true }
                            )
                        }
                    }
                    }
                }
            }
        }

        EchoOnlineActionDialogs(
            state = onlineActionState,
            repository = repository
        )

        // Create Playlist Dialog
        if (showCreateDialog) {
            CreatePlaylistDialog(
                onDismiss = { showCreateDialog = false },
                onCreate = { name, coverMedia, tempPreviewKey ->
                    val created = repository.createPlaylist(name)
                    showCreateDialog = false
                    repository.setActivePlaylistDetailId(created.id)
                    if (coverMedia != null) {
                        coroutineScope.launch {
                            val savedPath = withContext(echoIoDispatcher) {
                                when {
                                    coverMedia.stagedFilePath != null -> {
                                        val path = PlatformStorage.copyCustomCoverFromFile(
                                            category = "playlists",
                                            entityId = created.id,
                                            sourcePath = coverMedia.stagedFilePath,
                                            extension = coverMedia.extension
                                        )
                                        if (path != null) {
                                            ArtworkCache.loadArtwork(path)
                                        }
                                        path
                                    }
                                    coverMedia.bytes != null -> {
                                        val decoded = ArtworkImageDecoder.decode(coverMedia.bytes)
                                        val isGif = coverMedia.mediaType == CoverMediaType.GIF || isGifCoverBytes(coverMedia.bytes)
                                        if (decoded != null || isGif) {
                                            val path = PlatformStorage.savePlaylistCoverFile(
                                                playlistId = created.id,
                                                bytes = coverMedia.bytes
                                            )
                                            if (path != null && decoded != null) {
                                                ArtworkCache.putBitmap(path, decoded)
                                            }
                                            path
                                        } else null
                                    }
                                    else -> null
                                }
                            }
                            if (savedPath != null) {
                                repository.updatePlaylistCover(created.id, savedPath)
                            }
                            if (tempPreviewKey != null) {
                                PlatformStorage.deleteCoverFile(tempPreviewKey)
                                ArtworkCache.invalidate(tempPreviewKey)
                            }
                        }
                    }
                }
            )
        }

        // Playlist Options Sheet & Rename Dialog for grid cards (Liked Songs, Download & custom playlists)
        val gridMenuPlaylist = gridMenuPlaylistId?.let { id ->
            if (id == PLAYLIST_DOWNLOAD_ID) downloadPlaylist else playlists.firstOrNull { it.id == id }
        }
        if (gridMenuPlaylist != null) {
            val isDownloadTarget = gridMenuPlaylist.id == PLAYLIST_DOWNLOAD_ID
            PlaylistOptionsSheet(
                playlist = gridMenuPlaylist,
                onDismiss = { gridMenuPlaylistId = null },
                onEditName = if (!isDownloadTarget) {
                    {
                        gridMenuPlaylistId = null
                        gridRenameInput = gridMenuPlaylist.title
                        renameDialogPlaylistId = gridMenuPlaylist.id
                    }
                } else null,
                onEditCover = {
                    val targetId = gridMenuPlaylist.id
                    gridMenuPlaylistId = null
                    launchPlaylistCoverPicker(
                        playlistId = targetId,
                        scope = coroutineScope,
                        repository = repository
                    )
                },
                editCoverLabel = if (isDownloadTarget && downloadPlaylistCover.isBlank()) {
                    "Add Playlist Cover"
                } else if (isDownloadTarget) {
                    "Change Cover"
                } else {
                    null
                },
                onAddSongs = if (!isDownloadTarget) {
                    {
                        val targetId = gridMenuPlaylist.id
                        gridMenuPlaylistId = null
                        gridAddSongsPlaylistId = targetId
                    }
                } else null,
                onRemoveSongs = if (!isDownloadTarget) {
                    {
                        val targetId = gridMenuPlaylist.id
                        gridMenuPlaylistId = null
                        gridRemoveSongsPlaylistId = targetId
                    }
                } else null,
                onDeletePlaylist = if (!gridMenuPlaylist.isLikedSongs && !isDownloadTarget) {
                    {
                        gridMenuPlaylistId = null
                        repository.deletePlaylist(gridMenuPlaylist.id)
                    }
                } else null
            )
        }

        val gridAddTarget = gridAddSongsPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
        if (gridAddTarget != null) {
            AddSongsToPlaylistSheet(
                playlist = gridAddTarget,
                allTracks = allTracks,
                onAddTrack = { track -> repository.addTrackToPlaylist(gridAddTarget.id, track) },
                onDismiss = { gridAddSongsPlaylistId = null }
            )
        }

        val gridRemoveTarget = gridRemoveSongsPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
        if (gridRemoveTarget != null) {
            RemoveSongsFromPlaylistSheet(
                playlist = gridRemoveTarget,
                onRemoveTrack = { trackId -> repository.removeTrackFromPlaylist(gridRemoveTarget.id, trackId) },
                onDismiss = { gridRemoveSongsPlaylistId = null }
            )
        }

        val renameTarget = renameDialogPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
        if (renameTarget != null) {
            EditPlaylistNameDialog(
                value = gridRenameInput,
                onValueChange = { gridRenameInput = it },
                onDismiss = { renameDialogPlaylistId = null },
                onSave = {
                    if (gridRenameInput.isNotBlank()) {
                        repository.updatePlaylistName(renameTarget.id, gridRenameInput)
                    }
                    renameDialogPlaylistId = null
                }
            )
        }

        // More Options Menu for track
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = {
                    val scopedTracks = (activePlaylist?.tracks ?: listOf(track)).ifEmpty { listOf(track) }
                    GrapheneServices.activePlaybackController().playTrack(
                        track.toTrackItem(),
                        scopedTracks.map { it.toTrackItem() }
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

@Composable
private fun LocalPlaylistPreviewRow(
    playlist: Playlist,
    enableVideoPlayback: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowShape = RoundedCornerShape(12.dp.sdp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(EchoSurface)
            .border(1.dp, EchoBorder.copy(alpha = 0.4f), rowShape)
            .clickable { onClick() }
            .padding(10.dp.sdp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlaylistArtwork(
            artworkType = playlist.coverArtworkType,
            modifier = Modifier.size(48.dp.sdp),
            cornerRadius = 10.dp.sdp,
            enableVideoPlayback = enableVideoPlayback
        )
        Spacer(modifier = Modifier.width(12.dp.sdp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                fontSize = 14.5.sp.ssp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp.sdp))
            val plSubtitle = if (playlist.trackCount > 0) {
                "${playlist.trackCount} tracks • ${playlist.description.ifBlank { "Playlist" }}"
            } else {
                playlist.description.ifBlank { "Playlist" }
            }
            Text(
                text = plSubtitle,
                fontSize = 11.5.sp.ssp,
                color = EchoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Top Featured 'Favorite' Horizontal Banner Card matching image_de449b.png / image_de47bb.jpg.
 */
@Composable
private fun FeaturedLikedCard(
    playlist: Playlist,
    enableVideoPlayback: Boolean = true,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val s = LocalEchoStrings.current
    val glassSurface = LocalAppGlassSurface.current
    val likedInteraction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp.sdp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .echoPressScale(likedInteraction, 0.96f)
            .clip(shape)
            .background(glassSurface.resolveSurfaceColor(EchoOriginalSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoOriginalBorder.copy(alpha = 0.5f)), shape)
            .clickable(
                interactionSource = likedInteraction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        val coverSize = 152.dp.sdp.coerceAtMost(maxWidth * 0.42f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp.sdp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlaylistArtwork(
                artworkType = playlist.coverArtworkType,
                modifier = Modifier.size(coverSize),
                cornerRadius = 16.dp.sdp,
                enableVideoPlayback = enableVideoPlayback
            )

            Spacer(modifier = Modifier.width(16.dp.sdp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (
                        playlist.title == "Liked Song List" ||
                        playlist.title == "Liked Songs" ||
                        (playlist.isLikedSongs && playlist.title == "Favorite")
                    ) {
                        s.likedSongListTitle
                    } else {
                        playlist.title
                    },
                    fontSize = 26.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = EchoOriginalTextPrimary,
                    lineHeight = 28.sp.ssp,
                    letterSpacing = 0.5.sp.ssp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(40.dp.sdp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Favorite Playlist Options",
                    tint = EchoOriginalTextSecondary,
                    modifier = Modifier.size(22.dp.sdp)
                )
            }
        }
    }
}

/**
 * Playlist Detail View matching Figma Screen 8.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetailView(
    playlist: Playlist,
    currentTrack: Track,
    onBackClick: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onOpenNowPlaying: () -> Unit = {},
    onMoreClick: (Track) -> Unit,
    isScreenActive: Boolean = true,
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val allTracks by repository.tracks.collectAsState()
    val isDownloadCollection = playlist.id == PLAYLIST_DOWNLOAD_ID
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val downloadManager = remember(servicesReady) { GrapheneServices.musicDownloadManager }
    val allDownloads by (downloadManager?.downloads ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val activeTransfers = remember(allDownloads, isDownloadCollection) {
        if (!isDownloadCollection) emptyList()
        else allDownloads.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PAUSED ||
                it.status == DownloadStatus.FAILED
        }
    }
    var showPlaylistMenu by remember { mutableStateOf(false) }
    var showDetailSearch by remember(playlist.id) { mutableStateOf(false) }
    var detailSearchQuery by remember(playlist.id) { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showAddSongsSheet by remember { mutableStateOf(false) }
    var showRemoveSongsSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var isReorderMode by remember(playlist.id) { mutableStateOf(false) }
    var sortModeOrdinal by remember(playlist.id) { mutableStateOf(0) } // 0=Custom, 1=Title, 2=Artist, 3=Duration
    var renameInput by remember(playlist.title) { mutableStateOf(playlist.title) }
    val detailCoroutineScope = rememberCoroutineScope()

    val onPickCover: () -> Unit = {
        launchPlaylistCoverPicker(
            playlistId = playlist.id,
            scope = detailCoroutineScope,
            repository = repository
        )
    }

    val baseTracks = remember(playlist.tracks, showDetailSearch, detailSearchQuery) {
        val unique = playlist.tracks.distinctBy { it.id }
        val q = if (showDetailSearch) detailSearchQuery.trim() else ""
        if (q.isBlank()) unique
        else unique.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }
    val tracks = remember(baseTracks, sortModeOrdinal) {
        when (sortModeOrdinal) {
            1 -> baseTracks.sortedBy { it.title.lowercase() }
            2 -> baseTracks.sortedBy { it.artist.lowercase() }
            3 -> baseTracks.sortedByDescending { it.durationSeconds }
            else -> baseTracks
        }
    }
    val totalDurationSec = remember(tracks) { tracks.sumOf { it.durationSeconds } }
    val totalDurationLabel = remember(totalDurationSec) {
        val hrs = totalDurationSec / 3600
        val mins = (totalDurationSec % 3600) / 60
        val secs = totalDurationSec % 60
        when {
            hrs > 0 -> "${hrs}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    val detailHeaderCount = 2 + (if (activeTransfers.isNotEmpty()) 1 else 0) + (if (showDetailSearch) 1 else 0)
    val detailListState = rememberEchoLazyListState(
        scrollKey = "playlist_detail_${playlist.id}",
        itemCount = detailHeaderCount + tracks.size
    )
    val workingTracks = remember { mutableStateListOf<Track>() }
    val detailDragState = rememberEchoDragReorderState(
        listState = detailListState,
        headerItemsCount = detailHeaderCount,
        movableItemsCount = workingTracks.size,
        onSwap = { from, to ->
            if (from in workingTracks.indices && to in workingTracks.indices && from != to) {
                workingTracks.add(to, workingTracks.removeAt(from))
            }
        },
        onDragComplete = {
            if (detailSearchQuery.isBlank()) {
                sortModeOrdinal = 0
                repository.reorderPlaylistTracks(playlist.id, workingTracks.toList())
            }
        }
    )
    LaunchedEffect(tracks, detailDragState.draggedItemKey) {
        if (detailDragState.draggedItemKey == null) {
            workingTracks.clear()
            workingTracks.addAll(tracks)
        }
    }
    LaunchedTrackScrollPrefetch(
        listState = detailListState,
        tracks = workingTracks,
        headerItemsCount = detailHeaderCount
    )

    val detailNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val detailExtraBottom = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
    Box(modifier = modifier.fillMaxSize()) {
        EchoHeroFadeGridScaffold(
            coverArtworkKey = playlist.coverArtworkType,
            isScreenActive = isScreenActive,
            listState = detailListState,
            contentPadding = PaddingValues(bottom = maxOf(88.dp.sdp, detailExtraBottom) + detailNavBottom),
            heroForeground = {
                // Floating Top Controls: Back (left) + Search & Options menu (right), positioned below cutout while artwork stays flush at y=0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .padding(start = 16.dp.sdp, end = 16.dp.sdp, top = 12.dp.sdp, bottom = 10.dp.sdp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                if (showDetailSearch) {
                                    detailSearchQuery = ""
                                }
                                showDetailSearch = !showDetailSearch
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showDetailSearch) Color(0xCCADA5A9)
                                    else Color.Black.copy(alpha = 0.48f)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search Songs in Playlist",
                                tint = if (showDetailSearch) Color(0xFF2D2328) else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = { showPlaylistMenu = true },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.48f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Playlist Options",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Lower Faded Header Zone: Playlist Name, Metadata, Shuffle (Random) + Play Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (
                            playlist.title == "Liked Song List" ||
                            playlist.title == "Liked Songs" ||
                            (playlist.isLikedSongs && playlist.title == "Favorite")
                        ) {
                            s.likedSongListTitle
                        } else {
                            playlist.title
                        },
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 0.3.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = if (playlist.isLikedSongs) s.likedSongs else if (playlist.description.isNotBlank()) playlist.description else s.ex.yourPlaylist,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.90f)
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "${tracks.size} ${if (tracks.size == 1) s.trackSingular else s.trackPlural} • $totalDurationLabel",
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action Row: Circular Random/Shuffle button + Prominent Play pill (no download icon)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (tracks.isNotEmpty()) {
                                    val shuffled = tracks.shuffled()
                                    GrapheneServices.activePlaybackController().playTrack(
                                        shuffled.first().toTrackItem(),
                                        shuffled.map { it.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Random / Shuffle",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(18.dp))

                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White)
                                .clickable {
                                    if (tracks.isNotEmpty()) {
                                        GrapheneServices.activePlaybackController().playTrack(
                                            tracks.first().toTrackItem(),
                                            tracks.map { it.toTrackItem() }
                                        )
                                        onOpenNowPlaying()
                                    }
                                }
                                .padding(horizontal = 30.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.play,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                    }
                }
            },
            listContent = {

            // Sub-playlist strictly scoped in-list song search bar
            if (showDetailSearch) {
                item(key = "pl_detail_inlist_search") {
                    EchoInPageSearchBar(
                        query = detailSearchQuery,
                        placeholder = "Search songs in ${playlist.title}...",
                        onQueryChange = { detailSearchQuery = it },
                        onSubmit = {},
                        onClose = {
                            detailSearchQuery = ""
                            showDetailSearch = false
                        }
                    )
                }
            }

            // Track count & Custom order sort header
            item {
                val activeSortLabel = when (sortModeOrdinal) {
                    1 -> "${s.sortByPrefix}: ${s.ex.sortByTitle}"
                    2 -> "${s.sortByPrefix}: ${s.ex.sortByArtist}"
                    3 -> "${s.sortByPrefix}: ${s.ex.sortByDuration}"
                    else -> s.sortByCustomOrder
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${tracks.size} ${if (tracks.size == 1) s.trackSingular else s.trackPlural}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (playlist.isLikedSongs) EchoOriginalTextPrimary else EchoTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background((if (playlist.isLikedSongs) EchoOriginalSurfaceVariant else EchoSurfaceVariant).copy(alpha = 0.78f))
                                    .clickable { showSortSheet = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = null,
                                    tint = if (playlist.isLikedSongs) EchoOriginalTextSecondary else EchoTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = activeSortLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (playlist.isLikedSongs) EchoOriginalTextSecondary else EchoTextSecondary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isReorderMode) EchoSurfaceVariant
                                    else Color.Transparent
                                )
                                .clickable {
                                    isReorderMode = !isReorderMode
                                    if (isReorderMode) sortModeOrdinal = 0
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isReorderMode) s.doneBtn else s.changeOrder,
                                fontSize = 13.sp,
                                fontWeight = if (isReorderMode) FontWeight.Bold else FontWeight.Medium,
                                color = if (isReorderMode) {
                                    EchoTextPrimary
                                } else if (playlist.isLikedSongs) {
                                    EchoOriginalTextSecondary
                                } else {
                                    EchoTextSecondary
                                }
                            )
                        }
                    }

                    if (isReorderMode && tracks.size > 1) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = s.ex.reorderHint,
                            fontSize = 11.5.sp,
                            color = if (playlist.isLikedSongs) EchoOriginalTextSecondary else EchoTextSecondary
                        )
                    }
                }
            }

            if (activeTransfers.isNotEmpty()) {
                item(key = "pl_download_active_transfers") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(EchoSurface)
                            .border(1.dp, EchoBorder.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ACTIVE & RECENT TRANSFERS (${activeTransfers.size})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextSecondary
                        )
                        activeTransfers.forEach { rec ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.originalTitle,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statusText = when (rec.status) {
                                        DownloadStatus.QUEUED -> "Queued"
                                        DownloadStatus.DOWNLOADING -> "Downloading ${rec.progressPercent}% ${rec.formattedSpeed}"
                                        DownloadStatus.PAUSED -> "Paused (${rec.progressPercent}%)"
                                        DownloadStatus.FAILED -> rec.errorMessage ?: "Failed"
                                        else -> rec.status.name
                                    }
                                    Text(
                                        text = statusText,
                                        fontSize = 11.5.sp,
                                        color = EchoTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row {
                                    when (rec.status) {
                                        DownloadStatus.DOWNLOADING -> IconButton(
                                            onClick = { detailCoroutineScope.launch { downloadManager?.pauseDownload(rec.downloadId) } },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = EchoTextPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        DownloadStatus.PAUSED -> IconButton(
                                            onClick = { detailCoroutineScope.launch { downloadManager?.resumeDownload(rec.downloadId) } },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = EchoTextPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        DownloadStatus.FAILED -> IconButton(
                                            onClick = { detailCoroutineScope.launch { downloadManager?.retryDownload(rec.downloadId) } },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = EchoTextPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        else -> Unit
                                    }
                                    IconButton(
                                        onClick = { detailCoroutineScope.launch { downloadManager?.cancelDownload(rec.downloadId) } },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = EchoTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Song rows showing ONLY the songs belonging to this playlist
            if (tracks.isEmpty()) {
                item {
                    EmptyLibraryState(
                        title = if (showDetailSearch && detailSearchQuery.isNotBlank()) "No Matching Songs" else if (isDownloadCollection) "No Downloads Yet" else s.ex.playlistIsEmpty,
                        description = if (showDetailSearch && detailSearchQuery.isNotBlank()) {
                            "No songs in ${playlist.title} matched \"${detailSearchQuery.trim()}\"."
                        } else if (isDownloadCollection) {
                            "Download songs or videos from Search or Home to play them offline here."
                        } else {
                            s.ex.playlistIsEmptyDesc
                        },
                        actionLabel = null,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = workingTracks,
                    key = { _, track -> "pl_song_${track.id}" },
                    contentType = { _, _ -> "playlist_song" }
                ) { index, track ->
                    val itemKey = "pl_song_${track.id}"
                    val isDragging = detailDragState.draggedItemKey == itemKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .echoDragReorderItem(state = detailDragState, itemKey = itemKey)
                            .then(if (isDragging) Modifier else Modifier.animateItem()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            val completedDownloadRecords = remember(allDownloads, isDownloadCollection) {
                                if (!isDownloadCollection) emptyList()
                                else allDownloads.filter { it.status == DownloadStatus.COMPLETED }
                            }
                            SongRow(
                                track = track,
                                isPlaying = track.id == currentTrack.id,
                                onClick = {
                                    if (isDownloadCollection) {
                                        val isVideoDownload = track.mimeType.startsWith("video/", ignoreCase = true) ||
                                            track.audioFormat.equals("MP4", ignoreCase = true) ||
                                            track.audioFormat.equals("MKV", ignoreCase = true) ||
                                            track.contentUri.endsWith(".mp4", ignoreCase = true) ||
                                            track.contentUri.endsWith(".mkv", ignoreCase = true)
                                        if (isVideoDownload) {
                                            com.echo.musicplayer.settings.EchoPreferencesManager.instance.setVideoInPlayer(true)
                                        }
                                    }
                                    GrapheneServices.activePlaybackController().playTrack(
                                        track.toTrackItem(),
                                        workingTracks.map { it.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                },
                                onMoreClick = { onMoreClick(track) },
                                onDeleteClick = if (isDownloadCollection) {
                                    {
                                        detailCoroutineScope.launch {
                                            deleteDownloadedTrack(
                                                track = track,
                                                completedRecords = completedDownloadRecords,
                                                downloadManager = downloadManager,
                                                repository = repository
                                            )
                                            com.echo.musicplayer.platform.PlatformStorage.showToast("Deleted \"${track.title}\"")
                                        }
                                    }
                                } else null,
                                showDivider = index < workingTracks.lastIndex,
                                horizontalPadding = 0.dp,
                                titleColor = if (playlist.isLikedSongs) EchoOriginalTextPrimary else EchoTextPrimary,
                                subtitleColor = if (playlist.isLikedSongs) EchoOriginalTextSecondary else EchoTextSecondary,
                                controlTint = if (playlist.isLikedSongs) EchoOriginalControlTint else EchoTextPrimary,
                                dividerColor = if (playlist.isLikedSongs) EchoOriginalBorder.copy(alpha = 0.4f) else EchoBorder.copy(alpha = 0.15f)
                            )
                        }

                        if (isReorderMode) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val updated = workingTracks.toMutableList()
                                            updated.add(index - 1, updated.removeAt(index))
                                            workingTracks.clear()
                                            workingTracks.addAll(updated)
                                            repository.reorderPlaylistTracks(playlist.id, updated)
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Move Up",
                                        tint = if (index > 0) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < workingTracks.lastIndex) {
                                            val updated = workingTracks.toMutableList()
                                            updated.add(index + 1, updated.removeAt(index))
                                            workingTracks.clear()
                                            workingTracks.addAll(updated)
                                            repository.reorderPlaylistTracks(playlist.id, updated)
                                        }
                                    },
                                    enabled = index < workingTracks.lastIndex,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Move Down",
                                        tint = if (index < workingTracks.lastIndex) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = null,
                                    tint = EchoTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
        )
    }

    // Vertical Three-Dots Menu Options Sheet
    if (showPlaylistMenu) {
        val currentDownloadCover by repository.downloadPlaylistCover.collectAsState()
        PlaylistOptionsSheet(
            playlist = playlist,
            onDismiss = { showPlaylistMenu = false },
            onEditName = if (!isDownloadCollection) {
                {
                    showPlaylistMenu = false
                    renameInput = playlist.title
                    showRenameDialog = true
                }
            } else null,
            onEditCover = {
                showPlaylistMenu = false
                onPickCover()
            },
            editCoverLabel = if (isDownloadCollection && currentDownloadCover.isBlank()) {
                "Add Playlist Cover"
            } else if (isDownloadCollection) {
                "Change Cover"
            } else {
                null
            },
            onAddSongs = if (!isDownloadCollection) {
                {
                    showPlaylistMenu = false
                    showAddSongsSheet = true
                }
            } else null,
            onRemoveSongs = if (!isDownloadCollection) {
                {
                    showPlaylistMenu = false
                    showRemoveSongsSheet = true
                }
            } else null
        )
    }

    // Rename Playlist Dialog
    if (showRenameDialog) {
        EditPlaylistNameDialog(
            value = renameInput,
            onValueChange = { renameInput = it },
            onDismiss = { showRenameDialog = false },
            onSave = {
                if (renameInput.isNotBlank()) {
                    repository.updatePlaylistName(playlist.id, renameInput)
                }
                showRenameDialog = false
            }
        )
    }

    // Add Songs Sheet
    if (showAddSongsSheet) {
        AddSongsToPlaylistSheet(
            playlist = playlist,
            allTracks = allTracks,
            onAddTrack = { track -> repository.addTrackToPlaylist(playlist.id, track) },
            onDismiss = { showAddSongsSheet = false }
        )
    }

    // Remove Songs Sheet
    if (showRemoveSongsSheet) {
        RemoveSongsFromPlaylistSheet(
            playlist = playlist,
            onRemoveTrack = { trackId -> repository.removeTrackFromPlaylist(playlist.id, trackId) },
            onDismiss = { showRemoveSongsSheet = false }
        )
    }

    // Playlist Sort Mode Sheet
    if (showSortSheet) {
        val sortOptions = listOf(
            0 to s.sortByCustomOrder,
            1 to s.ex.sortByTitle,
            2 to s.ex.sortByArtist,
            3 to s.ex.sortByDuration
        )
        MobileBottomSheet(
            onDismiss = { showSortSheet = false },
            maxHeightFraction = 0.45f
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.sortByPrefix.uppercase(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary,
                        letterSpacing = 0.5.sp
                    )
                    IconButton(onClick = { showSortSheet = false }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = s.closeDesc, tint = EchoTextSecondary, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(4.dp))
                sortOptions.forEach { (ordinal, label) ->
                    val selected = sortModeOrdinal == ordinal
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) EchoSurfaceVariant else Color.Transparent)
                            .clickable {
                                sortModeOrdinal = ordinal
                                if (ordinal != 0) isReorderMode = false
                                showSortSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            fontSize = 14.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = EchoTextPrimary
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = EchoTextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun AddSongsToPlaylistSheet(
    playlist: Playlist,
    allTracks: List<Track>,
    onAddTrack: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    val existingIds = remember(playlist.tracks) { playlist.tracks.map { it.id }.toSet() }
    val availableSongs = remember(allTracks, existingIds) { allTracks.filter { it.id !in existingIds } }
    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.75f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.addSongsToPlaylist,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = s.closeDesc, tint = EchoTextSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)

            if (availableSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(s.ex.allSongsInPlaylist, color = EchoTextSecondary, fontSize = 14.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(
                        items = availableSongs,
                        key = { "add_song_${it.id}" },
                        contentType = { _ -> "add_song_sheet_row" }
                    ) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAddTrack(track) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                MusicArtwork(track = track, modifier = Modifier.size(44.dp), cornerRadius = 8.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(track.title, fontWeight = FontWeight.Bold, color = EchoTextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = EchoTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(EchoSurfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = s.add, tint = EchoTextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveSongsFromPlaylistSheet(
    playlist: Playlist,
    onRemoveTrack: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.75f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.removeFromPlaylist,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = s.closeDesc, tint = EchoTextSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)

            if (playlist.tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(s.ex.noSongsToRemove, color = EchoTextSecondary, fontSize = 14.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(
                        items = playlist.tracks,
                        key = { "rem_song_${it.id}" },
                        contentType = { _ -> "remove_song_sheet_row" }
                    ) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onRemoveTrack(track.id) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                MusicArtwork(track = track, modifier = Modifier.size(44.dp), cornerRadius = 8.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(track.title, fontWeight = FontWeight.Bold, color = EchoTextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = EchoTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(
                                onClick = { onRemoveTrack(track.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = s.remove, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared cover picker flow: copies picked image stream into persistent
 * filesDir/playlist_covers/<playlistId>_<timestamp>.jpg, deletes stale cover files,
 * updates ArtworkCache immediately, and persists cover path in MusicRepository.
 */
private fun launchPlaylistCoverPicker(
    playlistId: String,
    scope: CoroutineScope,
    repository: MusicRepository
) {
    PlatformImagePicker.pickCoverMedia { media, _ ->
        val picked = media ?: return@pickCoverMedia
        scope.launch {
            val previousCover = repository.playlists.value.firstOrNull { it.id == playlistId }?.coverArtworkType
                ?: if (playlistId == PLAYLIST_DOWNLOAD_ID) repository.downloadPlaylistCover.value else null

            val savedResult = withContext(echoIoDispatcher) {
                when {
                    picked.stagedFilePath != null -> {
                        val savedPath = PlatformStorage.copyCustomCoverFromFile(
                            category = "playlists",
                            entityId = playlistId,
                            sourcePath = picked.stagedFilePath,
                            extension = picked.extension,
                            previousCoverPath = previousCover
                        ) ?: return@withContext null
                        ArtworkCache.loadArtwork(savedPath)
                        savedPath to null
                    }
                    picked.bytes != null -> {
                        val bytes = picked.bytes
                        val isGif = picked.mediaType == CoverMediaType.GIF || isGifCoverBytes(bytes)
                        if (!isGif && !ArtworkCache.isValidImageBytes(bytes)) return@withContext null
                        val decoded = ArtworkImageDecoder.decode(bytes)
                        if (decoded == null && !isGif) return@withContext null
                        val savedPath = PlatformStorage.savePlaylistCoverFile(
                            playlistId = playlistId,
                            bytes = bytes,
                            previousCoverPath = previousCover
                        ) ?: return@withContext null
                        savedPath to decoded
                    }
                    else -> null
                }
            } ?: return@launch

            val (savedPath, decoded) = savedResult
            if (!previousCover.isNullOrBlank()) {
                ArtworkCache.invalidate(previousCover)
            }
            if (decoded != null) {
                ArtworkCache.putBitmap(savedPath, decoded)
            }
            repository.updatePlaylistCover(playlistId, savedPath)
        }
    }
}

@Composable
private fun PlaylistOptionsSheet(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onEditName: (() -> Unit)? = null,
    onEditCover: () -> Unit,
    editCoverLabel: String? = null,
    onAddSongs: (() -> Unit)? = null,
    onRemoveSongs: (() -> Unit)? = null,
    onDeletePlaylist: (() -> Unit)? = null
) {
    val s = LocalEchoStrings.current
    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.55f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (
                        playlist.title == "Liked Song List" ||
                        playlist.title == "Liked Songs" ||
                        (playlist.isLikedSongs && playlist.title == "Favorite")
                    ) {
                        s.likedSongListTitle
                    } else {
                        playlist.title
                    }).uppercase(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = s.closeDesc,
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(4.dp))

            if (onEditName != null) {
                PlaylistOptionRow(
                    icon = Icons.Rounded.Edit,
                    label = s.editPlaylistName,
                    onClick = onEditName
                )
            }
            PlaylistOptionRow(
                icon = Icons.Rounded.AddPhotoAlternate,
                label = editCoverLabel ?: s.ex.editPlaylistCover,
                onClick = onEditCover
            )
            if (onAddSongs != null) {
                PlaylistOptionRow(
                    icon = Icons.Rounded.Add,
                    label = s.ex.addSongToPlaylist,
                    onClick = onAddSongs
                )
            }
            if (onRemoveSongs != null) {
                PlaylistOptionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = s.ex.removeSongFromPlaylist,
                    onClick = onRemoveSongs
                )
            }
            if (onDeletePlaylist != null) {
                PlaylistOptionRow(
                    icon = Icons.Rounded.Delete,
                    label = s.deletePlaylist,
                    tint = Color(0xFFEF4444),
                    onClick = onDeletePlaylist
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun PlaylistOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = EchoTextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlaylistNameDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val s = LocalEchoStrings.current
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                .padding(22.dp)
        ) {
            Text(
                text = s.editPlaylistName,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                color = EchoTextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(s.ex.playlistName, color = EchoTextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoBorder,
                    unfocusedBorderColor = EchoBorder.copy(alpha = 0.5f),
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = EchoSurfaceVariant, contentColor = EchoTextPrimary)
                ) {
                    Text(s.cancel)
                }
                Spacer(modifier = Modifier.width(10.dp))
                FilledTonalButton(
                    onClick = onSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = EchoTextPrimary, contentColor = EchoSurface)
                ) {
                    Text(s.ex.saveBtn, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, PickedCoverMedia?, String?) -> Unit
) {
    val s = LocalEchoStrings.current
    var name by remember { mutableStateOf("") }
    var customCoverKey by remember { mutableStateOf<String?>(null) }
    var customCoverMedia by remember { mutableStateOf<PickedCoverMedia?>(null) }
    val dialogScope = rememberCoroutineScope()
    val shape = RoundedCornerShape(22.dp)

    BasicAlertDialog(onDismissRequest = {
        customCoverKey?.let {
            PlatformStorage.deleteCoverFile(it)
            ArtworkCache.invalidate(it)
        }
        onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(EchoSurface)
                .border(1.dp, EchoBorder, shape)
                .padding(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.createPlaylistTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary
                )
                IconButton(
                    onClick = {
                        customCoverKey?.let {
                            PlatformStorage.deleteCoverFile(it)
                            ArtworkCache.invalidate(it)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Cover preview and gallery picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, EchoBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            PlatformImagePicker.pickCoverMedia { media, _ ->
                                val picked = media ?: return@pickCoverMedia
                                dialogScope.launch {
                                    when {
                                        picked.stagedFilePath != null -> {
                                            withContext(echoIoDispatcher) {
                                                ArtworkCache.loadArtwork(picked.stagedFilePath)
                                            }
                                            val oldPreview = customCoverKey
                                            customCoverKey = picked.stagedFilePath
                                            customCoverMedia = picked
                                            if (oldPreview != null && oldPreview != picked.stagedFilePath) {
                                                ArtworkCache.invalidate(oldPreview)
                                            }
                                        }
                                        picked.bytes != null && ArtworkCache.isValidImageBytes(picked.bytes) -> {
                                            val bytes = picked.bytes
                                            val isGif = picked.mediaType == CoverMediaType.GIF || isGifCoverBytes(bytes)
                                            val decoded = withContext(echoIoDispatcher) { ArtworkImageDecoder.decode(bytes) }
                                            if (decoded != null || isGif) {
                                                val oldPreview = customCoverKey
                                                val ext = if (isGif) "gif" else picked.extension
                                                val tempKey = "new_playlist_cover_${currentTimeMillis()}.$ext"
                                                if (isGif) {
                                                    PlatformStorage.setBytes(tempKey, bytes)
                                                }
                                                if (decoded != null) {
                                                    ArtworkCache.putBitmap(tempKey, decoded)
                                                }
                                                customCoverKey = tempKey
                                                customCoverMedia = picked
                                                if (oldPreview != null) {
                                                    PlatformStorage.deleteCoverFile(oldPreview)
                                                    ArtworkCache.invalidate(oldPreview)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (customCoverKey != null) {
                        PlaylistArtwork(
                            artworkType = customCoverKey!!,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 12.dp,
                            enableVideoPlayback = true
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Add Cover",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = if (customCoverKey != null) s.ex.coverSelected else s.ex.addCoverOptional,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Text(
                        text = s.tapToChooseCoverGallery,
                        fontSize = 11.sp,
                        color = EchoTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(s.ex.playlistName, color = EchoTextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoBorder,
                    unfocusedBorderColor = EchoBorder.copy(alpha = 0.5f),
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = {
                        customCoverKey?.let {
                            PlatformStorage.deleteCoverFile(it)
                            ArtworkCache.invalidate(it)
                        }
                        onDismiss()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EchoSurfaceVariant,
                        contentColor = EchoTextPrimary
                    )
                ) {
                    Text(s.cancel)
                }
                Spacer(modifier = Modifier.width(10.dp))
                FilledTonalButton(
                    onClick = { if (name.isNotBlank()) onCreate(name, customCoverMedia, customCoverKey) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EchoTextPrimary,
                        contentColor = EchoSurface
                    )
                ) {
                    Text(s.ex.createBtn, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
