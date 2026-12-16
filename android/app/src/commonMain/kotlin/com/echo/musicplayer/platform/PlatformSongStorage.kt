package com.echo.musicplayer.platform

import com.echo.musicplayer.model.Track

/**
 * Persistent storage for downloaded/saved songs.
 * Writes complete audio files to persistent storage (MediaStore IS_PENDING=0 + filesDir/saved_songs/)
 * and caches cover mappings so saved tracks survive restarts and adb install -r updates.
 */
expect object PlatformSongStorage {
    suspend fun saveDownloadedSong(
        track: Track,
        audioBytes: ByteArray,
        fileExtension: String = "mp3",
        coverBytes: ByteArray? = null
    ): Track?

    fun isSavedAudioReadable(uriOrPath: String): Boolean

    fun hasAudioReadPermission(): Boolean
}
