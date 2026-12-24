package com.echo.musicplayer.music.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.domain.SearchPageResult
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class SearchContextScope(val filterType: SearchFilterType) {
    ALL(SearchFilterType.ALL),
    SONGS_ONLY(SearchFilterType.SONGS),
    ARTISTS_ONLY(SearchFilterType.ARTISTS),
    ALBUMS_ONLY(SearchFilterType.ALBUMS),
    PLAYLISTS_ONLY(SearchFilterType.PLAYLISTS)
}

data class ScopedSearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val tracks: List<OnlineTrack> = emptyList(),
    val artists: List<OnlineArtist> = emptyList(),
    val albums: List<OnlineAlbum> = emptyList(),
    val playlists: List<OnlinePlaylist> = emptyList(),
    val hasMore: Boolean = false,
    val contextDetailTitle: String? = null,
    val contextDetailSubtitle: String? = null,
    val contextDetailArtworkUrl: String = "",
    val isContextDetailLoading: Boolean = false,
    val contextDetailError: String? = null,
    val contextDetailTracks: List<OnlineTrack> = emptyList()
) {
    val hasAnyResults: Boolean
        get() = tracks.isNotEmpty() || artists.isNotEmpty() || albums.isNotEmpty() || playlists.isNotEmpty()
}

/**
 * Isolated per-page online search controller so searching inside Home, Downloads/Library,
 * Artist, Album, or Playlist queries only that context's media type and never leaks results across pages.
 */
@Stable
class ScopedOnlineSearchController(
    private val contextScope: SearchContextScope,
    private val providerRegistry: MusicProviderRegistry?,
    private val coroutineScope: CoroutineScope
) {
    var query by mutableStateOf("")
        private set

    var selectedFilter by mutableStateOf(
        if (contextScope == SearchContextScope.ALL) SearchFilterType.SONGS else contextScope.filterType
    )
        private set

    var uiState by mutableStateOf(ScopedSearchUiState())
        private set

    private var activeJob: Job? = null
    private var contextJob: Job? = null
    private var nextOffset: Int = 0

    fun updateFilter(newFilter: SearchFilterType) {
        if (selectedFilter == newFilter && uiState.contextDetailTitle == null) return
        selectedFilter = newFilter
        uiState = uiState.copy(contextDetailTitle = null, contextDetailTracks = emptyList())
        activeJob?.cancel()
        nextOffset = 0
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            activeJob = coroutineScope.launch {
                executeSearch(trimmed, loadMore = false)
            }
        }
    }

    fun updateQuery(newQuery: String, immediate: Boolean = false) {
        query = newQuery
        activeJob?.cancel()

        val trimmed = newQuery.trim()
        if (trimmed.length < 2) {
            nextOffset = 0
            uiState = ScopedSearchUiState(query = newQuery)
            return
        }

        activeJob = coroutineScope.launch {
            if (!immediate) delay(300L)
            executeSearch(trimmed, loadMore = false)
        }
    }

    fun loadMore() {
        val trimmed = query.trim()
        if (trimmed.length < 2 || uiState.isLoading || uiState.isLoadingMore || !uiState.hasMore) return
        activeJob?.cancel()
        activeJob = coroutineScope.launch {
            executeSearch(trimmed, loadMore = true)
        }
    }

    fun openContextTracks(
        title: String,
        subtitle: String,
        artworkUrl: String,
        searchQueryForTracks: String,
        playlistId: String? = null,
        albumId: String? = null,
        artistId: String? = null,
        artistName: String = ""
    ) {
        contextJob?.cancel()
        uiState = uiState.copy(
            contextDetailTitle = title,
            contextDetailSubtitle = subtitle,
            contextDetailArtworkUrl = artworkUrl,
            isContextDetailLoading = true,
            contextDetailError = null,
            contextDetailTracks = emptyList()
        )
        val resolvedRegistry = providerRegistry ?: run {
            GrapheneServices.providerRegistry
        }
        contextJob = coroutineScope.launch {
            val activeReg = resolvedRegistry ?: withTimeoutOrNull(2_000L) {
                GrapheneServices.servicesReady.first { it }
                GrapheneServices.providerRegistry
            }
            val providers = activeReg?.activeConfiguredProviders().orEmpty()
            if (providers.isEmpty()) {
                uiState = uiState.copy(
                    isContextDetailLoading = false,
                    contextDetailError = "No results found"
                )
                return@launch
            }
            val found = mutableListOf<OnlineTrack>()
            var errMsg: String? = null
            val primaryYtm = providers.firstOrNull { it.source == ProviderSource.YOUTUBE_MUSIC }
            if (primaryYtm != null) {
                when {
                    !playlistId.isNullOrBlank() -> {
                        when (val res = primaryYtm.fetchPlaylistTracks(playlistId, limit = 50)) {
                            is AppResult.Success -> found += res.data
                            is AppResult.Error -> errMsg = res.error.userMessage
                            AppResult.Loading -> Unit
                        }
                    }
                    !albumId.isNullOrBlank() -> {
                        when (val res = primaryYtm.fetchAlbumTracks(albumId, artistName.ifBlank { title }, limit = 50)) {
                            is AppResult.Success -> found += res.data
                            is AppResult.Error -> errMsg = res.error.userMessage
                            AppResult.Loading -> Unit
                        }
                    }
                    !artistId.isNullOrBlank() || artistName.isNotBlank() -> {
                        when (val res = primaryYtm.fetchArtistTopTracks(artistId.orEmpty(), artistName.ifBlank { title }, limit = 30)) {
                            is AppResult.Success -> found += res.data.second
                            is AppResult.Error -> errMsg = res.error.userMessage
                            AppResult.Loading -> Unit
                        }
                    }
                }
            }
            if (found.isEmpty() && searchQueryForTracks.isNotBlank()) {
                val searchProviders = if (primaryYtm != null) listOf(primaryYtm) else providers
                coroutineScope {
                    searchProviders.map { provider ->
                        async { provider.searchTracks(searchQueryForTracks.trim(), limit = 25, offset = 0) }
                    }.awaitAll().forEach { res ->
                        when (res) {
                            is AppResult.Success -> found += res.data.items
                            is AppResult.Error -> if (errMsg == null) errMsg = res.error.userMessage
                            AppResult.Loading -> Unit
                        }
                    }
                }
            }
            val deduped = found.distinctBy { it.stableCompositeId }
            uiState = uiState.copy(
                isContextDetailLoading = false,
                contextDetailError = if (deduped.isEmpty()) errMsg ?: "No playable tracks found" else null,
                contextDetailTracks = deduped
            )
        }
    }

    fun closeContextTracks() {
        contextJob?.cancel()
        uiState = uiState.copy(
            contextDetailTitle = null,
            contextDetailSubtitle = null,
            contextDetailArtworkUrl = "",
            isContextDetailLoading = false,
            contextDetailError = null,
            contextDetailTracks = emptyList()
        )
    }

    fun clear() {
        activeJob?.cancel()
        contextJob?.cancel()
        query = ""
        nextOffset = 0
        uiState = ScopedSearchUiState()
    }

    private suspend fun resolveActiveProviders(): List<com.echo.musicplayer.music.providers.MusicProvider> {
        val currentRegistry = GrapheneServices.providerRegistry ?: providerRegistry
        if (currentRegistry != null) {
            val active = currentRegistry.activeConfiguredProviders()
            if (active.isNotEmpty()) return active
        }
        return withTimeoutOrNull(2_000L) {
            GrapheneServices.servicesReady.first { it }
            (GrapheneServices.providerRegistry ?: providerRegistry)?.activeConfiguredProviders().orEmpty()
        }.orEmpty()
    }

    private suspend fun executeSearch(trimmedQuery: String, loadMore: Boolean) {
        val offset = if (loadMore) nextOffset else 0
        uiState = if (loadMore) {
            uiState.copy(isLoadingMore = true, errorMessage = null)
        } else {
            uiState.copy(
                query = trimmedQuery,
                isLoading = true,
                errorMessage = null,
                contextDetailTitle = null,
                contextDetailTracks = emptyList()
            )
        }

        val providers = resolveActiveProviders()
        if (providers.isEmpty()) {
            uiState = uiState.copy(
                query = trimmedQuery,
                isLoading = false,
                isLoadingMore = false,
                errorMessage = null
            )
            return
        }

        val effectiveFilter = if (contextScope == SearchContextScope.ALL) {
            selectedFilter
        } else {
            contextScope.filterType
        }
        val limit = 18

        var tracksOut = if (loadMore && (effectiveFilter == SearchFilterType.SONGS || effectiveFilter == SearchFilterType.VIDEOS)) {
            uiState.tracks
        } else emptyList()
        var artistsOut = if (loadMore && effectiveFilter == SearchFilterType.ARTISTS) uiState.artists else emptyList()
        var albumsOut = if (loadMore && effectiveFilter == SearchFilterType.ALBUMS) uiState.albums else emptyList()
        var playlistsOut = if (loadMore && effectiveFilter == SearchFilterType.PLAYLISTS) uiState.playlists else emptyList()
        var hasMoreAny = false
        var errMsg: String? = null

        fun <T> pickYtmPriority(
            resultsByProvider: Map<ProviderSource, AppResult<SearchPageResult<T>>>
        ): Pair<List<T>, Boolean> {
            val ytmRes = resultsByProvider[ProviderSource.YOUTUBE_MUSIC]
            if (ytmRes is AppResult.Success && ytmRes.data.items.isNotEmpty()) {
                return ytmRes.data.items to ytmRes.data.hasMore
            }
            val collected = mutableListOf<T>()
            var more = false
            resultsByProvider.forEach { (_, res) ->
                when (res) {
                    is AppResult.Success -> {
                        collected += res.data.items
                        if (res.data.hasMore) more = true
                    }
                    is AppResult.Error -> if (errMsg == null) errMsg = res.error.userMessage
                    AppResult.Loading -> Unit
                }
            }
            if (ytmRes is AppResult.Error && collected.isEmpty() && errMsg == null) {
                errMsg = ytmRes.error.userMessage
            }
            return collected to more
        }

        try {
            val ytmProvider = providers.firstOrNull { it.source == ProviderSource.YOUTUBE_MUSIC }
            val fallbackProviders = providers.filter { it.source != ProviderSource.YOUTUBE_MUSIC }

            suspend fun <T> runPrioritySearch(
                block: suspend (com.echo.musicplayer.music.providers.MusicProvider) -> AppResult<SearchPageResult<T>>
            ): Pair<List<T>, Boolean> {
                val resultsByProvider = linkedMapOf<ProviderSource, AppResult<SearchPageResult<T>>>()
                if (ytmProvider != null) {
                    val ytmRes = block(ytmProvider)
                    resultsByProvider[ProviderSource.YOUTUBE_MUSIC] = ytmRes
                    if (ytmRes is AppResult.Success && ytmRes.data.items.isNotEmpty()) {
                        return ytmRes.data.items to ytmRes.data.hasMore
                    }
                    val ytmOffline = (ytmRes as? AppResult.Error)?.error is com.echo.musicplayer.core.NetworkError.Offline
                    if (ytmOffline) {
                        errMsg = (ytmRes as AppResult.Error).error.userMessage
                        return emptyList<T>() to false
                    }
                }
                if (fallbackProviders.isNotEmpty()) {
                    coroutineScope {
                        fallbackProviders.map { p ->
                            async {
                                p.source to withTimeoutOrNull(3_000L) { block(p) }
                            }
                        }.awaitAll().forEach { (src, res) ->
                            if (res != null) resultsByProvider[src] = res
                        }
                    }
                }
                return pickYtmPriority(resultsByProvider)
            }

            when (effectiveFilter) {
                SearchFilterType.SONGS, SearchFilterType.ALL -> {
                    val (items, more) = runPrioritySearch { p -> p.searchTracks(trimmedQuery, limit = limit, offset = offset) }
                    tracksOut = (tracksOut + items).distinctBy { it.stableCompositeId }
                    hasMoreAny = more
                }

                SearchFilterType.VIDEOS -> {
                    val (items, more) = runPrioritySearch { p -> p.searchVideos(trimmedQuery, limit = limit, offset = offset) }
                    val hydrated = items.map { item ->
                        val cleanArt = item.artworkUrl?.takeIf { it.isNotBlank() }
                            ?: "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg"
                        if (item.isVideo && !item.artworkUrl.isNullOrBlank()) item
                        else item.copy(isVideo = true, artworkUrl = cleanArt)
                    }
                    tracksOut = (tracksOut + hydrated).distinctBy { it.stableCompositeId }
                    hasMoreAny = more
                }

                SearchFilterType.ARTISTS -> {
                    val (items, more) = runPrioritySearch { p -> p.searchArtists(trimmedQuery, limit = limit, offset = offset) }
                    artistsOut = (artistsOut + items).distinctBy { it.stableCompositeId }
                    hasMoreAny = more
                }

                SearchFilterType.ALBUMS -> {
                    val (items, more) = runPrioritySearch { p -> p.searchAlbums(trimmedQuery, limit = limit, offset = offset) }
                    albumsOut = (albumsOut + items).distinctBy { it.stableCompositeId }
                    hasMoreAny = more
                }

                SearchFilterType.PLAYLISTS -> {
                    val (items, more) = runPrioritySearch { p -> p.searchPlaylists(trimmedQuery, limit = limit, offset = offset) }
                    playlistsOut = (playlistsOut + items).distinctBy { it.stableCompositeId }
                    hasMoreAny = more
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            errMsg = null
        }

        nextOffset = offset + limit
        if (!loadMore && trimmedQuery.isNotBlank()) {
            val totalFound = tracksOut.size + artistsOut.size + albumsOut.size + playlistsOut.size
            GrapheneServices.onlineSearchRepository?.recordSearchHistory(
                query = trimmedQuery,
                filterType = effectiveFilter,
                resultCount = totalFound
            )
        }
        val onlyOfflineError = errMsg?.takeIf { it.contains("offline", ignoreCase = true) || it.contains("internet", ignoreCase = true) }
        uiState = uiState.copy(
            query = trimmedQuery,
            isLoading = false,
            isLoadingMore = false,
            errorMessage = if (!loadMore && onlyOfflineError != null && tracksOut.isEmpty() && artistsOut.isEmpty() && albumsOut.isEmpty() && playlistsOut.isEmpty()) onlyOfflineError else null,
            tracks = tracksOut,
            artists = artistsOut,
            albums = albumsOut,
            playlists = playlistsOut,
            hasMore = hasMoreAny
        )
    }
}

@Composable
fun rememberScopedOnlineSearchController(
    scopeType: SearchContextScope
): ScopedOnlineSearchController {
    val coroutineScope = rememberCoroutineScope()
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val providerRegistry = remember(servicesReady) { GrapheneServices.providerRegistry }
    return remember(scopeType, providerRegistry) {
        ScopedOnlineSearchController(scopeType, providerRegistry, coroutineScope)
    }
}
