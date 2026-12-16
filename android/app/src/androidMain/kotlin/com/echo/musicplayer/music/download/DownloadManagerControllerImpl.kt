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
        // Purge any synthetic non-Graphene SAF scan rows; keep only real Room DownloadEntity records
        // verified inside the user's selected SAF download folder URI or Graphene Zero storage.
        runCatching { downloadDao.deleteLegacySafImportRows() }

        val completedRows = downloadDao.observeCompleted().first()
        if (completedRows.isEmpty()) return@withContext

        var removedAny = false
        for (entity in completedRows) {
            val accessible = ScopedAudioStorageWriter.isCommittedMediaAccessible(
                context = appContext,
                fileUri = entity.fileUri,
                localFilePath = entity.localFilePath
            )
            if (!accessible) {
                downloadDao.deleteByDownloadId(entity.downloadId)
                removedAny = true
            }
        }
        if (removedAny) {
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
