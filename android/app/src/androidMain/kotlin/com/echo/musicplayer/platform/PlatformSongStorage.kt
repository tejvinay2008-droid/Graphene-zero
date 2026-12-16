package com.echo.musicplayer.platform

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.permission.AndroidPermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

actual object PlatformSongStorage {
    @Volatile
    private var filesRootDir: File? = null
    @Volatile
    private var appContext: Context? = null

    fun init(filesDir: File, context: Context? = null) {
        filesRootDir = filesDir
        if (context != null) {
            appContext = context.applicationContext
        }
    }

    actual fun hasAudioReadPermission(): Boolean {
        val ctx = appContext ?: return false
        return AndroidPermissionHelper.hasAudioPermission(ctx)
    }

    actual suspend fun saveDownloadedSong(
        track: Track,
        audioBytes: ByteArray,
        fileExtension: String,
        coverBytes: ByteArray?
    ): Track? = withContext(Dispatchers.IO) {
        if (audioBytes.isEmpty()) return@withContext null
        try {
            val baseDir = filesRootDir ?: appContext?.filesDir ?: File(System.getProperty("java.io.tmpdir", "."))
            val savedDir = File(baseDir, "saved_songs")
            if (!savedDir.exists()) savedDir.mkdirs()

            val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "song_${System.currentTimeMillis()}" }
            val ext = fileExtension.trim().lowercase().ifBlank { "m4a" }
            val mime = when (ext) {
                "flac" -> "audio/flac"
                "wav" -> "audio/wav"
                "ogg" -> "audio/ogg"
                "webm" -> "audio/webm"
                "m4a", "mp4" -> "audio/mp4"
                else -> "audio/mpeg"
            }

            // 1. Atomic write into persistent internal context.filesDir/saved_songs/
            val tmpFile = File(savedDir, "${safeId}.${ext}.tmp")
            val finalFile = File(savedDir, "${safeId}.${ext}")
            FileOutputStream(tmpFile).use { out ->
                out.write(audioBytes)
                out.flush()
            }
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
            if (!finalFile.exists() || finalFile.length() <= 0L) return@withContext null

            var localFilePath = finalFile.absolutePath
            var resolvedContentUri = finalFile.toURI().toString()
            var insertedMediaId: String? = null
            var insertedPublicPath: String? = null

            val safeFileTitle = buildSafeFileName(track.title, track.artist, safeId)
            val ctx = appContext

            if (ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // 2a. Android 10–17 Scoped Storage: MediaStore IS_PENDING = 1 -> write -> IS_PENDING = 0
                runCatching {
                    val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, "${safeFileTitle}.$ext")
                        put(MediaStore.Audio.Media.TITLE, track.title.ifBlank { safeFileTitle })
                        put(MediaStore.Audio.Media.ARTIST, track.artist.ifBlank { "Unknown Artist" })
                        put(MediaStore.Audio.Media.ALBUM, track.album.ifBlank { AppBranding.downloadAlbumName })
                        put(MediaStore.Audio.Media.MIME_TYPE, mime)
                        if (track.durationSeconds > 0) {
                            put(MediaStore.Audio.Media.DURATION, track.durationSeconds * 1000L)
                        }
                        put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/${AppBranding.downloadFolderName}")
                        put(MediaStore.Audio.Media.IS_MUSIC, 1)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                    val insertedUri = ctx.contentResolver.insert(collection, values)
                    if (insertedUri != null) {
                        var writeOk = false
                        ctx.contentResolver.openOutputStream(insertedUri)?.use { out ->
                            out.write(audioBytes)
                            out.flush()
                            writeOk = true
                        }
                        if (writeOk) {
                            val publishValues = ContentValues().apply {
                                put(MediaStore.Audio.Media.IS_PENDING, 0)
                            }
                            ctx.contentResolver.update(insertedUri, publishValues, null, null)
                            resolvedContentUri = insertedUri.toString()
                            insertedMediaId = insertedUri.lastPathSegment
                            insertedPublicPath = queryMediaStoreDataPath(ctx, insertedUri)
                            if (!insertedPublicPath.isNullOrBlank()) {
                                localFilePath = insertedPublicPath!!
                            }
                        } else {
                            ctx.contentResolver.delete(insertedUri, null, null)
                        }
                    }
                }
            } else if (ctx != null && AndroidPermissionHelper.hasWriteStoragePermission(ctx)) {
                // 2b. Android 8–9 (API 26–28): Guarded by WRITE_EXTERNAL_STORAGE permission
                runCatching {
                    @Suppress("DEPRECATION")
                    val musicDir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        AppBranding.downloadFolderName
                    )
                    if (!musicDir.exists()) musicDir.mkdirs()
                    val publicFile = File(musicDir, "${safeFileTitle}.$ext")
                    FileOutputStream(publicFile).use { out ->
                        out.write(audioBytes)
                        out.flush()
                    }
                    if (publicFile.exists() && publicFile.length() > 0L) {
                        localFilePath = publicFile.absolutePath
                        insertedPublicPath = publicFile.absolutePath
                        val scannedUri = scanFileBlocking(ctx, publicFile.absolutePath, mime)
                        if (scannedUri != null) {
                            resolvedContentUri = scannedUri.toString()
                            insertedMediaId = scannedUri.lastPathSegment
                        } else {
                            resolvedContentUri = publicFile.toURI().toString()
                        }
                    }
                }
            }

            // 3. Persist cover in context.cacheDir/song_covers/ + lookup map (for both track ID & MediaStore ID)
            var resolvedArtworkUri = track.artworkUri
            if (coverBytes != null && coverBytes.isNotEmpty()) {
                val cachedCover = PlatformStorage.saveSongCoverFile(
                    trackId = track.id,
                    bytes = coverBytes,
                    previousCoverPath = track.artworkUri,
                    isMonogramFallback = false
                )
                if (!cachedCover.isNullOrBlank()) {
                    resolvedArtworkUri = cachedCover
                }
            }
            if (resolvedArtworkUri.isNotBlank() &&
                (resolvedArtworkUri.contains("song_covers") || resolvedArtworkUri.startsWith("/"))
            ) {
                PlatformStorage.setCachedSongCoverPath(
                    trackId = track.id,
                    filePath = localFilePath,
                    coverPath = resolvedArtworkUri
                )
                PlatformStorage.setCachedSongCoverPath(
                    trackId = track.id,
                    filePath = finalFile.absolutePath,
                    coverPath = resolvedArtworkUri
                )
                if (!insertedMediaId.isNullOrBlank()) {
                    PlatformStorage.setCachedSongCoverPath(
                        trackId = "local_$insertedMediaId",
                        filePath = insertedPublicPath.orEmpty(),
                        coverPath = resolvedArtworkUri
                    )
                }
            }

            val formatLabel = when (ext) {
                "flac" -> "FLAC Lossless"
                "wav" -> "WAV PCM"
                "ogg" -> "OGG Vorbis"
                "webm" -> "Opus Audio"
                "m4a", "mp4" -> "AAC Audio"
                else -> "MP3 Audio"
            }

            track.copy(
                audioFormat = formatLabel,
                filePath = localFilePath,
                contentUri = resolvedContentUri,
                mimeType = mime,
                artworkUri = resolvedArtworkUri,
                artworkType = if (resolvedArtworkUri.contains("_mono")) "monogram_file" else if (resolvedArtworkUri.isNotBlank()) "online" else track.artworkType
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildSafeFileName(title: String, artist: String, fallbackId: String): String {
        val raw = if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
            "$title - $artist"
        } else {
            title
        }
        return raw
            .replace(Regex("""[\\/:*?"<>|]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(100)
            .ifBlank { fallbackId }
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreDataPath(ctx: Context, uri: Uri): String? {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private suspend fun scanFileBlocking(ctx: Context, path: String, mime: String): Uri? {
        return withTimeoutOrNull(4000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    MediaScannerConnection.scanFile(ctx, arrayOf(path), arrayOf(mime)) { _, uri ->
                        if (cont.isActive) cont.resume(uri)
                    }
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    actual fun isSavedAudioReadable(uriOrPath: String): Boolean {
        val trimmed = uriOrPath.trim()
        if (trimmed.isBlank()) return false
        return try {
            when {
                trimmed.startsWith("/") -> {
                    val f = File(trimmed)
                    f.exists() && f.isFile && f.length() > 0L
                }
                trimmed.startsWith("file://") -> {
                    val f = File(Uri.parse(trimmed).path ?: trimmed.removePrefix("file://"))
                    f.exists() && f.isFile && f.length() > 0L
                }
                trimmed.startsWith("content://") -> {
                    val ctx = appContext ?: return false
                    ctx.contentResolver.openFileDescriptor(Uri.parse(trimmed), "r")?.use { pfd ->
                        pfd.statSize > 0L
                    } ?: false
                }
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }
}
