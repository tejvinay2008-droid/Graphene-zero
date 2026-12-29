package com.echo.musicplayer.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal fun ByteArray.toNSData(): NSData = usePinned { pinned ->
    NSData.create(
        bytes = if (isEmpty()) null else pinned.addressOf(0),
        length = size.toULong()
    )
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val out = ByteArray(size)
    val src = bytes ?: return ByteArray(0)
    out.usePinned { pinned ->
        memcpy(pinned.addressOf(0), src, length)
    }
    return out
}

@OptIn(ExperimentalForeignApi::class)
internal object IosFilePaths {
    private val fileManager: NSFileManager
        get() = NSFileManager.defaultManager

    fun documentsRootDir(): String {
        val base = NSSearchPathForDirectoriesInDomains(
            NSDocumentDirectory,
            NSUserDomainMask,
            true
        ).firstOrNull() as? String ?: ""
        val dir = if (base.isNotBlank()) "$base/GrapheneZero" else "/tmp/GrapheneZero"
        ensureDirectory(dir)
        return dir
    }

    fun cachesRootDir(): String {
        val base = NSSearchPathForDirectoriesInDomains(
            NSCachesDirectory,
            NSUserDomainMask,
            true
        ).firstOrNull() as? String ?: ""
        val dir = if (base.isNotBlank()) "$base/GrapheneZero" else "/tmp/GrapheneZeroCache"
        ensureDirectory(dir)
        return dir
    }

    fun ensureDirectory(path: String): String {
        if (path.isNotBlank() && !fileManager.fileExistsAtPath(path)) {
            fileManager.createDirectoryAtPath(
                path = path,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }
        return path
    }
}

@OptIn(ExperimentalForeignApi::class)
actual object PlatformStorage {
    private val defaults: NSUserDefaults
        get() = NSUserDefaults.standardUserDefaults

    private val fileManager: NSFileManager
        get() = NSFileManager.defaultManager

    private fun blobDir(): String = IosFilePaths.ensureDirectory("${IosFilePaths.documentsRootDir()}/blobs")
    private fun coversDir(): String = IosFilePaths.ensureDirectory("${IosFilePaths.cachesRootDir()}/covers")
    private fun songCoversDir(): String = IosFilePaths.ensureDirectory("${coversDir()}/songs")
    private fun artistCoversDir(): String = IosFilePaths.ensureDirectory("${coversDir()}/artists")
    private fun playlistCoversDir(): String = IosFilePaths.ensureDirectory("${coversDir()}/playlists")
    private fun albumCoversDir(): String = IosFilePaths.ensureDirectory("${coversDir()}/albums")
    private fun lyricsDir(): String = IosFilePaths.ensureDirectory("${IosFilePaths.documentsRootDir()}/lyrics")

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "item" }

    actual fun getString(key: String, defaultValue: String): String {
        return defaults.stringForKey(key) ?: defaultValue
    }

    actual fun setString(key: String, value: String) {
        defaults.setObject(value, forKey = key)
    }

    actual fun getBytes(key: String): ByteArray? {
        if (key.isBlank()) return null
        val path = if (key.startsWith("/")) key else "${blobDir()}/${sanitizeFileName(key)}"
        if (!fileManager.fileExistsAtPath(path)) return null
        return NSData.dataWithContentsOfFile(path)?.toByteArray()
    }

    actual fun setBytes(key: String, bytes: ByteArray) {
        if (key.isBlank()) return
        val path = if (key.startsWith("/")) key else "${blobDir()}/${sanitizeFileName(key)}"
        val parent = path.substringBeforeLast('/', "")
        if (parent.isNotBlank()) IosFilePaths.ensureDirectory(parent)
        bytes.toNSData().writeToFile(path, atomically = true)
    }

    actual fun savePlaylistCoverFile(playlistId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        if (bytes.isEmpty()) return null
        deleteCoverFile(previousCoverPath)
        val path = "${playlistCoversDir()}/${sanitizeFileName(playlistId)}_${currentTimeMillis()}.jpg"
        return if (bytes.toNSData().writeToFile(path, atomically = true)) path else null
    }

    actual fun copyCustomCoverFromFile(
        category: String,
        entityId: String,
        sourcePath: String,
        extension: String,
        previousCoverPath: String?
    ): String? {
        if (sourcePath.isBlank() || !fileManager.fileExistsAtPath(sourcePath)) return null
        val data = NSData.dataWithContentsOfFile(sourcePath) ?: return null
        deleteCoverFile(previousCoverPath)
        val targetDir = IosFilePaths.ensureDirectory("${coversDir()}/${sanitizeFileName(category)}")
        val ext = extension.trim('.').ifBlank { "jpg" }
        val targetPath = "$targetDir/${sanitizeFileName(entityId)}_${currentTimeMillis()}.$ext"
        return if (data.writeToFile(targetPath, atomically = true)) targetPath else null
    }

    actual fun saveCustomCoverBytes(
        category: String,
        entityId: String,
        bytes: ByteArray,
        extension: String?,
        previousCoverPath: String?
    ): String? {
        if (bytes.isEmpty()) return null
        deleteCoverFile(previousCoverPath)
        val targetDir = IosFilePaths.ensureDirectory("${coversDir()}/${sanitizeFileName(category)}")
        val ext = extension?.trim('.')?.ifBlank { "jpg" } ?: "jpg"
        val targetPath = "$targetDir/${sanitizeFileName(entityId)}_${currentTimeMillis()}.$ext"
        return if (bytes.toNSData().writeToFile(targetPath, atomically = true)) targetPath else null
    }

    actual fun extractVideoCoverPosterBytes(videoPathOrUri: String): ByteArray? = null

    actual fun saveAlbumCoverFile(albumId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        if (bytes.isEmpty()) return null
        deleteCoverFile(previousCoverPath)
        val path = "${albumCoversDir()}/${sanitizeFileName(albumId)}_${currentTimeMillis()}.jpg"
        return if (bytes.toNSData().writeToFile(path, atomically = true)) path else null
    }

    actual fun saveSongCoverFile(
        trackId: String,
        bytes: ByteArray,
        previousCoverPath: String?,
        isMonogramFallback: Boolean
    ): String? {
        if (bytes.isEmpty()) return null
        deleteCoverFile(previousCoverPath)
        val suffix = if (isMonogramFallback) "_mono.png" else ".jpg"
        val path = "${songCoversDir()}/${sanitizeFileName(trackId)}$suffix"
        return if (bytes.toNSData().writeToFile(path, atomically = true)) {
            setCachedSongCoverPath(trackId, "", path)
            path
        } else {
            null
        }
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

    actual fun saveArtistCoverFile(
        artistName: String,
        bytes: ByteArray,
        previousCoverPath: String?
    ): String? {
        if (bytes.isEmpty() || artistName.isBlank()) return null
        deleteCoverFile(previousCoverPath)
        val path = "${artistCoversDir()}/${sanitizeFileName(artistName.lowercase().trim())}.jpg"
        return if (bytes.toNSData().writeToFile(path, atomically = true)) {
            setCachedArtistCoverPath(artistName, path)
            path
        } else {
            null
        }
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

    actual fun warmCachesSync() {
        IosFilePaths.documentsRootDir()
        IosFilePaths.cachesRootDir()
    }

    actual fun showToast(message: String) {
        // iOS uses non-intrusive status banners inside Compose rather than Android Toasts.
    }

    actual fun isLocalCoverReadable(uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        val cleanPath = uriOrPath.removePrefix("file://")
        return fileManager.fileExistsAtPath(cleanPath)
    }

    actual fun deleteCoverFile(pathOrKey: String?) {
        if (pathOrKey.isNullOrBlank()) return
        val cleanPath = pathOrKey.removePrefix("file://")
        if (fileManager.fileExistsAtPath(cleanPath)) {
            fileManager.removeItemAtPath(cleanPath, error = null)
        }
    }

    actual fun clearAllCachedSongCovers(): Int {
        val dir = songCoversDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return 0
        var removed = 0
        for (entry in entries) {
            val name = entry as? String ?: continue
            if (fileManager.removeItemAtPath("$dir/$name", error = null)) {
                removed++
            }
        }
        return removed
    }

    actual fun getCachedSongCoverStats(): Pair<Int, Float> {
        val dir = songCoversDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return 0 to 0f
        var count = 0
        var totalBytes = 0L
        for (entry in entries) {
            val name = entry as? String ?: continue
            val attrs = fileManager.attributesOfItemAtPath("$dir/$name", error = null)
            val sizeNum = attrs?.get(NSFileSize) as? NSNumber
            if (sizeNum != null) {
                count++
                totalBytes += sizeNum.longLongValue
            }
        }
        return count to (totalBytes / (1024f * 1024f))
    }

    actual fun saveLyricsFile(trackId: String, jsonContent: String) {
        if (trackId.isBlank() || jsonContent.isBlank()) return
        val path = "${lyricsDir()}/${sanitizeFileName(trackId)}.json"
        jsonContent.encodeToByteArray().toNSData().writeToFile(path, atomically = true)
    }

    actual fun loadLyricsFile(trackId: String): String? {
        if (trackId.isBlank()) return null
        val path = "${lyricsDir()}/${sanitizeFileName(trackId)}.json"
        if (!fileManager.fileExistsAtPath(path)) return null
        return NSData.dataWithContentsOfFile(path)?.toByteArray()?.decodeToString()
    }

    actual fun loadAllLyricsFiles(): List<String> {
        val dir = lyricsDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return emptyList()
        val results = mutableListOf<String>()
        for (entry in entries) {
            val name = entry as? String ?: continue
            if (!name.endsWith(".json")) continue
            val content = NSData.dataWithContentsOfFile("$dir/$name")?.toByteArray()?.decodeToString()
            if (!content.isNullOrBlank()) results.add(content)
        }
        return results
    }

    actual fun deleteLyricsFile(trackId: String) {
        if (trackId.isBlank()) return
        val path = "${lyricsDir()}/${sanitizeFileName(trackId)}.json"
        if (fileManager.fileExistsAtPath(path)) {
            fileManager.removeItemAtPath(path, error = null)
        }
    }

    internal fun exportAppStringEntries(excludedKeys: Set<String>): Map<String, String> {
        val raw = defaults.dictionaryRepresentation()
        val result = linkedMapOf<String, String>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            val value = v as? String ?: continue
            if (!isBackupSafeAppKey(key, excludedKeys)) continue
            result[key] = value
        }
        return result
    }

    internal fun exportLyricsMap(): Map<String, String> {
        val dir = lyricsDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        for (entry in entries) {
            val name = entry as? String ?: continue
            if (!name.endsWith(".json")) continue
            val content = NSData.dataWithContentsOfFile("$dir/$name")?.toByteArray()?.decodeToString()
            if (!content.isNullOrBlank()) {
                result[name.removeSuffix(".json")] = content
            }
        }
        return result
    }

    internal fun importAppStringEntries(entries: Map<String, String>, excludedKeys: Set<String>): Int {
        var applied = 0
        for ((key, value) in entries) {
            if (!isBackupSafeAppKey(key, excludedKeys)) continue
            defaults.setObject(value, forKey = key)
            applied++
        }
        return applied
    }

    private fun isBackupSafeAppKey(key: String, excludedKeys: Set<String>): Boolean {
        if (key in excludedKeys) return false
        val lower = key.lowercase()
        if (lower.contains("cookie") || lower.contains("token") || lower.contains("secret") || lower.contains("password")) {
            return false
        }
        return key.startsWith("echo_") ||
            key.startsWith("graphene_") ||
            key.startsWith("ios_eq_")
    }
}
