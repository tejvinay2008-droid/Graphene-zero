package com.echo.musicplayer.downloads

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.domain.model.DownloadStorageMode
import com.echo.musicplayer.domain.model.DownloadTask
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * WorkManager-backed download controller contract supporting queue observation,
 * real-time 0-100% progress Flow, HTTP Range pause/resume, cancel, retry,
 * duplicate prevention, storage location management, and Room history.
 */
interface DownloadManagerController : DownloadRepository {
    val downloads: Flow<List<DownloadTask>>
    val storageMode: StateFlow<DownloadStorageMode>

    fun observeActiveQueue(): Flow<List<DownloadTask>>
    fun observeCompletedHistory(): Flow<List<DownloadTask>>
    fun setStorageMode(mode: DownloadStorageMode)
    suspend fun getStorageUsageBytes(): Long
    suspend fun clearCompletedHistory(): AppResult<Unit>
    suspend fun deleteDownloadedTrack(trackId: String): AppResult<Unit>

    suspend fun enqueueDownload(track: TrackItem): AppResult<DownloadTask> = enqueue(track)
    suspend fun pauseDownload(trackId: String): AppResult<Unit> = pause(trackId)
    suspend fun resumeDownload(trackId: String): AppResult<Unit> = resume(trackId)
    suspend fun cancelDownload(trackId: String): AppResult<Unit> = cancel(trackId)
    suspend fun retryDownload(trackId: String): AppResult<Unit> = retry(trackId)
}
