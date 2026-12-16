package com.echo.musicplayer.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.domain.model.LyricsMatch
import com.echo.musicplayer.domain.model.MetadataResolveRequest
import com.echo.musicplayer.domain.model.TrackItem

/**
 * Independent metadata resolution contract backed by MusicBrainz, Cover Art Archive,
 * iTunes Search API, and LRCLIB. Implementations never fabricate metadata or fake covers.
 */
interface MetadataRepository {
    suspend fun resolveTrackMetadata(request: MetadataResolveRequest): AppResult<TrackItem?>
    suspend fun resolveAlbumArtworkUrl(
        title: String,
        artist: String,
        album: String? = null,
        musicBrainzReleaseId: String? = null
    ): AppResult<String?>
    suspend fun resolveLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int = 0
    ): AppResult<LyricsMatch?>
}
