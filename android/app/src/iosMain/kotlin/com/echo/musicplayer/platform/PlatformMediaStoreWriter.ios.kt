package com.echo.musicplayer.platform

actual object PlatformMediaStoreWriter {
    actual suspend fun updateTracksMetadata(
        updates: List<MediaStoreTrackUpdate>
    ): MediaStoreWriteBatchResult {
        // iOS uses local repository metadata records rather than a shared Android MediaStore database.
        return MediaStoreWriteBatchResult(
            updatedTrackIds = updates.map { it.trackId }.toSet()
        )
    }
}
