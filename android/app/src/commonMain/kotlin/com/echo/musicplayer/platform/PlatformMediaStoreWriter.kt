package com.echo.musicplayer.platform

data class MediaStoreTrackUpdate(
    val trackId: String,
    val contentUri: String,
    val filePath: String,
    val newTitle: String,
    val newArtist: String,
    val updateDisplayName: Boolean = true
)

data class MediaStoreWriteBatchResult(
    val updatedTrackIds: Set<String> = emptySet(),
    val updatedFilePaths: Map<String, String> = emptyMap(),
    val permissionPendingCount: Int = 0,
    val failedCount: Int = 0
)

/**
 * Updates local audio metadata in the platform media catalog (Android MediaStore)
 * using scoped storage write requests when required without breaking content URIs.
 */
expect object PlatformMediaStoreWriter {
    suspend fun updateTracksMetadata(updates: List<MediaStoreTrackUpdate>): MediaStoreWriteBatchResult
}
