package com.echo.musicplayer.music.providers.audius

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
 * Authorized public Audius API v1 catalog provider.
 * Checks explicit `is_downloadable` / `download.is_downloadable` flags before allowing downloads.
 */
class AudiusProvider(
    private val audiusApi: AudiusApi,
    private val dispatchers: DispatcherProvider
) : MusicProvider {

    companion object {
        const val BASE_URL = "https://api.audius.co/"
        private const val APP_NAME = "GrapheneZero"
    }

    override val source: ProviderSource = ProviderSource.AUDIUS
    override val displayName: String = "Audius"
    override val isConfigured: Boolean = true
    override val configurationNotice: String? = null

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineTrack>> = withContext(dispatchers.io) {
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            audiusApi.searchTracks(
                query = query.trim(),
                appName = APP_NAME,
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.data.mapNotNull { dto -> mapTrack(dto) }
            val hasMore = resp.data.size >= safeLimit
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
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            audiusApi.searchUsers(
                query = query.trim(),
                appName = APP_NAME,
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.data.mapNotNull { user ->
                if (user.id.isBlank() || user.name.isBlank()) return@mapNotNull null
                OnlineArtist(
                    id = user.id,
                    provider = ProviderSource.AUDIUS,
                    name = user.name.trim(),
                    artworkUrl = user.profilePicture?.medium480
                        ?: user.profilePicture?.large1000
                        ?: user.profilePicture?.small150,
                    bio = user.bio?.takeIf { it.isNotBlank() },
                    trackCount = user.trackCount
                )
            }
            val hasMore = resp.data.size >= safeLimit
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
    ): AppResult<SearchPageResult<OnlineAlbum>> =
        // Audius exposes tracks, artists, and playlists without a separate album search endpoint.
        AppResult.Success(SearchPageResult(emptyList(), null, false))

    override suspend fun searchPlaylists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlinePlaylist>> = withContext(dispatchers.io) {
        val safeLimit = limit.coerceIn(1, 50)
        val safeOffset = offset.coerceAtLeast(0)
        executeSafeApiCall {
            audiusApi.searchPlaylists(
                query = query.trim(),
                appName = APP_NAME,
                limit = safeLimit,
                offset = safeOffset
            )
        }.map { resp ->
            val items = resp.data.mapNotNull { pl ->
                if (pl.id.isBlank() || pl.playlistName.isBlank()) return@mapNotNull null
                OnlinePlaylist(
                    id = pl.id,
                    provider = ProviderSource.AUDIUS,
                    title = pl.playlistName.trim(),
                    creatorName = pl.user?.name?.takeIf { it.isNotBlank() },
                    artworkUrl = pl.artwork?.medium480 ?: pl.artwork?.large1000 ?: pl.artwork?.small150,
                    trackCount = pl.trackCount ?: 0
                )
            }
            val hasMore = resp.data.size >= safeLimit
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
            executeSafeApiCall {
                audiusApi.getTrack(trackId = trackId, appName = APP_NAME)
            }.map { resp ->
                val dto = resp.data ?: return@map null
                if (dto.isStreamable != false) buildStreamUrl(dto.id) else null
            }
        }

    override suspend fun resolveDownloadUrl(trackId: String): AppResult<String?> =
        withContext(dispatchers.io) {
            executeSafeApiCall {
                audiusApi.getTrack(trackId = trackId, appName = APP_NAME)
            }.map { resp ->
                val dto = resp.data ?: return@map null
                if (dto.download?.isDownloadable == true) buildDownloadUrl(dto.id) else null
            }
        }

    private fun mapTrack(dto: AudiusTrackDto): OnlineTrack? {
        if (dto.id.isBlank() || dto.title.isBlank()) return null
        val streamAllowed = dto.isStreamable != false
        // Require Audius v1 structured `download.is_downloadable == true` so deprecated `is_downloadable` flags
        // without download entitlement never expose broken HTTP 403 Download buttons.
        val canDownload = dto.download?.isDownloadable == true
        val cover = dto.artwork?.medium480
            ?: dto.artwork?.large1000
            ?: dto.artwork?.small150
        return OnlineTrack(
            id = dto.id,
            provider = ProviderSource.AUDIUS,
            title = dto.title.trim(),
            artistName = dto.user?.name?.trim()?.ifBlank { dto.user.handle } ?: "Unknown Artist",
            albumName = null,
            artworkUrl = cover?.takeIf { it.isNotBlank() },
            durationMs = dto.duration.coerceAtLeast(0L) * 1000L,
            isFullTrackStreamAllowed = streamAllowed,
            streamUrl = if (streamAllowed) buildStreamUrl(dto.id) else "",
            isDownloadAuthorized = canDownload,
            downloadUrl = if (canDownload) buildDownloadUrl(dto.id) else null,
            licenseLabel = dto.license?.takeIf { it.isNotBlank() } ?: "Audius Creator Stream",
            genre = dto.genre?.takeIf { it.isNotBlank() },
            releaseYear = dto.releaseDate?.take(4)?.toIntOrNull()
        )
    }

    private fun buildStreamUrl(trackId: String): String =
        "${BASE_URL}v1/tracks/$trackId/stream?app_name=$APP_NAME"

    private fun buildDownloadUrl(trackId: String): String =
        "${BASE_URL}v1/tracks/$trackId/download?app_name=$APP_NAME"
}
