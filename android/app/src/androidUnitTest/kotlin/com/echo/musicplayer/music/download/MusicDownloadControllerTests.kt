package com.echo.musicplayer.music.download

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.data.DownloadDao
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicDownloadControllerTests {

    private class FakeMusicDownloadDao : DownloadDao {
        private val items = MutableStateFlow<Map<String, DownloadedTrackEntity>>(emptyMap())

        override fun observeAll(): Flow<List<DownloadedTrackEntity>> =
            items.map { it.values.toList() }

        override fun observeActiveQueue(): Flow<List<DownloadedTrackEntity>> =
            items.map { map ->
                map.values.filter {
                    it.status in setOf(
                        DownloadStatus.QUEUED.name,
                        DownloadStatus.DOWNLOADING.name,
                        DownloadStatus.PAUSED.name
                    )
                }
            }

        override fun observeDownloadHistory(): Flow<List<DownloadedTrackEntity>> =
            items.map { map ->
                map.values.filter {
                    it.status in setOf(
                        DownloadStatus.COMPLETED.name,
                        DownloadStatus.FAILED.name,
                        DownloadStatus.CANCELLED.name
                    )
                }
            }

        override fun observeCompleted(): Flow<List<DownloadedTrackEntity>> =
            items.map { map -> map.values.filter { it.status == DownloadStatus.COMPLETED.name } }

        override fun observeByDownloadId(downloadId: String): Flow<DownloadedTrackEntity?> =
            items.map { it[downloadId] }

        override suspend fun getByDownloadId(downloadId: String): DownloadedTrackEntity? =
            items.value[downloadId]

        override suspend fun getByTrack(provider: String, remoteTrackId: String): DownloadedTrackEntity? =
            items.value.values.firstOrNull {
                it.provider == provider && it.remoteTrackId == remoteTrackId
            }

        override suspend fun isAlreadyDownloaded(provider: String, remoteTrackId: String): Boolean {
            val status = getByTrack(provider, remoteTrackId)?.status
            return status == DownloadStatus.QUEUED.name ||
                status == DownloadStatus.DOWNLOADING.name ||
                status == DownloadStatus.COMPLETED.name
        }

        override suspend fun upsert(entity: DownloadedTrackEntity) {
            items.value = items.value + (entity.downloadId to entity)
        }

        override suspend fun deleteLegacySafImportRows() {
            items.value = items.value.filterKeys { !it.startsWith("saf:") }
        }

        override suspend fun updateProgress(
            downloadId: String,
            status: String,
            bytesDownloaded: Long,
            totalBytes: Long,
            progressPercent: Int,
            speedBytesPerSec: Long,
            updatedAtMs: Long
        ) {
            val cur = items.value[downloadId] ?: return
            if (cur.status == DownloadStatus.PAUSED.name || cur.status == DownloadStatus.CANCELLED.name) return
            items.value = items.value + (
                downloadId to cur.copy(
                    status = status,
                    bytesDownloaded = bytesDownloaded,
                    totalBytes = totalBytes,
                    progressPercent = progressPercent,
                    speedBytesPerSec = speedBytesPerSec,
                    updatedAtMs = updatedAtMs
                )
            )
        }

        override suspend fun forceUpdatePausedProgress(
            downloadId: String,
            bytesDownloaded: Long,
            totalBytes: Long,
            progressPercent: Int,
            updatedAtMs: Long
        ) {
            val cur = items.value[downloadId] ?: return
            if (cur.status == DownloadStatus.CANCELLED.name) return
            items.value = items.value + (
                downloadId to cur.copy(
                    status = DownloadStatus.PAUSED.name,
                    bytesDownloaded = bytesDownloaded,
                    totalBytes = totalBytes,
                    progressPercent = progressPercent,
                    speedBytesPerSec = 0L,
                    updatedAtMs = updatedAtMs
                )
            )
        }

        override suspend fun updateStatus(
            downloadId: String,
            status: String,
            errorMessage: String?,
            updatedAtMs: Long
        ) {
            val cur = items.value[downloadId] ?: return
            items.value = items.value + (
                downloadId to cur.copy(
                    status = status,
                    errorMessage = errorMessage,
                    speedBytesPerSec = 0L,
                    updatedAtMs = updatedAtMs
                )
            )
        }

        override suspend fun markCompleted(
            downloadId: String,
            fileUri: String,
            localFilePath: String,
            relativePath: String,
            fileName: String,
            mimeType: String,
            audioFormat: String,
            localCoverPath: String,
            bytesDownloaded: Long,
            totalBytes: Long,
            completedAtMs: Long
        ) {
            val cur = items.value[downloadId] ?: return
            items.value = items.value + (
                downloadId to cur.copy(
                    status = DownloadStatus.COMPLETED.name,
                    fileUri = fileUri,
                    localFilePath = localFilePath,
                    relativePath = relativePath,
                    fileName = fileName,
                    mimeType = mimeType,
                    audioFormat = audioFormat,
                    localCoverPath = localCoverPath,
                    bytesDownloaded = bytesDownloaded,
                    totalBytes = totalBytes,
                    progressPercent = 100,
                    speedBytesPerSec = 0L,
                    downloadDate = completedAtMs,
                    updatedAtMs = completedAtMs
                )
            )
        }

        override suspend fun deleteByDownloadId(downloadId: String) {
            items.value = items.value - downloadId
        }

        override suspend fun clearHistory() {
            items.value = items.value.filterValues {
                it.status !in setOf(
                    DownloadStatus.COMPLETED.name,
                    DownloadStatus.FAILED.name,
                    DownloadStatus.CANCELLED.name
                )
            }
        }
    }

    @Test
    fun entityMappingAndFakeDaoTrackLifecycleBehaveCorrectly() = runBlocking {
        val dao = FakeMusicDownloadDao()
        val id = DownloadHelpers.buildDownloadId(ProviderSource.INTERNET_ARCHIVE, "ia-item::track.ogg")

        assertFalse(dao.isAlreadyDownloaded(ProviderSource.INTERNET_ARCHIVE.name, "ia-item::track.ogg"))

        dao.upsert(
            DownloadedTrackEntity(
                downloadId = id,
                provider = ProviderSource.INTERNET_ARCHIVE.name,
                remoteTrackId = "ia-item::track.ogg",
                originalTitle = "Open Air Suite",
                artist = "Public Domain Ensemble",
                album = "Archive Vol 1",
                artworkUri = "https://archive.org/download/ia-item/cover.jpg",
                sourceUrl = "https://archive.org/download/ia-item/track.ogg",
                durationMs = 240_000L,
                fileName = "Public Domain Ensemble - Open Air Suite.ogg",
                mimeType = "audio/ogg",
                audioFormat = AudioFormat.OGG.name,
                status = DownloadStatus.QUEUED.name
            )
        )
        assertTrue(dao.isAlreadyDownloaded(ProviderSource.INTERNET_ARCHIVE.name, "ia-item::track.ogg"))

        dao.updateProgress(id, DownloadStatus.DOWNLOADING.name, 512L, 1024L, 50, 256_000L, 1000L)
        val active = dao.observeActiveQueue().first()
        assertEquals(1, active.size)
        assertEquals("250 KB/s", active.first().toRecord().formattedSpeed)

        dao.markCompleted(
            downloadId = id,
            fileUri = "content://media/external/audio/media/999",
            localFilePath = "",
            relativePath = DownloadHelpers.RELATIVE_MUSIC_PATH,
            fileName = "Public Domain Ensemble - Open Air Suite.ogg",
            mimeType = AudioFormat.OGG.defaultMimeType,
            audioFormat = AudioFormat.OGG.name,
            localCoverPath = "/files/downloaded_covers/cover.jpg",
            bytesDownloaded = 1024L,
            totalBytes = 1024L,
            completedAtMs = 2000L
        )
        val completed = dao.observeCompleted().first().single().toRecord()
        assertEquals(DownloadStatus.COMPLETED, completed.status)
        assertEquals(100, completed.progressPercent)
        assertEquals(AudioFormat.OGG, completed.audioFormat)
        assertEquals(DownloadHelpers.RELATIVE_MUSIC_PATH, completed.relativePath)

        // Verify unauthorized OnlineTrack gating metadata remains explicit
        val streamOnly = OnlineTrack(
            id = "j-no-dl",
            provider = ProviderSource.JAMENDO,
            title = "Stream Only",
            artistName = "Artist",
            isFullTrackStreamAllowed = true,
            streamUrl = "https://mp3d.jamendo.com/stream",
            isDownloadAuthorized = false,
            downloadUrl = null,
            licenseLabel = "CC BY-NC-ND"
        )
        assertFalse(streamOnly.isDownloadAuthorized)
        assertEquals(null, streamOnly.downloadUrl)
    }
}
