package com.echo.musicplayer.model

/**
 * Empty data container. Real audio files and actual user actions drive ECHO.
 * All early-stage dummy/mock/sample data has been permanently removed.
 */
object DummyData {
    val tracks: List<Track> = emptyList()
    val albums: List<Album> = emptyList()
    val artists: List<Artist> = emptyList()
    val playlists: List<Playlist> = emptyList()
    val recommendations: List<Track> = emptyList()
    val directoryFolders: List<DirectoryFolder> = emptyList()
    val history: List<HistoryItem> = emptyList()
}
