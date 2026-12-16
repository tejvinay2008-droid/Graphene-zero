package com.echo.musicplayer.platform

import kotlinx.browser.window

actual object PlatformStorage {
    private val memoryByteStore = mutableMapOf<String, ByteArray>()

    actual fun getString(key: String, defaultValue: String): String {
        return try {
            window.localStorage.getItem(key) ?: defaultValue
        } catch (_: Throwable) {
            defaultValue
        }
    }

    actual fun setString(key: String, value: String) {
        try {
            window.localStorage.setItem(key, value)
        } catch (_: Throwable) {}
    }

    actual fun getBytes(key: String): ByteArray? {
        return memoryByteStore[key]
    }

    actual fun setBytes(key: String, bytes: ByteArray) {
        memoryByteStore[key] = bytes
    }

    actual fun savePlaylistCoverFile(playlistId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        if (bytes.isEmpty()) return null
        if (!previousCoverPath.isNullOrBlank()) {
            memoryByteStore.remove(previousCoverPath)
        }
        val key = "playlist_covers/${playlistId}_${currentTimeMillis()}.jpg"
        memoryByteStore[key] = bytes
        return key
    }

    actual fun copyCustomCoverFromFile(
        category: String,
        entityId: String,
        sourcePath: String,
        extension: String,
        previousCoverPath: String?
    ): String? = null

    actual fun saveCustomCoverBytes(
        category: String,
        entityId: String,
        bytes: ByteArray,
        extension: String?,
        previousCoverPath: String?
    ): String? {
        if (bytes.isEmpty()) return null
        val key = "custom_covers/${category}/${entityId}_${currentTimeMillis()}.${extension ?: "jpg"}"
        memoryByteStore[key] = bytes
        return key
    }

    actual fun extractVideoCoverPosterBytes(videoPathOrUri: String): ByteArray? = null

    actual fun saveAlbumCoverFile(albumId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        if (bytes.isEmpty()) return null
        if (!previousCoverPath.isNullOrBlank()) {
            memoryByteStore.remove(previousCoverPath)
        }
        val key = "album_covers/${albumId}_${currentTimeMillis()}.jpg"
        memoryByteStore[key] = bytes
        return key
    }

    actual fun saveSongCoverFile(
        trackId: String,
        bytes: ByteArray,
        previousCoverPath: String?,
        isMonogramFallback: Boolean
    ): String? {
        if (bytes.isEmpty()) return null
        if (!previousCoverPath.isNullOrBlank()) {
            memoryByteStore.remove(previousCoverPath)
        }
        val key = if (isMonogramFallback) {
            "song_covers/${trackId}_mono.png"
        } else {
            "song_covers/${trackId}.jpg"
        }
        memoryByteStore[key] = bytes
        setCachedSongCoverPath(trackId, "", key)
        return key
    }

    actual fun getCachedSongCoverPath(trackId: String, filePath: String): String? {
        val byId = getString("song_cover_map_id_$trackId", "")
        if (byId.isNotBlank() && isLocalCoverReadable(byId)) return byId
        if (filePath.isNotBlank()) {
            val byPath = getString("song_cover_map_path_$filePath", "")
            if (byPath.isNotBlank() && isLocalCoverReadable(byPath)) return byPath
        }
        return null
    }

    actual fun setCachedSongCoverPath(trackId: String, filePath: String, coverPath: String) {
        if (trackId.isNotBlank() && coverPath.isNotBlank()) {
            setString("song_cover_map_id_$trackId", coverPath)
        }
        if (filePath.isNotBlank() && coverPath.isNotBlank()) {
            setString("song_cover_map_path_$filePath", coverPath)
        }
    }

    actual fun saveArtistCoverFile(artistName: String, bytes: ByteArray, previousCoverPath: String?): String? {
        if (bytes.isEmpty() || artistName.isBlank()) return null
        val key = "artist_covers/${artistName.lowercase().trim()}.jpg"
        memoryByteStore[key] = bytes
        setCachedArtistCoverPath(artistName, key)
        return key
    }

    actual fun getCachedArtistCoverPath(artistName: String): String? {
        val byName = getString("artist_cover_map_${artistName.lowercase().trim()}", "")
        return if (byName.isNotBlank() && isLocalCoverReadable(byName)) byName else null
    }

    actual fun setCachedArtistCoverPath(artistName: String, coverPath: String) {
        if (artistName.isNotBlank() && coverPath.isNotBlank()) {
            setString("artist_cover_map_${artistName.lowercase().trim()}", coverPath)
        }
    }

    actual fun warmCachesSync() {}

    actual fun showToast(message: String) {}

    actual fun isLocalCoverReadable(uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        return memoryByteStore.containsKey(uriOrPath) || uriOrPath.startsWith("artwork/")
    }

    actual fun saveLyricsFile(trackId: String, jsonContent: String) {
        if (trackId.isNotBlank() && jsonContent.isNotBlank()) {
            setString("lyrics_json_$trackId", jsonContent)
        }
    }

    actual fun loadLyricsFile(trackId: String): String? {
        if (trackId.isBlank()) return null
        return getString("lyrics_json_$trackId", "").takeIf { it.isNotBlank() }
    }

    actual fun loadAllLyricsFiles(): List<String> = emptyList()

    actual fun deleteLyricsFile(trackId: String) {
        if (trackId.isNotBlank()) setString("lyrics_json_$trackId", "")
    }

    actual fun deleteCoverFile(pathOrKey: String?) {
        if (!pathOrKey.isNullOrBlank()) {
            memoryByteStore.remove(pathOrKey)
        }
    }

    actual fun clearAllCachedSongCovers(): Int {
        val count = memoryByteStore.keys.count { it.startsWith("song_covers/") }
        memoryByteStore.keys.removeAll { it.startsWith("song_covers/") }
        return count
    }

    actual fun getCachedSongCoverStats(): Pair<Int, Float> {
        var totalBytes = 0L
        var count = 0
        for ((k, v) in memoryByteStore) {
            if (k.startsWith("song_covers/")) {
                count++
                totalBytes += v.size
            }
        }
        return count to (totalBytes / (1024f * 1024f))
    }
}
