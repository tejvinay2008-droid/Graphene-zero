package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.SearchCategory
import com.echo.musicplayer.data.SearchEngine
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.AlbumItem
import com.echo.musicplayer.domain.model.ArtistItem
import com.echo.musicplayer.domain.model.DownloadState
import com.echo.musicplayer.domain.model.DownloadTask
import com.echo.musicplayer.domain.model.PlaylistItem
import com.echo.musicplayer.domain.model.SearchScope
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.OnlineCatalogSearchPage
import com.echo.musicplayer.model.Album
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.download.DownloadHelpers
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.DownloadedTrackRecord
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.music.search.OnlineSearchUiState
import com.echo.musicplayer.music.ui.search.OnlineProviderLicenseBadge
import com.echo.musicplayer.music.ui.search.OnlineRecentSearchesRow
import com.echo.musicplayer.music.ui.search.OnlineSongDetailsSheet
import com.echo.musicplayer.music.ui.search.OnlineTrackDownloadOrLicenseControl
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.image.ArtworkCache
import kotlinx.coroutines.flow.MutableStateFlow
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.ArtistArtwork
import com.echo.musicplayer.ui.components.ArtistCard
import com.echo.musicplayer.ui.components.EchoContextTrackDetailView
import com.echo.musicplayer.ui.components.EchoLoadMoreButton
import com.echo.musicplayer.ui.components.EchoOnlineActionDialogs
import com.echo.musicplayer.ui.components.EchoSearchFilterPillsRow
import com.echo.musicplayer.ui.components.ExplicitBadge
import com.echo.musicplayer.ui.components.GrapheneLoadingAnimation
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoRoundedContainerItems
import com.echo.musicplayer.ui.components.echoRoundedSongContainer
import com.echo.musicplayer.ui.components.rememberEchoOnlineActionState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.LocalEchoColors
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Universal Online Search Screen for ECHO.
 * Provides debounced online catalog search, suggestions, Media3 streaming playback,
 * and offline downloads saved to `Music/Graphene Zero/`.
 * Kept strictly grid-free on EchoBackground (#4C4B4D dark / #EFEEED light).
 */
@Composable
fun SearchScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    onArtistSelect: (Artist) -> Unit = {},
    onAlbumSelect: (Album) -> Unit = {},
    onPlaylistSelect: (Playlist) -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onBackClick: () -> Unit = {},
    initialQuery: String = "",
    initialFilter: SearchFilterType = SearchFilterType.SONGS,
    onQueryChange: (String) -> Unit = {},
    onFilterChange: (SearchFilterType) -> Unit = {},
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val tracks by repository.tracks.collectAsState()
    val artists by repository.artists.collectAsState()
    val albums by repository.albums.collectAsState()
    val playlists by repository.playlists.collectAsState()
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val onlineSearchRepo = remember(servicesReady) { GrapheneServices.onlineSearchRepository }
    val musicDownloadManager = remember(servicesReady) { GrapheneServices.musicDownloadManager }
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val playbackUiState by playbackController.playbackUiState.collectAsState()
    val musicDownloads by (musicDownloadManager?.downloads ?: remember { flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val activeDownloadsCount = remember(musicDownloads) {
        musicDownloads.count {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PAUSED
        }
    }
    val recentOnlineSearches by (
        onlineSearchRepo?.observeSearchHistory(20)
            ?: remember { flowOf(emptyList()) }
        ).collectAsState(initial = emptyList())
    val onlineUiState by (
        onlineSearchRepo?.uiState ?: remember { MutableStateFlow(OnlineSearchUiState.Idle()) }
        ).collectAsState()
    val onlineSuggestions by (
        onlineSearchRepo?.liveSuggestions ?: remember { MutableStateFlow(emptyList()) }
        ).collectAsState()

    var searchQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedOnlineFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var selectedMoreOnlineTrack by remember { mutableStateOf<OnlineTrack?>(null) }
    var selectedDetailsOnlineTrack by remember { mutableStateOf<OnlineTrack?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var pendingDownloadFolderTarget by remember { mutableStateOf<OnlineTrack?>(null) }
    var isLoadingMoreOnline by remember { mutableStateOf(false) }
    var onlineTriggerTick by remember { mutableIntStateOf(0) }
    var lastRequestedQuery by remember { mutableStateOf("") }
    var lastRequestedFilter by remember { mutableStateOf(SearchFilterType.SONGS) }
    var lastRequestedTick by remember { mutableIntStateOf(0) }
    var openedContextTitle by remember { mutableStateOf<String?>(null) }
    var openedContextSubtitle by remember { mutableStateOf("") }
    var openedContextTracks by remember { mutableStateOf<List<OnlineTrack>>(emptyList()) }
    var isLoadingContextDetail by remember { mutableStateOf(false) }
    var contextDetailError by remember { mutableStateOf<String?>(null) }

    val downloadsByDownloadId = remember(musicDownloads) {
        musicDownloads.associateBy { it.downloadId }
    }

    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    DisposableEffect(Unit) {
        onDispose { dismissKeyboard() }
    }
    val playlistActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = repository,
        onDismissKeyboard = dismissKeyboard
    )
    var hasRequestedInitialFocus by rememberSaveable { mutableStateOf(false) }
    var isSearchFieldAttached by remember { mutableStateOf(false) }
    val submitSearch: (String) -> Unit = { raw ->
        val trimmedInput = raw.trim()
        dismissKeyboard()
        if (trimmedInput.isNotEmpty()) {
            if (searchQuery != trimmedInput) {
                searchQuery = trimmedInput
            }
            scope.launch {
                onlineSearchRepo?.recordSearchHistory(trimmedInput, selectedOnlineFilter)
            }
            onlineTriggerTick++
        }
    }

    LaunchedEffect(isSearchFieldAttached) {
        if (isSearchFieldAttached && initialQuery.isBlank() && searchQuery.isEmpty() && !hasRequestedInitialFocus) {
            hasRequestedInitialFocus = true
            kotlinx.coroutines.yield()
            delay(60)
            runCatching { searchFocusRequester.requestFocus() }
            runCatching { keyboardController?.show() }
        }
    }

    // Room-backed + live catalog search suggestions while typing (Online only)
    LaunchedEffect(searchQuery, selectedOnlineFilter, servicesReady) {
        if (onlineSearchRepo == null) return@LaunchedEffect
        val prefix = searchQuery.trim()
        if (prefix.isNotEmpty()) {
            delay(140)
        }
        onlineSearchRepo.updateQueryPrefix(prefix, selectedOnlineFilter)
    }

    // Debounced query search + immediate category switch for Song / Video / Playlist / Artist
    LaunchedEffect(searchQuery, selectedOnlineFilter, onlineTriggerTick, servicesReady) {
        if (onlineSearchRepo == null) return@LaunchedEffect
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            lastRequestedQuery = ""
            lastRequestedFilter = selectedOnlineFilter
            lastRequestedTick = onlineTriggerTick
            onlineSearchRepo.search("", selectedOnlineFilter, loadMore = false)
            return@LaunchedEffect
        }
        if (trimmed.length < 2) return@LaunchedEffect

        val filterChanged = lastRequestedFilter != selectedOnlineFilter
        val manuallyTriggered = lastRequestedTick != onlineTriggerTick
        if (!filterChanged && !manuallyTriggered && trimmed == lastRequestedQuery) {
            return@LaunchedEffect
        }
        if (!filterChanged && !manuallyTriggered) {
            delay(300)
        }
        lastRequestedQuery = trimmed
        lastRequestedFilter = selectedOnlineFilter
        lastRequestedTick = onlineTriggerTick
        isLoadingMoreOnline = false
        onlineSearchRepo.search(trimmed, selectedOnlineFilter, loadMore = false)
    }

    val onlineSuccess = onlineUiState as? OnlineSearchUiState.Success
    val isOnlineSearching = onlineUiState is OnlineSearchUiState.Loading
    val providerTracks = onlineSuccess?.tracks.orEmpty()
    val onlineSongs = remember(providerTracks) {
        providerTracks.map { it.toTrackItem() }
    }
    val providerTrackById = remember(providerTracks) {
        providerTracks.associateBy { it.stableCompositeId }
    }
    val onlineArtists = remember(onlineSuccess) {
        onlineSuccess?.artists.orEmpty().map {
            ArtistItem(
                id = it.stableCompositeId,
                name = it.name,
                genre = it.provider.displayName,
                bio = it.bio.orEmpty(),
                artworkUrl = it.artworkUrl.orEmpty(),
                trackCount = it.trackCount
            )
        }
    }
    val rawOnlineAlbums = onlineSuccess?.albums.orEmpty()
    val onlineAlbums = remember(rawOnlineAlbums) {
        rawOnlineAlbums.map {
            AlbumItem(
                id = it.stableCompositeId,
                title = it.title,
                artist = it.artistName,
                releaseYear = it.releaseDate?.take(4)?.toIntOrNull() ?: 0,
                trackCount = it.trackCount,
                artworkUrl = it.artworkUrl.orEmpty()
            )
        }
    }
    val rawOnlinePlaylists = onlineSuccess?.playlists.orEmpty()
    val onlinePlaylistArtById = remember(rawOnlinePlaylists) {
        rawOnlinePlaylists.associate { it.stableCompositeId to it.artworkUrl.orEmpty() }
    }
    val onlinePlaylists = remember(rawOnlinePlaylists) {
        rawOnlinePlaylists.map {
            PlaylistItem(
                id = it.stableCompositeId,
                title = it.title,
                description = it.creatorName ?: it.provider.displayName
            )
        }
    }

    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo.current
    val tabletWidthModifier = if (windowInfo.isTablet) Modifier.widthIn(max = 980.dp) else Modifier
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        com.echo.musicplayer.ui.components.EchoSearchFrostBlurBackdrop(
            currentTrack = currentTrack,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(4.dp.sdp))

            // 1. Top Search Header Bar
            Row(
                modifier = Modifier
                    .then(tabletWidthModifier)
                    .fillMaxWidth()
                    .padding(horizontal = adaptive.horizontalPadding, vertical = 8.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        dismissKeyboard()
                        onBackClick()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        onQueryChange(it)
                    },
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = EchoTextPrimary
                    ),
                    placeholder = {
                        Text(
                            text = "Search online songs & artists...",
                            fontSize = 15.5.sp,
                            color = EchoTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    onQueryChange("")
                                    onlineTriggerTick++
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = EchoTextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { submitSearch(searchQuery) },
                        onDone = { submitSearch(searchQuery) }
                    ),
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = EchoSurface,
                        unfocusedContainerColor = EchoSurface,
                        focusedBorderColor = EchoTextPrimary,
                        unfocusedBorderColor = EchoBorder,
                        focusedTextColor = EchoTextPrimary,
                        unfocusedTextColor = EchoTextPrimary,
                        cursorColor = EchoTextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .onGloballyPositioned { isSearchFieldAttached = true }
                        .focusRequester(searchFocusRequester)
                )

                Spacer(modifier = Modifier.width(6.dp))

                Box(contentAlignment = Alignment.TopEnd) {
                    IconButton(
                        onClick = {
                            dismissKeyboard()
                            onOpenDownloads()
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download Manager",
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    if (activeDownloadsCount > 0) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp, end = 4.dp)
                                .clip(CircleShape)
                                .background(EchoTextPrimary)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = activeDownloadsCount.toString(),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EchoSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Pill-Style Ordered Online Category Filter Chips: Songs, Videos, Playlist, Album, Artist
                EchoSearchFilterPillsRow(
                    selectedFilter = selectedOnlineFilter,
                    onSelectFilter = { filter ->
                        dismissKeyboard()
                        openedContextTitle = null
                        selectedOnlineFilter = filter
                        onFilterChange(filter)
                        val activeTrimmed = searchQuery.trim()
                        if (activeTrimmed.isNotEmpty()) {
                            scope.launch {
                                onlineSearchRepo?.recordSearchHistory(activeTrimmed, filter)
                            }
                        }
                    },
                    horizontalPadding = adaptive.horizontalPadding,
                    modifier = Modifier.then(tabletWidthModifier)
                )

                Spacer(modifier = Modifier.height(10.dp.sdp))

                val trimmedQuery = searchQuery.trim()
                val errState = onlineUiState as? OnlineSearchUiState.Error
                val isTrackFilter = selectedOnlineFilter == SearchFilterType.SONGS ||
                    selectedOnlineFilter == SearchFilterType.VIDEOS
                val isPlaylistFilter = selectedOnlineFilter == SearchFilterType.PLAYLISTS
                val isAlbumFilter = selectedOnlineFilter == SearchFilterType.ALBUMS
                val isArtistFilter = selectedOnlineFilter == SearchFilterType.ARTISTS
                val activeResultFilterMatches = onlineSuccess?.filterType == selectedOnlineFilter
                val visibleTracks = if (isTrackFilter && activeResultFilterMatches) onlineSongs else emptyList()
                val visibleProviderTracks = if (isTrackFilter && activeResultFilterMatches) providerTracks else emptyList()
                val visiblePlaylists = if (isPlaylistFilter && activeResultFilterMatches) onlinePlaylists else emptyList()
                val visibleAlbums = if (isAlbumFilter && activeResultFilterMatches) onlineAlbums else emptyList()
                val visibleArtists = if (isArtistFilter && activeResultFilterMatches) onlineArtists else emptyList()
                val hasAnyOnlineData = visibleTracks.isNotEmpty() ||
                    visibleArtists.isNotEmpty() ||
                    visibleAlbums.isNotEmpty() ||
                    visiblePlaylists.isNotEmpty()

                val activeDetailTitle = openedContextTitle
                if (activeDetailTitle != null) {
                    EchoContextTrackDetailView(
                        title = activeDetailTitle,
                        subtitle = openedContextSubtitle,
                        isLoading = isLoadingContextDetail,
                        errorMessage = contextDetailError,
                        tracks = openedContextTracks,
                        currentTrackId = currentTrack.id,
                        actionState = playlistActionState,
                        onBack = { openedContextTitle = null },
                        modifier = Modifier.weight(1f)
                    )
                } else when {
                    trimmedQuery.isEmpty() -> {
                        if (recentOnlineSearches.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 112.dp.sdp)
                            ) {
                                item {
                                    OnlineRecentSearchesRow(
                                        history = recentOnlineSearches,
                                        onSelectQuery = { record ->
                                            submitSearch(record.query)
                                        },
                                        onDeleteItem = { itemId ->
                                            scope.launch {
                                                onlineSearchRepo?.deleteSearchHistoryItem(itemId)
                                            }
                                        },
                                        onClearAll = {
                                            scope.launch {
                                                onlineSearchRepo?.clearSearchHistory()
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                }
                                item {
                                    OnlineIdlePromptState()
                                }
                            }
                        } else {
                            OnlineIdlePromptState()
                        }
                    }

                    isOnlineSearching && !hasAnyOnlineData -> {
                        Column(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (onlineSuggestions.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(
                                        onlineSuggestions,
                                        key = { index, suggestion -> "loading_sug_${index}_${suggestion.text}" }
                                    ) { _, suggestion ->
                                        Text(
                                            text = suggestion.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = EchoTextPrimary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(EchoSurface)
                                                .border(1.dp, EchoBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                                .clickable {
                                                    submitSearch(suggestion.text)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OnlineSearchStatusCard(
                                    isLoading = true,
                                    isOffline = false,
                                    message = "Searching online catalog for \"$trimmedQuery\"...",
                                    onRetry = null
                                )
                            }
                        }
                    }

                    errState != null && !hasAnyOnlineData -> {
                        val isOfflineError = errState.message.contains("offline", ignoreCase = true) ||
                            errState.message.contains("internet", ignoreCase = true) ||
                            errState.message.contains("network", ignoreCase = true) ||
                            errState.message.contains("connect", ignoreCase = true)
                        if (isOfflineError) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OnlineSearchStatusCard(
                                    isLoading = false,
                                    isOffline = true,
                                    message = errState.message,
                                    onRetry = if (errState.retryable) {
                                        { onlineTriggerTick++ }
                                    } else null
                                )
                            }
                        } else {
                            SearchEmptyStateBox(
                                title = "No results found",
                                subtitle = "Try another song title, artist name, or album"
                            )
                        }
                    }

                    onlineUiState is OnlineSearchUiState.Empty -> {
                        SearchEmptyStateBox(
                            title = "No online matches for \"$trimmedQuery\"",
                            subtitle = "Try another song title, artist name, or album"
                        )
                    }

                    else -> {
                        val listHorizontalMargin = 14.dp.sdp
                        val onlineListState = rememberEchoLazyListState(
                            scrollKey = "search_online_${selectedOnlineFilter.name}_$trimmedQuery",
                            itemCount = visibleTracks.size + visiblePlaylists.size + visibleAlbums.size + visibleArtists.size + 8
                        )
                        LaunchedEffect(onlineListState.isScrollInProgress) {
                            if (onlineListState.isScrollInProgress) {
                                dismissKeyboard()
                            }
                        }
                        LazyColumn(
                            state = onlineListState,
                            modifier = Modifier
                                .then(tabletWidthModifier)
                                .fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 112.dp.sdp)
                        ) {
                            if (onlineSuggestions.isNotEmpty()) {
                                item {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(
                                            onlineSuggestions,
                                            key = { index, suggestion -> "sug_${index}_${suggestion.text}" }
                                        ) { _, suggestion ->
                                            Text(
                                                text = suggestion.text,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = EchoTextPrimary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(EchoSurface)
                                                    .border(1.dp, EchoBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        submitSearch(suggestion.text)
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                            }

                            if (isOnlineSearching) {
                                item {
                                    OnlineSearchStatusCard(
                                        isLoading = true,
                                        isOffline = false,
                                        message = "Updating online catalog results...",
                                        onRetry = null,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }

                            if (isArtistFilter && visibleArtists.isNotEmpty()) {
                                item {
                                    SearchSectionHeader(
                                        title = "ARTISTS (${visibleArtists.size})",
                                        modifier = Modifier.padding(horizontal = 14.dp.sdp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp.sdp))
                                }
                                itemsIndexed(
                                    visibleArtists,
                                    key = { index, artist -> "online_art_${index}_${artist.id}" }
                                ) { _, onlineArtist ->
                                    val followedSnapshot = repository.followedArtists.collectAsState().value
                                    val isFollowed = followedSnapshot.any {
                                        it.id == onlineArtist.id ||
                                            it.name.trim().equals(onlineArtist.name.trim(), ignoreCase = true)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp.sdp, vertical = 5.dp.sdp)
                                            .clip(RoundedCornerShape(14.dp.sdp))
                                            .background(EchoSurface)
                                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp.sdp))
                                            .clickable {
                                                dismissKeyboard()
                                                val domain = Artist(
                                                    id = onlineArtist.id,
                                                    name = onlineArtist.name,
                                                    genre = onlineArtist.genre.ifBlank { "Online Artist" },
                                                    monthlyListeners = if (onlineArtist.trackCount > 0) "${onlineArtist.trackCount} tracks" else "Online",
                                                    followers = if (isFollowed) "Followed" else "Online",
                                                    bio = onlineArtist.bio.ifBlank { "Online artist on Graphene Zero." },
                                                    songCount = onlineArtist.trackCount,
                                                    photoUri = onlineArtist.artworkUrl
                                                )
                                                if (isFollowed) {
                                                    repository.setActiveArtistDetailId(domain.id)
                                                } else {
                                                    repository.setPreviewArtist(domain)
                                                }
                                                onArtistSelect(domain)
                                            }
                                            .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ArtistArtwork(
                                            imageType = "",
                                            name = onlineArtist.name,
                                            photoUri = onlineArtist.artworkUrl,
                                            modifier = Modifier.size(50.dp.sdp),
                                            cornerRadius = 25.dp.sdp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp.sdp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = onlineArtist.name,
                                                fontSize = 15.sp.ssp,
                                                fontWeight = FontWeight.Bold,
                                                color = EchoTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (onlineArtist.bio.isNotBlank()) {
                                                Text(
                                                    text = onlineArtist.bio,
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
                                                    val domain = Artist(
                                                        id = onlineArtist.id,
                                                        name = onlineArtist.name,
                                                        genre = onlineArtist.genre.ifBlank { "Online Artist" },
                                                        monthlyListeners = if (onlineArtist.trackCount > 0) "${onlineArtist.trackCount} tracks" else "Online",
                                                        followers = "Followed",
                                                        bio = onlineArtist.bio.ifBlank { "Followed online artist on Graphene Zero." },
                                                        songCount = onlineArtist.trackCount,
                                                        photoUri = onlineArtist.artworkUrl
                                                    )
                                                    val nowFollowed = repository.toggleFollowArtist(domain)
                                                    PlatformStorage.showToast(
                                                        if (nowFollowed) "Following ${onlineArtist.name}" else "Unfollowed ${onlineArtist.name}"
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

                            if (isPlaylistFilter && visiblePlaylists.isNotEmpty()) {
                                item {
                                    SearchSectionHeader(
                                        title = "PLAYLISTS (${visiblePlaylists.size})",
                                        modifier = Modifier.padding(horizontal = 14.dp.sdp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp.sdp))
                                }
                                itemsIndexed(
                                    visiblePlaylists,
                                    key = { index, pl -> "online_pl_${index}_${pl.id}" }
                                ) { _, onlinePlaylist ->
                                    SearchPlaylistRow(
                                        playlist = Playlist(
                                            id = onlinePlaylist.id,
                                            title = onlinePlaylist.title,
                                            trackCount = onlinePlaylist.trackIds.size,
                                            description = onlinePlaylist.description
                                        ),
                                        artworkUrl = onlinePlaylistArtById[onlinePlaylist.id].orEmpty(),
                                        onClick = {
                                            dismissKeyboard()
                                            openedContextTitle = onlinePlaylist.title
                                            openedContextSubtitle = onlinePlaylist.description.ifBlank { "Online Playlist" }
                                            openedContextTracks = emptyList()
                                            contextDetailError = null
                                            isLoadingContextDetail = true
                                            scope.launch {
                                                val rawPl = rawOnlinePlaylists.firstOrNull { it.stableCompositeId == onlinePlaylist.id }
                                                val provider = rawPl?.let { GrapheneServices.providerRegistry?.getProvider(it.provider) }
                                                    ?: GrapheneServices.providerRegistry?.activeConfiguredProviders()?.firstOrNull()
                                                val loaded = if (provider != null && rawPl != null) {
                                                    when (val browseRes = provider.fetchPlaylistTracks(rawPl.id, limit = 50)) {
                                                        is AppResult.Success -> browseRes.data
                                                        else -> emptyList()
                                                    }
                                                } else emptyList()
                                                val resolved = if (loaded.isNotEmpty()) {
                                                    loaded
                                                } else if (provider != null) {
                                                    (provider.searchTracks(onlinePlaylist.title, limit = 25, offset = 0) as? AppResult.Success)
                                                        ?.data?.items.orEmpty()
                                                } else emptyList()
                                                openedContextTracks = resolved
                                                contextDetailError = if (resolved.isEmpty()) "No playable tracks found in playlist" else null
                                                isLoadingContextDetail = false
                                            }
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp.sdp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp.sdp))
                                }
                            }

                            if (isAlbumFilter && visibleAlbums.isNotEmpty()) {
                                item {
                                    SearchSectionHeader(
                                        title = "ALBUMS (${visibleAlbums.size})",
                                        modifier = Modifier.padding(horizontal = 14.dp.sdp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp.sdp))
                                }
                                itemsIndexed(
                                    visibleAlbums,
                                    key = { index, alb -> "online_alb_${index}_${alb.id}" }
                                ) { _, onlineAlbum ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp.sdp, vertical = 5.dp.sdp)
                                            .clip(RoundedCornerShape(14.dp.sdp))
                                            .background(EchoSurface)
                                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp.sdp))
                                            .clickable {
                                                dismissKeyboard()
                                                openedContextTitle = onlineAlbum.title
                                                openedContextSubtitle = buildString {
                                                    if (onlineAlbum.artist.isNotBlank()) append(onlineAlbum.artist)
                                                    if (onlineAlbum.releaseYear > 0) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append(onlineAlbum.releaseYear)
                                                    }
                                                }.ifBlank { "Online Album" }
                                                openedContextTracks = emptyList()
                                                contextDetailError = null
                                                isLoadingContextDetail = true
                                                scope.launch {
                                                    val rawAlb = rawOnlineAlbums.firstOrNull { it.stableCompositeId == onlineAlbum.id }
                                                    val provider = rawAlb?.let { GrapheneServices.providerRegistry?.getProvider(it.provider) }
                                                        ?: GrapheneServices.providerRegistry?.activeConfiguredProviders()?.firstOrNull()
                                                    val loaded = if (provider != null && rawAlb != null) {
                                                        when (val browseRes = provider.fetchAlbumTracks(rawAlb.id, rawAlb.artistName, limit = 50)) {
                                                            is AppResult.Success -> browseRes.data
                                                            else -> emptyList()
                                                        }
                                                    } else emptyList()
                                                    val resolved = if (loaded.isNotEmpty()) {
                                                        loaded
                                                    } else if (provider != null) {
                                                        (provider.searchTracks("${onlineAlbum.artist} ${onlineAlbum.title}".trim(), limit = 25, offset = 0) as? AppResult.Success)
                                                            ?.data?.items.orEmpty()
                                                    } else emptyList()
                                                    openedContextTracks = resolved
                                                    contextDetailError = if (resolved.isEmpty()) "No playable tracks found in album" else null
                                                    isLoadingContextDetail = false
                                                }
                                            }
                                            .padding(horizontal = 12.dp.sdp, vertical = 10.dp.sdp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MusicArtwork(
                                            track = Track(
                                                id = onlineAlbum.id,
                                                title = onlineAlbum.title,
                                                artist = onlineAlbum.artist,
                                                album = onlineAlbum.title,
                                                durationSeconds = 180,
                                                artworkUri = onlineAlbum.artworkUrl
                                            ),
                                            modifier = Modifier.size(56.dp.sdp),
                                            cornerRadius = 10.dp.sdp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp.sdp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = onlineAlbum.title,
                                                fontFamily = getFontFamilyFor(onlineAlbum.title),
                                                fontSize = 15.5.sp.ssp,
                                                fontWeight = FontWeight.Bold,
                                                color = EchoTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val albumSub = buildString {
                                                append(onlineAlbum.artist)
                                                if (onlineAlbum.releaseYear > 0) append(" • ${onlineAlbum.releaseYear}")
                                            }
                                            if (albumSub.isNotBlank()) {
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
                            }

                            if (isTrackFilter && visibleTracks.isNotEmpty()) {
                                val renderTrackItem: @Composable (TrackItem, Boolean) -> Unit = { song, showDiv ->
                                    val providerTrack = providerTrackById[song.id]
                                    val downloadId = providerTrack?.let {
                                        DownloadHelpers.buildDownloadId(it.provider, it.id)
                                    }
                                    val dlRecord = downloadId?.let { downloadsByDownloadId[it] }
                                    val isCurrentResolving =
                                        (playbackUiState.isResolvingStream || playbackUiState.isBuffering) &&
                                            playbackUiState.currentTrack?.id == song.id
                                    OnlineSongRow(
                                        track = song,
                                        providerTrack = providerTrack,
                                        isPlaying = currentTrack.id == song.id,
                                        isResolvingStream = isCurrentResolving,
                                        downloadRecord = dlRecord,
                                        showDivider = showDiv,
                                        onClick = {
                                            dismissKeyboard()
                                            if (providerTrack != null) {
                                                if (!providerTrack.isFullTrackStreamAllowed) {
                                                    PlatformStorage.showToast("Full-track streaming is unavailable for this track")
                                                } else {
                                                    val asVideo = providerTrack.isVideo || selectedOnlineFilter == SearchFilterType.VIDEOS
                                                    val targetTrack = if (asVideo) {
                                                        providerTrack.copy(
                                                            isVideo = true,
                                                            streamUrl = com.echo.musicplayer.music.playback.buildGrapheneStreamUri(
                                                                providerTrack.provider,
                                                                providerTrack.id,
                                                                preferVideo = true
                                                            )
                                                        )
                                                    } else providerTrack
                                                    val exactQueue = visibleProviderTracks.map { item ->
                                                        if (item.stableCompositeId == targetTrack.stableCompositeId) targetTrack else item
                                                    }
                                                    playbackController.playOnlineTrack(targetTrack, exactQueue)
                                                    if (asVideo) {
                                                        com.echo.musicplayer.settings.EchoPreferencesManager.instance.setVideoInPlayer(true)
                                                    }
                                                    onOpenNowPlaying()
                                                }
                                            } else if (song.streamUrl.startsWith("http")) {
                                                playbackController.playTrack(song, visibleTracks)
                                                onOpenNowPlaying()
                                            } else {
                                                PlatformStorage.showToast("No authorized audio stream URL available")
                                            }
                                        },
                                        onWatchVideoClick = if (providerTrack != null && providerTrack.isFullTrackStreamAllowed) {
                                            {
                                                dismissKeyboard()
                                                val videoTrack = providerTrack.copy(
                                                    isVideo = true,
                                                    streamUrl = com.echo.musicplayer.music.playback.buildGrapheneStreamUri(
                                                        providerTrack.provider,
                                                        providerTrack.id,
                                                        preferVideo = true
                                                    )
                                                )
                                                val exactQueue = visibleProviderTracks.map { item ->
                                                    if (item.stableCompositeId == videoTrack.stableCompositeId) videoTrack else item
                                                }
                                                playbackController.playOnlineTrack(videoTrack, exactQueue)
                                                com.echo.musicplayer.settings.EchoPreferencesManager.instance.setVideoInPlayer(true)
                                                onOpenNowPlaying()
                                            }
                                        } else null,
                                        onDownloadAction = {
                                            dismissKeyboard()
                                            val trackTarget = providerTrack ?: return@OnlineSongRow
                                            val mgr = musicDownloadManager ?: return@OnlineSongRow
                                            if (!trackTarget.isDownloadAuthorized) {
                                                PlatformStorage.showToast("Stream Only — artist disabled downloads (${trackTarget.licenseLabel})")
                                                return@OnlineSongRow
                                            }
                                            scope.launch {
                                                when (dlRecord?.status) {
                                                    null,
                                                    DownloadStatus.CANCELLED -> {
                                                        val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
                                                        if (prefs.downloadFolderTreeUri.value.isBlank() &&
                                                            !prefs.hasPromptedDownloadFolder.value
                                                        ) {
                                                            pendingDownloadFolderTarget = trackTarget
                                                        } else {
                                                            val res = mgr.enqueueDownload(trackTarget)
                                                            if (res is AppResult.Error) {
                                                                PlatformStorage.showToast(res.error.userMessage)
                                                            }
                                                        }
                                                    }
                                                    DownloadStatus.QUEUED -> mgr.cancelDownload(dlRecord.downloadId)
                                                    DownloadStatus.DOWNLOADING -> mgr.pauseDownload(dlRecord.downloadId)
                                                    DownloadStatus.PAUSED -> mgr.resumeDownload(dlRecord.downloadId)
                                                    DownloadStatus.FAILED -> mgr.retryDownload(dlRecord.downloadId)
                                                    DownloadStatus.COMPLETED -> PlatformStorage.showToast("Saved in Music/Graphene Zero/")
                                                }
                                            }
                                        },
                                        onMoreClick = {
                                            dismissKeyboard()
                                            if (providerTrack != null) {
                                                selectedDetailsOnlineTrack = providerTrack
                                            } else {
                                                val cachedCover = PlatformStorage.getCachedSongCoverPath(song.id, "")
                                                selectedMoreOnlineTrack = providerTrack
                                                selectedMoreTrack = song.toLegacyTrack().let { legacy ->
                                                    if (!cachedCover.isNullOrBlank()) legacy.copy(artworkUri = cachedCover) else legacy
                                                }
                                            }
                                        }
                                    )
                                }
                                item {
                                    SearchSectionHeader(
                                        title = if (selectedOnlineFilter == SearchFilterType.VIDEOS) {
                                            "VIDEOS (${visibleTracks.size})"
                                        } else {
                                            "SONGS (${visibleTracks.size})"
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp.sdp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp.sdp))
                                }
                                if (windowInfo.isTablet && windowInfo.isLandscape) {
                                    val chunkedTracks = visibleTracks.chunked(2)
                                    itemsIndexed(
                                        chunkedTracks,
                                        key = { rowIdx, row -> "online_grid_${selectedOnlineFilter.name}_${rowIdx}_${row.firstOrNull()?.id.orEmpty()}" }
                                    ) { _, rowTracks ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = listHorizontalMargin, vertical = 5.dp.sdp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
                                        ) {
                                            rowTracks.forEach { song ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(16.dp.sdp))
                                                        .background(EchoSurface)
                                                        .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(16.dp.sdp))
                                                ) {
                                                    renderTrackItem(song, false)
                                                }
                                            }
                                            repeat((2 - rowTracks.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                } else {
                                    echoRoundedContainerItems(
                                        itemsList = visibleTracks,
                                        keyPrefix = "search_online_songs_${selectedOnlineFilter.name}",
                                        horizontalMargin = listHorizontalMargin,
                                        itemKey = { index, song -> "online_${selectedOnlineFilter.name}_${index}_${song.id}" },
                                        contentType = "online_song_row"
                                    ) { index, song ->
                                        renderTrackItem(song, index < visibleTracks.lastIndex)
                                    }
                                }
                            }

                            if (onlineSuccess?.hasMore == true && hasAnyOnlineData) {
                                item {
                                    EchoLoadMoreButton(
                                        isLoadingMore = isLoadingMoreOnline,
                                        onClick = {
                                            val repo = onlineSearchRepo ?: return@EchoLoadMoreButton
                                            scope.launch {
                                                isLoadingMoreOnline = true
                                                repo.search(
                                                    query = trimmedQuery,
                                                    filterType = selectedOnlineFilter,
                                                    loadMore = true
                                                )
                                                isLoadingMoreOnline = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

        EchoOnlineActionDialogs(
            state = playlistActionState,
            repository = repository
        )

        // Phase 6 Online Song Details Sheet
        selectedDetailsOnlineTrack?.let { detailTrack ->
            val dlId = DownloadHelpers.buildDownloadId(detailTrack.provider, detailTrack.id)
            val dlRecord = downloadsByDownloadId[dlId]
            OnlineSongDetailsSheet(
                track = detailTrack,
                downloadRecord = dlRecord,
                onPlay = {
                    dismissKeyboard()
                    if (detailTrack.isFullTrackStreamAllowed) {
                        playbackController.playOnlineTrack(detailTrack, providerTracks.ifEmpty { listOf(detailTrack) })
                        onOpenNowPlaying()
                    } else {
                        PlatformStorage.showToast("Full-track streaming is unavailable for this track")
                    }
                },
                onAddToQueue = {
                    if (detailTrack.isFullTrackStreamAllowed) {
                        playbackController.addToQueue(detailTrack.toPlayableTrack())
                        PlatformStorage.showToast("Added \"${detailTrack.title}\" to queue")
                    } else {
                        PlatformStorage.showToast("Full-track streaming unavailable")
                    }
                },
                onDownloadAction = {
                    val mgr = musicDownloadManager ?: return@OnlineSongDetailsSheet
                    if (!detailTrack.isDownloadAuthorized) return@OnlineSongDetailsSheet
                    scope.launch {
                        when (dlRecord?.status) {
                            null, DownloadStatus.CANCELLED -> {
                                val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
                                if (prefs.downloadFolderTreeUri.value.isBlank() &&
                                    !prefs.hasPromptedDownloadFolder.value
                                ) {
                                    pendingDownloadFolderTarget = detailTrack
                                } else {
                                    val res = mgr.enqueueDownload(detailTrack)
                                    if (res is AppResult.Error) {
                                        PlatformStorage.showToast(res.error.userMessage)
                                    }
                                }
                            }
                            DownloadStatus.QUEUED -> mgr.cancelDownload(dlRecord.downloadId)
                            DownloadStatus.DOWNLOADING -> mgr.pauseDownload(dlRecord.downloadId)
                            DownloadStatus.PAUSED -> mgr.resumeDownload(dlRecord.downloadId)
                            DownloadStatus.FAILED -> mgr.retryDownload(dlRecord.downloadId)
                            DownloadStatus.COMPLETED -> PlatformStorage.showToast("Saved in Music/Graphene Zero/")
                        }
                    }
                },
                onOpenMoreActions = {
                    val cachedCover = PlatformStorage.getCachedSongCoverPath(detailTrack.stableCompositeId, "")
                    selectedMoreOnlineTrack = detailTrack
                    selectedMoreTrack = detailTrack.toTrackItem().toLegacyTrack().let { legacy ->
                        if (!cachedCover.isNullOrBlank()) legacy.copy(artworkUri = cachedCover) else legacy
                    }
                },
                onDismiss = { selectedDetailsOnlineTrack = null }
            )
        }

        // More Options Menu for local & online tracks inside Search
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onlineTrack = selectedMoreOnlineTrack?.toTrackItem(),
                onDismiss = {
                    selectedMoreTrack = null
                    selectedMoreOnlineTrack = null
                },
                onPlayNext = {
                    dismissKeyboard()
                    val online = selectedMoreOnlineTrack
                    if (online != null) {
                        if (online.isFullTrackStreamAllowed) {
                            playbackController.playOnlineTrack(online, providerTracks.ifEmpty { listOf(online) })
                            onOpenNowPlaying()
                        } else {
                            PlatformStorage.showToast("Full-track streaming unavailable")
                        }
                    } else {
                        val item = track.toTrackItem()
                        val preserved = onlineSongs.ifEmpty { listOf(item) }
                        playbackController.playTrack(item, if (preserved.any { it.id == item.id }) preserved else listOf(item) + preserved)
                        onOpenNowPlaying()
                    }
                },
                onAddToPlaylist = {
                    val target = track
                    selectedMoreTrack = null
                    selectedMoreOnlineTrack = null
                    selectedTrackForPlaylist = target
                    showAddToPlaylist = true
                },
                onWatchVideo = {
                    selectedDetailsOnlineTrack = null
                    onOpenNowPlaying()
                },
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

        pendingDownloadFolderTarget?.let { target ->
            com.echo.musicplayer.music.ui.downloads.DownloadDestinationPromptDialog(
                trackTitle = target.title,
                isVideo = target.isVideo,
                onProceedWithDownload = {
                    val mgr = musicDownloadManager ?: return@DownloadDestinationPromptDialog
                    scope.launch {
                        val res = mgr.enqueueDownload(target)
                        if (res is AppResult.Error) {
                            PlatformStorage.showToast(res.error.userMessage)
                        } else {
                            PlatformStorage.showToast("Downloading \"${target.title}\"")
                        }
                    }
                },
                onDismiss = { pendingDownloadFolderTarget = null }
            )
        }
    }
}

@Composable
private fun SearchEmptyStateBox(
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(EchoSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = EchoTextSecondary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = EchoTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun OnlineIdlePromptState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(EchoSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Search Online Music",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Enter a song or artist above to stream tracks or download them into your local library.",
                fontSize = 12.5.sp,
                color = EchoTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

private suspend fun resolveOnlineTrackStream(
    track: TrackItem,
    onlineCatalogRepo: com.echo.musicplayer.domain.repository.OnlineCatalogRepository?
): TrackItem? {
    val direct = track.streamUrl.ifBlank { track.contentUri }
    if (direct.startsWith("https://", ignoreCase = true) ||
        direct.startsWith("http://", ignoreCase = true)
    ) {
        return track.copy(streamUrl = direct, contentUri = direct)
    }
    if (onlineCatalogRepo != null && onlineCatalogRepo.isAuthorizedStreamEndpointConfigured()) {
        val resolved = onlineCatalogRepo.resolveAuthorizedStreamUrl(track.id).getOrNull()
        if (!resolved.isNullOrBlank()) {
            return track.copy(streamUrl = resolved, contentUri = resolved)
        }
    }
    return null
}

@Composable
internal fun OnlineSongRow(
    track: TrackItem,
    providerTrack: OnlineTrack?,
    isPlaying: Boolean,
    isResolvingStream: Boolean,
    downloadRecord: DownloadedTrackRecord?,
    showDivider: Boolean,
    onClick: () -> Unit,
    onDownloadAction: () -> Unit,
    onMoreClick: () -> Unit,
    onWatchVideoClick: (() -> Unit)? = null
) {
    val rowFocusManager = LocalFocusManager.current
    val rowKeyboardController = LocalSoftwareKeyboardController.current
    val dismissRowKeyboard: () -> Unit = {
        rowFocusManager.clearFocus(force = true)
        rowKeyboardController?.hide()
    }
    var cachedCoverPath by remember(track.id) {
        mutableStateOf(PlatformStorage.getCachedSongCoverPath(track.id, ""))
    }
    LaunchedEffect(track.id, track.artworkUrl, providerTrack?.isVideo) {
        if (cachedCoverPath.isNullOrBlank()) {
            val rawId = track.id.removePrefix("youtube_music_").trim()
            val candidates = buildList {
                if (track.artworkUrl.isNotBlank()) add(track.artworkUrl)
                if (providerTrack?.isVideo == true && rawId.length in 8..16 && !rawId.contains(" ")) {
                    add("https://i.ytimg.com/vi/$rawId/maxresdefault.jpg")
                    add("https://i.ytimg.com/vi/$rawId/sddefault.jpg")
                    add("https://i.ytimg.com/vi/$rawId/hqdefault.jpg")
                }
            }.distinct()
            for (url in candidates) {
                val bytes = PlatformHttpClient.getBytes(url)
                if (bytes != null && ArtworkCache.isValidImageBytes(bytes)) {
                    val saved = PlatformStorage.saveSongCoverFile(
                        trackId = track.id,
                        bytes = bytes,
                        isMonogramFallback = false
                    )
                    if (!saved.isNullOrBlank()) {
                        cachedCoverPath = saved
                        break
                    }
                }
            }
        }
    }

    val previewTrack = remember(track, cachedCoverPath) {
        val legacy = track.toLegacyTrack()
        if (!cachedCoverPath.isNullOrBlank()) legacy.copy(artworkUri = cachedCoverPath!!) else legacy
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isPlaying) EchoSurfaceVariant else Color.Transparent)
                .clickable {
                    dismissRowKeyboard()
                    onClick()
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                MusicArtwork(
                    track = previewTrack,
                    modifier = Modifier.size(62.dp),
                    cornerRadius = 12.dp
                )
                if (isResolvingStream) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        GrapheneLoadingAnimation(
                            size = 42.dp,
                            cornerRadius = 10.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = getFontFamilyFor(track.title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(tint = EchoTextSecondary)
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    val subtitle = if (track.album.isNotBlank()) {
                        "${track.artist} • ${track.album}"
                    } else {
                        track.artist
                    }
                    Text(
                        text = subtitle,
                        fontFamily = getFontFamilyFor(subtitle),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = EchoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (providerTrack != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OnlineProviderLicenseBadge(
                        providerLabel = providerTrack.provider.displayName,
                        licenseLabel = providerTrack.licenseLabel
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (providerTrack != null && providerTrack.isFullTrackStreamAllowed && onWatchVideoClick != null) {
                IconButton(
                    onClick = onWatchVideoClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SmartDisplay,
                        contentDescription = "Watch Video",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            // Conditional Download Action (Download / Queued / Downloading % / Paused / Downloaded / Retry) or Stream Only badge
            if (providerTrack != null) {
                OnlineTrackDownloadOrLicenseControl(
                    track = providerTrack,
                    record = downloadRecord,
                    onActionClick = onDownloadAction
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Song options",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (track.durationSeconds > 0) {
                    Text(
                        text = track.durationFormatted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextSecondary
                    )
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 86.dp, end = 12.dp),
                thickness = 0.8.dp,
                color = EchoBorder.copy(alpha = 0.15f)
            )
        }
    }
}

@Composable
private fun OnlineDownloadButton(
    state: DownloadState,
    hasPlayableStream: Boolean,
    onClick: () -> Unit
) {
    when (state) {
        is DownloadState.Idle,
        is DownloadState.Cancelled -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant.copy(alpha = if (hasPlayableStream) 1f else 0.65f))
                    .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { onClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Download",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }

        is DownloadState.Queued -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onClick() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = EchoTextSecondary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Queued",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EchoTextSecondary
                )
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel queued download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        is DownloadState.Downloading -> {
            val pct = state.progressPercent
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoTextPrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable { onClick() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    progress = { state.progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = EchoTextPrimary,
                    trackColor = EchoBorder.copy(alpha = 0.4f)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "$pct%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = "Pause download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        is DownloadState.Paused -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoBorder, RoundedCornerShape(10.dp))
                    .clickable { onClick() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Resume",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }

        is DownloadState.Completed -> {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(EchoSurfaceVariant.copy(alpha = 0.65f))
                    .clickable { onClick() }
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = Color(0xFFADA5A9),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        is DownloadState.Failed -> {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoBorder, RoundedCornerShape(10.dp))
                    .clickable { onClick() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Retry download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Retry",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

@Composable
internal fun OnlineArtistResultCard(
    artist: ArtistItem,
    onClick: () -> Unit,
    isFollowed: Boolean? = null,
    onToggleFollow: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtistArtwork(
            name = artist.name,
            photoUri = artist.artworkUrl,
            modifier = Modifier.size(88.dp),
            cornerRadius = 44.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = artist.name,
            fontFamily = getFontFamilyFor(artist.name),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = EchoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = artist.genre.ifBlank { "Artist" },
            fontSize = 10.5.sp,
            color = EchoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (isFollowed != null && onToggleFollow != null) {
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isFollowed) EchoSurfaceVariant else EchoSurface)
                    .border(1.dp, EchoBorder.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleFollow)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (isFollowed) "Following" else "+ Follow",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

@Composable
internal fun OnlineAlbumResultCard(
    album: AlbumItem,
    onClick: () -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    Column(
        modifier = Modifier
            .width(114.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.45f)), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        MusicArtwork(
            track = Track(
                id = album.id,
                title = album.title,
                artist = album.artist,
                album = album.title,
                durationSeconds = 180,
                artworkUri = album.artworkUrl
            ),
            modifier = Modifier.size(98.dp),
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = album.title,
            fontFamily = getFontFamilyFor(album.title),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = EchoTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = album.artist,
            fontFamily = getFontFamilyFor(album.artist),
            fontSize = 10.5.sp,
            color = EchoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun OnlineSearchStatusCard(
    isLoading: Boolean,
    isOffline: Boolean,
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val glassSurface = LocalAppGlassSurface.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.5f)), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLoading) {
            GrapheneLoadingAnimation(
                size = 36.dp,
                cornerRadius = 10.dp
            )
        } else {
            Icon(
                imageVector = if (isOffline) Icons.Rounded.CloudOff else Icons.Rounded.Search,
                contentDescription = null,
                tint = EchoTextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = message,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = EchoTextSecondary,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onRetry() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Retry",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

@Composable
internal fun SearchSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = EchoTextSecondary,
        modifier = modifier
    )
}

@Composable
internal fun SearchAlbumRow(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassSurface = LocalAppGlassSurface.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.4f)), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicArtwork(
            track = Track(
                id = "alb_${album.id}",
                title = album.title,
                artist = album.artist,
                album = album.title,
                durationSeconds = 180,
                primaryColor = album.primaryColor,
                secondaryColor = album.secondaryColor,
                artworkUri = album.coverUri
            ),
            modifier = Modifier.size(48.dp),
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                fontFamily = getFontFamilyFor(album.title),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val albumSubtitle = "${album.artist} • ${album.trackCount} tracks"
            Text(
                text = albumSubtitle,
                fontFamily = getFontFamilyFor(albumSubtitle),
                fontSize = 12.sp,
                color = EchoTextSecondary
            )
        }
    }
}

@Composable
internal fun SearchPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artworkUrl: String = ""
) {
    val glassSurface = LocalAppGlassSurface.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.4f)), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (artworkUrl.isNotBlank()) {
            MusicArtwork(
                track = Track(
                    id = "pl_${playlist.id}",
                    title = playlist.title,
                    artist = playlist.description,
                    album = playlist.title,
                    durationSeconds = 180,
                    artworkUri = artworkUrl
                ),
                modifier = Modifier.size(48.dp),
                cornerRadius = 10.dp
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                fontFamily = getFontFamilyFor(playlist.title),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val plSubtitle = if (playlist.trackCount > 0) {
                "${playlist.trackCount} tracks • ${playlist.description}"
            } else {
                playlist.description.ifBlank { "Playlist" }
            }
            Text(
                text = plSubtitle,
                fontSize = 11.5.sp,
                color = EchoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
