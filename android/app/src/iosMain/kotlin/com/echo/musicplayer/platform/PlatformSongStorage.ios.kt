package com.echo.musicplayer.platform

import com.echo.musicplayer.model.Track
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
actual object PlatformSongStorage {
    private val fileManager: NSFileManager
        get() = NSFileManager.defaultManager

    private fun savedSongsDir(): String =
        IosFilePaths.ensureDirectory("${IosFilePaths.documentsRootDir()}/saved_songs")

    private fun sanitize(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "track" }

    actual suspend fun saveDownloadedSong(
        track: Track,
        audioBytes: ByteArray,
        fileExtension: String,
        coverBytes: ByteArray?
    ): Track? {
        if (audioBytes.isEmpty()) return null
        val ext = fileExtension.trim('.').ifBlank { "m4a" }
        val filePath = "${savedSongsDir()}/${sanitize(track.id)}.$ext"
        val wrote = audioBytes.toNSData().writeToFile(filePath, atomically = true)
        if (!wrote) return null

        val savedCover = if (coverBytes != null && coverBytes.isNotEmpty()) {
            PlatformStorage.saveSongCoverFile(
                trackId = track.id,
                bytes = coverBytes,
                previousCoverPath = track.artworkUri
            )
        } else {
            track.artworkUri
        }

        return track.copy(
            filePath = filePath,
            contentUri = "file://$filePath",
            artworkType = "downloaded",
            artworkUri = savedCover.orEmpty()
        )
    }

    actual fun isSavedAudioReadable(uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        val clean = uriOrPath.removePrefix("file://")
        return fileManager.fileExistsAtPath(clean)
    }

    actual fun hasAudioReadPermission(): Boolean = true
}
