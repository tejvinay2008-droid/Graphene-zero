package com.echo.musicplayer.platform

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.echo.musicplayer.ui.image.isVideoCoverPath
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

actual object PlatformStorage {
    private const val PREF_APP_SETTINGS = "graphene_app_preferences"
    private const val PREF_SONG_COVER_CACHE = "echo_song_cover_cache"
    private const val PREF_ARTIST_COVER_CACHE = "echo_artist_cover_cache"

    private val inMemoryStore = ConcurrentHashMap<String, String>()
    private val inMemoryByteStore = ConcurrentHashMap<String, ByteArray>()
    private val inMemorySongCoverMap = ConcurrentHashMap<String, String>()
    private val inMemoryArtistCoverMap = ConcurrentHashMap<String, String>()

    @Volatile
    private var storageDir: File? = null
    @Volatile
    private var cacheRootDir: File? = null
    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var appPrefs: SharedPreferences? = null
    @Volatile
    private var songCoverPrefs: SharedPreferences? = null
    @Volatile
    private var artistCoverPrefs: SharedPreferences? = null
    @Volatile
    private var hasWarmedCaches = false
    private val cacheWarmLock = Any()

    fun init(filesDir: File, context: Context? = null) {
        storageDir = filesDir
        if (context != null) {
            val appCtx = context.applicationContext
            appContext = appCtx
            cacheRootDir = appCtx.cacheDir
            getOrInitAppPrefs()
        }
    }

    private fun getOrInitAppPrefs(): SharedPreferences? {
        appPrefs?.let { return it }
        val ctx = appContext ?: return null
        return synchronized(cacheWarmLock) {
            appPrefs ?: ctx.getSharedPreferences(PREF_APP_SETTINGS, Context.MODE_PRIVATE).also {
                appPrefs = it
            }
        }
    }

    private fun getOrInitSongCoverPrefs(): SharedPreferences? {
        songCoverPrefs?.let { return it }
        val ctx = appContext ?: return null
        return synchronized(cacheWarmLock) {
            songCoverPrefs ?: ctx.getSharedPreferences(PREF_SONG_COVER_CACHE, Context.MODE_PRIVATE).also {
                songCoverPrefs = it
            }
        }
    }

    private fun getOrInitArtistCoverPrefs(): SharedPreferences? {
        artistCoverPrefs?.let { return it }
        val ctx = appContext ?: return null
        return synchronized(cacheWarmLock) {
            artistCoverPrefs ?: ctx.getSharedPreferences(PREF_ARTIST_COVER_CACHE, Context.MODE_PRIVATE).also {
                artistCoverPrefs = it
            }
        }
    }

    /**
     * Hydrates SharedPreferences cover mappings and migrates legacy filesDir/song_covers/ + artist photos
     * into cacheDir/song_covers/ and filesDir/artist_covers/ on Dispatchers.IO in one single pass.
     */
    actual fun warmCachesSync() {
        if (hasWarmedCaches) return
        synchronized(cacheWarmLock) {
            if (hasWarmedCaches) return
            val filesDir = storageDir
            val cacheDir = cacheRootDir ?: appContext?.cacheDir
            if (filesDir != null && cacheDir != null) {
                getOrInitSongCoverPrefs()
                getOrInitArtistCoverPrefs()
                hydrateAndMigrateSongCoverCache(filesDir, cacheDir)
                hydrateAndMigrateArtistCoverCache(filesDir)
            }
            hasWarmedCaches = true
        }
    }

    actual fun showToast(message: String) {
        val ctx = appContext ?: return
        if (message.isBlank()) return
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            runCatching {
                Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun songCoversCacheDir(): File {
        val root = cacheRootDir ?: appContext?.cacheDir ?: storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
        return File(root, "song_covers")
    }

    internal fun resolveCacheRootDir(): File =
        cacheRootDir ?: appContext?.cacheDir ?: storageDir ?: File(System.getProperty("java.io.tmpdir", "."))

    private fun artistCoversDir(): File {
        val root = storageDir ?: appContext?.filesDir ?: File(System.getProperty("java.io.tmpdir", "."))
        return File(root, "artist_covers")
    }

    private fun normalizeArtistKey(artistName: String): String =
        artistName.lowercase().trim()

    private fun sanitizeEntityId(entityId: String): String =
        entityId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }

    /**
     * Migrates any legacy covers in filesDir/song_covers/ into cacheDir/song_covers/ with stable names
     * and hydrates SharedPreferences mappings for zero loss across app restarts and adb install -r updates.
     */
    private fun hydrateAndMigrateSongCoverCache(filesDir: File, cacheDir: File) {
        try {
            val prefs = songCoverPrefs
            prefs?.all?.forEach { (k, v) ->
                if (v is String && v.isNotBlank()) {
                    inMemorySongCoverMap[k] = v
                }
            }

            val targetDir = File(cacheDir, "song_covers")
            if (!targetDir.exists()) targetDir.mkdirs()

            val legacyDir = File(filesDir, "song_covers")
            if (legacyDir.exists() && legacyDir.isDirectory) {
                val tsSuffixRegex = Regex("""^(.+?)(_mono)?_(\d{10,})\.(jpg|jpeg|png|webp)$""", RegexOption.IGNORE_CASE)
                legacyDir.listFiles()?.forEach { src ->
                    if (!src.isFile || src.length() <= 0L) return@forEach
                    val m = tsSuffixRegex.matchEntire(src.name)
                    val stableName = if (m != null) {
                        val safeId = m.groupValues[1]
                        val mono = m.groupValues[2]
                        val ext = m.groupValues[4].lowercase()
                        "${safeId}${mono}.${ext}"
                    } else {
                        src.name
                    }
                    val dest = File(targetDir, stableName)
                    if (!dest.exists() || dest.length() == 0L) {
                        runCatching {
                            src.copyTo(dest, overwrite = true)
                        }
                    }
                    if (dest.exists() && dest.isFile && dest.length() > 0L) {
                        val baseId = stableName
                            .substringBeforeLast('.')
                            .removeSuffix("_mono")
                        if (baseId.isNotBlank()) {
                            inMemorySongCoverMap["id:$baseId"] = dest.absolutePath
                            prefs?.edit()?.putString("id:$baseId", dest.absolutePath)?.apply()
                        }
                        runCatching { src.delete() }
                    }
                }
            }

            // Single directory scan of cacheDir/song_covers/ so startup mapping hits ConcurrentHashMap in O(1)
            targetDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0L) {
                    val baseId = f.nameWithoutExtension.removeSuffix("_mono")
                    if (baseId.isNotBlank() && !inMemorySongCoverMap.containsKey("id:$baseId")) {
                        inMemorySongCoverMap["id:$baseId"] = f.absolutePath
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun hydrateAndMigrateArtistCoverCache(filesDir: File) {
        try {
            val prefs = artistCoverPrefs
            prefs?.all?.forEach { (k, v) ->
                if (v is String && v.isNotBlank()) {
                    inMemoryArtistCoverMap[k] = v
                }
            }

            val dir = File(filesDir, "artist_covers")
            if (!dir.exists()) dir.mkdirs()

            // Index valid existing files inside filesDir/artist_covers/ once in O(N)
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() > 0L) {
                    val key = "id:${f.nameWithoutExtension}"
                    if (!inMemoryArtistCoverMap.containsKey(key)) {
                        inMemoryArtistCoverMap[key] = f.absolutePath
                    }
                }
            }

            // Migrate legacy echo_artist_photo_*.bin bytes into filesDir/artist_covers/ cleanly
            filesDir.listFiles()?.forEach { f ->
                if (f.isFile && f.length() >= 64L && f.name.startsWith("echo_artist_photo_") && f.name.endsWith(".bin")) {
                    val rawKey = f.name.removePrefix("echo_").removeSuffix(".bin")
                    val artistPart = rawKey.removePrefix("artist_photo_").trim()
                    if (artistPart.isNotBlank() && !inMemoryArtistCoverMap.containsKey("artist:$artistPart")) {
                        val bytes = runCatching { f.readBytes() }.getOrNull()
                        if (bytes != null && bytes.size >= 64) {
                            saveArtistCoverFile(artistPart, bytes)
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    actual fun getString(key: String, defaultValue: String): String {
        val mem = inMemoryStore[key]
        if (mem != null) return mem

        val prefs = getOrInitAppPrefs()
        if (prefs != null && prefs.contains(key)) {
            val persisted = prefs.getString(key, null)
            if (persisted != null) {
                inMemoryStore[key] = persisted
                return persisted
            }
        }

        val dir = storageDir ?: return defaultValue
        val file = File(dir, "echo_$key.dat")
        return if (file.exists() && file.isFile) {
            try {
                val diskValue = file.readText()
                inMemoryStore[key] = diskValue
                prefs?.edit()?.putString(key, diskValue)?.apply()
                diskValue
            } catch (_: Throwable) {
                defaultValue
            }
        } else {
            defaultValue
        }
    }

    actual fun setString(key: String, value: String) {
        inMemoryStore[key] = value
        runCatching {
            getOrInitAppPrefs()?.edit()?.putString(key, value)?.apply()
        }
        try {
            val dir = storageDir ?: return
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "echo_$key.dat")
            val tmp = File(dir, "echo_$key.dat.tmp")
            tmp.writeText(value)
            if (!tmp.renameTo(file)) {
                file.writeText(value)
                tmp.delete()
            }
        } catch (_: Throwable) {}
    }

    actual fun getBytes(key: String): ByteArray? {
        if (key.isBlank() || isVideoCoverPath(key)) return null
        val mem = inMemoryByteStore[key]
        if (mem != null) return mem

        val dir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
        // Support direct internal file paths (e.g. context.cacheDir/song_covers/ or filesDir/custom_covers/)
        val directFile = when {
            key.startsWith("file://") -> File(Uri.parse(key).path ?: key.removePrefix("file://"))
            key.startsWith("/") -> {
                val f = File(key)
                if (f.exists() && f.isFile && f.length() > 0L) {
                    f
                } else if (key.contains("/song_covers/")) {
                    val fileName = key.substringAfterLast('/')
                    val tsRegex = Regex("""^(.+?)(_mono)?_(\d{10,})\.(jpg|jpeg|png|webp|gif)$""", RegexOption.IGNORE_CASE)
                    val m = tsRegex.matchEntire(fileName)
                    val stableName = if (m != null) "${m.groupValues[1]}${m.groupValues[2]}.${m.groupValues[4].lowercase()}" else fileName
                    File(songCoversCacheDir(), stableName)
                } else {
                    f
                }
            }
            key.startsWith("song_covers/") -> {
                val cacheCandidate = File(songCoversCacheDir(), key.removePrefix("song_covers/"))
                if (cacheCandidate.exists() && cacheCandidate.isFile && cacheCandidate.length() > 0L) {
                    cacheCandidate
                } else {
                    File(dir, key)
                }
            }
            key.startsWith("custom_covers/") -> File(dir, key)
            key.startsWith("playlist_covers/") -> File(dir, key)
            key.startsWith("album_covers/") -> File(dir, key)
            key.startsWith("artist_covers/") -> File(dir, key)
            else -> null
        }
        if (directFile != null && directFile.exists() && directFile.isFile) {
            if (isVideoCoverPath(directFile.name) || directFile.length() > 20L * 1024L * 1024L) {
                return null
            }
            return try {
                directFile.readBytes().also { inMemoryByteStore[key] = it }
            } catch (_: Throwable) {
                null
            }
        }

        val safeName = key.replace("/", "_").replace("\\", "_")
        val file = File(dir, "echo_$safeName.bin")
        return if (file.exists() && file.isFile) {
            try {
                file.readBytes().also { inMemoryByteStore[key] = it }
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    actual fun setBytes(key: String, bytes: ByteArray) {
        inMemoryByteStore[key] = bytes
        try {
            val dir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
            val safeName = key.replace("/", "_").replace("\\", "_")
            val file = File(dir, "echo_$safeName.bin")
            FileOutputStream(file).use { out ->
                out.write(bytes)
                out.flush()
            }
        } catch (_: Throwable) {}
    }

    actual fun savePlaylistCoverFile(playlistId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        return saveCoverFileInSubdir(
            subdir = "custom_covers/playlists",
            entityId = playlistId,
            bytes = bytes,
            previousCoverPath = previousCoverPath,
            legacyBinKey = "playlist_cover_$playlistId"
        )
    }

    actual fun copyCustomCoverFromFile(
        category: String,
        entityId: String,
        sourcePath: String,
        extension: String,
        previousCoverPath: String?
    ): String? {
        val src = File(sourcePath)
        if (!src.exists() || !src.isFile || src.length() <= 0L) return null
        return try {
            val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
            val safeCategory = category.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "media" }
            val coversDir = File(baseDir, "custom_covers/$safeCategory")
            if (!coversDir.exists()) coversDir.mkdirs()

            val safeId = sanitizeEntityId(entityId)
            val cleanExt = extension.trim().lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
            var ts = System.currentTimeMillis()
            var targetFile = File(coversDir, "${safeId}_${ts}.$cleanExt")
            while (targetFile.exists()) {
                ts += 1
                targetFile = File(coversDir, "${safeId}_${ts}.$cleanExt")
            }

            FileInputStream(src).use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            }
            if (!targetFile.exists() || targetFile.length() <= 0L) return null
            val savedPath = targetFile.absolutePath

            if (!previousCoverPath.isNullOrBlank() && previousCoverPath != savedPath) {
                deleteCoverFile(previousCoverPath)
            }
            coversDir.listFiles()?.forEach { candidate ->
                if (candidate.isFile && candidate.name.startsWith("${safeId}_") && candidate.absolutePath != savedPath) {
                    inMemoryByteStore.remove(candidate.absolutePath)
                    runCatching { candidate.delete() }
                }
            }
            if (src.absolutePath.contains("staged_covers")) {
                runCatching { src.delete() }
            }
            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    actual fun saveCustomCoverBytes(
        category: String,
        entityId: String,
        bytes: ByteArray,
        extension: String?,
        previousCoverPath: String?
    ): String? {
        if (bytes.isEmpty()) return null
        val safeCategory = category.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "media" }
        val saved = saveCoverFileInSubdir(
            subdir = "custom_covers/$safeCategory",
            entityId = entityId,
            bytes = bytes,
            previousCoverPath = previousCoverPath,
            legacyBinKey = "custom_cover_$entityId",
            forcedExtension = extension
        )
        if (saved != null && safeCategory == "songs") {
            setCachedSongCoverPath(trackId = entityId, filePath = "", coverPath = saved)
        }
        return saved
    }

    actual fun extractVideoCoverPosterBytes(videoPathOrUri: String): ByteArray? {
        val trimmed = videoPathOrUri.trim()
        if (trimmed.isBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            when {
                trimmed.startsWith("/") -> {
                    val f = File(trimmed)
                    if (!f.exists() || !f.isFile || f.length() <= 0L) return null
                    retriever.setDataSource(f.absolutePath)
                }
                trimmed.startsWith("file://") -> {
                    val path = Uri.parse(trimmed).path ?: return null
                    val f = File(path)
                    if (!f.exists() || !f.isFile || f.length() <= 0L) return null
                    retriever.setDataSource(f.absolutePath)
                }
                trimmed.startsWith("content://") -> {
                    val ctx = appContext ?: return null
                    retriever.setDataSource(ctx, Uri.parse(trimmed))
                }
                else -> return null
            }
            val rawFrame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val maxDim = 720
            val scaled = if (rawFrame.width > maxDim || rawFrame.height > maxDim) {
                val scale = maxDim.toFloat() / maxOf(rawFrame.width, rawFrame.height).toFloat()
                Bitmap.createScaledBitmap(
                    rawFrame,
                    (rawFrame.width * scale).toInt().coerceAtLeast(1),
                    (rawFrame.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                rawFrame
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
            if (scaled !== rawFrame) scaled.recycle()
            rawFrame.recycle()
            out.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    actual fun saveAlbumCoverFile(albumId: String, bytes: ByteArray, previousCoverPath: String?): String? {
        return saveCoverFileInSubdir(
            subdir = "album_covers",
            entityId = albumId,
            bytes = bytes,
            previousCoverPath = previousCoverPath,
            legacyBinKey = "album_cover_$albumId"
        )
    }

    actual fun saveSongCoverFile(
        trackId: String,
        bytes: ByteArray,
        previousCoverPath: String?,
        isMonogramFallback: Boolean
    ): String? {
        if (bytes.isEmpty()) return null
        return try {
            val coversDir = songCoversCacheDir()
            if (!coversDir.exists()) {
                coversDir.mkdirs()
            }

            val safeId = sanitizeEntityId(trackId)
            val ext = detectImageExtension(bytes, isMonogramFallback)
            val targetName = if (isMonogramFallback) "${safeId}_mono.png" else "${safeId}.$ext"
            val targetFile = File(coversDir, targetName)

            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
                out.flush()
            }

            if (!targetFile.exists() || targetFile.length() <= 0L) return null
            val savedPath = targetFile.absolutePath
            inMemoryByteStore[savedPath] = bytes

            if (!previousCoverPath.isNullOrBlank() && previousCoverPath != savedPath) {
                deleteCoverFile(previousCoverPath)
            }
            coversDir.listFiles()?.forEach { candidate ->
                if (candidate.isFile &&
                    candidate.absolutePath != savedPath &&
                    (candidate.name == "${safeId}_mono.png" ||
                        candidate.name.startsWith("${safeId}.") ||
                        candidate.name.startsWith("${safeId}_"))
                ) {
                    inMemoryByteStore.remove(candidate.absolutePath)
                    runCatching { candidate.delete() }
                }
            }
            deleteCoverFile("custom_cover_$trackId")
            setCachedSongCoverPath(trackId = trackId, filePath = "", coverPath = savedPath)
            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    actual fun getCachedSongCoverPath(trackId: String, filePath: String): String? {
        val safeId = sanitizeEntityId(trackId)
        val prefs = getOrInitSongCoverPrefs()
        val candidates = listOfNotNull(
            inMemorySongCoverMap["id:$trackId"],
            prefs?.getString("id:$trackId", null),
            inMemorySongCoverMap["id:$safeId"],
            prefs?.getString("id:$safeId", null),
            if (filePath.isNotBlank()) inMemorySongCoverMap["path:$filePath"] else null,
            if (filePath.isNotBlank()) prefs?.getString("path:$filePath", null) else null
        )

        val cacheDir = songCoversCacheDir()
        for (raw in candidates) {
            val path = raw.trim()
            if (path.isBlank()) continue
            val f = File(path)
            if (f.exists() && f.isFile && f.length() > 0L) {
                // Ensure path sits in cacheDir/song_covers if migrated or still valid on disk
                return f.absolutePath
            }
        }

        // Direct probe by stable song ID filename inside context.cacheDir/song_covers/
        val probeNames = listOf("${safeId}.jpg", "${safeId}.png", "${safeId}.webp", "${safeId}_mono.png")
        for (name in probeNames) {
            val f = File(cacheDir, name)
            if (f.exists() && f.isFile && f.length() > 0L) {
                val resolved = f.absolutePath
                setCachedSongCoverPath(trackId, filePath, resolved)
                return resolved
            }
        }
        return null
    }

    actual fun setCachedSongCoverPath(trackId: String, filePath: String, coverPath: String) {
        val trimmed = coverPath.trim()
        if (trimmed.isBlank()) return
        val editor = getOrInitSongCoverPrefs()?.edit()
        if (trackId.isNotBlank()) {
            inMemorySongCoverMap["id:$trackId"] = trimmed
            editor?.putString("id:$trackId", trimmed)
            val safeId = sanitizeEntityId(trackId)
            inMemorySongCoverMap["id:$safeId"] = trimmed
            editor?.putString("id:$safeId", trimmed)
        }
        if (filePath.isNotBlank()) {
            inMemorySongCoverMap["path:$filePath"] = trimmed
            editor?.putString("path:$filePath", trimmed)
        }
        editor?.apply()
    }

    actual fun saveArtistCoverFile(
        artistName: String,
        bytes: ByteArray,
        previousCoverPath: String?
    ): String? {
        if (bytes.isEmpty() || artistName.isBlank()) return null
        return try {
            val dir = artistCoversDir()
            if (!dir.exists()) dir.mkdirs()

            val norm = normalizeArtistKey(artistName)
            val safeId = sanitizeEntityId(norm)
            val ext = detectImageExtension(bytes, isMonogramFallback = false)
            val targetFile = File(dir, "${safeId}.$ext")

            val tempFile = File(dir, "${safeId}.${ext}.tmp")
            FileOutputStream(tempFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val savedPath = targetFile.absolutePath
            inMemoryByteStore[savedPath] = bytes
            setCachedArtistCoverPath(artistName, savedPath)

            if (!previousCoverPath.isNullOrBlank() && previousCoverPath != savedPath) {
                deleteCoverFile(previousCoverPath)
            }
            listOf("jpg", "jpeg", "png", "webp").forEach { candidateExt ->
                if (candidateExt != ext) {
                    val stale = File(dir, "${safeId}.$candidateExt")
                    if (stale.exists() && stale.absolutePath != savedPath) {
                        inMemoryByteStore.remove(stale.absolutePath)
                        runCatching { stale.delete() }
                    }
                }
            }

            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    actual fun getCachedArtistCoverPath(artistName: String): String? {
        val norm = normalizeArtistKey(artistName)
        if (norm.isBlank()) return null
        val safeId = sanitizeEntityId(norm)
        val prefs = getOrInitArtistCoverPrefs()
        val candidates = listOfNotNull(
            inMemoryArtistCoverMap["artist:$norm"],
            prefs?.getString("artist:$norm", null),
            inMemoryArtistCoverMap["id:$safeId"]
        )
        for (raw in candidates) {
            val path = raw.trim()
            if (path.isBlank()) continue
            val f = File(path)
            if (f.exists() && f.isFile && f.length() > 0L) {
                return f.absolutePath
            }
        }
        val dir = artistCoversDir()
        if (dir.exists()) {
            for (name in listOf("${safeId}.jpg", "${safeId}.png", "${safeId}.webp")) {
                val f = File(dir, name)
                if (f.exists() && f.isFile && f.length() > 0L) {
                    val resolved = f.absolutePath
                    setCachedArtistCoverPath(artistName, resolved)
                    return resolved
                }
            }
        }
        return null
    }

    actual fun setCachedArtistCoverPath(artistName: String, coverPath: String) {
        val norm = normalizeArtistKey(artistName)
        val trimmed = coverPath.trim()
        if (norm.isBlank() || trimmed.isBlank()) return
        val safeId = sanitizeEntityId(norm)
        inMemoryArtistCoverMap["artist:$norm"] = trimmed
        inMemoryArtistCoverMap["id:$safeId"] = trimmed
        getOrInitArtistCoverPrefs()?.edit()
            ?.putString("artist:$norm", trimmed)
            ?.putString("id:$safeId", trimmed)
            ?.apply()
    }

    private fun detectImageExtension(bytes: ByteArray, isMonogramFallback: Boolean): String {
        if (isMonogramFallback) return "png"
        if (bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0x89 &&
            (bytes[1].toInt() and 0xFF) == 0x50 &&
            (bytes[2].toInt() and 0xFF) == 0x4E &&
            (bytes[3].toInt() and 0xFF) == 0x47
        ) return "png"
        if (bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 'R'.code &&
            (bytes[1].toInt() and 0xFF) == 'I'.code &&
            (bytes[2].toInt() and 0xFF) == 'F'.code &&
            (bytes[3].toInt() and 0xFF) == 'F'.code
        ) return "webp"
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) return "gif"
        return "jpg"
    }

    private fun saveCoverFileInSubdir(
        subdir: String,
        entityId: String,
        bytes: ByteArray,
        previousCoverPath: String?,
        legacyBinKey: String,
        isMonogramFallback: Boolean = false,
        forcedExtension: String? = null
    ): String? {
        if (bytes.isEmpty()) return null
        return try {
            val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
            val coversDir = File(baseDir, subdir)
            if (!coversDir.exists()) {
                coversDir.mkdirs()
            }

            val safeId = entityId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }
            val ext = forcedExtension?.takeIf { it.isNotBlank() } ?: detectImageExtension(bytes, isMonogramFallback)
            val marker = if (isMonogramFallback) "_mono_" else "_"
            var ts = System.currentTimeMillis()
            var targetFile = File(coversDir, "${safeId}${marker}${ts}.$ext")
            while (targetFile.exists()) {
                ts += 1
                targetFile = File(coversDir, "${safeId}${marker}${ts}.$ext")
            }

            FileOutputStream(targetFile).use { out ->
                out.write(bytes)
                out.flush()
            }

            val savedPath = targetFile.absolutePath
            inMemoryByteStore[savedPath] = bytes

            if (!previousCoverPath.isNullOrBlank() && previousCoverPath != savedPath) {
                deleteCoverFile(previousCoverPath)
            }
            coversDir.listFiles()?.forEach { candidate ->
                if (candidate.isFile &&
                    candidate.name.startsWith("${safeId}_") &&
                    candidate.absolutePath != savedPath
                ) {
                    inMemoryByteStore.remove(candidate.absolutePath)
                    runCatching { candidate.delete() }
                }
            }
            deleteCoverFile(legacyBinKey)

            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    actual fun isLocalCoverReadable(uriOrPath: String): Boolean {
        val trimmed = uriOrPath.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.startsWith("artwork/")) return true
        if (inMemoryByteStore[trimmed]?.let { it.size >= 64 } == true) return true

        val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
        return when {
            trimmed.startsWith("file://") -> {
                val f = File(Uri.parse(trimmed).path ?: trimmed.removePrefix("file://"))
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("/") -> {
                val f = File(trimmed)
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("song_covers/") -> {
                val cacheFile = File(songCoversCacheDir(), trimmed.removePrefix("song_covers/"))
                val legacyFile = File(baseDir, trimmed)
                (cacheFile.exists() && cacheFile.isFile && cacheFile.length() > 0L) ||
                    (legacyFile.exists() && legacyFile.isFile && legacyFile.length() > 0L)
            }
            trimmed.startsWith("custom_covers/") -> {
                val f = File(baseDir, trimmed)
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("playlist_covers/") -> {
                val f = File(baseDir, trimmed)
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("album_covers/") -> {
                val f = File(baseDir, trimmed)
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("artist_covers/") -> {
                val f = File(baseDir, trimmed)
                f.exists() && f.isFile && f.length() > 0L
            }
            trimmed.startsWith("content://") -> {
                val ctx = appContext ?: return false
                try {
                    ctx.contentResolver.openInputStream(Uri.parse(trimmed))?.use { stream ->
                        val probe = ByteArray(64)
                        stream.read(probe) >= 16
                    } ?: false
                } catch (_: Throwable) {
                    false
                }
            }
            else -> {
                val safeName = trimmed.replace("/", "_").replace("\\", "_")
                val legacyBin = File(baseDir, "echo_$safeName.bin")
                legacyBin.exists() && legacyBin.isFile && legacyBin.length() >= 64L
            }
        }
    }

    private fun lyricsFileForTrack(trackId: String): File {
        val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
        val lyricsDir = File(baseDir, "lyrics")
        if (!lyricsDir.exists()) lyricsDir.mkdirs()
        val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "track" }
        return File(lyricsDir, "$safeId.json")
    }

    actual fun saveLyricsFile(trackId: String, jsonContent: String) {
        if (trackId.isBlank() || jsonContent.isBlank()) return
        try {
            val file = lyricsFileForTrack(trackId)
            file.writeText(jsonContent, Charsets.UTF_8)
        } catch (_: Throwable) {}
    }

    actual fun loadLyricsFile(trackId: String): String? {
        if (trackId.isBlank()) return null
        return try {
            val file = lyricsFileForTrack(trackId)
            if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else null
        } catch (_: Throwable) {
            null
        }
    }

    actual fun loadAllLyricsFiles(): List<String> {
        return try {
            val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
            val lyricsDir = File(baseDir, "lyrics")
            if (!lyricsDir.exists() || !lyricsDir.isDirectory) return emptyList()
            lyricsDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json") }
                ?.mapNotNull { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
                ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    actual fun deleteLyricsFile(trackId: String) {
        if (trackId.isBlank()) return
        try {
            val file = lyricsFileForTrack(trackId)
            if (file.exists() && file.isFile) file.delete()
        } catch (_: Throwable) {}
    }

    actual fun deleteCoverFile(pathOrKey: String?) {
        if (pathOrKey.isNullOrBlank()) return
        inMemoryByteStore.remove(pathOrKey)
        try {
            val baseDir = storageDir ?: File(System.getProperty("java.io.tmpdir", "."))
            when {
                pathOrKey.startsWith("file://") -> {
                    val f = File(Uri.parse(pathOrKey).path ?: pathOrKey.removePrefix("file://"))
                    if (f.exists() && f.isFile) f.delete()
                }
                pathOrKey.startsWith("/") -> {
                    val f = File(pathOrKey)
                    val customDir = File(baseDir, "custom_covers")
                    val playlistDir = File(baseDir, "playlist_covers")
                    val albumDir = File(baseDir, "album_covers")
                    val artistDir = File(baseDir, "artist_covers")
                    val legacySongDir = File(baseDir, "song_covers")
                    val cacheSongDir = songCoversCacheDir()
                    val canDelete = f.canonicalPath.startsWith(customDir.canonicalPath) ||
                        f.canonicalPath.startsWith(playlistDir.canonicalPath) ||
                        f.canonicalPath.startsWith(albumDir.canonicalPath) ||
                        f.canonicalPath.startsWith(artistDir.canonicalPath) ||
                        f.canonicalPath.startsWith(legacySongDir.canonicalPath) ||
                        f.canonicalPath.startsWith(cacheSongDir.canonicalPath)
                    if (f.exists() && f.isFile && canDelete) {
                        f.delete()
                    }
                }
                pathOrKey.startsWith("custom_covers/") -> {
                    val f = File(baseDir, pathOrKey)
                    if (f.exists() && f.isFile) f.delete()
                }
                pathOrKey.startsWith("song_covers/") -> {
                    val cacheF = File(songCoversCacheDir(), pathOrKey.removePrefix("song_covers/"))
                    val legacyF = File(baseDir, pathOrKey)
                    if (cacheF.exists() && cacheF.isFile) cacheF.delete()
                    if (legacyF.exists() && legacyF.isFile) legacyF.delete()
                }
                pathOrKey.startsWith("playlist_covers/") -> {
                    val f = File(baseDir, pathOrKey)
                    if (f.exists() && f.isFile) f.delete()
                }
                pathOrKey.startsWith("album_covers/") -> {
                    val f = File(baseDir, pathOrKey)
                    if (f.exists() && f.isFile) f.delete()
                }
                pathOrKey.startsWith("artist_covers/") -> {
                    val f = File(baseDir, pathOrKey)
                    if (f.exists() && f.isFile) f.delete()
                }
                else -> {
                    val safeName = pathOrKey.replace("/", "_").replace("\\", "_")
                    val legacyBin = File(baseDir, "echo_$safeName.bin")
                    if (legacyBin.exists() && legacyBin.isFile) legacyBin.delete()
                }
            }
        } catch (_: Throwable) {}
    }

    actual fun clearAllCachedSongCovers(): Int {
        var deleted = 0
        try {
            val cacheDir = songCoversCacheDir()
            if (cacheDir.exists() && cacheDir.isDirectory) {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) deleted++
                }
            }
            val legacyDir = storageDir?.let { File(it, "song_covers") }
            if (legacyDir != null && legacyDir.exists() && legacyDir.isDirectory) {
                legacyDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) deleted++
                }
            }
            inMemorySongCoverMap.clear()
            getOrInitSongCoverPrefs()?.edit()?.clear()?.apply()
            inMemoryByteStore.keys.removeAll { it.startsWith("song_covers/") }
        } catch (_: Throwable) {}
        return deleted
    }

    actual fun getCachedSongCoverStats(): Pair<Int, Float> {
        var count = 0
        var totalBytes = 0L
        try {
            val cacheDir = songCoversCacheDir()
            if (cacheDir.exists() && cacheDir.isDirectory) {
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        count++
                        totalBytes += file.length()
                    }
                }
            }
        } catch (_: Throwable) {}
        return count to (totalBytes / (1024f * 1024f))
    }
}
