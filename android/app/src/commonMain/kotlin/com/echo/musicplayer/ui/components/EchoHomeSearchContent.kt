package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.search.ScopedOnlineSearchController
import com.echo.musicplayer.music.search.SearchContextScope
import com.echo.musicplayer.music.search.rememberScopedOnlineSearchController
import com.echo.musicplayer.music.ui.search.OnlineRecentSearchesRow
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.echoClippedFrostBlur
import com.echo.musicplayer.platform.supportsTrueBackdropBlur
import com.echo.musicplayer.settings.AppStyleMode
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.screens.OnlineSearchStatusCard
import com.echo.musicplayer.ui.screens.SearchPlaylistRow
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoColors
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Reusable Home online search experience (Search bar + Songs/Videos/Playlist/Album/Artist pills +
 * results) shared across Home and all other non-song/non-subplaylist pages.
 */
@Composable
fun EchoHomeSearchContent(
    currentTrack: Track,
    onOpenNowPlaying: () -> Unit,
    onCloseSearch: () -> Unit,
    modifier: Modifier = Modifier,
    searchController: ScopedOnlineSearchController = rememberScopedOnlineSearchController(SearchContextScope.ALL),
    onlineActionState: EchoOnlineActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = MusicRepository.instance
    ),
    repository: MusicRepository = MusicRepository.instance
) {
    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val searchGridColumns = if (windowInfo.isTablet && windowInfo.isLandscape) 2 else 1
    val searchState = searchController.uiState
    val trimmedQuery = searchController.query.trim()
    val activeFilter = searchController.selectedFilter
    val followedArtists by repository.followedArtists.collectAsState()
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val onlineSearchRepo = remember(servicesReady) { GrapheneServices.onlineSearchRepository }
    val recentSearches by (
        onlineSearchRepo?.observeSearchHistory(20) ?: remember { flowOf(emptyList()) }
        ).collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    DisposableEffect(Unit) {
        onDispose { dismissKeyboard() }
    }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .then(if (windowInfo.isTablet) Modifier.widthIn(max = 980.dp) else Modifier)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EchoInPageSearchBar(
            query = searchController.query,
            placeholder = "Search songs, videos, playlists, albums, artists...",
            onQueryChange = { searchController.updateQuery(it) },
            onSubmit = {
                dismissKeyboard()
                searchController.updateQuery(searchController.query, immediate = true)
            },
            onClose = {
                dismissKeyboard()
                searchController.clear()
                onCloseSearch()
            }
        )

        Spacer(modifier = Modifier.height(6.dp.sdp))

        EchoSearchFilterPillsRow(
            selectedFilter = activeFilter,
            onSelectFilter = { filter ->
                dismissKeyboard()
                searchController.updateFilter(filter)
            },
            horizontalPadding = adaptive.horizontalPadding
        )

        Spacer(modifier = Modifier.height(8.dp.sdp))

        if (searchState.contextDetailTitle != null) {
            EchoContextTrackDetailView(
                title = searchState.contextDetailTitle,
                subtitle = searchState.contextDetailSubtitle.orEmpty(),
                isLoading = searchState.isContextDetailLoading,
                errorMessage = searchState.contextDetailError,
                tracks = searchState.contextDetailTracks,
                currentTrackId = currentTrack.id,
                actionState = onlineActionState,
                onBack = { searchController.closeContextTracks() },
                modifier = Modifier.weight(1f)
            )
        } else {
            val activeCategoryHasResults = when (activeFilter) {
                SearchFilterType.SONGS, SearchFilterType.VIDEOS, SearchFilterType.ALL -> searchState.tracks.isNotEmpty()
                SearchFilterType.PLAYLISTS -> searchState.playlists.isNotEmpty()
                SearchFilterType.ALBUMS -> searchState.albums.isNotEmpty()
                SearchFilterType.ARTISTS -> searchState.artists.isNotEmpty()
            }
            val searchListState = rememberEchoLazyListState(
                scrollKey = "home_inline_search_${activeFilter.name}_$trimmedQuery",
                itemCount = searchState.tracks.size + searchState.playlists.size + searchState.albums.size + searchState.artists.size + 8
            )
            LaunchedEffect(searchListState.isScrollInProgress) {
                if (searchListState.isScrollInProgress) {
                    dismissKeyboard()
                }
            }
            LazyColumn(
                state = searchListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp.sdp, bottom = 112.dp.sdp + navBottomPadding)
            ) {
                when {
                    trimmedQuery.isEmpty() -> {
                        if (recentSearches.isNotEmpty()) {
                            item {
                                OnlineRecentSearchesRow(
                                    history = recentSearches,
                                    onSelectQuery = { record ->
                                        dismissKeyboard()
                                        searchController.updateQuery(record.query, immediate = true)
                                    },
                                    onDeleteItem = { itemId ->
                                        coroutineScope.launch {
                                            onlineSearchRepo?.deleteSearchHistoryItem(itemId)
                                        }
                                    },
                                    onClearAll = {
                                        coroutineScope.launch {
                                            onlineSearchRepo?.clearSearchHistory()
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(10.dp.sdp))
                            }
                        }
                        item {
                            OnlineSearchStatusCard(
                                isLoading = false,
                                isOffline = false,
                                message = "Type at least 2 characters to search ${activeFilter.label.lowercase()}.",
                                onRetry = null,
                                modifier = Modifier.padding(horizontal = adaptive.horizontalPadding)
                            )
                        }
                    }
                    trimmedQuery.length < 2 -> {
                        item {
                            OnlineSearchStatusCard(
                                isLoading = false,
                                isOffline = false,
                                message = "Type at least 2 characters to search ${activeFilter.label.lowercase()}.",
                                onRetry = null,
                                modifier = Modifier.padding(horizontal = adaptive.horizontalPadding)
                            )
                        }
                    }
                    searchState.isLoading && !activeCategoryHasResults -> {
                        item {
                            OnlineSearchStatusCard(
                                isLoading = true,
                                isOffline = false,
                                message = "Searching ${activeFilter.label.lowercase()} for \"$trimmedQuery\"...",
                                onRetry = null,
                                modifier = Modifier.padding(horizontal = adaptive.horizontalPadding)
                            )
                        }
                    }
                    searchState.errorMessage != null && !activeCategoryHasResults -> {
                        val isOfflineError = searchState.errorMessage.contains("offline", ignoreCase = true) ||
                            searchState.errorMessage.contains("internet", ignoreCase = true) ||
                            searchState.errorMessage.contains("network", ignoreCase = true) ||
                            searchState.errorMessage.contains("connect", ignoreCase = true)
                        item {
                            OnlineSearchStatusCard(
                                isLoading = false,
                                isOffline = isOfflineError,
                                message = if (isOfflineError) {
                                    searchState.errorMessage
                                } else {
                                    "No ${activeFilter.label.lowercase()} matched \"$trimmedQuery\""
                                },
                                onRetry = if (isOfflineError) {
                                    { searchController.updateQuery(trimmedQuery, immediate = true) }
                                } else null,
                                modifier = Modifier.padding(horizontal = adaptive.horizontalPadding)
                            )
                        }
                    }
                    !activeCategoryHasResults -> {
                        item {
                            OnlineSearchStatusCard(
                                isLoading = false,
                                isOffline = false,
                                message = "No ${activeFilter.label.lowercase()} matched \"$trimmedQuery\"",
                                onRetry = null,
                                modifier = Modifier.padding(horizontal = adaptive.horizontalPadding)
                            )
                        }
                    }
                    else -> {
                        when (activeFilter) {
                            SearchFilterType.ARTISTS -> {
                                itemsIndexed(
                                    searchState.artists,
                                    key = { idx, a -> "home_ar_${idx}_${a.stableCompositeId}" }
                                ) { _, artist ->
                                    val isFollowed = followedArtists.any {
                                        it.id == artist.stableCompositeId ||
                                            it.name.trim().equals(artist.name.trim(), ignoreCase = true)
                                    }
                                    val glassSurface = LocalAppGlassSurface.current
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = adaptive.horizontalPadding, vertical = 5.dp.sdp)
                                            .clip(RoundedCornerShape(14.dp.sdp))
                                            .background(glassSurface.resolveSurfaceColor(EchoSurface))
                                            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.35f)), RoundedCornerShape(14.dp.sdp))
                                            .clickable {
                                                dismissKeyboard()
                                                searchController.openContextTracks(
                                                    title = artist.name,
                                                    subtitle = "Artist • ${artist.provider.displayName}",
                                                    artworkUrl = artist.artworkUrl.orEmpty(),
                                                    searchQueryForTracks = artist.name,
                                                    artistId = artist.id,
                                                    artistName = artist.name
                                                )
                                            }
                                            .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ArtistArtwork(
                                            imageType = "",
                                            name = artist.name,
                                            photoUri = artist.artworkUrl.orEmpty(),
                                            modifier = Modifier.size(50.dp.sdp),
                                            cornerRadius = 25.dp.sdp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp.sdp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist.name,
                                                fontSize = 15.sp.ssp,
                                                fontWeight = FontWeight.Bold,
                                                color = EchoTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sub = artist.bio.orEmpty()
                                            if (sub.isNotBlank()) {
                                                Text(
                                                    text = sub,
                                                    fontSize = 12.sp.ssp,
                                                    color = EchoTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp.sdp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp.sdp))
                                                .background(if (isFollowed) EchoSurfaceVariant else EchoTextPrimary)
                                                .clickable {
                                                    dismissKeyboard()
                                                    val nowFollowed = repository.toggleFollowOnlineArtist(artist)
                                                    PlatformStorage.showToast(
                                                        if (nowFollowed) "Following ${artist.name}" else "Unfollowed ${artist.name}"
                                                    )
                                                }
                                                .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
                                        ) {
                                            Text(
                                                text = if (isFollowed) "Following" else "+ Follow",
                                                fontSize = 11.5.sp.ssp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isFollowed) EchoTextPrimary else EchoSurface
                                            )
                                        }
                                    }
                                }
                            }

                            SearchFilterType.ALBUMS -> {
                                itemsIndexed(
                                    searchState.albums,
                                    key = { idx, al -> "home_al_${idx}_${al.stableCompositeId}" }
                                ) { _, album ->
                                    val glassSurface = LocalAppGlassSurface.current
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = adaptive.horizontalPadding, vertical = 5.dp.sdp)
                                            .clip(RoundedCornerShape(14.dp.sdp))
                                            .background(glassSurface.resolveSurfaceColor(EchoSurface))
                                            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.35f)), RoundedCornerShape(14.dp.sdp))
                                            .clickable {
                                                dismissKeyboard()
                                                searchController.openContextTracks(
                                                    title = album.title,
                                                    subtitle = album.artistName,
                                                    artworkUrl = album.artworkUrl.orEmpty(),
                                                    searchQueryForTracks = "${album.title} ${album.artistName}",
                                                    albumId = album.id,
                                                    artistName = album.artistName
                                                )
                                            }
                                            .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MusicArtwork(
                                            track = Track(
                                                id = album.stableCompositeId,
                                                title = album.title,
                                                artist = album.artistName,
                                                album = album.title,
                                                durationSeconds = 180,
                                                artworkUri = album.artworkUrl.orEmpty()
                                            ),
                                            modifier = Modifier.size(56.dp.sdp),
                                            cornerRadius = 10.dp.sdp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp.sdp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = album.title,
                                                fontFamily = getFontFamilyFor(album.title),
                                                fontSize = 15.5.sp.ssp,
                                                fontWeight = FontWeight.Bold,
                                                color = EchoTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val albumSub = buildString {
                                                append(album.artistName)
                                                if (!album.releaseDate.isNullOrBlank()) append(" • ${album.releaseDate}")
                                            }
                                            Text(
                                                text = albumSub,
                                                fontFamily = getFontFamilyFor(albumSub),
                                                fontSize = 12.5.sp.ssp,
                                                color = EchoTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            SearchFilterType.PLAYLISTS -> {
                                itemsIndexed(
                                    searchState.playlists,
                                    key = { idx, pl -> "home_pl_${idx}_${pl.stableCompositeId}" }
                                ) { _, pl ->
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
                                            dismissKeyboard()
                                            searchController.openContextTracks(
                                                title = pl.title,
                                                subtitle = pl.creatorName ?: pl.provider.displayName,
                                                artworkUrl = pl.artworkUrl.orEmpty(),
                                                searchQueryForTracks = pl.title,
                                                playlistId = pl.id
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = adaptive.horizontalPadding, vertical = 4.dp.sdp)
                                    )
                                }
                            }

                            SearchFilterType.SONGS, SearchFilterType.VIDEOS, SearchFilterType.ALL -> {
                                echoOnlineTrackRows(
                                    onlineTracks = searchState.tracks,
                                    currentTrackId = currentTrack.id,
                                    keyPrefix = "home_online_${activeFilter.name}",
                                    horizontalMargin = adaptive.horizontalPadding,
                                    actionState = onlineActionState,
                                    forceVideoMode = (activeFilter == SearchFilterType.VIDEOS),
                                    columns = searchGridColumns
                                )
                            }
                        }

                        if (searchState.hasMore) {
                            item {
                                EchoLoadMoreButton(
                                    isLoadingMore = searchState.isLoadingMore,
                                    onClick = { searchController.loadMore() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified full-screen Frost Blur backdrop for Search overlays and [SearchScreen].
 * Diffuses underlying screen content on Android API 31+ (~26dp RenderEffect) with artwork/scrim
 * fallback on older APIs/WasmJS, while absorbing background taps cleanly.
 */
@Composable
fun EchoSearchFrostBlurBackdrop(
    currentTrack: Track,
    modifier: Modifier = Modifier
) {
    val backdropHolder = LocalEchoDockBackdrop.current
    val supportsBlur = remember { supportsTrueBackdropBlur() }
    val density = LocalDensity.current
    val blurRadiusPx = remember(density) { with(density) { 26.dp.toPx() } }
    val glassSurface = LocalAppGlassSurface.current
    val echoColors = LocalEchoColors.current
    val isLightSearch = echoColors.isLight && glassSurface.appStyleMode == AppStyleMode.DEFAULT_THEME
    val scrimColor = if (isLightSearch) {
        Color(0xFFEFEEED).copy(alpha = 0.72f)
    } else {
        Color(0xFF1B1619).copy(alpha = 0.62f)
    }
    val containerOriginHolder = remember {
        object {
            var origin: Offset = Offset.Zero
        }
    }
    val touchSinkInteraction = remember { MutableInteractionSource() }

    val canDrawRecordedBackdrop = supportsBlur && backdropHolder != null && backdropHolder.canDraw()
    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                containerOriginHolder.origin = coords.positionInRoot()
            }
            .clickable(
                interactionSource = touchSinkInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        if (canDrawRecordedBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .echoClippedFrostBlur(blurRadiusPx = blurRadiusPx, frostedAlpha = 1f)
                    .drawBehind {
                        if (backdropHolder != null && backdropHolder.canDraw()) {
                            val dx = backdropHolder.rootOriginInRoot.x - containerOriginHolder.origin.x
                            val dy = backdropHolder.rootOriginInRoot.y - containerOriginHolder.origin.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropHolder.layer)
                            }
                        }
                    }
            )
        } else if (currentTrack.id != "none") {
            FrostBlurStageBackdrop(
                artworkUri = currentTrack.artworkUri,
                fallbackPrimary = currentTrack.primaryColor,
                fallbackSecondary = currentTrack.secondaryColor,
                isVideoActive = false,
                enableLiveVideoSampling = false,
                blurRadiusPx = 26f,
                frostedVeilAlpha = 0.16f,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EchoBackground)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
        )
    }
}

/**
 * Full-screen overlay container reusing Home's online search experience across Playlist overview,
 * Artist, History, Settings, Most Listened, and Player screens while keeping top compact header clearance.
 */
@Composable
fun EchoReusableHomeSearchOverlay(
    currentTrack: Track,
    onOpenNowPlaying: () -> Unit,
    onCloseSearch: () -> Unit,
    modifier: Modifier = Modifier,
    searchController: ScopedOnlineSearchController = rememberScopedOnlineSearchController(SearchContextScope.ALL),
    repository: MusicRepository = MusicRepository.instance
) {
    val onlineActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = repository
    )

    Box(modifier = modifier.fillMaxSize()) {
        EchoSearchFrostBlurBackdrop(
            currentTrack = currentTrack,
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .echoHorizontalCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))
            EchoHomeSearchContent(
                currentTrack = currentTrack,
                onOpenNowPlaying = onOpenNowPlaying,
                onCloseSearch = onCloseSearch,
                searchController = searchController,
                onlineActionState = onlineActionState,
                repository = repository,
                modifier = Modifier.weight(1f)
            )
        }
    }

    EchoOnlineActionDialogs(
        state = onlineActionState,
        repository = repository
    )
}
