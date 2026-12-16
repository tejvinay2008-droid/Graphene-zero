package com.echo.musicplayer.platform

/**
 * Cross-platform persistent key-value storage for ECHO preferences and metadata.
 * Persists favorites, settings, and playback state across runtime restarts.
 */
expect object PlatformStorage {
    fun getString(key: String, defaultValue: String = ""): String
    fun setString(key: String, value: String)
    fun getBytes(key: String): ByteArray?
    fun setBytes(key: String, bytes: ByteArray)
    fun savePlaylistCoverFile(playlistId: String, bytes: ByteArray, previousCoverPath: String? = null): String?
    fun copyCustomCoverFromFile(
        category: String,
        entityId: String,
        sourcePath: String,
        extension: String,
        previousCoverPath: String? = null
    ): String?
    fun saveCustomCoverBytes(
        category: String,
        entityId: String,
        bytes: ByteArray,
        extension: String? = null,
        previousCoverPath: String? = null
    ): String?
    fun extractVideoCoverPosterBytes(videoPathOrUri: String): ByteArray?
    fun saveAlbumCoverFile(albumId: String, bytes: ByteArray, previousCoverPath: String? = null): String?
    fun saveSongCoverFile(
        trackId: String,
        bytes: ByteArray,
        previousCoverPath: String? = null,
        isMonogramFallback: Boolean = false
    ): String?
    fun getCachedSongCoverPath(trackId: String, filePath: String = ""): String?
    fun setCachedSongCoverPath(trackId: String, filePath: String = "", coverPath: String)
    fun saveArtistCoverFile(
        artistName: String,
        bytes: ByteArray,
        previousCoverPath: String? = null
    ): String?
    fun getCachedArtistCoverPath(artistName: String): String?
    fun setCachedArtistCoverPath(artistName: String, coverPath: String)
    fun warmCachesSync()
    fun showToast(message: String)
    fun isLocalCoverReadable(uriOrPath: String): Boolean
    fun deleteCoverFile(pathOrKey: String?)
    fun clearAllCachedSongCovers(): Int
    fun getCachedSongCoverStats(): Pair<Int, Float>
    fun saveLyricsFile(trackId: String, jsonContent: String)
    fun loadLyricsFile(trackId: String): String?
    fun loadAllLyricsFiles(): List<String>
    fun deleteLyricsFile(trackId: String)
}
