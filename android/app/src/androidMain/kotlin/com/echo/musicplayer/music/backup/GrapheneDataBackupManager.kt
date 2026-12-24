package com.echo.musicplayer.music.backup

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.GrapheneDatabase
import com.echo.musicplayer.data.local.entity.DownloadEntity
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.AudioFormat
import com.echo.musicplayer.music.download.DownloadHelpers
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.SafScannedMediaFile
import com.echo.musicplayer.music.download.ScopedAudioStorageWriter
import com.echo.musicplayer.platform.AppBranding
import com.echo.musicplayer.platform.BackupActionResult
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BackupDownloadedTrackRecord(
    val downloadId: String,
    val provider: String = ProviderSource.YOUTUBE_MUSIC.name,
    val remoteTrackId: String = "",
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUri: String = "",
    val localCoverPath: String = "",
    val sourceUrl: String = "",
    val durationMs: Long = 0L,
    val fileUri: String = "",
    val localFilePath: String = "",
    val relativePath: String = DownloadHelpers.RELATIVE_MUSIC_PATH,
    val safTreeUri: String = "",
    val safFolderLabel: String = "",
    val fileName: String = "",
    val mimeType: String = "audio/mpeg",
    val audioFormat: String = AudioFormat.MP3.name,
    val status: String = DownloadStatus.COMPLETED.name,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val completedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Serializable
data class BackupLegacyDownloadRecord(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val sourceUrl: String = "",
    val destinationFileName: String = "",
    val mimeType: String = "audio/mpeg",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
    val releaseYear: Int = 0,
    val genre: String = "",
    val storageMode: String = "PUBLIC_MUSIC_DIRECTORY",
    val metadataTagged: Boolean = false,
    val status: String = DownloadEntity.STATUS_COMPLETED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val localPath: String = "",
    val contentUri: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Serializable
data class BackupTrackSourceRecord(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val trackNumber: Int = 0,
    val releaseYear: Int = 0,
    val genre: String = "",
    val artworkUrl: String = "",
    val localPath: String = "",
    val contentUri: String = "",
    val streamUrl: String = "",
    val mimeType: String = "audio/*",
    val bitrateKbps: Int = 0,
    val playbackSource: String = PlaybackSource.DOWNLOADED.name,
    val legacyTrackId: String? = null,
    val playlistRefsCsv: String = "",
    val isFavoriteSnapshot: Boolean = false,
    val isExplicit: Boolean = false,
    val musicBrainzRecordingId: String = "",
    val musicBrainzReleaseId: String = "",
    val updatedAtMs: Long = 0L
)

@Serializable
data class GrapheneBackupPayload(
    val schemaVersion: Int = 2,
    val appId: String = "",
    val exportedAtMs: Long = 0L,
    val backupKind: String = "manual",
    val safDownloadTreeUri: String = "",
    val safDownloadFolderLabel: String = "",
    val storageEntries: Map<String, String> = emptyMap(),
    val lyricsFiles: Map<String, String> = emptyMap(),
    val downloadedTracks: List<BackupDownloadedTrackRecord> = emptyList(),
    val legacyDownloads: List<BackupLegacyDownloadRecord> = emptyList(),
    val downloadedTrackSources: List<BackupTrackSourceRecord> = emptyList()
)

object GrapheneDataBackupManager {
    const val MANUAL_BACKUP_FILENAME = "graphene_zero_backup.json"
    const val AUTO_BACKUP_FILENAME = "graphene_zero_autosave.json"

    private const val CURRENT_SCHEMA_VERSION = 2
    private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    // Device-local caches and SAF permission handles must remain bound to the current phone
    private val EXCLUDED_STORAGE_KEYS = setOf(
        "echo_cached_library_v1",
        EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI,
        EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL,
        EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_PROMPTED,
        EchoPreferencesManager.KEY_BACKUP_TREE_URI,
        EchoPreferencesManager.KEY_BACKUP_FOLDER_LABEL,
        EchoPreferencesManager.KEY_AUTO_BACKUP_ENABLED,
        EchoPreferencesManager.KEY_AUTO_BACKUP_INTERVAL,
        EchoPreferencesManager.KEY_LAST_BACKUP_TIMESTAMP_MS
    )

    fun hasValidWritableBackupFolder(context: Context): Boolean {
        val appContext = context.applicationContext
        val uriStr = EchoPreferencesManager.instance.backupFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_BACKUP_TREE_URI, "") }
            .trim()
        if (uriStr.isEmpty()) return false
        return runCatching {
            val uri = Uri.parse(uriStr)
            val hasPersistedGrant = appContext.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == uri && perm.isWritePermission && perm.isReadPermission
            }
            val doc = DocumentFile.fromTreeUri(appContext, uri)
            val isDirWritable = doc != null && doc.exists() && doc.isDirectory && doc.canWrite()
            hasPersistedGrant && isDirWritable
        }.getOrDefault(false)
    }

    fun formatTreeDisplayLabel(context: Context, uri: Uri): String {
        val doc = runCatching { DocumentFile.fromTreeUri(context.applicationContext, uri) }.getOrNull()
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        if (docId.contains(':')) {
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':').trim('/')
            val rootName = when {
                volume.equals("primary", ignoreCase = true) -> "Internal Storage"
                uri.authority.orEmpty().contains("google", ignoreCase = true) -> "Google Drive"
                else -> volume
            }
            if (rel.isNotEmpty() && !rel.startsWith("com.")) {
                return "$rootName/$rel"
            }
        }
        return doc?.name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: "Selected Backup Folder"
    }

    suspend fun exportManualBackup(context: Context): BackupActionResult =
        exportBackupInternal(
            context = context.applicationContext,
            fileName = MANUAL_BACKUP_FILENAME,
            backupKind = "manual"
        )

    suspend fun exportAutoSaveBackup(context: Context): BackupActionResult =
        exportBackupInternal(
            context = context.applicationContext,
            fileName = AUTO_BACKUP_FILENAME,
            backupKind = "autosave"
        )

    private suspend fun exportBackupInternal(
        context: Context,
        fileName: String,
        backupKind: String
    ): BackupActionResult = withContext(Dispatchers.IO) {
        PlatformStorage.init(context.filesDir, context)
        val uriStr = EchoPreferencesManager.instance.backupFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_BACKUP_TREE_URI, "") }
            .trim()
        if (uriStr.isBlank()) {
            return@withContext BackupActionResult(
                success = false,
                message = "No backup folder selected. Choose a Drive or storage folder first."
            )
        }

        val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull()
            ?: return@withContext BackupActionResult(false, "Saved backup folder URI is invalid.")

        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (rootDoc == null || !rootDoc.exists() || !rootDoc.isDirectory || !rootDoc.canWrite()) {
            return@withContext BackupActionResult(
                success = false,
                message = "Backup folder permission expired or folder is read-only. Re-select the folder."
            )
        }

        val now = System.currentTimeMillis()
        val safDownloadTreeUri = EchoPreferencesManager.instance.downloadFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI, "") }
            .trim()
        val safDownloadLabel = EchoPreferencesManager.instance.downloadFolderLabel.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL, "") }
            .trim()

        val db = GrapheneDatabase.getInstance(context)
        val downloadedTracks = collectCompletedDownloads(db, safDownloadTreeUri, safDownloadLabel)
        val legacyDownloads = collectLegacyDownloads(db)
        val downloadedTrackSources = collectDownloadedTrackSources(db)

        val payload = GrapheneBackupPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            appId = context.packageName,
            exportedAtMs = now,
            backupKind = backupKind,
            safDownloadTreeUri = safDownloadTreeUri,
            safDownloadFolderLabel = safDownloadLabel,
            storageEntries = collectStorageEntries(context),
            lyricsFiles = collectLyricsFiles(context),
            downloadedTracks = downloadedTracks,
            legacyDownloads = legacyDownloads,
            downloadedTrackSources = downloadedTrackSources
        )
        val jsonBytes = jsonCodec.encodeToString(GrapheneBackupPayload.serializer(), payload)
            .toByteArray(Charsets.UTF_8)

        val existing = runCatching { rootDoc.findFile(fileName) }.getOrNull()
        if (existing != null && existing.exists()) {
            runCatching { existing.delete() }
        }

        val createdFile = runCatching {
            rootDoc.createFile("application/json", fileName)
        }.getOrNull() ?: return@withContext BackupActionResult(
            success = false,
            message = "Could not create $fileName in the selected folder."
        )

        val writeOutcome = runCatching {
            context.contentResolver.openOutputStream(createdFile.uri, "wt")?.use { out ->
                out.write(jsonBytes)
                out.flush()
            } ?: throw IllegalStateException("Unable to open output stream for backup file")
        }

        if (writeOutcome.isFailure) {
            runCatching { createdFile.delete() }
            return@withContext BackupActionResult(
                success = false,
                message = writeOutcome.exceptionOrNull()?.message ?: "Failed writing backup file."
            )
        }

        EchoPreferencesManager.instance.setLastBackupTimestampMs(now)
        val kindLabel = if (backupKind == "autosave") "Auto-saved" else "Exported"
        val dlNote = if (downloadedTracks.isNotEmpty()) {
            " (${downloadedTracks.size} downloads)"
        } else {
            ""
        }
        BackupActionResult(
            success = true,
            message = "$kindLabel $fileName$dlNote cleanly",
            timestampMs = now
        )
    }

    suspend fun importBackupFromUri(context: Context, uri: Uri): BackupActionResult =
        withContext(Dispatchers.IO) {
            PlatformStorage.init(context.filesDir, context)
            val rawText = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) {
                            throw IllegalArgumentException("Backup file is too large (over 25 MB).")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: throw IllegalStateException("Unable to open selected backup file.")
            }.getOrElse { err ->
                return@withContext BackupActionResult(
                    success = false,
                    message = err.message ?: "Could not read selected file."
                )
            }

            val payload = runCatching {
                jsonCodec.decodeFromString(GrapheneBackupPayload.serializer(), rawText)
            }.getOrElse {
                return@withContext BackupActionResult(
                    success = false,
                    message = "Malformed or invalid Graphene-0 JSON backup file."
                )
            }

            val hasRestorableContent = payload.storageEntries.isNotEmpty() ||
                payload.lyricsFiles.isNotEmpty() ||
                payload.downloadedTracks.isNotEmpty() ||
                payload.legacyDownloads.isNotEmpty() ||
                payload.downloadedTrackSources.isNotEmpty()
            if (payload.schemaVersion < 1 || !hasRestorableContent) {
                return@withContext BackupActionResult(
                    success = false,
                    message = "Backup file contains no restorable playlists, favorites, downloads, history, or settings."
                )
            }

            var restoredKeys = 0
            payload.storageEntries.forEach { (key, value) ->
                if (key.isNotBlank() && key !in EXCLUDED_STORAGE_KEYS) {
                    PlatformStorage.setString(key, value)
                    restoredKeys++
                }
            }

            var restoredLyrics = 0
            if (payload.lyricsFiles.isNotEmpty()) {
                val lyricsDir = File(context.filesDir, "lyrics")
                if (!lyricsDir.exists()) lyricsDir.mkdirs()
                payload.lyricsFiles.forEach { (rawName, content) ->
                    val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    if (safeName.endsWith(".json") && content.isNotBlank()) {
                        runCatching {
                            File(lyricsDir, safeName).writeText(content, Charsets.UTF_8)
                            restoredLyrics++
                        }
                    }
                }
            }

            val downloadRestoreStats = restoreDownloadMetadata(context, payload)

            runCatching { EchoPreferencesManager.instance.reloadPersistedPreferences() }
            runCatching { EchoPreferencesManager.instance.setHasCompletedTasteOnboarding(true) }
            runCatching { PlatformAudioEffectManager.reloadFromStorage() }
            runCatching {
                MusicRepository.instance.reloadFromPersistedBackup(downloadRestoreStats.verifiedLegacyTracks)
            }
            runCatching { GrapheneServices.musicDownloadManager?.syncSafFolderDownloads() }
            runCatching { GrapheneServices.grapheneUnifiedLibraryRepository?.refreshLibrary(false) }

            val summaryParts = buildList {
                if (restoredKeys > 0) add("$restoredKeys data entries")
                if (restoredLyrics > 0) add("$restoredLyrics lyrics files")
                if (downloadRestoreStats.totalRecords > 0) {
                    add(
                        "${downloadRestoreStats.verifiedCount}/${downloadRestoreStats.totalRecords} downloads verified"
                    )
                }
            }
            BackupActionResult(
                success = true,
                message = "Restored ${summaryParts.joinToString(", ").ifBlank { "backup data" }}."
            )
        }

    fun releaseFolderPermission(context: Context, uriStr: String) {
        if (uriStr.isBlank()) return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.applicationContext.contentResolver.releasePersistableUriPermission(Uri.parse(uriStr), flags)
        }
    }

    private suspend fun collectCompletedDownloads(
        db: GrapheneDatabase,
        safTreeUri: String,
        safFolderLabel: String
    ): List<BackupDownloadedTrackRecord> = runCatching {
        db.musicDownloadDao().observeCompleted().first().map { entity ->
            val usesSafUri = safTreeUri.isNotBlank() &&
                (entity.fileUri.startsWith("content://com.android.externalstorage.documents") ||
                    (safFolderLabel.isNotBlank() && entity.relativePath.contains(safFolderLabel, ignoreCase = true)))
            BackupDownloadedTrackRecord(
                downloadId = entity.downloadId,
                provider = entity.provider,
                remoteTrackId = entity.remoteTrackId,
                title = entity.originalTitle,
                artist = entity.artist,
                album = entity.album,
                artworkUri = entity.artworkUri,
                localCoverPath = entity.localCoverPath,
                sourceUrl = entity.sourceUrl,
                durationMs = entity.durationMs,
                fileUri = entity.fileUri,
                localFilePath = entity.localFilePath,
                relativePath = entity.relativePath,
                safTreeUri = if (usesSafUri) safTreeUri else "",
                safFolderLabel = if (usesSafUri) safFolderLabel else "",
                fileName = entity.fileName,
                mimeType = entity.mimeType,
                audioFormat = entity.audioFormat,
                status = DownloadStatus.COMPLETED.name,
                bytesDownloaded = entity.bytesDownloaded,
                totalBytes = entity.totalBytes,
                completedAtMs = entity.downloadDate.takeIf { it > 0L } ?: entity.updatedAtMs,
                updatedAtMs = entity.updatedAtMs
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun collectLegacyDownloads(db: GrapheneDatabase): List<BackupLegacyDownloadRecord> =
        runCatching {
            db.downloadDao().observeCompletedHistory().first().map { entity ->
                BackupLegacyDownloadRecord(
                    trackId = entity.trackId,
                    title = entity.title,
                    artist = entity.artist,
                    album = entity.album,
                    sourceUrl = entity.sourceUrl,
                    destinationFileName = entity.destinationFileName,
                    mimeType = entity.mimeType,
                    artworkUrl = entity.artworkUrl,
                    durationMs = entity.durationMs,
                    releaseYear = entity.releaseYear,
                    genre = entity.genre,
                    storageMode = entity.storageMode,
                    metadataTagged = entity.metadataTagged,
                    status = DownloadEntity.STATUS_COMPLETED,
                    downloadedBytes = entity.downloadedBytes,
                    totalBytes = entity.totalBytes,
                    localPath = entity.localPath,
                    contentUri = entity.contentUri,
                    createdAtMs = entity.createdAtMs,
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }.getOrDefault(emptyList())

    private suspend fun collectDownloadedTrackSources(db: GrapheneDatabase): List<BackupTrackSourceRecord> =
        runCatching {
            db.trackSourceDao().observeBySource(PlaybackSource.DOWNLOADED.name).first().map { entity ->
                BackupTrackSourceRecord(
                    trackId = entity.trackId,
                    title = entity.title,
                    artist = entity.artist,
                    album = entity.album,
                    durationMs = entity.durationMs,
                    trackNumber = entity.trackNumber,
                    releaseYear = entity.releaseYear,
                    genre = entity.genre,
                    artworkUrl = entity.artworkUrl,
                    localPath = entity.localPath,
                    contentUri = entity.contentUri,
                    streamUrl = entity.streamUrl,
                    mimeType = entity.mimeType,
                    bitrateKbps = entity.bitrateKbps,
                    playbackSource = PlaybackSource.DOWNLOADED.name,
                    legacyTrackId = entity.legacyTrackId,
                    playlistRefsCsv = entity.playlistRefsCsv,
                    isFavoriteSnapshot = entity.isFavoriteSnapshot,
                    isExplicit = entity.isExplicit,
                    musicBrainzRecordingId = entity.musicBrainzRecordingId,
                    musicBrainzReleaseId = entity.musicBrainzReleaseId,
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }.getOrDefault(emptyList())

    private data class DownloadRestoreStats(
        val totalRecords: Int,
        val verifiedCount: Int,
        val verifiedLegacyTracks: List<Track>
    )

    private data class VerifiedLocation(
        val fileUri: String,
        val localFilePath: String,
        val verified: Boolean
    )

    private suspend fun restoreDownloadMetadata(
        context: Context,
        payload: GrapheneBackupPayload
    ): DownloadRestoreStats {
        if (payload.downloadedTracks.isEmpty() &&
            payload.legacyDownloads.isEmpty() &&
            payload.downloadedTrackSources.isEmpty()
        ) {
            return DownloadRestoreStats(0, 0, emptyList())
        }

        val appContext = context.applicationContext
        val db = GrapheneDatabase.getInstance(appContext)
        val now = currentTimeMillis()

        // Restore SAF download folder reference only if this device already holds a valid grant for it
        val currentTreeUri = EchoPreferencesManager.instance.downloadFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI, "") }
            .trim()
        if (currentTreeUri.isBlank() && payload.safDownloadTreeUri.isNotBlank() &&
            hasPersistedSafReadAccess(appContext, payload.safDownloadTreeUri)
        ) {
            val label = payload.safDownloadFolderLabel.ifBlank {
                runCatching {
                    formatTreeDisplayLabel(appContext, Uri.parse(payload.safDownloadTreeUri))
                }.getOrDefault("Selected Folder")
            }
            EchoPreferencesManager.instance.setDownloadFolder(payload.safDownloadTreeUri, label)
        }

        // Lazy media pools for validating/re-linking local files and SAF documents
        val activeSafFiles by lazy { ScopedAudioStorageWriter.scanSafDownloadFolder(appContext) }
        val payloadSafFiles by lazy {
            val distinctTrees = buildSet {
                if (payload.safDownloadTreeUri.isNotBlank() &&
                    payload.safDownloadTreeUri != currentTreeUri
                ) {
                    add(payload.safDownloadTreeUri)
                }
                payload.downloadedTracks.forEach { rec ->
                    if (rec.safTreeUri.isNotBlank() && rec.safTreeUri != currentTreeUri) {
                        add(rec.safTreeUri)
                    }
                }
            }
            distinctTrees.flatMap { tree -> scanSafTreeIfGranted(appContext, tree) }
        }
        val mediaStoreFiles by lazy { ScopedAudioStorageWriter.findGrapheneMediaStoreDownloads(appContext) }
        val localAppFiles by lazy {
            val dirs = buildList {
                add(File(appContext.filesDir, "saved_songs"))
                appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.let {
                    add(File(it, AppBranding.downloadFolderName))
                }
                appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let {
                    add(File(it, AppBranding.downloadFolderName))
                }
            }
            dirs.flatMap { dir ->
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
                } else {
                    emptyList()
                }
            }
        }

        fun normalizeMeta(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

        fun resolveVerifiedLocation(
            rawFileUri: String,
            rawLocalPath: String,
            fileName: String,
            title: String,
            artist: String,
            downloadId: String,
            remoteTrackId: String
        ): VerifiedLocation {
            val cleanUri = rawFileUri.trim()
            val cleanPath = rawLocalPath.trim()
            if (ScopedAudioStorageWriter.isCommittedMediaAccessible(appContext, cleanUri, cleanPath)) {
                val resolvedUri = cleanUri.ifBlank {
                    cleanPath.takeIf { it.isNotBlank() }?.let { Uri.fromFile(File(it)).toString() }.orEmpty()
                }
                val resolvedPath = if (cleanPath.isNotBlank() && File(cleanPath).exists()) cleanPath else ""
                return VerifiedLocation(fileUri = resolvedUri, localFilePath = resolvedPath, verified = true)
            }

            val bareRemote = remoteTrackId
                .removePrefix("youtube_music:")
                .removePrefix("youtube_music_")
                .removePrefix("yt_")
                .trim()
            val normTitle = normalizeMeta(title)
            val normArtist = normalizeMeta(artist)
            val candidates = activeSafFiles + payloadSafFiles + mediaStoreFiles

            val matchedRemote = candidates.firstOrNull { item ->
                (fileName.isNotBlank() && item.fileName.equals(fileName, ignoreCase = true)) ||
                    (bareRemote.length >= 6 && item.fileName.contains(bareRemote, ignoreCase = true)) ||
                    (downloadId.length >= 6 && item.fileName.contains(downloadId, ignoreCase = true)) ||
                    (normTitle.isNotBlank() && normalizeMeta(item.title) == normTitle &&
                        (normArtist.isBlank() || normArtist == "unknown artist" || normalizeMeta(item.artist) == normArtist))
            }
            if (matchedRemote != null) {
                return VerifiedLocation(fileUri = matchedRemote.fileUri, localFilePath = "", verified = true)
            }

            val matchedFile = localAppFiles.firstOrNull { f ->
                (fileName.isNotBlank() && f.name.equals(fileName, ignoreCase = true)) ||
                    (bareRemote.length >= 6 && f.name.contains(bareRemote, ignoreCase = true)) ||
                    (normTitle.isNotBlank() && normalizeMeta(f.nameWithoutExtension).contains(normTitle))
            }
            if (matchedFile != null) {
                return VerifiedLocation(
                    fileUri = Uri.fromFile(matchedFile).toString(),
                    localFilePath = matchedFile.absolutePath,
                    verified = true
                )
            }

            return VerifiedLocation(fileUri = "", localFilePath = "", verified = false)
        }

        val musicDownloadDao = db.musicDownloadDao()
        val legacyDownloadDao = db.downloadDao()
        val trackSourceDao = db.trackSourceDao()

        val verifiedLegacyTracks = mutableListOf<Track>()
        val sourceTrackIdsHandled = HashSet<String>()
        var verifiedCount = 0
        var totalRecords = 0

        for (rec in payload.downloadedTracks) {
            if (rec.downloadId.isBlank()) continue
            totalRecords++
            val resolvedLoc = resolveVerifiedLocation(
                rawFileUri = rec.fileUri,
                rawLocalPath = rec.localFilePath,
                fileName = rec.fileName,
                title = rec.title,
                artist = rec.artist,
                downloadId = rec.downloadId,
                remoteTrackId = rec.remoteTrackId
            )
            if (resolvedLoc.verified) verifiedCount++

            val validCoverPath = rec.localCoverPath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val parsedProvider = runCatching { ProviderSource.valueOf(rec.provider) }
                .getOrDefault(ProviderSource.YOUTUBE_MUSIC)
            val parsedFormat = runCatching { AudioFormat.valueOf(rec.audioFormat) }
                .getOrDefault(DownloadHelpers.inferAudioFormat(rec.mimeType, rec.fileName))
            val completedAt = rec.completedAtMs.takeIf { it > 0L } ?: rec.updatedAtMs.takeIf { it > 0L } ?: now
            val updatedAt = rec.updatedAtMs.takeIf { it > 0L } ?: completedAt

            val entity = DownloadedTrackEntity(
                downloadId = rec.downloadId,
                provider = parsedProvider.name,
                remoteTrackId = rec.remoteTrackId.ifBlank { rec.downloadId },
                originalTitle = rec.title,
                artist = rec.artist.ifBlank { "Unknown Artist" },
                album = rec.album,
                artworkUri = rec.artworkUri,
                localCoverPath = validCoverPath,
                sourceUrl = rec.sourceUrl,
                durationMs = rec.durationMs.coerceAtLeast(0L),
                fileUri = resolvedLoc.fileUri,
                localFilePath = resolvedLoc.localFilePath,
                relativePath = rec.relativePath.ifBlank {
                    if (parsedFormat.isVideo) DownloadHelpers.RELATIVE_MOVIES_PATH else DownloadHelpers.RELATIVE_MUSIC_PATH
                },
                fileName = rec.fileName,
                mimeType = rec.mimeType.ifBlank { parsedFormat.defaultMimeType },
                audioFormat = parsedFormat.name,
                status = DownloadStatus.COMPLETED.name,
                bytesDownloaded = rec.bytesDownloaded.coerceAtLeast(0L),
                totalBytes = rec.totalBytes,
                progressPercent = 100,
                speedBytesPerSec = 0L,
                errorMessage = null,
                downloadDate = completedAt,
                updatedAtMs = updatedAt
            )
            musicDownloadDao.upsert(entity)

            val legacyTrackId = if (entity.downloadId.startsWith("dl_")) {
                entity.downloadId
            } else {
                "dl_${entity.downloadId}"
            }
            if (resolvedLoc.verified) {
                val playableUri = resolvedLoc.fileUri.ifBlank { resolvedLoc.localFilePath }
                verifiedLegacyTracks.add(
                    Track(
                        id = legacyTrackId,
                        title = entity.originalTitle,
                        artist = entity.artist,
                        album = entity.album.ifBlank { AppBranding.downloadAlbumName },
                        durationSeconds = (entity.durationMs / 1000L).toInt().coerceAtLeast(0),
                        audioFormat = parsedFormat.name,
                        filePath = resolvedLoc.localFilePath.ifBlank { entity.relativePath + entity.fileName },
                        artworkType = "downloaded",
                        contentUri = playableUri,
                        mimeType = entity.mimeType,
                        artworkUri = validCoverPath.ifBlank { entity.artworkUri }
                    )
                )
            }

            // Ensure TrackSourceEntity stays populated for unified library lookups
            val matchingSource = payload.downloadedTrackSources.firstOrNull {
                it.trackId == entity.downloadId || it.trackId == legacyTrackId || it.legacyTrackId == legacyTrackId
            }
            if (matchingSource == null) {
                sourceTrackIdsHandled.add(entity.downloadId)
                trackSourceDao.upsert(
                    TrackSourceEntity(
                        trackId = entity.downloadId,
                        title = entity.originalTitle,
                        artist = entity.artist,
                        album = entity.album,
                        durationMs = entity.durationMs,
                        artworkUrl = validCoverPath.ifBlank { entity.artworkUri },
                        localPath = resolvedLoc.localFilePath,
                        contentUri = resolvedLoc.fileUri,
                        streamUrl = entity.sourceUrl,
                        mimeType = entity.mimeType,
                        playbackSource = PlaybackSource.DOWNLOADED.name,
                        legacyTrackId = legacyTrackId,
                        updatedAtMs = updatedAt
                    )
                )
            }
        }

        for (legacy in payload.legacyDownloads) {
            if (legacy.trackId.isBlank()) continue
            val resolvedLoc = resolveVerifiedLocation(
                rawFileUri = legacy.contentUri,
                rawLocalPath = legacy.localPath,
                fileName = legacy.destinationFileName,
                title = legacy.title,
                artist = legacy.artist,
                downloadId = legacy.trackId,
                remoteTrackId = legacy.trackId
            )
            legacyDownloadDao.upsert(
                DownloadEntity(
                    trackId = legacy.trackId,
                    title = legacy.title,
                    artist = legacy.artist,
                    album = legacy.album,
                    sourceUrl = legacy.sourceUrl,
                    destinationFileName = legacy.destinationFileName,
                    mimeType = legacy.mimeType,
                    artworkUrl = legacy.artworkUrl,
                    durationMs = legacy.durationMs.coerceAtLeast(0L),
                    releaseYear = legacy.releaseYear,
                    genre = legacy.genre,
                    storageMode = legacy.storageMode,
                    metadataTagged = legacy.metadataTagged,
                    status = DownloadEntity.STATUS_COMPLETED,
                    downloadedBytes = legacy.downloadedBytes.coerceAtLeast(0L),
                    totalBytes = legacy.totalBytes,
                    progress = 1f,
                    localPath = resolvedLoc.localFilePath,
                    contentUri = resolvedLoc.fileUri,
                    errorMessage = null,
                    attemptCount = 0,
                    supportsRangeResume = false,
                    createdAtMs = legacy.createdAtMs.takeIf { it > 0L } ?: now,
                    updatedAtMs = legacy.updatedAtMs.takeIf { it > 0L } ?: now
                )
            )
        }

        for (src in payload.downloadedTrackSources) {
            if (src.trackId.isBlank()) continue
            val isAlreadyCounted = payload.downloadedTracks.any {
                it.downloadId == src.trackId || "dl_${it.downloadId}" == src.trackId || src.legacyTrackId == "dl_${it.downloadId}"
            }
            val resolvedLoc = resolveVerifiedLocation(
                rawFileUri = src.contentUri,
                rawLocalPath = src.localPath,
                fileName = src.localPath.substringAfterLast('/'),
                title = src.title,
                artist = src.artist,
                downloadId = src.trackId,
                remoteTrackId = src.legacyTrackId ?: src.trackId
            )
            if (!isAlreadyCounted) {
                totalRecords++
                if (resolvedLoc.verified) verifiedCount++
            }
            val validArt = if (src.artworkUrl.startsWith("/") && !File(src.artworkUrl).exists()) "" else src.artworkUrl
            trackSourceDao.upsert(
                TrackSourceEntity(
                    trackId = src.trackId,
                    title = src.title,
                    artist = src.artist,
                    album = src.album,
                    durationMs = src.durationMs.coerceAtLeast(0L),
                    trackNumber = src.trackNumber,
                    releaseYear = src.releaseYear,
                    genre = src.genre,
                    artworkUrl = validArt,
                    localPath = resolvedLoc.localFilePath,
                    contentUri = resolvedLoc.fileUri,
                    streamUrl = src.streamUrl,
                    mimeType = src.mimeType,
                    bitrateKbps = src.bitrateKbps,
                    playbackSource = PlaybackSource.DOWNLOADED.name,
                    legacyTrackId = src.legacyTrackId,
                    playlistRefsCsv = src.playlistRefsCsv,
                    isFavoriteSnapshot = src.isFavoriteSnapshot,
                    isExplicit = src.isExplicit,
                    musicBrainzRecordingId = src.musicBrainzRecordingId,
                    musicBrainzReleaseId = src.musicBrainzReleaseId,
                    updatedAtMs = src.updatedAtMs.takeIf { it > 0L } ?: now
                )
            )
            if (!isAlreadyCounted && resolvedLoc.verified) {
                val playableUri = resolvedLoc.fileUri.ifBlank { resolvedLoc.localFilePath }
                val legacyId = src.legacyTrackId?.takeIf { it.isNotBlank() } ?: src.trackId
                verifiedLegacyTracks.add(
                    Track(
                        id = legacyId,
                        title = src.title,
                        artist = src.artist.ifBlank { "Unknown Artist" },
                        album = src.album.ifBlank { AppBranding.downloadAlbumName },
                        durationSeconds = (src.durationMs / 1000L).toInt().coerceAtLeast(0),
                        audioFormat = src.mimeType,
                        filePath = resolvedLoc.localFilePath,
                        artworkType = "downloaded",
                        contentUri = playableUri,
                        mimeType = src.mimeType,
                        artworkUri = validArt,
                        isFavorite = src.isFavoriteSnapshot,
                        isExplicit = src.isExplicit
                    )
                )
            }
        }

        return DownloadRestoreStats(
            totalRecords = totalRecords,
            verifiedCount = verifiedCount,
            verifiedLegacyTracks = verifiedLegacyTracks.distinctBy { it.id }
        )
    }

    private fun hasPersistedSafReadAccess(context: Context, treeUriStr: String): Boolean {
        if (treeUriStr.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(treeUriStr)
            val hasGrant = context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == uri && perm.isReadPermission
            }
            val doc = DocumentFile.fromTreeUri(context, uri)
            hasGrant && doc != null && doc.exists() && doc.isDirectory
        }.getOrDefault(false)
    }

    private fun scanSafTreeIfGranted(context: Context, treeUriStr: String): List<SafScannedMediaFile> {
        if (!hasPersistedSafReadAccess(context, treeUriStr)) return emptyList()
        val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return emptyList()
        val treeDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return emptyList()
        val relPath = (treeDoc.name ?: "Selected Folder").trimEnd('/') + "/"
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
            val parsedArtist = if (baseName.contains(" - ")) baseName.substringBefore(" - ").trim() else ""
            val parsedTitle = if (baseName.contains(" - ")) baseName.substringAfter(" - ").trim() else baseName

            var metaTitle = ""
            var metaArtist = ""
            var metaAlbum = ""
            var metaDurationMs = 0L
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, child.uri)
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
                    title = metaTitle.ifBlank { parsedTitle }.ifBlank { name },
                    artist = metaArtist.ifBlank { parsedArtist }.ifBlank { "Unknown Artist" },
                    album = metaAlbum.ifBlank { AppBranding.downloadAlbumName },
                    durationMs = metaDurationMs,
                    fileSizeBytes = size,
                    lastModifiedMs = child.lastModified().takeIf { it > 0L } ?: currentTimeMillis()
                )
            )
        }
        return scanned
    }

    private fun collectStorageEntries(context: Context): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        val files = context.filesDir.listFiles().orEmpty()
        files.forEach { f ->
            if (f.isFile && f.name.startsWith("echo_") && f.name.endsWith(".dat")) {
                val key = f.name.removePrefix("echo_").removeSuffix(".dat")
                if (key.isNotBlank() && key !in EXCLUDED_STORAGE_KEYS) {
                    val value = PlatformStorage.getString(key, "")
                    if (value.isNotEmpty()) {
                        entries[key] = value
                    }
                }
            }
        }
        return entries
    }

    private fun collectLyricsFiles(context: Context): Map<String, String> {
        val lyricsMap = linkedMapOf<String, String>()
        val lyricsDir = File(context.filesDir, "lyrics")
        if (!lyricsDir.exists() || !lyricsDir.isDirectory) return lyricsMap
        lyricsDir.listFiles().orEmpty().forEach { f ->
            if (f.isFile && f.name.endsWith(".json") && f.length() in 1L..512_000L) {
                runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { text ->
                    lyricsMap[f.name] = text
                }
            }
        }
        return lyricsMap
    }
}
