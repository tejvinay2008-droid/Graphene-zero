package com.echo.musicplayer.music.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.music.domain.OnlineTrack

/**
 * Optional non-destructive artwork & metadata enricher backed by Cover Art Archive
 * and MusicBrainz (strictly rate-limited at 1 req/sec). Never fabricates fake artwork.
 */
interface MetadataEnricher {
    suspend fun enrichIfMissingCover(track: OnlineTrack): AppResult<OnlineTrack>
}
