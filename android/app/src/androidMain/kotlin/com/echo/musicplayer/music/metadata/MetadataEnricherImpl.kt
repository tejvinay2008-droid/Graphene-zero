package com.echo.musicplayer.music.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.metadata.CoverArtArchiveResolver
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.network.MusicBrainzClient
import kotlinx.coroutines.withContext

/**
 * Enriches [OnlineTrack] entries using MusicBrainz (1 req/sec rate-limited + User-Agent: GrapheneZero/1.0)
 * and Cover Art Archive ONLY when a track lacks real artwork or release metadata.
 * Never fabricates covers or overwrites provider-supplied real artwork.
 */
class MetadataEnricherImpl(
    private val musicBrainzClient: MusicBrainzClient,
    private val coverArtArchiveResolver: CoverArtArchiveResolver,
    private val dispatchers: DispatcherProvider
) : MetadataEnricher {

    override suspend fun enrichIfMissingCover(track: OnlineTrack): AppResult<OnlineTrack> =
        withContext(dispatchers.io) {
            if (!track.artworkUrl.isNullOrBlank()) {
                return@withContext AppResult.Success(track)
            }

            val query = "recording:\"${track.title.replace("\"", "\\\"")}\" " +
                "AND artist:\"${track.artistName.replace("\"", "\\\"")}\""
            val mbResult = musicBrainzClient.searchRecordings(query = query, limit = 3, offset = 0)
            val recording = when (mbResult) {
                is AppResult.Success -> mbResult.data.recordings.firstOrNull()
                is AppResult.Error -> return@withContext mbResult
                AppResult.Loading -> return@withContext AppResult.Loading
            } ?: return@withContext AppResult.Success(track)

            val release = recording.releases.firstOrNull()
            val releaseMbid = release?.id?.trim().orEmpty()
            val resolvedCover = if (releaseMbid.isNotBlank()) {
                coverArtArchiveResolver.resolveFrontCoverUrl(releaseMbid).getOrNull()
            } else null

            val resolvedAlbum = track.albumName ?: release?.title?.takeIf { it.isNotBlank() }
            val resolvedYear = track.releaseYear ?: (release?.date ?: recording.firstReleaseDate)
                ?.take(4)?.toIntOrNull()

            AppResult.Success(
                track.copy(
                    artworkUrl = resolvedCover ?: track.artworkUrl,
                    albumName = resolvedAlbum,
                    releaseYear = resolvedYear
                )
            )
        }
}
