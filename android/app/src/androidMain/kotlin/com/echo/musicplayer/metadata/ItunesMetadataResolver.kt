package com.echo.musicplayer.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.map
import com.echo.musicplayer.domain.model.AlbumItem
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.network.api.ItunesSearchApi
import com.echo.musicplayer.network.executeSafeApiCall

/**
 * Official iTunes Search API metadata & cover art resolver.
 * Extracts verified title, artist, album, release year, genre, duration, and upgraded artwork URLs.
 */
class ItunesMetadataResolver(
    private val itunesSearchApi: ItunesSearchApi
) {
    suspend fun searchTracks(
        term: String,
        limit: Int = 25,
        offset: Int = 0
    ): AppResult<List<TrackItem>> {
        val cleanTerm = term.trim()
        if (cleanTerm.isEmpty()) return AppResult.Success(emptyList())

        val fetchLimit = (offset + limit).coerceIn(1, 100)
        return executeSafeApiCall {
            itunesSearchApi.search(term = cleanTerm, media = "music", entity = "song", limit = fetchLimit)
        }.map { response ->
            response.results
                .drop(offset.coerceAtLeast(0))
                .take(limit.coerceAtLeast(1))
                .mapNotNull { dto ->
                    val title = dto.trackName?.trim().orEmpty()
                    val artist = dto.artistName?.trim().orEmpty()
                    if (title.isEmpty() || artist.isEmpty()) return@mapNotNull null
                    TrackItem(
                        id = "itunes_${dto.trackId ?: (artist + title).hashCode()}",
                        title = title,
                        artist = artist,
                        album = dto.collectionName?.trim().orEmpty(),
                        durationMs = dto.trackTimeMillis ?: 0L,
                        trackNumber = dto.trackNumber ?: 0,
                        releaseYear = dto.releaseDate?.take(4)?.toIntOrNull() ?: 0,
                        genre = dto.primaryGenreName?.trim().orEmpty(),
                        artworkUrl = upgradeArtworkUrl(dto.artworkUrl100).orEmpty(),
                        streamUrl = dto.previewUrl?.trim().orEmpty(),
                        mimeType = "audio/mp4",
                        playbackSource = PlaybackSource.AUTHORIZED_ONLINE,
                        isExplicit = dto.trackExplicitness.equals("explicit", ignoreCase = true)
                    )
                }
        }
    }

    suspend fun searchAlbums(
        term: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<List<AlbumItem>> {
        val cleanTerm = term.trim()
        if (cleanTerm.isEmpty()) return AppResult.Success(emptyList())

        val fetchLimit = (offset + limit).coerceIn(1, 100)
        return executeSafeApiCall {
            itunesSearchApi.search(term = cleanTerm, media = "music", entity = "album", limit = fetchLimit)
        }.map { response ->
            response.results
                .drop(offset.coerceAtLeast(0))
                .take(limit.coerceAtLeast(1))
                .mapNotNull { dto ->
                    val albumTitle = dto.collectionName?.trim().orEmpty()
                    val artist = dto.artistName?.trim().orEmpty()
                    if (albumTitle.isEmpty() || artist.isEmpty()) return@mapNotNull null
                    AlbumItem(
                        id = "itunes_alb_${dto.collectionId ?: (artist + albumTitle).hashCode()}",
                        title = albumTitle,
                        artist = artist,
                        releaseYear = dto.releaseDate?.take(4)?.toIntOrNull() ?: 0,
                        artworkUrl = upgradeArtworkUrl(dto.artworkUrl100).orEmpty()
                    )
                }
        }
    }

    suspend fun resolveBestCoverUrl(title: String, artist: String, album: String?): AppResult<String?> {
        val term = listOfNotNull(
            title.trim().takeIf { it.isNotEmpty() },
            artist.trim().takeIf { it.isNotEmpty() },
            album?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(" ")
        if (term.isEmpty()) return AppResult.Success(null)

        return searchTracks(term = term, limit = 3, offset = 0).map { tracks ->
            tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
        }
    }

    fun upgradeArtworkUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed
            .replace("100x100bb", "600x600bb")
            .replace("60x60bb", "600x600bb")
    }
}
