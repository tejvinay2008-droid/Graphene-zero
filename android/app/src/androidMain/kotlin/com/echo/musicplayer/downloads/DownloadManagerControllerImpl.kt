package com.echo.musicplayer.downloads

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.echo.musicplayer.core.AndroidStoragePermissionCompat
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.data.local.dao.DownloadDao
import com.echo.musicplayer.data.local.entity.DownloadEntity
import com.echo.musicplayer.domain.model.DownloadStorageMode
import com.echo.musicplayer.domain.model.DownloadTask
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.network.ConnectivityCheckInterceptor
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * WorkManager + Room [DownloadManagerController] implementation supporting:
 * - Authorized audio downloads only (rejects non-HTTP(S) / non-authorized / local-only tracks)
 * - Persistent Room download queue & download history
 * - Real-time 0-100% progress Flow
 * - Pause & resume via HTTP Range headers when supported
 * - Cancellation, retry, and duplicate download prevention
 * - Configurable Android 8-17 Scoped Storage / private directory management
 */
class DownloadManagerControllerImpl(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val dispatchers: DispatcherProvider
) : DownloadManagerController {

    companion object {
        private const val PREF_DOWNLOAD_SETTINGS = "graphene_download_settings"
        private const val KEY_STORAGE_MODE = "storage_mode"
    }

    private val appContext = context.applicationContext
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }
    private val prefs by lazy {
        appContext.getSharedPreferences(PREF_DOWNLOAD_SETTINGS, Context.MODE_PRIVATE)
    }

    private val _storageMode = MutableStateFlow(
        runCatching {
            val saved = prefs.getString(KEY_STORAGE_MODE, DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY.name)
            DownloadStorageMode.valueOf(saved ?: DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY.name)
        }.getOrDefault(DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY)
    )
    override val storageMode: StateFlow<DownloadStorageMode> = _storageMode.asStateFlow()

    override val downloads: Flow<List<DownloadTask>> =
        downloadDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeDownloads(): Flow<List<DownloadTask>> = downloads

    override fun observeActiveQueue(): Flow<List<DownloadTask>> =
        downloadDao.observeActiveQueue().map { entities -> entities.map { it.toDomain() } }

    override fun observeCompletedHistory(): Flow<List<DownloadTask>> =
        downloadDao.observeCompletedHistory().map { entities -> entities.map { it.toDomain() } }

    override fun observeDownload(trackId: String): Flow<DownloadTask?> =
        downloadDao.observeById(trackId).map { it?.toDomain() }

    override fun setStorageMode(mode: DownloadStorageMode) {
        _storageMode.value = mode
        prefs.edit().putString(KEY_STORAGE_MODE, mode.name).apply()
    }

    override suspend fun getStorageUsageBytes(): Long = withContext(dispatchers.io) {
        val privateBytes = AndroidStoragePermissionCompat
            .resolvePrivateCompletedAudioDir(appContext)
            .walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
        val stagingBytes = AndroidStoragePermissionCompat
            .resolveDownloadStagingDir(appContext)
            .walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
        privateBytes + stagingBytes
    }

    override suspend fun clearCompletedHistory(): AppResult<Unit> = withContext(dispatchers.io) {
        downloadDao.clearCompletedHistory()
        AppResult.Success(Unit)
    }

    override suspend fun deleteDownloadedTrack(trackId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            val existing = downloadDao.getById(trackId)
            workManager.cancelUniqueWork(uniqueWorkName(trackId))
            deleteStagingFile(trackId)
            if (existing != null && existing.localPath.isNotBlank()) {
                runCatching {
                    val file = File(existing.localPath)
                    if (file.exists() && file.absolutePath.startsWith(appContext.filesDir.absolutePath)) {
                        file.delete()
                    }
                }
            }
            downloadDao.deleteById(trackId)
            AppResult.Success(Unit)
        }

    override suspend fun isDownloaded(trackId: String): Boolean = withContext(dispatchers.io) {
        val existing = downloadDao.getById(trackId) ?: return@withContext false
        if (existing.status != DownloadEntity.STATUS_COMPLETED) return@withContext false
        existing.contentUri.startsWith("content://") ||
            (existing.localPath.isNotBlank() && File(existing.localPath).exists())
    }

    override suspend fun enqueue(track: TrackItem): AppResult<DownloadTask> = withContext(dispatchers.io) {
        if (track.playbackSource != PlaybackSource.AUTHORIZED_ONLINE) {
            return@withContext AppResult.Error(
                NetworkError.NotConfigured("Authorized downloadable source for '${track.title}'")
            )
        }

        val sourceUrl = track.streamUrl.ifBlank { track.contentUri }.trim()
        if (!sourceUrl.startsWith("https://", ignoreCase = true) &&
            !sourceUrl.startsWith("http://", ignoreCase = true)
        ) {
            return@withContext AppResult.Error(
                NetworkError.NotConfigured("Authorized download URL for '${track.title}'")
            )
        }

        if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
            return@withContext AppResult.Error(NetworkError.Offline)
        }

        // Duplicate download prevention across queued, active, and already-completed entries
        val existing = downloadDao.getById(track.id)
        if (existing != null) {
            when (existing.status) {
                DownloadEntity.STATUS_QUEUED,
                DownloadEntity.STATUS_DOWNLOADING -> {
                    return@withContext AppResult.Success(existing.toDomain())
                }
                DownloadEntity.STATUS_PAUSED -> {
                    resume(track.id)
                    return@withContext AppResult.Success(
                        (downloadDao.getById(track.id) ?: existing).toDomain()
                    )
                }
                DownloadEntity.STATUS_COMPLETED -> {
                    val fileValid = existing.contentUri.startsWith("content://") ||
                        (existing.localPath.isNotBlank() && File(existing.localPath).exists())
                    if (fileValid) {
                        return@withContext AppResult.Success(existing.toDomain())
                    }
                }
            }
        }

        val now = currentTimeMillis()
        val ext = inferExtension(track.mimeType, sourceUrl)
        val fileName = AndroidStoragePermissionCompat.sanitizeFilenameComponent(
            "${track.artist} - ${track.title}",
            track.id
        ) + ".$ext"

        val entity = DownloadEntity(
            trackId = track.id,
            title = track.title,
            artist = track.artist.ifBlank { "Unknown Artist" },
            album = track.album,
            sourceUrl = sourceUrl,
            destinationFileName = fileName,
            mimeType = track.mimeType.takeIf { it.startsWith("audio/") } ?: "audio/mp4",
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            releaseYear = track.releaseYear,
            genre = track.genre,
            storageMode = _storageMode.value.name,
            metadataTagged = false,
            status = DownloadEntity.STATUS_QUEUED,
            downloadedBytes = 0L,
            totalBytes = -1L,
            progress = 0f,
            attemptCount = (existing?.attemptCount ?: 0) + 1,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        downloadDao.upsert(entity)
        enqueueWorker(track.id, ExistingWorkPolicy.KEEP)
        AppResult.Success(entity.toDomain())
    }

    override suspend fun pause(trackId: String): AppResult<Unit> = withContext(dispatchers.io) {
        val existing = downloadDao.getById(trackId)
            ?: return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
        downloadDao.updateProgress(
            trackId = trackId,
            status = DownloadEntity.STATUS_PAUSED,
            downloadedBytes = existing.downloadedBytes,
            totalBytes = existing.totalBytes,
            progress = existing.progress,
            supportsRange = existing.supportsRangeResume,
            updatedAtMs = currentTimeMillis()
        )
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        AppResult.Success(Unit)
    }

    override suspend fun resume(trackId: String): AppResult<Unit> = withContext(dispatchers.io) {
        val existing = downloadDao.getById(trackId)
            ?: return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
        if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
            return@withContext AppResult.Error(NetworkError.Offline)
        }
        downloadDao.updateStatus(
            trackId = trackId,
            status = DownloadEntity.STATUS_QUEUED,
            errorMessage = null,
            updatedAtMs = currentTimeMillis()
        )
        enqueueWorker(trackId, ExistingWorkPolicy.REPLACE)
        AppResult.Success(Unit)
    }

    override suspend fun cancel(trackId: String): AppResult<Unit> = withContext(dispatchers.io) {
        downloadDao.updateStatus(
            trackId = trackId,
            status = DownloadEntity.STATUS_CANCELLED,
            errorMessage = null,
            updatedAtMs = currentTimeMillis()
        )
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        deleteStagingFile(trackId)
        downloadDao.deleteById(trackId)
        AppResult.Success(Unit)
    }

    override suspend fun retry(trackId: String): AppResult<Unit> = withContext(dispatchers.io) {
        val existing = downloadDao.getById(trackId)
            ?: return@withContext AppResult.Error(NetworkError.Unknown("Download not found"))
        if (!ConnectivityCheckInterceptor.hasInternetCapability(appContext)) {
            return@withContext AppResult.Error(NetworkError.Offline)
        }
        downloadDao.upsert(
            existing.copy(
                status = DownloadEntity.STATUS_QUEUED,
                errorMessage = null,
                attemptCount = existing.attemptCount + 1,
                updatedAtMs = currentTimeMillis()
            )
        )
        enqueueWorker(trackId, ExistingWorkPolicy.REPLACE)
        AppResult.Success(Unit)
    }

    private fun enqueueWorker(trackId: String, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<TrackDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(TrackDownloadWorker.KEY_TRACK_ID to trackId))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag("graphene_download")
            .build()

        workManager.enqueueUniqueWork(uniqueWorkName(trackId), policy, request)
    }

    private fun uniqueWorkName(trackId: String): String = "graphene_dl_$trackId"

    private fun deleteStagingFile(trackId: String) {
        runCatching {
            val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "track" }
            val staging = File(AndroidStoragePermissionCompat.resolveDownloadStagingDir(appContext), "$safeId.part")
            if (staging.exists()) staging.delete()
        }
    }

    private fun inferExtension(mimeType: String, url: String): String = when {
        mimeType.contains("flac", ignoreCase = true) || url.contains(".flac", ignoreCase = true) -> "flac"
        mimeType.contains("mpeg", ignoreCase = true) || url.contains(".mp3", ignoreCase = true) -> "mp3"
        mimeType.contains("ogg", ignoreCase = true) || url.contains(".ogg", ignoreCase = true) -> "ogg"
        mimeType.contains("wav", ignoreCase = true) || url.contains(".wav", ignoreCase = true) -> "wav"
        else -> "m4a"
    }
}
