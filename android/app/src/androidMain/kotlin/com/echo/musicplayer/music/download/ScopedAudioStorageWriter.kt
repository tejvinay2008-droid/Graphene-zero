package com.echo.musicplayer.music.download

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.platform.AppBranding
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.image.ArtworkCache
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

data class CommittedDownloadFile(
    val fileUri: String,
    val localFilePath: String,
    val relativePath: String,
    val fileName: String
)

data class SafScannedMediaFile(
    val fileUri: String,
    val relativePath: String,
    val fileName: String,
    val mimeType: String,
    val audioFormat: AudioFormat,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val lastModifiedMs: Long
)

/**
 * Isolated permanent audio & artwork storage writer for Phase 4 downloads.
 *
 * - Partial transfers strictly live in `cacheDir/partial_downloads/` and are never exposed
 *   as completed songs.
 * - Real cover artwork caches locally under `filesDir/downloaded_covers/`.
 * - Completed audio writes atomically to `Music/Graphene Zero/` across Android 8–17:
 *   - API 29–37: `MediaStore.Audio.Media` with `IS_PENDING = 1` during stream copy and
 *     cleanup deletion if the write aborts before `IS_PENDING = 0`.
 *   - API 26–28: `Environment.getExternalStoragePublicDirectory(DIRECTORY_MUSIC)/Graphene Zero/`
 *     (guarded by `WRITE_EXTERNAL_STORAGE` with app-external fallback) + `MediaScannerConnection.scanFile`.
 */
object ScopedAudioStorageWriter {

    private const val PARTIAL_DOWNLOADS_DIR = "partial_downloads"
    private const val DOWNLOADED_COVERS_DIR = "downloaded_covers"

    fun resolvePartialDownloadsDir(context: Context): File =
        File(context.cacheDir, PARTIAL_DOWNLOADS_DIR).apply {
            if (!exists()) mkdirs()
        }

    fun resolvePartialDownloadFile(context: Context, downloadId: String): File {
        val safeId = sanitizeId(downloadId)
        return File(resolvePartialDownloadsDir(context), "$safeId.part")
    }

    fun resolvePartialCompanionAudioFile(context: Context, downloadId: String): File {
        val safeId = sanitizeId(downloadId)
        return File(resolvePartialDownloadsDir(context), "$safeId.aud.part")
    }

    fun resolvePartialMuxFile(context: Context, downloadId: String): File {
        val safeId = sanitizeId(downloadId)
        return File(resolvePartialDownloadsDir(context), "$safeId.mux.part")
    }

    fun deletePartialDownloadFile(context: Context, downloadId: String) {
        deleteAllPartialDownloadFiles(context, downloadId)
    }

    fun deleteAllPartialDownloadFiles(context: Context, downloadId: String) {
        val dir = resolvePartialDownloadsDir(context)
        val safeId = sanitizeId(downloadId)
        listOf("$safeId.part", "$safeId.aud.part", "$safeId.mux.part").forEach { name ->
            runCatching {
                val f = File(dir, name)
                if (f.exists()) f.delete()
            }
        }
    }

    fun resolveDownloadedCoversDir(context: Context): File =
        File(context.filesDir, DOWNLOADED_COVERS_DIR).apply {
            if (!exists()) mkdirs()
        }

    fun resolveCoverFile(context: Context, downloadId: String): File {
        val safeId = sanitizeId(downloadId)
        return File(resolveDownloadedCoversDir(context), "$safeId.jpg")
    }

    fun cacheRealCoverArtwork(
        context: Context,
        okHttpClient: OkHttpClient,
        downloadId: String,
        artworkUrl: String
    ): String {
        val coverTarget = resolveCoverFile(context, downloadId)
        if (coverTarget.exists() && coverTarget.length() > 0L) {
            return coverTarget.absolutePath
        }
        val cleanUrl = artworkUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            return ""
        }

        return runCatching {
            val req = Request.Builder().url(cleanUrl).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val bytes = resp.body?.bytes() ?: return@use ""
                if (!ArtworkCache.isValidImageBytes(bytes)) return@use ""
                FileOutputStream(coverTarget).use { it.write(bytes) }
                coverTarget.absolutePath
            }
        }.getOrDefault("")
    }

    suspend fun commitAudioToPermanentStorage(
        context: Context,
        stagingFile: File,
        fileName: String,
        mimeType: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): CommittedDownloadFile? {
        if (!stagingFile.exists() || stagingFile.length() <= 0L) return null
        val appContext = context.applicationContext

        val treeUriStr = PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI, "").trim()
        val treeLabel = PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL, "").trim()
        if (treeUriStr.isNotBlank()) {
            commitViaSafTreeUri(
                context = appContext,
                treeUri = Uri.parse(treeUriStr),
                treeLabel = treeLabel,
                stagingFile = stagingFile,
                fileName = fileName,
                mimeType = mimeType
            )?.let { return it }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            commitViaMediaStore(
                context = appContext,
                stagingFile = stagingFile,
                fileName = fileName,
                mimeType = mimeType,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs
            )
        } else {
            commitLegacyExternalOrAppDir(
                context = appContext,
                stagingFile = stagingFile,
                fileName = fileName,
                mimeType = mimeType
            )
        }
    }

    fun isCommittedMediaAccessible(
        context: Context,
        fileUri: String,
        localFilePath: String
    ): Boolean {
        if (localFilePath.isNotBlank() && File(localFilePath).exists()) return true
        val trimmedUri = fileUri.trim()
        if (trimmedUri.startsWith("/")) {
            return File(trimmedUri).exists()
        }
        if (trimmedUri.startsWith("content://")) {
            val afdOk = runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(trimmedUri), "r")?.use { true }
                    ?: false
            }.getOrDefault(false)
            if (afdOk) return true
            return runCatching {
                DocumentFile.fromSingleUri(context, Uri.parse(trimmedUri))?.exists() == true
            }.getOrDefault(false)
        }
        if (trimmedUri.startsWith("file://")) {
            return runCatching {
                val path = Uri.parse(trimmedUri).path ?: return@runCatching false
                File(path).exists()
            }.getOrDefault(false)
        }
        return false
    }

    /**
     * Queries MediaStore audio/video strictly inside `Graphene Zero/` folders (`Music/Graphene Zero/`
     * and `Movies/Graphene Zero/`), never scanning unrelated phone music directories.
     */
    @Suppress("DEPRECATION")
    fun findGrapheneMediaStoreDownloads(context: Context): List<SafScannedMediaFile> {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val results = mutableListOf<SafScannedMediaFile>()
        val folderToken = AppBranding.downloadFolderName

        fun queryCollection(uri: Uri, isVideo: Boolean) {
            val projection = buildList {
                add(MediaStore.MediaColumns._ID)
                add(MediaStore.MediaColumns.DISPLAY_NAME)
                add(MediaStore.MediaColumns.TITLE)
                add(MediaStore.MediaColumns.MIME_TYPE)
                add(MediaStore.MediaColumns.SIZE)
                add(MediaStore.MediaColumns.DATE_MODIFIED)
                add(MediaStore.MediaColumns.DURATION)
                if (!isVideo) {
                    add(MediaStore.Audio.Media.ARTIST)
                    add(MediaStore.Audio.Media.ALBUM)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    add(MediaStore.MediaColumns.DATA)
                }
            }.toTypedArray()

            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.MediaColumns.IS_PENDING} = 0 AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.MediaColumns.DATA} LIKE ?"
            }
            val selArgs = arrayOf("%$folderToken%")

            runCatching {
                resolver.query(uri, projection, selection, selArgs, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")
                    ?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val titleIdx = cursor.getColumnIndex(MediaStore.MediaColumns.TITLE)
                        val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                        val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        val durIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
                        val artistIdx = if (!isVideo) cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST) else -1
                        val albumIdx = if (!isVideo) cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM) else -1
                        val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        } else -1

                        while (cursor.moveToNext()) {
                            if (idIdx < 0) continue
                            val id = cursor.getLong(idIdx)
                            val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                            if (size <= 0L) continue
                            val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)?.trim().orEmpty()
                            if (name.endsWith(".part", ignoreCase = true) || name.endsWith(".tmp", ignoreCase = true)) {
                                continue
                            }
                            val contentUri = Uri.withAppendedPath(uri, id.toString()).toString()
                            val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null)
                                ?.trim()
                                .orEmpty()
                                .ifBlank { if (isVideo) "video/mp4" else "audio/mpeg" }
                            val rawTitle = (if (titleIdx >= 0) cursor.getString(titleIdx) else null)?.trim().orEmpty()
                            val rawArtist = (if (artistIdx >= 0) cursor.getString(artistIdx) else null)?.trim().orEmpty()
                            val rawAlbum = (if (albumIdx >= 0) cursor.getString(albumIdx) else null)?.trim().orEmpty()
                            val durationMs = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                            val modSec = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                            val relPath = (if (relIdx >= 0) cursor.getString(relIdx) else null)?.trim().orEmpty()
                                .ifBlank {
                                    if (isVideo) DownloadHelpers.RELATIVE_MOVIES_PATH else DownloadHelpers.RELATIVE_MUSIC_PATH
                                }
                            val base = name.substringBeforeLast('.')
                            val parsedArtist = if (base.contains(" - ")) base.substringBefore(" - ").trim() else ""
                            val parsedTitle = if (base.contains(" - ")) base.substringAfter(" - ").trim() else base
                            results.add(
                                SafScannedMediaFile(
                                    fileUri = contentUri,
                                    relativePath = relPath,
                                    fileName = name.ifBlank { "track_$id" },
                                    mimeType = mime,
                                    audioFormat = DownloadHelpers.inferAudioFormat(mime, name, isVideoSong = isVideo),
                                    title = rawTitle.ifBlank { parsedTitle }.ifBlank { name },
                                    artist = rawArtist.ifBlank { parsedArtist }.ifBlank { "Unknown Artist" },
                                    album = rawAlbum.ifBlank { AppBranding.downloadAlbumName },
                                    durationMs = durationMs,
                                    fileSizeBytes = size,
                                    lastModifiedMs = if (modSec > 0L) modSec * 1000L else currentTimeMillis()
                                )
                            )
                        }
                    }
            }
        }

        queryCollection(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, isVideo = false)
        queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
        return results
    }

    /**
     * Deletes a committed downloaded file from SAF (`DocumentFile`), MediaStore (`ContentResolver.delete`),
     * or app/external filesystem storage. Returns `true` if deleted or no longer present.
     */
    fun deleteCommittedMedia(
        context: Context,
        fileUri: String,
        localFilePath: String = ""
    ): Boolean {
        val appContext = context.applicationContext
        var deletedAny = false

        if (fileUri.startsWith("content://")) {
            val uri = runCatching { Uri.parse(fileUri) }.getOrNull()
            if (uri != null) {
                val docDeleted = runCatching {
                    DocumentFile.fromSingleUri(appContext, uri)?.delete() == true
                }.getOrDefault(false)
                if (docDeleted) {
                    deletedAny = true
                } else {
                    val resolverDeleted = runCatching {
                        appContext.contentResolver.delete(uri, null, null) > 0
                    }.getOrDefault(false)
                    if (resolverDeleted) deletedAny = true
                }
            }
        } else if (fileUri.startsWith("file://")) {
            val path = runCatching { Uri.parse(fileUri).path }.getOrNull()
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists() && runCatching { file.delete() }.getOrDefault(false)) {
                    deletedAny = true
                }
            }
        }

        if (localFilePath.isNotBlank()) {
            val localFile = File(localFilePath)
            if (localFile.exists() && runCatching { localFile.delete() }.getOrDefault(false)) {
                deletedAny = true
            }
        }

        return deletedAny || !isCommittedMediaAccessible(appContext, fileUri, localFilePath)
    }

    private fun commitViaSafTreeUri(
        context: Context,
        treeUri: Uri,
        treeLabel: String,
        stagingFile: File,
        fileName: String,
        mimeType: String
    ): CommittedDownloadFile? {
        val treeDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (treeDoc == null || !treeDoc.exists() || !treeDoc.isDirectory || !treeDoc.canWrite()) {
            return null
        }

        val targetName = uniqueSafFileName(treeDoc, fileName)
        val createdDoc = treeDoc.createFile(mimeType, targetName) ?: return null
        return try {
            val outStream = context.contentResolver.openOutputStream(createdDoc.uri)
                ?: throw IllegalStateException("SAF openOutputStream returned null for ${createdDoc.uri}")
            outStream.use { out ->
                stagingFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                out.flush()
            }
            if (createdDoc.length() <= 0L && stagingFile.length() > 0L) {
                throw IllegalStateException("SAF output file remained empty")
            }
            stagingFile.delete()
            val relLabel = treeLabel.ifBlank { treeDoc.name ?: "Selected Folder" }.trimEnd('/') + "/"
            CommittedDownloadFile(
                fileUri = createdDoc.uri.toString(),
                localFilePath = "",
                relativePath = relLabel,
                fileName = createdDoc.name ?: targetName
            )
        } catch (_: Throwable) {
            runCatching { createdDoc.delete() }
            null
        }
    }

    private fun uniqueSafFileName(treeDoc: DocumentFile, fileName: String): String {
        if (treeDoc.findFile(fileName) == null) return fileName
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var idx = 1
        while (idx < 100) {
            val candidate = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            if (treeDoc.findFile(candidate) == null) return candidate
            idx++
        }
        return fileName
    }

    private fun commitViaMediaStore(
        context: Context,
        stagingFile: File,
        fileName: String,
        mimeType: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): CommittedDownloadFile? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val isVideo = mimeType.startsWith("video/", ignoreCase = true)
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val relPath = if (isVideo) DownloadHelpers.RELATIVE_MOVIES_PATH else DownloadHelpers.RELATIVE_MUSIC_PATH
        val pendingValues = ContentValues().apply {
            if (isVideo) {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.TITLE, title.ifBlank { fileName.substringBeforeLast('.') })
                if (durationMs > 0L) {
                    put(MediaStore.Video.Media.DURATION, durationMs)
                }
                put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            } else {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.TITLE, title.ifBlank { fileName.substringBeforeLast('.') })
                put(MediaStore.Audio.Media.ARTIST, artist.ifBlank { "Unknown Artist" })
                put(MediaStore.Audio.Media.ALBUM, album.ifBlank { AppBranding.downloadAlbumName })
                if (durationMs > 0L) {
                    put(MediaStore.Audio.Media.DURATION, durationMs)
                }
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        val insertedUri = resolver.insert(collection, pendingValues) ?: return null
        return try {
            val outStream = resolver.openOutputStream(insertedUri)
                ?: throw IllegalStateException("MediaStore openOutputStream returned null for $insertedUri")
            outStream.use { out ->
                stagingFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                out.flush()
            }
            val publishValues = ContentValues().apply {
                put(
                    if (isVideo) MediaStore.Video.Media.IS_PENDING else MediaStore.Audio.Media.IS_PENDING,
                    0
                )
            }
            resolver.update(insertedUri, publishValues, null, null)
            stagingFile.delete()
            CommittedDownloadFile(
                fileUri = insertedUri.toString(),
                localFilePath = "",
                relativePath = relPath,
                fileName = fileName
            )
        } catch (_: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun commitLegacyExternalOrAppDir(
        context: Context,
        stagingFile: File,
        fileName: String,
        mimeType: String
    ): CommittedDownloadFile? {
        val hasLegacyWrite = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        val isVideo = mimeType.startsWith("video/", ignoreCase = true)
        val envDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
        val relPath = if (isVideo) DownloadHelpers.RELATIVE_MOVIES_PATH else DownloadHelpers.RELATIVE_MUSIC_PATH
        val targetDir = if (hasLegacyWrite) {
            File(
                Environment.getExternalStoragePublicDirectory(envDir),
                AppBranding.downloadFolderName
            )
        } else {
            val appExternal = context.getExternalFilesDir(envDir)
            File(appExternal ?: context.filesDir, AppBranding.downloadFolderName)
        }
        if (!targetDir.exists()) targetDir.mkdirs()

        val targetFile = uniqueTargetFile(targetDir, fileName)
        return try {
            stagingFile.inputStream().use { input ->
                FileOutputStream(targetFile).use { out ->
                    input.copyTo(out)
                    out.flush()
                }
            }
            stagingFile.delete()

            var resolvedUri = Uri.fromFile(targetFile).toString()
            withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine<Unit> { cont ->
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf(mimeType)
                    ) { _, scannedUri ->
                        if (scannedUri != null) {
                            resolvedUri = scannedUri.toString()
                        }
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }

            CommittedDownloadFile(
                fileUri = resolvedUri,
                localFilePath = targetFile.absolutePath,
                relativePath = relPath,
                fileName = targetFile.name
            )
        } catch (_: Throwable) {
            runCatching { if (targetFile.exists()) targetFile.delete() }
            null
        }
    }

    private fun uniqueTargetFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "mp3")
        var idx = 1
        while (idx < 100) {
            val next = File(dir, "${base}_$idx.$ext")
            if (!next.exists()) return next
            idx++
        }
        return candidate
    }

    private fun sanitizeId(downloadId: String): String =
        downloadId.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "track" }

    /**
     * Scans the user's selected SAF download folder for completed audio/video downloads
     * so newly downloaded or pre-existing files sync immediately into Room, Songs, and
     * the Playlist > Download sub-playlist ordered newest-first.
     */
    fun scanSafDownloadFolder(context: Context): List<SafScannedMediaFile> {
        val appContext = context.applicationContext
        val treeUriStr = PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI, "").trim()
        if (treeUriStr.isBlank()) return emptyList()
        val treeLabel = PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL, "").trim()
        val treeDoc = runCatching { DocumentFile.fromTreeUri(appContext, Uri.parse(treeUriStr)) }.getOrNull()
            ?: return emptyList()
        if (!treeDoc.exists() || !treeDoc.isDirectory) return emptyList()

        val relPath = treeLabel.ifBlank { treeDoc.name ?: "Selected Folder" }.trimEnd('/') + "/"
        val supportedExts = setOf("mp3", "m4a", "mp4", "mkv", "ogg", "opus", "webm", "flac", "aac", "wav")
        val scanned = mutableListOf<SafScannedMediaFile>()

        for (child in treeDoc.listFiles()) {
            if (!child.isFile) continue
            val name = child.name?.trim().orEmpty()
            if (name.isEmpty() || name.endsWith(".part", ignoreCase = true) || name.endsWith(".tmp", ignoreCase = true)) {
                continue
            }
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in supportedExts) continue
            val size = child.length()
            if (size <= 0L) continue

            val mime = child.type?.trim().takeIf { !it.isNullOrBlank() } ?: when (ext) {
                "mp4" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "m4a" -> "audio/mp4"
                "ogg" -> "audio/ogg"
                "opus" -> "audio/opus"
                "flac" -> "audio/flac"
                else -> "audio/mpeg"
            }
            val isVideo = mime.startsWith("video/", ignoreCase = true) || ext == "mp4" || ext == "mkv"
            val audioFormat = DownloadHelpers.inferAudioFormat(mime, name, isVideoSong = isVideo)

            val baseName = name.substringBeforeLast('.')
            val parsedArtistFromName = if (baseName.contains(" - ")) {
                baseName.substringBefore(" - ").trim()
            } else {
                ""
            }
            val parsedTitleFromName = if (baseName.contains(" - ")) {
                baseName.substringAfter(" - ").trim()
            } else {
                baseName
            }

            var metaTitle = ""
            var metaArtist = ""
            var metaAlbum = ""
            var metaDurationMs = 0L
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(appContext, child.uri)
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().trim()
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
                metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
                metaDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
                retriever.release()
            }

            scanned.add(
                SafScannedMediaFile(
                    fileUri = child.uri.toString(),
                    relativePath = relPath,
                    fileName = name,
                    mimeType = mime,
                    audioFormat = audioFormat,
                    title = metaTitle.ifBlank { parsedTitleFromName }.ifBlank { name },
                    artist = metaArtist.ifBlank { parsedArtistFromName }.ifBlank { "Unknown Artist" },
                    album = metaAlbum.ifBlank { AppBranding.downloadAlbumName },
                    durationMs = metaDurationMs,
                    fileSizeBytes = size,
                    lastModifiedMs = child.lastModified().takeIf { it > 0L } ?: currentTimeMillis()
                )
            )
        }

        return scanned.sortedByDescending { it.lastModifiedMs }
    }
}
