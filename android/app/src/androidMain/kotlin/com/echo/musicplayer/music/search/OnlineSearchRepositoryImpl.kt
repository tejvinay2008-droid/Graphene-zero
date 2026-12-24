package com.echo.musicplayer.music.search

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import kotlinx.coroutines.CancellationException
import com.echo.musicplayer.music.data.OnlineSearchHistoryDao
import com.echo.musicplayer.music.data.OnlineSearchHistoryEntity
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.domain.SearchSuggestion
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Complete independent [OnlineSearchRepository] implementation across pluggable [MusicProvider]s.
 * Supports Songs, Artists, Albums, Playlists, pagination ("Load more"), Room-persisted search history,
 * live prefix suggestions, and cross-provider / intra-provider duplicate prevention.
 */
class OnlineSearchRepositoryImpl(
    private val providerRegistry: MusicProviderRegistry,
    private val historyDao: OnlineSearchHistoryDao,
    private val dispatchers: DispatcherProvider
) : OnlineSearchRepository {

    companion object {
        private const val TRACK_PAGE_SIZE = 15
        private const val SECONDARY_PAGE_SIZE = 12
        private const val MAX_SEARCH_HISTORY_ITEMS = 20
    }

    private val _uiState = MutableStateFlow<OnlineSearchUiState>(OnlineSearchUiState.Idle())
    override val uiState: StateFlow<OnlineSearchUiState> = _uiState.asStateFlow()

    private val _liveSuggestions = MutableStateFlow<List<SearchSuggestion>>(emptyList())
    override val liveSuggestions: StateFlow<List<SearchSuggestion>> = _liveSuggestions.asStateFlow()

    private var activeQuery: String = ""
    private var activeFilter: SearchFilterType = SearchFilterType.ALL
    private val trackOffsets = mutableMapOf<ProviderSource, Int?>()
    private val artistOffsets = mutableMapOf<ProviderSource, Int?>()
    private val albumOffsets = mutableMapOf<ProviderSource, Int?>()
    private val playlistOffsets = mutableMapOf<ProviderSource, Int?>()

    override fun observeSearchHistory(limit: Int): Flow<List<OnlineSearchHistoryRecord>> =
        historyDao.observeHistory((limit * 2).coerceAtLeast(limit)).map { rows ->
            rows.map { it.toRecord() }
                .distinctBy { it.query.trim().lowercase() }
                .take(limit)
        }

    override suspend fun updateQueryPrefix(prefix: String, filterType: SearchFilterType) =
        withContext(dispatchers.io) {
            val cleanPrefix = prefix.trim()
            if (cleanPrefix.isEmpty()) {
                val recent = historyDao.observeHistory(15).first().map { it.toRecord() }
                _liveSuggestions.value = recent.take(6).map {
                    SearchSuggestion(text = it.query, isFromHistory = true, filterType = it.filterType)
                }
                if (_uiState.value !is OnlineSearchUiState.Loading) {
                    _uiState.value = OnlineSearchUiState.Idle(
                        history = recent,
                        suggestions = _liveSuggestions.value
                    )
                }
                return@withContext
            }

            val historyMatches = historyDao.suggestByPrefix(cleanPrefix.lowercase(), 6)
                .map {
                    SearchSuggestion(
                        text = it.query,
                        isFromHistory = true,
                        filterType = filterType
                    )
                }

            val activeProviders = providerRegistry.activeConfiguredProviders()
            val ytmSuggestionsProvider = activeProviders.firstOrNull { it.source == ProviderSource.YOUTUBE_MUSIC }
            val providerSuggestions = kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                if (ytmSuggestionsProvider != null) {
                    ytmSuggestionsProvider.getSuggestions(cleanPrefix, 6)
                } else {
                    activeProviders.flatMap { provider -> provider.getSuggestions(cleanPrefix, 6) }
                }
            }.orEmpty()

            _liveSuggestions.value = (historyMatches + providerSuggestions)
                .distinctBy { it.text.lowercase().trim() }
                .take(8)
        }

    override suspend fun search(
        query: String,
        filterType: SearchFilterType,
        loadMore: Boolean
    ) = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            val recent = historyDao.observeHistory(15).first().map { it.toRecord() }
            _uiState.value = OnlineSearchUiState.Idle(
                history = recent,
                suggestions = _liveSuggestions.value
            )
            return@withContext
        }

        val isFreshSearch = !loadMore ||
            !cleanQuery.equals(activeQuery, ignoreCase = true) ||
            filterType != activeFilter

        val providers = providerRegistry.activeConfiguredProviders()
        val notices = providerRegistry.unconfiguredNotices()
        if (providers.isEmpty()) {
            _uiState.value = OnlineSearchUiState.Empty(
                query = cleanQuery,
                filterType = filterType,
                providerNotices = emptyList()
            )
            return@withContext
        }

        if (isFreshSearch) {
            activeQuery = cleanQuery
            activeFilter = filterType
            trackOffsets.clear()
            artistOffsets.clear()
            albumOffsets.clear()
            playlistOffsets.clear()
            providers.forEach { p ->
                trackOffsets[p.source] = 0
                artistOffsets[p.source] = 0
                albumOffsets[p.source] = 0
                playlistOffsets[p.source] = 0
            }
            _uiState.value = OnlineSearchUiState.Loading(cleanQuery, filterType)
        }

        val prevSuccess = (_uiState.value as? OnlineSearchUiState.Success).takeIf { !isFreshSearch }
        val accumulatedTracks = prevSuccess?.tracks?.toMutableList() ?: mutableListOf()
        val accumulatedArtists = prevSuccess?.artists?.toMutableList() ?: mutableListOf()
        val accumulatedAlbums = prevSuccess?.albums?.toMutableList() ?: mutableListOf()
        val accumulatedPlaylists = prevSuccess?.playlists?.toMutableList() ?: mutableListOf()

        var anyErrorMessage: String? = null
        var sawOfflineError = false
        var anySuccess = false
        val wantTracks = filterType == SearchFilterType.ALL || filterType == SearchFilterType.SONGS
        val wantVideos = filterType == SearchFilterType.VIDEOS
        val wantArtists = filterType == SearchFilterType.ALL || filterType == SearchFilterType.ARTISTS
        val wantAlbums = filterType == SearchFilterType.ALL || filterType == SearchFilterType.ALBUMS
        val wantPlaylists = filterType == SearchFilterType.ALL || filterType == SearchFilterType.PLAYLISTS

        val ytmProvider = providers.firstOrNull { it.source == ProviderSource.YOUTUBE_MUSIC }
        val secondaryProviders = providers.filter { it.source != ProviderSource.YOUTUBE_MUSIC }

        suspend fun runBatchForProviders(
            targetProviders: List<com.echo.musicplayer.music.providers.MusicProvider>,
            timeoutMs: Long? = null
        ) = coroutineScope {
            suspend fun <R> runWithOptionalTimeout(block: suspend () -> R): R? =
                if (timeoutMs != null) kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { block() } else block()

            val trackTasks = when {
                wantVideos -> targetProviders.mapNotNull { provider ->
                    val offset = trackOffsets[provider.source] ?: return@mapNotNull null
                    async { provider.source to runWithOptionalTimeout { provider.searchVideos(cleanQuery, TRACK_PAGE_SIZE, offset) } }
                }
                wantTracks -> targetProviders.mapNotNull { provider ->
                    val offset = trackOffsets[provider.source] ?: return@mapNotNull null
                    async { provider.source to runWithOptionalTimeout { provider.searchTracks(cleanQuery, TRACK_PAGE_SIZE, offset) } }
                }
                else -> emptyList()
            }

            val artistTasks = if (wantArtists) {
                targetProviders.mapNotNull { provider ->
                    val offset = artistOffsets[provider.source] ?: return@mapNotNull null
                    async { provider.source to runWithOptionalTimeout { provider.searchArtists(cleanQuery, SECONDARY_PAGE_SIZE, offset) } }
                }
            } else emptyList()

            val albumTasks = if (wantAlbums) {
                targetProviders.mapNotNull { provider ->
                    val offset = albumOffsets[provider.source] ?: return@mapNotNull null
                    async { provider.source to runWithOptionalTimeout { provider.searchAlbums(cleanQuery, SECONDARY_PAGE_SIZE, offset) } }
                }
            } else emptyList()

            val playlistTasks = if (wantPlaylists) {
                targetProviders.mapNotNull { provider ->
                    val offset = playlistOffsets[provider.source] ?: return@mapNotNull null
                    async { provider.source to runWithOptionalTimeout { provider.searchPlaylists(cleanQuery, SECONDARY_PAGE_SIZE, offset) } }
                }
            } else emptyList()

            val tracksByProvider = linkedMapOf<ProviderSource, List<OnlineTrack>>()
            trackTasks.awaitAll().forEach { (source, res) ->
                when (res) {
                    is AppResult.Success -> {
                        anySuccess = true
                        if (res.data.items.isNotEmpty()) {
                            tracksByProvider[source] = res.data.items
                        }
                        trackOffsets[source] = if (res.data.hasMore) res.data.nextOffset else null
                    }
                    is AppResult.Error -> {
                        trackOffsets[source] = null
                        if (res.error is NetworkError.Offline) sawOfflineError = true
                        if (anyErrorMessage == null) anyErrorMessage = res.error.userMessage
                    }
                    AppResult.Loading, null -> {
                        trackOffsets[source] = null
                    }
                }
            }
            val ytmTracks = tracksByProvider[ProviderSource.YOUTUBE_MUSIC].orEmpty()
            if (ytmTracks.isNotEmpty()) {
                accumulatedTracks.addAll(ytmTracks)
                trackOffsets.keys.filter { it != ProviderSource.YOUTUBE_MUSIC }.forEach { trackOffsets[it] = null }
            } else {
                val secondaryBuckets = tracksByProvider.filterKeys { it != ProviderSource.YOUTUBE_MUSIC }.values.toList()
                val maxBucketSize = secondaryBuckets.maxOfOrNull { it.size } ?: 0
                for (idx in 0 until maxBucketSize) {
                    for (bucket in secondaryBuckets) {
                        if (idx < bucket.size) accumulatedTracks.add(bucket[idx])
                    }
                }
            }

            val artistsByProvider = linkedMapOf<ProviderSource, List<OnlineArtist>>()
            artistTasks.awaitAll().forEach { (source, res) ->
                when (res) {
                    is AppResult.Success -> {
                        anySuccess = true
                        if (res.data.items.isNotEmpty()) {
                            artistsByProvider[source] = res.data.items
                        }
                        artistOffsets[source] = if (res.data.hasMore) res.data.nextOffset else null
                    }
                    is AppResult.Error -> {
                        artistOffsets[source] = null
                        if (res.error is NetworkError.Offline) sawOfflineError = true
                        if (anyErrorMessage == null) anyErrorMessage = res.error.userMessage
                    }
                    AppResult.Loading, null -> {
                        artistOffsets[source] = null
                    }
                }
            }
            val ytmArtists = artistsByProvider[ProviderSource.YOUTUBE_MUSIC].orEmpty()
            if (ytmArtists.isNotEmpty()) {
                accumulatedArtists.addAll(ytmArtists)
                artistOffsets.keys.filter { it != ProviderSource.YOUTUBE_MUSIC }.forEach { artistOffsets[it] = null }
            } else {
                artistsByProvider.values.forEach { accumulatedArtists.addAll(it) }
            }

            val albumsByProvider = linkedMapOf<ProviderSource, List<OnlineAlbum>>()
            albumTasks.awaitAll().forEach { (source, res) ->
                when (res) {
                    is AppResult.Success -> {
                        anySuccess = true
                        if (res.data.items.isNotEmpty()) {
                            albumsByProvider[source] = res.data.items
                        }
                        albumOffsets[source] = if (res.data.hasMore) res.data.nextOffset else null
                    }
                    is AppResult.Error -> {
                        albumOffsets[source] = null
                        if (res.error is NetworkError.Offline) sawOfflineError = true
                        if (anyErrorMessage == null) anyErrorMessage = res.error.userMessage
                    }
                    AppResult.Loading, null -> {
                        albumOffsets[source] = null
                    }
                }
            }
            val ytmAlbums = albumsByProvider[ProviderSource.YOUTUBE_MUSIC].orEmpty()
            if (ytmAlbums.isNotEmpty()) {
                accumulatedAlbums.addAll(ytmAlbums)
                albumOffsets.keys.filter { it != ProviderSource.YOUTUBE_MUSIC }.forEach { albumOffsets[it] = null }
            } else {
                albumsByProvider.values.forEach { accumulatedAlbums.addAll(it) }
            }

            val playlistsByProvider = linkedMapOf<ProviderSource, List<OnlinePlaylist>>()
            playlistTasks.awaitAll().forEach { (source, res) ->
                when (res) {
                    is AppResult.Success -> {
                        anySuccess = true
                        if (res.data.items.isNotEmpty()) {
                            playlistsByProvider[source] = res.data.items
                        }
                        playlistOffsets[source] = if (res.data.hasMore) res.data.nextOffset else null
                    }
                    is AppResult.Error -> {
                        playlistOffsets[source] = null
                        if (res.error is NetworkError.Offline) sawOfflineError = true
                        if (anyErrorMessage == null) anyErrorMessage = res.error.userMessage
                    }
                    AppResult.Loading, null -> {
                        playlistOffsets[source] = null
                    }
                }
            }
            val ytmPlaylists = playlistsByProvider[ProviderSource.YOUTUBE_MUSIC].orEmpty()
            if (ytmPlaylists.isNotEmpty()) {
                accumulatedPlaylists.addAll(ytmPlaylists)
                playlistOffsets.keys.filter { it != ProviderSource.YOUTUBE_MUSIC }.forEach { playlistOffsets[it] = null }
            } else {
                playlistsByProvider.values.forEach { accumulatedPlaylists.addAll(it) }
            }
        }

        if (ytmProvider != null) {
            // Query primary provider first without blocking on slower secondary catalogs;
            // fall back cleanly to Audius/Archive/Jamendo if offline-excluded YTM yields zero results.
            runBatchForProviders(listOf(ytmProvider))
            val ytmReturnedAny = accumulatedTracks.isNotEmpty() || accumulatedArtists.isNotEmpty() ||
                accumulatedAlbums.isNotEmpty() || accumulatedPlaylists.isNotEmpty()
            if (!ytmReturnedAny && !sawOfflineError && secondaryProviders.isNotEmpty()) {
                runBatchForProviders(secondaryProviders, timeoutMs = 3_000L)
            }
        } else {
            runBatchForProviders(providers, timeoutMs = 3_000L)
        }

        val dedupedTracks = deduplicateTracks(accumulatedTracks, preferVideo = wantVideos)
        val dedupedArtists = accumulatedArtists.distinctBy { "${it.provider.name}:${it.id}" }
        val dedupedAlbums = accumulatedAlbums.distinctBy { "${it.provider.name}:${it.id}" }
        val dedupedPlaylists = accumulatedPlaylists.distinctBy { "${it.provider.name}:${it.id}" }
        val totalFound = dedupedTracks.size + dedupedArtists.size + dedupedAlbums.size + dedupedPlaylists.size

        if (isFreshSearch) {
            recordSearchHistory(
                query = cleanQuery,
                filterType = filterType,
                resultCount = totalFound
            )
        }

        val hasMore = ((wantTracks || wantVideos) && trackOffsets.values.any { it != null }) ||
            (wantArtists && artistOffsets.values.any { it != null }) ||
            (wantAlbums && albumOffsets.values.any { it != null }) ||
            (wantPlaylists && playlistOffsets.values.any { it != null })

        _uiState.value = when {
            !anySuccess && totalFound == 0 && sawOfflineError -> {
                OnlineSearchUiState.Error(
                    query = cleanQuery,
                    message = anyErrorMessage ?: "You're offline. Connect to the internet to search online.",
                    retryable = true
                )
            }
            totalFound == 0 -> {
                OnlineSearchUiState.Empty(
                    query = cleanQuery,
                    filterType = filterType,
                    providerNotices = notices
                )
            }
            else -> {
                OnlineSearchUiState.Success(
                    query = cleanQuery,
                    filterType = filterType,
                    tracks = dedupedTracks,
                    artists = dedupedArtists,
                    albums = dedupedAlbums,
                    playlists = dedupedPlaylists,
                    hasMore = hasMore,
                    providerNotices = notices
                )
            }
        }
    }

    override suspend fun recordSearchHistory(
        query: String,
        filterType: SearchFilterType,
        resultCount: Int
    ) = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext
        val normalized = cleanQuery.lowercase()
        val existing = runCatching { historyDao.observeHistory(60).first() }.getOrDefault(emptyList())
        existing
            .filter { it.normalizedQuery == normalized && it.filterType != filterType.name }
            .forEach { dup -> historyDao.deleteById(dup.id) }
        historyDao.upsert(
            OnlineSearchHistoryEntity(
                query = cleanQuery,
                normalizedQuery = normalized,
                filterType = filterType.name,
                resultCount = resultCount,
                searchedAtMs = currentTimeMillis()
            )
        )
        val afterUpsert = runCatching { historyDao.observeHistory(60).first() }.getOrDefault(emptyList())
        if (afterUpsert.size > MAX_SEARCH_HISTORY_ITEMS) {
            afterUpsert.drop(MAX_SEARCH_HISTORY_ITEMS).forEach { stale ->
                historyDao.deleteById(stale.id)
            }
        }
    }

    override suspend fun deleteSearchHistoryItem(id: Long) = withContext(dispatchers.io) {
        historyDao.deleteById(id)
    }

    override suspend fun clearSearchHistory() = withContext(dispatchers.io) {
        historyDao.clearAll()
    }

    private fun deduplicateTracks(
        items: List<OnlineTrack>,
        preferVideo: Boolean = false
    ): List<OnlineTrack> {
        val seenCompositeIds = HashSet<String>()
        val dedupedByNorm = LinkedHashMap<String, OnlineTrack>()

        for (rawTrack in items) {
            val track = if ((preferVideo || rawTrack.isVideo) && rawTrack.artworkUrl.isNullOrBlank()) {
                rawTrack.copy(artworkUrl = "https://i.ytimg.com/vi/${rawTrack.id}/hqdefault.jpg")
            } else {
                rawTrack
            }
            if (!seenCompositeIds.add(track.stableCompositeId)) continue
            val normKey = "${track.provider.name}|${normalize(track.artistName)}|${normalize(track.title)}"
            val existing = dedupedByNorm[normKey]
            val shouldReplace = when {
                existing == null -> true
                preferVideo && !existing.isVideo && track.isVideo -> true
                existing.artworkUrl.isNullOrBlank() && !track.artworkUrl.isNullOrBlank() -> true
                !existing.isDownloadAuthorized && track.isDownloadAuthorized -> true
                else -> false
            }
            if (shouldReplace) {
                dedupedByNorm[normKey] = track
            }
        }
        return dedupedByNorm.values.toList()
    }

    private fun normalize(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
}
