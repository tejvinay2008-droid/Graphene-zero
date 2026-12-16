package com.echo.musicplayer.music.domain

enum class PlaylistImportSource(val label: String) {
    AUTO("Auto"),
    YOUTUBE_MUSIC("YouTube Music"),
    SPOTIFY("Spotify")
}

data class PlaylistImportProgress(
    val message: String,
    val completed: Int = 0,
    val total: Int = 0
)

sealed interface PlaylistImportResult {
    data class Success(
        val playlistTitle: String,
        val source: PlaylistImportSource,
        val importedCount: Int,
        val skippedCount: Int,
        val playlistId: String
    ) : PlaylistImportResult

    data class Failure(val message: String) : PlaylistImportResult
}

interface PlaylistImporter {
    suspend fun importFromUrl(
        urlOrId: String,
        sourceHint: PlaylistImportSource = PlaylistImportSource.AUTO,
        onProgress: (PlaylistImportProgress) -> Unit = {}
    ): PlaylistImportResult
}
