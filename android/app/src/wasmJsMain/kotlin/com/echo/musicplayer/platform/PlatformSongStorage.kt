package com.echo.musicplayer.platform

import com.echo.musicplayer.model.Track

actual object PlatformSongStorage {
    actual suspend fun saveDownloadedSong(
        track: Track,
        audioBytes: ByteArray,
        fileExtension: String,
        coverBytes: ByteArray?
    ): Track? = null

    actual fun isSavedAudioReadable(uriOrPath: String): Boolean = uriOrPath.isNotBlank()

    actual fun hasAudioReadPermission(): Boolean = false
}
