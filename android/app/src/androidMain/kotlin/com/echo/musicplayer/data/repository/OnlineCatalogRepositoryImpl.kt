package com.echo.musicplayer.data.repository

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.core.mapResult
import com.echo.musicplayer.data.local.dao.SearchHistoryDao
import com.echo.musicplayer.data.local.entity.SearchHistoryEntity
import com.echo.musicplayer.domain.model.AlbumItem
import com.echo.musicplayer.domain.model.ArtistItem
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.PlaylistItem
import com.echo.musicplayer.domain.model.SearchHistoryRecord
import com.echo.musicplayer.domain.model.SearchScope
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.repository.CatalogSearchState
import com.echo.musicplayer.domain.repository.OnlineCatalogRepository
import com.echo.musicplayer.domain.repository.OnlineCatalogSearchPage
import com.echo.musicplayer.metadata.CoverArtArchiveResolver
import com.echo.musicplayer.metadata.ItunesMetadataResolver
import com.echo.musicplayer.network.AuthorizedEndpointRegistry
import com.echo.musicplayer.network.MusicBrainzClient
import com.echo.musicplayer.network.api.AuthorizedAudioCatalogApi
import com.echo.musicplayer.network.executeSafeApiCall
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Independent [OnlineCatalogRepository] implementation powered by:
 * - Configurable authorized audio catalog/stream endpoints
 * - Rate-limited MusicBrainz WS/2 search & lookup client (1 req/sec + 503 backoff)
 * - Official iTunes Search API & Cover Art Archive resolvers
 * - Room-backed search history and prefix suggestions
 * - Deduplication by MusicBrainz ID (MBID) and normalized artist+title keys
 */
class OnlineCatalogRepositoryImpl(
    private val musicBrainzClient: MusicBrainzClient,
    private val itunesMetadataResolver: ItunesMetadataResolver,
    private val coverArtArchiveResolver: CoverArtArchiveResolver,
    private val authorizedAudioCatalogApi: AuthorizedAudioCatalogApi,
    private val endpointRegistry: AuthorizedEndpointRegistry,
    private val searchHistoryDao: SearchHistoryDao,
    private val dispatchers: DispatcherProvider
) : OnlineCatalogRepository {

    private val _searchState = MutableStateFlow<CatalogSearchState>(CatalogSearchState.Idle)
    override val searchState: StateFlow<CatalogSearchState> = _searchState.asStateFlow()

    override fun isAuthorizedStreamEndpointConfigured(): Boolean =
        endpointRegistry.current().isConfigured

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<OnlineCatalogSearchPage> = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            _searchState.value = CatalogSearchState.Idle
            return@withContext AppResult.Success(OnlineCatalogSearchPage(query = ""))
        }

        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        _searchState.value = CatalogSearchState.Loading(cleanQuery, safeOffset)

        val endpoint = endpointRegistry.current()
        val combinedTracks = mutableListOf<TrackItem>()
        val combinedArtists = mutableListOf<ArtistItem>()
        val combinedAlbums = mutableListOf<AlbumItem>()
        val combinedPlaylists = mutableListOf<PlaylistItem>()
        var totalEstimate = 0
        var hasMore = false
        var firstError: AppResult.Error? = null

        // 1) Query configured authorized stream catalog if enabled
        if (endpoint.isConfigured) {
            val searchUrl = buildEndpointUrl(endpoint.baseUrl, "search")
            val headers = buildAuthHeaders(endpoint.authHeaderName, endpoint.apiKey)
            when (
                val authRes = executeSafeApiCall {
                    authorizedAudioCatalogApi.searchCatalog(
                        url = searchUrl,
                        query = cleanQuery,
                        type = "all",
                        limit = safeLimit,
                        offset = safeOffset,
                        headers = headers
                    )
                }
            ) {
                is AppResult.Success -> {
                    combinedTracks.addAll(
                        authRes.data.tracks.map { dto ->
                            TrackItem(
                                id = dto.id,
                                title = dto.title,
                                artist = dto.artist,
                                album = dto.album,
                                durationMs = dto.durationMs,
                                releaseYear = dto.releaseYear,
                                genre = dto.genre,
                                artworkUrl = dto.artworkUrl,
                                streamUrl = dto.streamUrl,
                                mimeType = dto.mimeType,
                                bitrateKbps = dto.bitrateKbps,
                                playbackSource = PlaybackSource.AUTHORIZED_ONLINE,
                                isExplicit = dto.isExplicit
                            )
                        }
                    )
                    combinedArtists.addAll(
                        authRes.data.artists.map {
                            ArtistItem(
                                id = it.id,
                                name = it.name,
                                genre = it.genre,
                                bio = it.bio,
                                artworkUrl = it.artworkUrl
                            )
                        }
                    )
                    combinedAlbums.addAll(
                        authRes.data.albums.map {
                            AlbumItem(
                                id = it.id,
                                title = it.title,
                                artist = it.artist,
                                releaseYear = it.releaseYear,
                                trackCount = it.trackCount,
                                artworkUrl = it.artworkUrl
                            )
                        }
                    )
                    combinedPlaylists.addAll(
                        authRes.data.playlists
                            .filter { it.isPublicPermitted }
                            .map {
                                PlaylistItem(
                                    id = it.id,
                                    title = it.title,
                                    description = it.description,
                                    trackIds = it.trackIds,
                                    isUserCreated = false
                                )
                            }
                    )
                    totalEstimate = authRes.data.totalCount.coerceAtLeast(combinedTracks.size)
                    hasMore = authRes.data.hasMore
                }
                is AppResult.Error -> firstError = authRes
                AppResult.Loading -> Unit
            }
        }

        // 2) Augment with official iTunes Search API (title, artist, album, cover art, 30s preview URLs)
        val itunesResult = itunesMetadataResolver.searchTracks(
            term = cleanQuery,
            limit = safeLimit,
            offset = safeOffset
        )
        when (itunesResult) {
            is AppResult.Success -> {
                combinedTracks.addAll(itunesResult.data)
                if (itunesResult.data.size >= safeLimit) {
                    hasMore = true
                }
            }
            is AppResult.Error -> if (firstError == null) firstError = itunesResult
            AppResult.Loading -> Unit
        }

        // 3) Cross-enrich / backfill from MusicBrainz when needed or on first page for MBID coverage
        val mbRes = musicBrainzClient.searchRecordings(
            query = cleanQuery,
            limit = safeLimit.coerceAtMost(15),
            offset = safeOffset
        )
        when (mbRes) {
            is AppResult.Success -> {
                totalEstimate = maxOf(totalEstimate, mbRes.data.count)
                if (safeOffset + mbRes.data.recordings.size < mbRes.data.count) {
                    hasMore = true
                }
                val mbTracks = mbRes.data.recordings.mapNotNull { rec ->
                    val recTitle = rec.title.trim()
                    val recArtist = rec.artistCredit.firstOrNull()?.name?.trim().orEmpty()
                    if (recTitle.isEmpty() || recArtist.isEmpty()) return@mapNotNull null
                    val release = rec.releases.firstOrNull()
                    TrackItem(
                        id = "mb_${rec.id}",
                        title = recTitle,
                        artist = recArtist,
                        album = release?.title.orEmpty(),
                        durationMs = rec.length ?: 0L,
                        releaseYear = (release?.date ?: rec.firstReleaseDate)?.take(4)?.toIntOrNull() ?: 0,
                        genre = rec.tags.maxByOrNull { it.count }?.name.orEmpty(),
                        musicBrainzRecordingId = rec.id,
                        musicBrainzReleaseId = release?.id.orEmpty(),
                        playbackSource = PlaybackSource.AUTHORIZED_ONLINE
                    )
                }
                combinedTracks.addAll(mbTracks)
            }
            is AppResult.Error -> if (firstError == null) firstError = mbRes
            AppResult.Loading -> Unit
        }

        val deduplicatedTracks = deduplicateTracks(combinedTracks)
        if (deduplicatedTracks.isEmpty() && firstError != null) {
            _searchState.value = CatalogSearchState.Error(cleanQuery, firstError.error)
            return@withContext firstError
        }

        if (safeOffset == 0) {
            searchHistoryDao.upsert(
                SearchHistoryEntity(
                    query = cleanQuery,
                    normalizedQuery = cleanQuery.lowercase(),
                    scope = SearchScope.ONLINE.name,
                    resultCount = deduplicatedTracks.size,
                    searchedAtMs = currentTimeMillis()
                )
            )
        }

        val page = OnlineCatalogSearchPage(
            query = cleanQuery,
            offset = safeOffset,
            limit = safeLimit,
            totalCount = totalEstimate.coerceAtLeast(safeOffset + deduplicatedTracks.size),
            hasMore = hasMore,
            tracks = deduplicatedTracks,
            artists = deduplicateArtists(combinedArtists),
            albums = deduplicateAlbums(combinedAlbums),
            playlists = combinedPlaylists.distinctBy { it.id },
            hasPlayableStreams = deduplicatedTracks.any { it.streamUrl.isNotBlank() }
        )
        _searchState.value = CatalogSearchState.Success(page)
        AppResult.Success(page)
    }

    override suspend fun searchArtists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<List<ArtistItem>> = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext AppResult.Success(emptyList())

        musicBrainzClient.searchArtists(
            query = "artist:\"${cleanQuery.replace("\"", "\\\"")}\"",
            limit = limit,
            offset = offset
        ).mapResult { response ->
            val raw = response.artists.map { dto ->
                ArtistItem(
                    id = "mb_artist_${dto.id}",
                    name = dto.name,
                    genre = dto.tags.maxByOrNull { it.count }?.name.orEmpty(),
                    bio = dto.disambiguation.orEmpty(),
                    musicBrainzArtistId = dto.id
                )
            }
            deduplicateArtists(raw)
        }
    }

    override suspend fun searchAlbums(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<List<AlbumItem>> = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext AppResult.Success(emptyList())

        val collected = mutableListOf<AlbumItem>()
        var primaryErr: AppResult.Error? = null

        when (val itunesAlbums = itunesMetadataResolver.searchAlbums(cleanQuery, limit, offset)) {
            is AppResult.Success -> collected.addAll(itunesAlbums.data)
            is AppResult.Error -> primaryErr = itunesAlbums
            AppResult.Loading -> Unit
        }

        when (
            val mbReleases = musicBrainzClient.searchReleases(
                query = "release:\"${cleanQuery.replace("\"", "\\\"")}\"",
                limit = limit.coerceAtMost(15),
                offset = offset
            )
        ) {
            is AppResult.Success -> {
                mbReleases.data.releases.forEach { rel ->
                    val coverUrl = if (collected.none { normalizeKey(it.title, it.artist) == normalizeKey(rel.title, rel.artistCredit.firstOrNull()?.name.orEmpty()) }) {
                        coverArtArchiveResolver.resolveFrontCoverUrl(rel.id).getOrNull().orEmpty()
                    } else {
                        ""
                    }
                    collected.add(
                        AlbumItem(
                            id = "mb_rel_${rel.id}",
                            title = rel.title,
                            artist = rel.artistCredit.firstOrNull()?.name.orEmpty(),
                            releaseYear = rel.date?.take(4)?.toIntOrNull() ?: 0,
                            trackCount = rel.trackCount,
                            artworkUrl = coverUrl,
                            musicBrainzReleaseId = rel.id
                        )
                    )
                }
            }
            is AppResult.Error -> if (primaryErr == null) primaryErr = mbReleases
            AppResult.Loading -> Unit
        }

        val deduped = deduplicateAlbums(collected)
        if (deduped.isEmpty() && primaryErr != null) {
            primaryErr
        } else {
            AppResult.Success(deduped)
        }
    }

    override suspend fun searchPlaylists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<List<PlaylistItem>> = withContext(dispatchers.io) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext AppResult.Success(emptyList())

        val endpoint = endpointRegistry.current()
        if (!endpoint.isConfigured) {
            return@withContext AppResult.Error(NetworkError.NotConfigured("Permitted playlist catalog"))
        }

        val url = buildEndpointUrl(endpoint.baseUrl, "search")
        val headers = buildAuthHeaders(endpoint.authHeaderName, endpoint.apiKey)
        executeSafeApiCall {
            authorizedAudioCatalogApi.searchCatalog(
                url = url,
                query = cleanQuery,
                type = "playlist",
                limit = limit,
                offset = offset,
                headers = headers
            ).playlists
                .filter { it.isPublicPermitted }
                .map { dto ->
                    PlaylistItem(
                        id = dto.id,
                        title = dto.title,
                        description = dto.description,
                        trackIds = dto.trackIds,
                        isUserCreated = false
                    )
                }
        }
    }

    override suspend fun getSearchSuggestions(
        prefix: String,
        scope: SearchScope,
        limit: Int
    ): List<String> = withContext(dispatchers.io) {
        val cleanPrefix = prefix.trim().lowercase()
        val historyMatches = searchHistoryDao
            .suggestByPrefix(scope = scope.name, prefix = cleanPrefix, limit = limit)
            .map { it.query }
            .distinct()
        historyMatches
    }

    override suspend fun resolveAuthorizedStreamUrl(trackId: String): AppResult<String> =
        withContext(dispatchers.io) {
            val endpoint = endpointRegistry.current()
            if (endpoint.isConfigured) {
                val streamEndpointUrl = buildEndpointUrl(endpoint.baseUrl, "stream/$trackId")
                val headers = buildAuthHeaders(endpoint.authHeaderName, endpoint.apiKey)
                val primaryRes = executeSafeApiCall {
                    authorizedAudioCatalogApi.resolveStream(url = streamEndpointUrl, headers = headers).streamUrl
                }
                if (primaryRes is AppResult.Success && primaryRes.data.isNotBlank()) {
                    return@withContext primaryRes
                }
            }
            // Fall back cleanly via GrapheneContainer's cascading provider when custom endpoint isn't configured
            val fallbackRes = com.echo.musicplayer.di.GrapheneContainer.youtubeMusicCatalogProvider
                .resolveStreamUrl(trackId)
            when (fallbackRes) {
                is AppResult.Success -> {
                    val resolved = fallbackRes.data
                    if (!resolved.isNullOrBlank()) {
                        AppResult.Success(resolved)
                    } else {
                        AppResult.Error(NetworkError.NotConfigured("Authorized streaming"))
                    }
                }
                is AppResult.Error -> fallbackRes
                AppResult.Loading -> AppResult.Loading
            }
        }

    override fun observeRecentSearches(scope: SearchScope, limit: Int): Flow<List<SearchHistoryRecord>> =
        searchHistoryDao.observeRecentByScope(scope.name, limit).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun clearSearchHistory(scope: SearchScope?) = withContext(dispatchers.io) {
        if (scope == null) {
            searchHistoryDao.clearAll()
        } else {
            searchHistoryDao.clearByScope(scope.name)
        }
    }

    /**
     * Deduplicates tracks by non-empty MusicBrainz Recording ID (MBID) and normalized artist+title,
     * preserving richer entries (entries carrying stream URL, artwork URL, or MBID).
     */
    private fun deduplicateTracks(items: List<TrackItem>): List<TrackItem> {
        val byMbid = HashSet<String>()
        val byNormalizedKey = LinkedHashMap<String, TrackItem>()

        for (item in items) {
            val mbid = item.musicBrainzRecordingId.trim()
            if (mbid.isNotEmpty() && !byMbid.add(mbid.lowercase())) {
                continue
            }
            val key = normalizeKey(item.artist, item.title)
            val existing = byNormalizedKey[key]
            if (existing == null) {
                byNormalizedKey[key] = item
            } else {
                // Merge missing MBID, artwork, album, or playable stream URL without duplicating rows
                byNormalizedKey[key] = existing.copy(
                    artworkUrl = existing.artworkUrl.ifBlank { item.artworkUrl },
                    album = existing.album.ifBlank { item.album },
                    streamUrl = existing.streamUrl.ifBlank { item.streamUrl },
                    musicBrainzRecordingId = existing.musicBrainzRecordingId.ifBlank { item.musicBrainzRecordingId },
                    musicBrainzReleaseId = existing.musicBrainzReleaseId.ifBlank { item.musicBrainzReleaseId },
                    durationMs = if (existing.durationMs > 0L) existing.durationMs else item.durationMs,
                    releaseYear = if (existing.releaseYear > 0) existing.releaseYear else item.releaseYear,
                    genre = existing.genre.ifBlank { item.genre }
                )
            }
        }
        return byNormalizedKey.values.toList()
    }

    private fun deduplicateArtists(items: List<ArtistItem>): List<ArtistItem> {
        val byMbid = HashSet<String>()
        val byName = LinkedHashMap<String, ArtistItem>()
        for (artist in items) {
            val mbid = artist.musicBrainzArtistId.trim()
            if (mbid.isNotEmpty() && !byMbid.add(mbid.lowercase())) continue
            val normName = artist.name.lowercase().trim()
            if (normName.isEmpty()) continue
            val existing = byName[normName]
            if (existing == null) {
                byName[normName] = artist
            } else {
                byName[normName] = existing.copy(
                    artworkUrl = existing.artworkUrl.ifBlank { artist.artworkUrl },
                    bio = existing.bio.ifBlank { artist.bio },
                    genre = existing.genre.ifBlank { artist.genre },
                    musicBrainzArtistId = existing.musicBrainzArtistId.ifBlank { artist.musicBrainzArtistId }
                )
            }
        }
        return byName.values.toList()
    }

    private fun deduplicateAlbums(items: List<AlbumItem>): List<AlbumItem> {
        val byMbid = HashSet<String>()
        val byKey = LinkedHashMap<String, AlbumItem>()
        for (album in items) {
            val mbid = album.musicBrainzReleaseId.trim()
            if (mbid.isNotEmpty() && !byMbid.add(mbid.lowercase())) continue
            val key = normalizeKey(album.artist, album.title)
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = album
            } else {
                byKey[key] = existing.copy(
                    artworkUrl = existing.artworkUrl.ifBlank { album.artworkUrl },
                    releaseYear = if (existing.releaseYear > 0) existing.releaseYear else album.releaseYear,
                    trackCount = if (existing.trackCount > 0) existing.trackCount else album.trackCount,
                    musicBrainzReleaseId = existing.musicBrainzReleaseId.ifBlank { album.musicBrainzReleaseId }
                )
            }
        }
        return byKey.values.toList()
    }

    private fun normalizeKey(first: String, second: String): String {
        val a = first.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val b = second.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        return "$a|$b"
    }

    private fun buildEndpointUrl(baseUrl: String, segment: String): String =
        "${baseUrl.trimEnd('/')}/${segment.trimStart('/')}"

    private fun buildAuthHeaders(headerName: String, apiKey: String): Map<String, String> =
        if (apiKey.isNotBlank() && headerName.isNotBlank()) mapOf(headerName to apiKey) else emptyMap()
}
