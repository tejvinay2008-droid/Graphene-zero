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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.ArtistItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.download.rememberDownloadedTracks
import com.echo.musicplayer.music.search.SearchContextScope
import com.echo.musicplayer.music.search.rememberScopedOnlineSearchController
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.ArtistArtwork
import com.echo.musicplayer.ui.components.ArtistCard
import com.echo.musicplayer.ui.components.ArtistOptionsSheet
import com.echo.musicplayer.ui.components.ChangeArtistPhotoDialog
import com.echo.musicplayer.ui.components.EchoContextTrackDetailView
import com.echo.musicplayer.ui.components.EchoInPageSearchBar
import com.echo.musicplayer.ui.components.EchoLoadMoreButton
import com.echo.musicplayer.ui.components.EchoOnlineActionDialogs
import com.echo.musicplayer.ui.components.EchoOnlineActionState
import com.echo.musicplayer.ui.components.EditArtistNameDialog
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoOnlineTrackRows
import com.echo.musicplayer.ui.components.rememberEchoOnlineActionState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyGridState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import com.echo.musicplayer.ui.image.LaunchedUriGridScrollPrefetch
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Artist Screen matching Figma Screen 10 (2-Column Grid) & Screen 11 (Artist Detail).
 * Features genuine photographs, horizontal swipe navigation, 6-dot pagination,
 * and mobile-optimized artist name and photo editing.
 */
@Composable
fun ArtistScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    isScreenActive: Boolean = true,
    initialSelectedArtist: Artist? = null,
    isSearchActive: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val artists by repository.followedArtists.collectAsState()
    val allTracks by repository.tracks.collectAsState()
    val downloadedTracks = rememberDownloadedTracks(repository)
    val offlineArtistPool = remember(allTracks, downloadedTracks) {
        (downloadedTracks + allTracks).distinctBy { it.id }
    }
    val activeArtistDetailId by repository.activeArtistDetailId.collectAsState()
    val previewArtist by repository.previewArtist.collectAsState()

    val artistSearchController = rememberScopedOnlineSearchController(SearchContextScope.ARTISTS_ONLY)
    val onlineActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = repository
    )
    var selectedContextOnlineArtist by remember { mutableStateOf<OnlineArtist?>(null) }
    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            selectedContextOnlineArtist = null
            artistSearchController.clear()
        }
    }
    androidx.compose.runtime.LaunchedEffect(initialSelectedArtist?.id) {
        if (initialSelectedArtist != null && repository.activeArtistDetailId.value == null) {
            repository.setActiveArtistDetailId(initialSelectedArtist.id)
        }
    }
    val selectedArtistIndex = remember(artists, activeArtistDetailId) {
        if (activeArtistDetailId != null) {
            artists.indexOfFirst { it.id == activeArtistDetailId }.takeIf { it >= 0 }
        } else null
    }
    val selectedFollowedArtist = selectedArtistIndex?.let { idx -> artists.getOrNull(idx) }
    val detailArtist = selectedFollowedArtist ?: previewArtist
    EchoBackHandler(enabled = isScreenActive && detailArtist != null) {
        if (selectedFollowedArtist != null) {
            repository.setActiveArtistDetailId(null)
        } else {
            repository.setPreviewArtist(null)
        }
    }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var showArtistOptions by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showChangePhotoDialog by remember { mutableStateOf(false) }

    val adaptive = LocalEchoAdaptiveMetrics.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showBackgroundGrid by com.echo.musicplayer.settings.EchoPreferencesManager.instance
        .showBackgroundGrid.collectAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        // Shared Grid Mesh Background matching Screen 10 & 11 (respects global grid setting)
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

            if (isSearchActive && selectedArtistIndex == null) {
                val searchState = artistSearchController.uiState
                val trimmed = artistSearchController.query.trim()

                EchoInPageSearchBar(
                    query = artistSearchController.query,
                    placeholder = "Search artists...",
                    onQueryChange = { artistSearchController.updateQuery(it) },
                    onSubmit = { artistSearchController.updateQuery(artistSearchController.query, immediate = true) },
                    onClose = {
                        artistSearchController.clear()
                        onCloseSearch()
                    }
                )

                if (searchState.contextDetailTitle != null) {
                    val contextArtist = selectedContextOnlineArtist
                    val isContextFollowed = if (contextArtist != null) {
                        artists.any {
                            it.id == contextArtist.stableCompositeId ||
                                it.name.trim().equals(contextArtist.name.trim(), ignoreCase = true)
                        }
                    } else null
                    EchoContextTrackDetailView(
                        title = searchState.contextDetailTitle,
                        subtitle = searchState.contextDetailSubtitle.orEmpty(),
                        isLoading = searchState.isContextDetailLoading,
                        errorMessage = searchState.contextDetailError,
                        tracks = searchState.contextDetailTracks,
                        currentTrackId = currentTrack.id,
                        actionState = onlineActionState,
                        isFollowed = isContextFollowed,
                        onToggleFollow = if (contextArtist != null) {
                            {
                                val nowFollowed = repository.toggleFollowOnlineArtist(contextArtist)
                                PlatformStorage.showToast(
                                    if (nowFollowed) "Following ${contextArtist.name}" else "Unfollowed ${contextArtist.name}"
                                )
                            }
                        } else null,
                        onBack = {
                            selectedContextOnlineArtist = null
                            artistSearchController.closeContextTracks()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val matchingLocalArtists = remember(artists, trimmed) {
                        if (trimmed.isBlank()) artists
                        else artists.filter { it.name.contains(trimmed, ignoreCase = true) }
                    }
                    val artistSearchGridState = rememberEchoLazyGridState(
                        scrollKey = "artists_inline_search_$trimmed",
                        itemCount = matchingLocalArtists.size + searchState.artists.size + 4
                    )
                    LazyVerticalGrid(
                        state = artistSearchGridState,
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (matchingLocalArtists.isNotEmpty()) {
                            item(
                                key = "artist_search_loc_header",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "artist_search_header"
                            ) {
                                SearchSectionHeader(
                                    title = "FOLLOWED ARTISTS (${matchingLocalArtists.size})",
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            itemsIndexed(
                                items = matchingLocalArtists,
                                key = { _, ar -> "ar_loc_${ar.id}" },
                                contentType = { _, _ -> "artist_grid_card" }
                            ) { _, artist ->
                                OnlineArtistResultCard(
                                    artist = ArtistItem(
                                        id = artist.id,
                                        name = artist.name,
                                        genre = artist.genre.ifBlank { "Followed" },
                                        artworkUrl = artist.photoUri,
                                        trackCount = artist.songCount
                                    ),
                                    isFollowed = true,
                                    onToggleFollow = {
                                        repository.unfollowArtist(artist.id, artist.name)
                                        PlatformStorage.showToast("Unfollowed ${artist.name}")
                                    },
                                    onClick = { repository.setActiveArtistDetailId(artist.id) }
                                )
                            }
                        }

                        when {
                            trimmed.length < 2 && matchingLocalArtists.isEmpty() -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    OnlineSearchStatusCard(
                                        isLoading = false,
                                        isOffline = false,
                                        message = "Type at least 2 characters to search online artists.",
                                        onRetry = null
                                    )
                                }
                            }
                            trimmed.length >= 2 && searchState.isLoading && searchState.artists.isEmpty() -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    OnlineSearchStatusCard(
                                        isLoading = true,
                                        isOffline = false,
                                        message = "Searching artists for \"$trimmed\"...",
                                        onRetry = null
                                    )
                                }
                            }
                            trimmed.length >= 2 && searchState.errorMessage != null && searchState.artists.isEmpty() -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    OnlineSearchStatusCard(
                                        isLoading = false,
                                        isOffline = searchState.errorMessage.contains("offline", ignoreCase = true),
                                        message = searchState.errorMessage,
                                        onRetry = { artistSearchController.updateQuery(trimmed, immediate = true) }
                                    )
                                }
                            }
                            searchState.artists.isNotEmpty() -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    SearchSectionHeader(
                                        title = "ONLINE ARTISTS (${searchState.artists.size})",
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                itemsIndexed(
                                    items = searchState.artists,
                                    key = { idx, ar -> "ar_onl_${idx}_${ar.stableCompositeId}" },
                                    contentType = { _, _ -> "online_artist_card" }
                                ) { _, artist ->
                                    val isFollowed = artists.any {
                                        it.id == artist.stableCompositeId ||
                                            it.name.trim().equals(artist.name.trim(), ignoreCase = true)
                                    }
                                    OnlineArtistResultCard(
                                        artist = ArtistItem(
                                            id = artist.stableCompositeId,
                                            name = artist.name,
                                            genre = artist.provider.displayName,
                                            bio = artist.bio.orEmpty(),
                                            artworkUrl = artist.artworkUrl.orEmpty(),
                                            trackCount = artist.trackCount
                                        ),
                                        isFollowed = isFollowed,
                                        onToggleFollow = {
                                            val nowFollowed = repository.toggleFollowOnlineArtist(artist)
                                            PlatformStorage.showToast(
                                                if (nowFollowed) "Following ${artist.name}" else "Unfollowed ${artist.name}"
                                            )
                                        },
                                        onClick = {
                                            selectedContextOnlineArtist = artist
                                            artistSearchController.openContextTracks(
                                                title = artist.name,
                                                subtitle = "Artist • ${artist.provider.displayName}",
                                                artworkUrl = artist.artworkUrl.orEmpty(),
                                                searchQueryForTracks = artist.name
                                            )
                                        }
                                    )
                                }
                                if (searchState.hasMore) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        EchoLoadMoreButton(
                                            isLoadingMore = searchState.isLoadingMore,
                                            onClick = { artistSearchController.loadMore() }
                                        )
                                    }
                                }
                            }
                            trimmed.length >= 2 && matchingLocalArtists.isEmpty() -> {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    OnlineSearchStatusCard(
                                        isLoading = false,
                                        isOffline = false,
                                        message = "No artists matched \"$trimmed\"",
                                        onRetry = null
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
            AnimatedContent(
                targetState = detailArtist?.id,
                transitionSpec = {
                    if (targetState != null && initialState == null) {
                        (fadeIn(tween(165, easing = LinearOutSlowInEasing)) +
                            scaleIn(initialScale = 0.96f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) +
                            slideInVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) { it / 20 })
                            .togetherWith(
                                fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.975f, animationSpec = tween(130, easing = FastOutSlowInEasing))
                            )
                    } else if (targetState == null && initialState != null) {
                        (fadeIn(tween(160, easing = LinearOutSlowInEasing)) +
                            scaleIn(initialScale = 0.975f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)))
                            .togetherWith(
                                fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.96f, animationSpec = tween(140, easing = FastOutSlowInEasing))
                            )
                    } else {
                        fadeIn(tween(160, easing = LinearOutSlowInEasing)) togetherWith
                            fadeOut(tween(130, easing = FastOutSlowInEasing))
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "ArtistDetailTransition"
            ) { targetDetailId ->
                val resolvedDetailArtist = if (targetDetailId != null) {
                    artists.firstOrNull { it.id == targetDetailId }
                        ?: previewArtist?.takeIf { it.id == targetDetailId }
                } else null
                if (resolvedDetailArtist != null) {
                    val safeIndex = artists.indexOfFirst { it.id == resolvedDetailArtist.id }
                    val isDetailFollowed = safeIndex >= 0 || repository.isArtistFollowed(resolvedDetailArtist.id, resolvedDetailArtist.name)

                    // Screen 11: Artist Detail View (Portrait, Title, Dots, Discography)
                    ArtistDetailView(
                        artist = resolvedDetailArtist,
                        allTracks = offlineArtistPool,
                        onlineActionState = onlineActionState,
                        isFollowed = isDetailFollowed,
                        onToggleFollow = {
                            if (isDetailFollowed) {
                                repository.unfollowArtist(resolvedDetailArtist.id, resolvedDetailArtist.name)
                                PlatformStorage.showToast("Unfollowed ${resolvedDetailArtist.name}")
                            } else {
                                val stored = repository.followArtist(resolvedDetailArtist)
                                repository.setActiveArtistDetailId(stored.id)
                                PlatformStorage.showToast("Following ${resolvedDetailArtist.name}")
                            }
                        },
                        currentIndex = if (safeIndex >= 0) safeIndex else 0,
                        totalArtists = if (safeIndex >= 0) artists.size else 1,
                        currentTrack = currentTrack,
                        onBackClick = {
                            if (safeIndex >= 0) {
                                repository.setActiveArtistDetailId(null)
                            } else {
                                repository.setPreviewArtist(null)
                            }
                        },
                        onTrackSelect = onTrackSelect,
                        onOpenNowPlaying = onOpenNowPlaying,
                        onMoreClick = { selectedMoreTrack = it },
                        onOptionsClick = {
                            if (safeIndex >= 0) showArtistOptions = true
                        },
                        onNextArtist = {
                            if (safeIndex >= 0 && artists.size > 1) {
                                val nextIdx = (safeIndex + 1) % artists.size
                                repository.setActiveArtistDetailId(artists[nextIdx].id)
                            }
                        },
                        onPreviousArtist = {
                            if (safeIndex >= 0 && artists.size > 1) {
                                val prevIdx = (safeIndex - 1 + artists.size) % artists.size
                                repository.setActiveArtistDetailId(artists[prevIdx].id)
                            }
                        },
                        onDotClick = { targetIndex ->
                            if (safeIndex >= 0 && artists.isNotEmpty()) {
                                val clamped = targetIndex.coerceIn(0, artists.size - 1)
                                repository.setActiveArtistDetailId(artists[clamped].id)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (artists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyLibraryState(
                            title = "No Followed Artists",
                            description = "Search online artists and tap + Follow to view them and their songs here.",
                            actionLabel = "Search Artists",
                            onActionClick = onOpenSearch
                        )
                    }
                } else {
                    val artistGridState = rememberEchoLazyGridState(
                        scrollKey = "artists_grid",
                        itemCount = artists.size
                    )
                    val artistPhotoUris = remember(artists) {
                        artists.map { ar ->
                            ar.photoUri.ifBlank {
                                com.echo.musicplayer.platform.PlatformStorage.getCachedArtistCoverPath(ar.name).orEmpty()
                            }
                        }
                    }
                    LaunchedUriGridScrollPrefetch(
                        gridState = artistGridState,
                        uris = artistPhotoUris,
                        headerItemsCount = 0
                    )
                    // Screen 10: Adaptive Tablet / 2-Column Mobile Grid of Followed Online Artists
                    val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
                    val artistWindowInfo = LocalGrapheneWindowInfo.current
                    LazyVerticalGrid(
                        state = artistGridState,
                        columns = if (artistWindowInfo.isTablet) {
                            GridCells.Adaptive(minSize = 170.dp.sdp)
                        } else {
                            GridCells.Fixed(2)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = adaptive.horizontalPadding),
                        contentPadding = PaddingValues(top = 8.dp.sdp, bottom = maxOf(84.dp.sdp, extraBottomBar) + navBottomPadding),
                        horizontalArrangement = Arrangement.spacedBy(12.dp.sdp),
                        verticalArrangement = Arrangement.spacedBy(12.dp.sdp)
                    ) {
                        itemsIndexed(
                            items = artists,
                            key = { _, artist -> "artist_card_${artist.id}" },
                            contentType = { _, _ -> "artist_grid_card" }
                        ) { _, artist ->
                            ArtistCard(
                                artist = artist,
                                isFollowed = true,
                                onToggleFollow = {
                                    repository.unfollowArtist(artist.id, artist.name)
                                    PlatformStorage.showToast("Unfollowed ${artist.name}")
                                },
                                onClick = { repository.setActiveArtistDetailId(artist.id) }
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

        // More Options Menu for Tracks
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = {
                    val activeArt = artists.firstOrNull { it.id == activeArtistDetailId }
                    val scoped = if (activeArt != null) {
                        offlineArtistPool.filter { matchesArtist(it.artist, activeArt.name) }
                            .distinctBy { it.id }
                            .ifEmpty { listOf(track) }
                    } else {
                        listOf(track)
                    }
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

        // Artist Options Sheet (Edit Name, Change Photo, Restore Name, Restore Photo)
        val currentIndex = selectedArtistIndex
        if (showArtistOptions && currentIndex != null && artists.isNotEmpty()) {
            val safeIndex = currentIndex.coerceIn(0, artists.size - 1)
            val currentArtist = artists[safeIndex]

            ArtistOptionsSheet(
                artist = currentArtist,
                onDismiss = { showArtistOptions = false },
                onEditName = {
                    showArtistOptions = false
                    showEditNameDialog = true
                },
                onChangePhoto = {
                    showArtistOptions = false
                    showChangePhotoDialog = true
                },
                onRestoreName = {
                    repository.restoreOriginalArtistName(currentArtist.id)
                    showArtistOptions = false
                },
                onRestorePhoto = {
                    repository.restoreRetrievedArtistPhoto(currentArtist.id)
                    showArtistOptions = false
                },
                onUnfollow = {
                    showArtistOptions = false
                    repository.unfollowArtist(currentArtist.id, currentArtist.name)
                    PlatformStorage.showToast("Unfollowed ${currentArtist.name}")
                }
            )
        }

        // Dialog: Edit Artist Name
        if (showEditNameDialog && currentIndex != null && artists.isNotEmpty()) {
            val safeIndex = currentIndex.coerceIn(0, artists.size - 1)
            val currentArtist = artists[safeIndex]

            EditArtistNameDialog(
                currentName = currentArtist.name,
                onConfirm = { newName ->
                    repository.updateArtist(currentArtist.id, newName = newName)
                    showEditNameDialog = false
                },
                onDismiss = { showEditNameDialog = false }
            )
        }

        // Dialog: Change Artist Photo
        if (showChangePhotoDialog && currentIndex != null && artists.isNotEmpty()) {
            val safeIndex = currentIndex.coerceIn(0, artists.size - 1)
            val currentArtist = artists[safeIndex]

            ChangeArtistPhotoDialog(
                artist = currentArtist,
                onConfirm = { newPhotoUri ->
                    repository.updateArtist(currentArtist.id, newPhotoUri = newPhotoUri)
                    showChangePhotoDialog = false
                },
                onDismiss = { showChangePhotoDialog = false }
            )
        }
    }
}

/**
 * Artist Detail View matching Figma Screen 11.
 * Supports horizontal swipe gesture between artists, atomic metadata updates,
 * 6-dot pagination cycling every 6 artists, and vertical scroll preservation.
 */
@Composable
private fun ArtistDetailView(
    artist: Artist,
    allTracks: List<Track>,
    onlineActionState: EchoOnlineActionState,
    isFollowed: Boolean,
    onToggleFollow: () -> Unit,
    currentIndex: Int,
    totalArtists: Int,
    currentTrack: Track,
    onBackClick: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onOpenNowPlaying: () -> Unit = {},
    onMoreClick: (Track) -> Unit,
    onOptionsClick: () -> Unit,
    onNextArtist: () -> Unit,
    onPreviousArtist: () -> Unit,
    onDotClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // Downloaded/cached tracks matching selected artist plus live online artist catalog tracks
    val s = LocalEchoStrings.current
    val artistTracks = remember(artist, allTracks) {
        allTracks.filter { track -> matchesArtist(track.artist, artist.name) }
    }
    var onlineTracks by remember(artist.id) { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var resolvedPhotoUri by remember(artist.id) { mutableStateOf(artist.photoUri) }
    var isLoadingOnline by remember(artist.id) { mutableStateOf(false) }

    LaunchedEffect(artist.id, artist.name) {
        val providers = GrapheneServices.providerRegistry?.activeConfiguredProviders().orEmpty()
        if (providers.isEmpty()) {
            onlineTracks = emptyList()
            isLoadingOnline = false
            return@LaunchedEffect
        }
        isLoadingOnline = true
        val (fetchedHeaderArt, fetched) = withContext(echoIoDispatcher) {
            var headerArt: String? = null
            val found = mutableListOf<OnlineTrack>()
            val primaryProvider = providers.firstOrNull { it.source.name == "YOUTUBE_MUSIC" }
            if (primaryProvider != null) {
                val browseRes = primaryProvider.fetchArtistTopTracks(artist.id, artist.name.trim(), limit = 25)
                if (browseRes is AppResult.Success) {
                    headerArt = browseRes.data.first?.artworkUrl
                    found += browseRes.data.second
                }
            }
            if (found.isEmpty()) {
                coroutineScope {
                    providers.map { provider ->
                        async { provider.searchTracks(artist.name.trim(), limit = 20, offset = 0) }
                    }.awaitAll().forEach { res ->
                        if (res is AppResult.Success) {
                            found += res.data.items
                        }
                    }
                }
            }
            val deduped = found.distinctBy { it.stableCompositeId }
            val matching = deduped.filter { matchesArtist(it.artistName, artist.name) }
            headerArt to (if (matching.isNotEmpty()) matching else deduped)
        }
        if (!fetchedHeaderArt.isNullOrBlank()) {
            resolvedPhotoUri = fetchedHeaderArt
        }
        onlineTracks = fetched
        isLoadingOnline = false
    }

    var dragOffsetX by remember { mutableStateOf(0f) }
    val detailListState = rememberEchoLazyListState(
        scrollKey = "artist_detail_${artist.id}",
        itemCount = 2 + artistTracks.size + onlineTracks.size
    )
    LaunchedTrackScrollPrefetch(
        listState = detailListState,
        tracks = artistTracks,
        headerItemsCount = 2
    )

    val adaptiveDetail = LocalEchoAdaptiveMetrics.current
    val detailNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val detailExtraBottom = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
    LazyColumn(
        state = detailListState,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = adaptiveDetail.horizontalPadding),
        contentPadding = PaddingValues(top = 6.dp.sdp, bottom = maxOf(84.dp.sdp, detailExtraBottom) + detailNavBottom)
    ) {
        // Artist Portrait, Back/Options Flanking Controls, Centered Name & 6-Dot Indicator (matches artist.png)
        item(
            key = "artist_detail_header_${artist.id}",
            contentType = "artist_detail_header"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(artist.id, currentIndex) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetX += dragAmount
                            },
                            onDragEnd = {
                                if (dragOffsetX < -40f) {
                                    onNextArtist()
                                } else if (dragOffsetX > 40f) {
                                    onPreviousArtist()
                                }
                                dragOffsetX = 0f
                            },
                            onDragCancel = {
                                dragOffsetX = 0f
                            }
                        )
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    val detailWindowInfo = LocalGrapheneWindowInfo.current
                    val maxArtistPortrait = (detailWindowInfo.windowHeightDp * 0.36f).coerceIn(190.dp, 340.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = maxArtistPortrait)
                            .fillMaxWidth(0.76f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(26.dp.sdp))
                            .border(1.dp, EchoBorder.copy(alpha = 0.4f), RoundedCornerShape(26.dp.sdp))
                    ) {
                        ArtistArtwork(
                            imageType = artist.imageType,
                            name = artist.name,
                            photoUri = resolvedPhotoUri,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 26.dp.sdp
                        )
                    }

                    IconButton(
                        onClick = onOptionsClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(38.dp.sdp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Artist Options",
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(24.dp.sdp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp.sdp))

                // Centered Artist Name
                Text(
                    text = artist.name,
                    fontSize = 30.sp.ssp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isFollowed) EchoSurfaceVariant else EchoSurface)
                        .border(1.dp, EchoBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isFollowed) "Following" else "+ Follow",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Six-Dot Pagination matching artist.png (cycles every 6 artists)
                val maxDots = 6
                val numDots = minOf(maxDots, totalArtists)
                val activeDotIndex = currentIndex % maxDots

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(numDots) { dotIndex ->
                        val isActive = dotIndex == activeDotIndex
                        Box(
                            modifier = Modifier
                                .size(if (isActive) 12.dp else 10.dp)
                                .clip(CircleShape)
                                .background(if (isActive) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.72f))
                                .clickable {
                                    val groupStart = (currentIndex / maxDots) * maxDots
                                    val targetIdx = (groupStart + dotIndex).coerceIn(0, totalArtists - 1)
                                    onDotClick(targetIdx)
                                }
                        )
                        if (dotIndex < numDots - 1) Spacer(modifier = Modifier.width(14.dp))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // Artist Songs List (downloaded/saved + live online tracks for followed online artist)
        if (artistTracks.isNotEmpty()) {
            item(
                key = "artist_tracks_header",
                contentType = "artist_tracks_header"
            ) {
                Text(
                    text = "DOWNLOADED & SAVED",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = EchoTextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
            }
            val distinctArtistTracks = artistTracks.distinctBy { it.id }
            items(
                items = distinctArtistTracks,
                key = { track -> "artist_${artist.id}_track_${track.id}" },
                contentType = { _ -> "artist_song_row" }
            ) { track ->
                SongRow(
                    track = track,
                    isPlaying = track.id == currentTrack.id,
                    onClick = {
                        GrapheneServices.activePlaybackController().playTrack(
                            track.toTrackItem(),
                            distinctArtistTracks.map { it.toTrackItem() }
                        )
                        onOpenNowPlaying()
                    },
                    onMoreClick = { onMoreClick(track) },
                    showDivider = false,
                    horizontalPadding = 2.dp
                )
            }
        }

        if (isLoadingOnline && onlineTracks.isEmpty()) {
            item {
                OnlineSearchStatusCard(
                    isLoading = true,
                    isOffline = false,
                    message = "Loading online songs for ${artist.name}...",
                    onRetry = null,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else if (onlineTracks.isNotEmpty()) {
            item {
                Text(
                    text = "ONLINE SONGS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = EchoTextSecondary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
                )
            }
            echoOnlineTrackRows(
                onlineTracks = onlineTracks,
                currentTrackId = currentTrack.id,
                keyPrefix = "artist_online_${artist.id}",
                horizontalMargin = 0.dp,
                actionState = onlineActionState
            )
        } else if (artistTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${s.noSongsFoundFor} ${artist.name}",
                        fontSize = 13.sp,
                        color = EchoTextSecondary
                    )
                }
            }
        }
    }
}

/**
 * Robust artist matching:
 * Matches track artist against target artist name with support for:
 * - Direct equality (case/whitespace insensitive)
 * - Collaboration delimiters (',', ';', '&', '/', 'feat.', 'ft.', 'vs.', 'x', 'and')
 * - Normalized substring containment
 */
private fun matchesArtist(trackArtist: String, targetArtistName: String): Boolean {
    val cleanTarget = targetArtistName.trim().lowercase()
    if (cleanTarget.isEmpty()) return false
    val cleanTrackArtist = trackArtist.trim().lowercase()
    if (cleanTrackArtist == cleanTarget) return true

    val delimiters = listOf(",", ";", "&", "/", " feat. ", " feat ", " ft. ", " ft ", " vs. ", " vs ", " x ", " and ")
    var parts = listOf(cleanTrackArtist)
    for (delim in delimiters) {
        parts = parts.flatMap { it.split(delim) }
    }
    val trimmedParts = parts.map { it.trim() }.filter { it.isNotEmpty() }
    if (trimmedParts.any { it == cleanTarget || it.contains(cleanTarget) || cleanTarget.contains(it) }) {
        return true
    }

    return cleanTrackArtist.contains(cleanTarget)
}
