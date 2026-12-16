package com.echo.musicplayer.music.providers.jamendo

import com.echo.musicplayer.BuildConfig
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.map
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchPageResult
import com.echo.musicplayer.music.domain.SearchSuggestion
import com.echo.musicplayer.music.providers.MusicProvider
import com.echo.musicplayer.network.executeSafeApiCall
import kotlinx.coroutines.withContext

/**
 * Authorized Creative Commons music provider backed by Jamendo API v3.0.
 * Strictly checks `audiodownload_allowed` before marking any track downloadable.
 */
class JamendoProvider(
    private val jamendoApi: JamendoApi,
    private val dispatchers: DispatcherProvider,
    private val clientIdProvider: () -> String = { BuildConfig.JAMENDO_CLIENT_ID }
) : MusicProvider {

    companion object {
        const val BASE_URL = "https://api.jamendo.com/"
    }

    override val source: ProviderSource = ProviderSource.JAMENDO
    override val displayName: String = "Jamendo (Creative Commons)"

    override val isConfigured: Boolean
        get() = clientIdProvider().trim().isNotEmpty()

    override val configurationNotice: String?
        get() = if (isConfigured) null else "Jamendo disabled: configure BuildConfig.JAMENDO_CLIENT_ID to search Jamendo CC catalog."

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineTrack>> = withContext(dispatchers.io) {
        val clientId = clientIdProvider().trim()
        if (clientId.isEmpty()) {
            return@withContext AppResult.Success(
                SearchPageResult(emptyList(), null, false, configurationNotice)
            )
        }
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            jamendoApi.searchTracks(
                clientId = clientId,
                nameSearch = query.trim(),
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.results.mapNotNull { dto -> mapTrack(dto) }
            val hasMore = resp.results.size >= safeLimit
            SearchPageResult(
                items = items,
                nextOffset = if (hasMore) safeOffset + safeLimit else null,
                hasMore = hasMore
            )
        }
    }

    override suspend fun searchArtists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineArtist>> = withContext(dispatchers.io) {
        val clientId = clientIdProvider().trim()
        if (clientId.isEmpty()) {
            return@withContext AppResult.Success(
                SearchPageResult(emptyList(), null, false, configurationNotice)
            )
        }
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            jamendoApi.searchArtists(
                clientId = clientId,
                nameSearch = query.trim(),
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.results.mapNotNull { dto ->
                if (dto.id.isBlank() || dto.name.isBlank()) return@mapNotNull null
                OnlineArtist(
                    id = dto.id,
                    provider = ProviderSource.JAMENDO,
                    name = dto.name.trim(),
                    artworkUrl = dto.image?.takeIf { it.isNotBlank() }
                )
            }
            val hasMore = resp.results.size >= safeLimit
            SearchPageResult(
                items = items,
                nextOffset = if (hasMore) safeOffset + safeLimit else null,
                hasMore = hasMore
            )
        }
    }

    override suspend fun searchAlbums(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineAlbum>> = withContext(dispatchers.io) {
        val clientId = clientIdProvider().trim()
        if (clientId.isEmpty()) {
            return@withContext AppResult.Success(
                SearchPageResult(emptyList(), null, false, configurationNotice)
            )
        }
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            jamendoApi.searchAlbums(
                clientId = clientId,
                nameSearch = query.trim(),
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.results.mapNotNull { dto ->
                if (dto.id.isBlank() || dto.name.isBlank()) return@mapNotNull null
                OnlineAlbum(
                    id = dto.id,
                    provider = ProviderSource.JAMENDO,
                    title = dto.name.trim(),
                    artistName = dto.artistName.trim().ifBlank { "Unknown Artist" },
                    artworkUrl = dto.image?.takeIf { it.isNotBlank() },
                    releaseDate = dto.releasedate?.takeIf { it.isNotBlank() }
                )
            }
            val hasMore = resp.results.size >= safeLimit
            SearchPageResult(
                items = items,
                nextOffset = if (hasMore) safeOffset + safeLimit else null,
                hasMore = hasMore
            )
        }
    }

    override suspend fun searchPlaylists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlinePlaylist>> = withContext(dispatchers.io) {
        val clientId = clientIdProvider().trim()
        if (clientId.isEmpty()) {
            return@withContext AppResult.Success(
                SearchPageResult(emptyList(), null, false, configurationNotice)
            )
        }
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            jamendoApi.searchPlaylists(
                clientId = clientId,
                nameSearch = query.trim(),
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.results.mapNotNull { dto ->
                if (dto.id.isBlank() || dto.name.isBlank()) return@mapNotNull null
                OnlinePlaylist(
                    id = dto.id,
                    provider = ProviderSource.JAMENDO,
                    title = dto.name.trim(),
                    creatorName = dto.userName?.takeIf { it.isNotBlank() }
                )
            }
            val hasMore = resp.results.size >= safeLimit
            SearchPageResult(
                items = items,
                nextOffset = if (hasMore) safeOffset + safeLimit else null,
                hasMore = hasMore
            )
        }
    }

    override suspend fun getSuggestions(query: String, limit: Int): List<SearchSuggestion> =
        emptyList()

    override suspend fun resolveStreamUrl(trackId: String): AppResult<String?> =
        withContext(dispatchers.io) {
            val clientId = clientIdProvider().trim()
            if (clientId.isEmpty()) return@withContext AppResult.Success(null)
            executeSafeApiCall {
                jamendoApi.searchTracks(clientId = clientId, trackId = trackId, limit = 1)
            }.map { resp ->
                resp.results.firstOrNull()?.audio?.takeIf { it.isNotBlank() }
            }
        }

    override suspend fun resolveDownloadUrl(trackId: String): AppResult<String?> =
        withContext(dispatchers.io) {
            val clientId = clientIdProvider().trim()
            if (clientId.isEmpty()) return@withContext AppResult.Success(null)
            executeSafeApiCall {
                jamendoApi.searchTracks(clientId = clientId, trackId = trackId, limit = 1)
            }.map { resp ->
                val dto = resp.results.firstOrNull() ?: return@map null
                if (dto.audioDownloadAllowed) dto.audiodownload?.takeIf { it.isNotBlank() } else null
            }
        }

    private fun mapTrack(dto: JamendoTrackDto): OnlineTrack? {
        if (dto.id.isBlank() || dto.name.isBlank()) return null
        val canDownload = dto.audioDownloadAllowed && !dto.audiodownload.isNullOrBlank()
        val realCover = dto.albumImage?.takeIf { it.isNotBlank() }
            ?: dto.image?.takeIf { it.isNotBlank() }
        val licenseUrl = dto.licenseCcUrl.orEmpty()
        return OnlineTrack(
            id = dto.id,
            provider = ProviderSource.JAMENDO,
            title = dto.name.trim(),
            artistName = dto.artistName.trim().ifBlank { "Unknown Artist" },
            albumName = dto.albumName?.takeIf { it.isNotBlank() },
            artworkUrl = realCover,
            durationMs = dto.duration.coerceAtLeast(0L) * 1000L,
            isFullTrackStreamAllowed = dto.audio.isNotBlank(),
            streamUrl = dto.audio.trim(),
            isDownloadAuthorized = canDownload,
            downloadUrl = if (canDownload) dto.audiodownload?.trim() else null,
            licenseLabel = parseCreativeCommonsLabel(licenseUrl),
            licenseUrl = licenseUrl,
            releaseYear = dto.releasedate?.take(4)?.toIntOrNull()
        )
    }

    private fun parseCreativeCommonsLabel(url: String): String {
        if (url.isBlank()) return "Creative Commons (Jamendo)"
        val lower = url.lowercase()
        val code = Regex("""licenses/([^/]+)""").find(lower)?.groupValues?.getOrNull(1)
        return if (!code.isNullOrBlank()) "CC ${code.uppercase()}" else "Creative Commons"
    }
}
