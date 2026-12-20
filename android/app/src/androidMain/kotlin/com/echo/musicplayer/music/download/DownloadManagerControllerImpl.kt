package com.echo.musicplayer.music.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.data.DownloadDao
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.network.ConnectivityCheckInterceptor
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * WorkManager + Room [MusicDownloadManager] orchestrating authorized online downloads.
 * Enforces `track.isDownloadAuthorized == true`, prevents duplicates via Room + file checks,
 * supports queue/pause/resume/cancel/retry, and persists finished audio in `Music/Graphene Zero/`.
 */
class DownloadManagerControllerImpl(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val providerRegistry: MusicProviderRegistry,
    private val dispatchers: DispatcherProvider
) : MusicDownloadManager {

    private val appContext = context.applicationContext
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }

    override val downloads: Flow<List<DownloadedTrackRecord>> =
        downloadDao.observeAll().map { entities -> entities.map { it.toRecord() } }

    override val activeQueue: Flow<List<DownloadedTrackRecord>> =
        downloadDao.observeActiveQueue().map { entities -> entities.map { it.toRecord() } }

    override val downloadHistory: Flow<List<DownloadedTrackRecord>> =
        downloadDao.observeDownloadHistory().map { entities -> entities.map { it.toRecord() } }

    override val completedDownloads: Flow<List<DownloadedTrackRecord>> =
        downloadDao.observeCompleted().map { entities -> entities.map { it.toRecord() } }

    override suspend fun isAlreadyDownloaded(provider: ProviderSource, remoteTrackId: String): Boolean =
        withContext(dispatchers.io) {
            val existing = downloadDao.getByTrack(provider.name, remoteTrackId) ?: return@withContext false
            if (existing.status != DownloadStatus.COMPLETED.name) return@withContext false
            ScopedAudioStorageWriter.isCommittedMediaAccessible(
                context = appContext,
                fileUri = existing.fileUri,
                localFilePath = existing.localFilePath
            )
        }

    override suspend fun enqueueDownload(track: OnlineTrack): AppResult<DownloadedTrackRecord> =
        withContext(dispatchers.io) {
            // Strictly enforce per-track download rights before touching network or WorkManager
            if (!track.isDownloadAuthorized) {
                return@withContext AppResult.Error(
                    NetworkError.NotConfigured(
                        "Downloads not authorized for '${track.title}' (${track.licenseLabel})"
                    )
                )
            }

            val downloadId = DownloadHelpers.buildDownloadId(track.provider, track.id)

            // Deduplication check across active, paused, and already-completed downloads
            val existing = downloadDao.getByDownloadId(downloadId)
                ?: downloadDao.getByTrack(track.provider.name, track.id)
            if (existing != null) {
                when (existing.status) {
                    DownloadStatus.QUEUED.name,
                    DownloadStatus.DOWNLOADING.name -> {
                        return@withContext AppResult.Success(existing.toRecord())
                    }
                    DownloadStatus.PAUSED.name -> {
                        resumeDownload(existing.downloadId)
                        return@withContext AppResult.Success(
                            (downloadDao.getByDownloadId(existing.downloadId) ?: existing).toRecord()
                        )
                    }
                    DownloadStatus.COMPLETED.name -> {
                        if (ScopedAudioStorageWriter.isCommittedMediaAccessible(
                                context = appContext,
                                fileUri = existing.fileUri,
                                localFilePath = existing.localFilePath
                            )
                        ) {
                            return@withContext AppResult.Success(existing.toRecord())
                        }
                    }
                }
            }

            if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
                return@withContext AppResult.Error(NetworkError.Offline)
            }

            // Never store or reuse pre-fetched googlevideo.com URLs at enqueue time;
            // TrackDownloadWorker resolves a fresh ANDROID_VR/fallback stream URL just-in-time.
            val isJustInTimeProvider = track.provider == ProviderSource.YOUTUBE_MUSIC
            val verifiedUrl = if (isJustInTimeProvider) {
                ""
            } else {
                track.downloadUrl
                    ?.trim()
                    ?.takeIf { isHttpUrl(it) }
                    ?: providerRegistry.getProvider(track.provider)
                        ?.resolveDownloadUrl(track.id)
                        ?.getOrNull()
                        ?.trim()
                        ?.takeIf { isHttpUrl(it) }
            }

            if (!isJustInTimeProvider && verifiedUrl.isNullOrBlank()) {
                return@withContext AppResult.Error(
                    NetworkError.NotConfigured("No authorized download URL returned for '${track.title}'")
                )
            }

            val format = when {
                track.isVideo -> DownloadHelpers.inferAudioFormat(
                    mimeType = null,
                    url = verifiedUrl.orEmpty(),
                    isVideoSong = true
                ).let { if (it == AudioFormat.MKV) AudioFormat.MKV else AudioFormat.MP4 }
                else -> AudioFormat.MP3
            }
            val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
            val customLabel = prefs.downloadFolderLabel.value
            val hasCustomFolder = prefs.downloadFolderTreeUri.value.isNotBlank()
            val targetRelativePath = when {
                hasCustomFolder -> "${customLabel.ifBlank { "Selected Folder" }}/"
                format.isVideo -> DownloadHelpers.RELATIVE_MOVIES_PATH
                else -> DownloadHelpers.RELATIVE_MUSIC_PATH
            }
            val baseName = DownloadHelpers.sanitizeFileBaseName(
                artist = track.artistName,
                title = track.title,
                fallback = downloadId
            )
            val fileName = "$baseName.${format.extension}"
            val now = currentTimeMillis()

            val entity = DownloadedTrackEntity(
                downloadId = downloadId,
                provider = track.provider.name,
                remoteTrackId = track.id,
                originalTitle = track.title.trim(),
                artist = track.artistName.trim().ifBlank { "Unknown Artist" },
                album = track.albumName?.trim().orEmpty(),
                artworkUri = track.artworkUrl?.trim().orEmpty(),
                localCoverPath = "",
                sourceUrl = verifiedUrl.orEmpty(),
                durationMs = track.durationMs.coerceAtLeast(0L),
                fileUri = "",
                localFilePath = "",
                relativePath = targetRelativePath,
                fileName = fileName,
                mimeType = format.defaultMimeType,
                audioFormat = format.name,
                status = DownloadStatus.QUEUED.name,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                progressPercent = 0,
                speedBytesPerSec = 0L,
                errorMessage = null,
                downloadDate = now,
                updatedAtMs = now
            )

            downloadDao.upsert(entity)
            enqueueWorker(downloadId, ExistingWorkPolicy.KEEP)
            AppResult.Success(entity.toRecord())
        }

    override suspend fun pauseDownload(downloadId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val existing = downloadDao.getByDownloadId(downloadId)
                ?: return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
            downloadDao.updateProgress(
                downloadId = downloadId,
                status = DownloadStatus.PAUSED.name,
                bytesDownloaded = existing.bytesDownloaded,
                totalBytes = existing.totalBytes,
                progressPercent = existing.progressPercent,
                speedBytesPerSec = 0L,
                updatedAtMs = currentTimeMillis()
            )
            workManager.cancelUniqueWork(uniqueWorkName(downloadId))
            AppResult.Success(Unit)
        }

    override suspend fun resumeDownload(downloadId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            if (downloadDao.getByDownloadId(downloadId) == null) {
                return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
            }
            if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
                return@withContext AppResult.Error(NetworkError.Offline)
            }
            downloadDao.updateStatus(
                downloadId = downloadId,
                status = DownloadStatus.QUEUED.name,
                errorMessage = null,
                updatedAtMs = currentTimeMillis()
            )
            enqueueWorker(downloadId, ExistingWorkPolicy.REPLACE)
            AppResult.Success(Unit)
        }

    override suspend fun cancelDownload(downloadId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            downloadDao.updateStatus(
                downloadId = downloadId,
                status = DownloadStatus.CANCELLED.name,
                errorMessage = null,
                updatedAtMs = currentTimeMillis()
            )
            workManager.cancelUniqueWork(uniqueWorkName(downloadId))
            ScopedAudioStorageWriter.deletePartialDownloadFile(appContext, downloadId)
            AppResult.Success(Unit)
        }

    override suspend fun retryDownload(downloadId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            if (downloadDao.getByDownloadId(downloadId) == null) {
                return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
            }
            if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
                return@withContext AppResult.Error(NetworkError.Offline)
            }
            downloadDao.updateStatus(
                downloadId = downloadId,
                status = DownloadStatus.QUEUED.name,
                errorMessage = null,
                updatedAtMs = currentTimeMillis()
            )
            enqueueWorker(downloadId, ExistingWorkPolicy.REPLACE)
            AppResult.Success(Unit)
        }

    override suspend fun deleteDownloadRecord(downloadId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            workManager.cancelUniqueWork(uniqueWorkName(downloadId))
            val existing = runCatching { downloadDao.getByDownloadId(downloadId) }.getOrNull()
            ScopedAudioStorageWriter.deleteAllPartialDownloadFiles(appContext, downloadId)
            if (existing != null) {
                ScopedAudioStorageWriter.deleteCommittedMedia(
                    context = appContext,
                    fileUri = existing.fileUri,
                    localFilePath = existing.localFilePath
                )
                if (existing.localCoverPath.isNotBlank()) {
                    runCatching { java.io.File(existing.localCoverPath).delete() }
                }
            }
            downloadDao.deleteByDownloadId(downloadId)
            runCatching {
                com.echo.musicplayer.data.MusicRepository.instance.removeDownloadedTrack(
                    downloadId = downloadId,
                    trackId = existing?.remoteTrackId.orEmpty(),
                    contentUri = existing?.fileUri.orEmpty()
                )
            }
            AppResult.Success(Unit)
        }

    override suspend fun deleteDownloadedMediaUri(fileUri: String, filePath: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            ScopedAudioStorageWriter.deleteCommittedMedia(
                context = appContext,
                fileUri = fileUri,
                localFilePath = filePath
            )
            AppResult.Success(Unit)
        }

    override suspend fun clearDownloadHistory(): AppResult<Unit> =
        withContext(dispatchers.io) {
            downloadDao.clearHistory()
            AppResult.Success(Unit)
        }

    override suspend fun syncSafFolderDownloads() = withContext(dispatchers.io) {
        var changedAny = false
        val db = com.echo.musicplayer.data.local.GrapheneDatabase.getInstance(appContext)
        val safFiles by lazy { ScopedAudioStorageWriter.scanSafDownloadFolder(appContext) }
        val mediaStoreFiles by lazy { ScopedAudioStorageWriter.findGrapheneMediaStoreDownloads(appContext) }
        val localAppFiles by lazy {
            val dirs = buildList {
                add(java.io.File(appContext.filesDir, "saved_songs"))
                appContext.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC)?.let {
                    add(java.io.File(it, com.echo.musicplayer.platform.AppBranding.downloadFolderName))
                }
                appContext.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES)?.let {
                    add(java.io.File(it, com.echo.musicplayer.platform.AppBranding.downloadFolderName))
                }
            }
            dirs.flatMap { dir ->
                if (dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
                } else emptyList()
            }
        }

        fun normalizeMeta(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()

        fun findMatchingRecoveryTarget(
            fileName: String,
            title: String,
            artist: String,
            downloadId: String,
            remoteTrackId: String
        ): Pair<String, String>? {
            val candidates = safFiles + mediaStoreFiles
            val bareRemote = remoteTrackId
                .removePrefix("youtube_music:")
                .removePrefix("youtube_music_")
                .removePrefix("yt_")
                .trim()
            val normTitle = normalizeMeta(title)
            val normArtist = normalizeMeta(artist)

            val matchedRemote = candidates.firstOrNull { item ->
                (fileName.isNotBlank() && item.fileName.equals(fileName, ignoreCase = true)) ||
                    (bareRemote.length >= 6 && item.fileName.contains(bareRemote, ignoreCase = true)) ||
                    (downloadId.length >= 6 && item.fileName.contains(downloadId, ignoreCase = true)) ||
                    (normTitle.isNotBlank() && normalizeMeta(item.title) == normTitle &&
                        (normArtist.isBlank() || normArtist == "unknown artist" || normalizeMeta(item.artist) == normArtist))
            }
            if (matchedRemote != null) {
                return matchedRemote.fileUri to ""
            }

            val matchedFile = localAppFiles.firstOrNull { f ->
                (fileName.isNotBlank() && f.name.equals(fileName, ignoreCase = true)) ||
                    (bareRemote.length >= 6 && f.name.contains(bareRemote, ignoreCase = true)) ||
                    (normTitle.isNotBlank() && normalizeMeta(f.nameWithoutExtension).contains(normTitle))
            }
            if (matchedFile != null) {
                return android.net.Uri.fromFile(matchedFile).toString() to matchedFile.absolutePath
            }
            return null
        }

        // 1. Bridge completed earlier-build rows from legacy `downloads` table (`DownloadEntity`) into `downloaded_tracks`
        val legacyDownloads = runCatching { db.downloadDao().observeCompletedHistory().first() }.getOrDefault(emptyList())
        for (legacy in legacyDownloads) {
            val cleanId = legacy.trackId.trim()
            if (cleanId.isEmpty() || cleanId.startsWith("local_")) continue
            val bareTrackId = cleanId
                .removePrefix("dl_")
                .removePrefix("youtube_music:")
                .removePrefix("youtube_music_")
                .removePrefix("yt_")
                .trim()
            val provider = when {
                cleanId.contains("audius", ignoreCase = true) -> ProviderSource.AUDIUS
                cleanId.contains("jamendo", ignoreCase = true) -> ProviderSource.JAMENDO
                cleanId.contains("archive", ignoreCase = true) -> ProviderSource.INTERNET_ARCHIVE
                else -> ProviderSource.YOUTUBE_MUSIC
            }
            val targetDlId = DownloadHelpers.buildDownloadId(provider, bareTrackId.ifBlank { cleanId })
            if (downloadDao.getByDownloadId(targetDlId) != null ||
                downloadDao.getByTrack(provider.name, bareTrackId.ifBlank { cleanId }) != null
            ) {
                continue
            }

            val accessible = ScopedAudioStorageWriter.isCommittedMediaAccessible(
                context = appContext,
                fileUri = legacy.contentUri,
                localFilePath = legacy.localPath
            )
            val recovered = if (accessible) {
                legacy.contentUri.ifBlank {
                    legacy.localPath.takeIf { it.isNotBlank() }?.let { android.net.Uri.fromFile(java.io.File(it)).toString() }.orEmpty()
                } to legacy.localPath
            } else {
                findMatchingRecoveryTarget(
                    fileName = legacy.destinationFileName,
                    title = legacy.title,
                    artist = legacy.artist,
                    downloadId = cleanId,
                    remoteTrackId = bareTrackId
                )
            } ?: continue

            val isVideo = legacy.mimeType.startsWith("video/", ignoreCase = true) ||
                legacy.destinationFileName.endsWith(".mp4", ignoreCase = true) ||
                legacy.destinationFileName.endsWith(".mkv", ignoreCase = true)
            val fmt = DownloadHelpers.inferAudioFormat(legacy.mimeType, legacy.destinationFileName, isVideoSong = isVideo)
            downloadDao.upsert(
                DownloadedTrackEntity(
                    downloadId = targetDlId,
                    provider = provider.name,
                    remoteTrackId = bareTrackId.ifBlank { cleanId },
                    originalTitle = legacy.title.ifBlank { legacy.destinationFileName.substringBeforeLast('.') },
                    artist = legacy.artist.ifBlank { "Unknown Artist" },
                    album = legacy.album,
                    artworkUri = legacy.artworkUrl,
                    localCoverPath = "",
                    sourceUrl = legacy.sourceUrl,
                    durationMs = legacy.durationMs,
                    fileUri = recovered.first,
                    localFilePath = recovered.second,
                    relativePath = if (fmt.isVideo) DownloadHelpers.RELATIVE_MOVIES_PATH else DownloadHelpers.RELATIVE_MUSIC_PATH,
                    fileName = legacy.destinationFileName.ifBlank { "${bareTrackId.ifBlank { cleanId }}.${fmt.extension}" },
                    mimeType = legacy.mimeType.ifBlank { fmt.defaultMimeType },
                    audioFormat = fmt.name,
                    status = DownloadStatus.COMPLETED.name,
                    bytesDownloaded = legacy.downloadedBytes,
                    totalBytes = legacy.totalBytes,
                    progressPercent = 100,
                    speedBytesPerSec = 0L,
                    errorMessage = null,
                    downloadDate = legacy.updatedAtMs.takeIf { it > 0L } ?: currentTimeMillis(),
                    updatedAtMs = currentTimeMillis()
                )
            )
            changedAny = true
        }

        // 2. Non-destructively verify and recover URIs/paths for existing completed rows in `downloaded_tracks`
        val completedRows = downloadDao.observeCompleted().first()
        for (entity in completedRows) {
            val accessible = ScopedAudioStorageWriter.isCommittedMediaAccessible(
                context = appContext,
                fileUri = entity.fileUri,
                localFilePath = entity.localFilePath
            )
            if (!accessible) {
                val recovered = findMatchingRecoveryTarget(
                    fileName = entity.fileName,
                    title = entity.originalTitle,
                    artist = entity.artist,
                    downloadId = entity.downloadId,
                    remoteTrackId = entity.remoteTrackId
                )
                if (recovered != null) {
                    downloadDao.updateCommittedLocation(
                        downloadId = entity.downloadId,
                        fileUri = recovered.first,
                        localFilePath = recovered.second,
                        updatedAtMs = currentTimeMillis()
                    )
                    changedAny = true
                }
            } else if (entity.fileUri.isBlank() && entity.localFilePath.isNotBlank()) {
                downloadDao.updateCommittedLocation(
                    downloadId = entity.downloadId,
                    fileUri = android.net.Uri.fromFile(java.io.File(entity.localFilePath)).toString(),
                    localFilePath = entity.localFilePath,
                    updatedAtMs = currentTimeMillis()
                )
                changedAny = true
            }
        }

        // 3. Re-index unreferenced files inside dedicated Graphene Zero MediaStore subfolders (e.g., earlier APK installs)
        val refreshedRows = downloadDao.observeCompleted().first()
        val knownUris = refreshedRows.mapNotNull { it.fileUri.takeIf(String::isNotBlank) }.toHashSet()
        val knownFileNames = refreshedRows.mapNotNull { it.fileName.takeIf(String::isNotBlank)?.lowercase() }.toHashSet()
        for (msFile in mediaStoreFiles) {
            if (msFile.fileUri in knownUris || msFile.fileName.lowercase() in knownFileNames) continue
            val msId = "graphene_ms:${msFile.fileUri.substringAfterLast('/')}"
            if (downloadDao.getByDownloadId(msId) != null) continue
            downloadDao.upsert(
                DownloadedTrackEntity(
                    downloadId = msId,
                    provider = ProviderSource.YOUTUBE_MUSIC.name,
                    remoteTrackId = msId,
                    originalTitle = msFile.title,
                    artist = msFile.artist,
                    album = msFile.album,
                    artworkUri = "",
                    localCoverPath = "",
                    sourceUrl = "",
                    durationMs = msFile.durationMs,
                    fileUri = msFile.fileUri,
                    localFilePath = "",
                    relativePath = msFile.relativePath,
                    fileName = msFile.fileName,
                    mimeType = msFile.mimeType,
                    audioFormat = msFile.audioFormat.name,
                    status = DownloadStatus.COMPLETED.name,
                    bytesDownloaded = msFile.fileSizeBytes,
                    totalBytes = msFile.fileSizeBytes,
                    progressPercent = 100,
                    speedBytesPerSec = 0L,
                    errorMessage = null,
                    downloadDate = msFile.lastModifiedMs,
                    updatedAtMs = currentTimeMillis()
                )
            )
            changedAny = true
        }

        if (changedAny) {
            runCatching {
                com.echo.musicplayer.di.GrapheneServices.grapheneUnifiedLibraryRepository?.refreshLibrary(false)
                Unit
            }
        }
    }

    private fun enqueueWorker(downloadId: String, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<TrackDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(TrackDownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10L, TimeUnit.SECONDS)
            .addTag("graphene_music_download")
            .build()

        workManager.enqueueUniqueWork(uniqueWorkName(downloadId), policy, request)
    }

    private fun uniqueWorkName(downloadId: String): String = "graphene_music_dl_$downloadId"

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}
