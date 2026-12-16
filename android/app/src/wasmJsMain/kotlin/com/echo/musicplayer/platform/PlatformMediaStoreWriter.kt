package com.echo.musicplayer.platform

actual object PlatformMediaStoreWriter {
    actual suspend fun updateTracksMetadata(
        updates: List<MediaStoreTrackUpdate>
    ): MediaStoreWriteBatchResult {
        return MediaStoreWriteBatchResult(
            updatedTrackIds = updates.map { it.trackId }.toSet()
        )
    }
}
