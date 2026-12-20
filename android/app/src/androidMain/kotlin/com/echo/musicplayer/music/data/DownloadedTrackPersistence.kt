package com.echo.musicplayer.music.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.AudioFormat
import com.echo.musicplayer.music.download.DownloadHelpers
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.DownloadedTrackRecord
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "downloaded_tracks",
    indices = [
        Index(value = ["provider", "remote_track_id"], unique = true),
        Index(value = ["status", "download_date"])
    ]
)
data class DownloadedTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "download_id")
    val downloadId: String,
    @ColumnInfo(name = "provider")
    val provider: String,
    @ColumnInfo(name = "remote_track_id")
    val remoteTrackId: String,
    @ColumnInfo(name = "original_title")
    val originalTitle: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String = "",
    @ColumnInfo(name = "artwork_uri")
    val artworkUri: String = "",
    @ColumnInfo(name = "local_cover_path")
    val localCoverPath: String = "",
    @ColumnInfo(name = "source_url")
    val sourceUrl: String,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "file_uri")
    val fileUri: String = "",
    @ColumnInfo(name = "local_file_path")
    val localFilePath: String = "",
    @ColumnInfo(name = "relative_path")
    val relativePath: String = DownloadHelpers.RELATIVE_MUSIC_PATH,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "audio_format")
    val audioFormat: String = AudioFormat.MP3.name,
    @ColumnInfo(name = "status")
    val status: String = DownloadStatus.QUEUED.name,
    @ColumnInfo(name = "bytes_downloaded")
    val bytesDownloaded: Long = 0L,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long = -1L,
    @ColumnInfo(name = "progress_percent")
    val progressPercent: Int = 0,
    @ColumnInfo(name = "speed_bytes_per_sec")
    val speedBytesPerSec: Long = 0L,
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "download_date")
    val downloadDate: Long = 0L,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
) {
    fun toRecord(): DownloadedTrackRecord {
        val parsedProvider = runCatching { ProviderSource.valueOf(provider) }
            .getOrDefault(ProviderSource.AUDIUS)
        val parsedFormat = runCatching { AudioFormat.valueOf(audioFormat) }
            .getOrDefault(AudioFormat.MP3)
        val parsedStatus = runCatching { DownloadStatus.valueOf(status) }
            .getOrDefault(DownloadStatus.QUEUED)
        return DownloadedTrackRecord(
            downloadId = downloadId,
            provider = parsedProvider,
            remoteTrackId = remoteTrackId,
            originalTitle = originalTitle,
            artist = artist,
            album = album,
            artworkUri = artworkUri,
            localCoverPath = localCoverPath,
            durationMs = durationMs,
            fileUri = fileUri,
            localFilePath = localFilePath,
            relativePath = relativePath,
            fileName = fileName,
            mimeType = mimeType,
            audioFormat = parsedFormat,
            status = parsedStatus,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            progressPercent = progressPercent,
            speedBytesPerSec = speedBytesPerSec,
            errorMessage = errorMessage,
            downloadDate = downloadDate
        )
    }
}

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloaded_tracks ORDER BY download_date DESC, updated_at_ms DESC")
    fun observeAll(): Flow<List<DownloadedTrackEntity>>

    @Query(
        "SELECT * FROM downloaded_tracks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED') " +
            "ORDER BY download_date ASC, updated_at_ms ASC"
    )
    fun observeActiveQueue(): Flow<List<DownloadedTrackEntity>>

    @Query(
        "SELECT * FROM downloaded_tracks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED') " +
            "ORDER BY updated_at_ms DESC"
    )
    fun observeDownloadHistory(): Flow<List<DownloadedTrackEntity>>

    @Query(
        "SELECT * FROM downloaded_tracks " +
            "WHERE UPPER(status) = 'COMPLETED' OR (progress_percent >= 100 AND UPPER(status) NOT IN ('FAILED', 'CANCELLED')) " +
            "ORDER BY download_date DESC, updated_at_ms DESC"
    )
    fun observeCompleted(): Flow<List<DownloadedTrackEntity>>

    @Query(
        "UPDATE downloaded_tracks SET status = 'COMPLETED', file_uri = :fileUri, " +
            "local_file_path = :localFilePath, updated_at_ms = :updatedAtMs " +
            "WHERE download_id = :downloadId"
    )
    suspend fun updateCommittedLocation(
        downloadId: String,
        fileUri: String,
        localFilePath: String,
        updatedAtMs: Long
    )

    @Query("SELECT * FROM downloaded_tracks WHERE download_id = :downloadId LIMIT 1")
    fun observeByDownloadId(downloadId: String): Flow<DownloadedTrackEntity?>

    @Query("SELECT * FROM downloaded_tracks WHERE download_id = :downloadId LIMIT 1")
    suspend fun getByDownloadId(downloadId: String): DownloadedTrackEntity?

    @Query(
        "SELECT * FROM downloaded_tracks WHERE provider = :provider AND remote_track_id = :remoteTrackId LIMIT 1"
    )
    suspend fun getByTrack(provider: String, remoteTrackId: String): DownloadedTrackEntity?

    @Query(
        "SELECT EXISTS(SELECT 1 FROM downloaded_tracks WHERE provider = :provider AND remote_track_id = :remoteTrackId AND status IN ('QUEUED', 'DOWNLOADING', 'COMPLETED'))"
    )
    suspend fun isAlreadyDownloaded(provider: String, remoteTrackId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedTrackEntity)

    @Query(
        "UPDATE downloaded_tracks SET status = :status, bytes_downloaded = :bytesDownloaded, " +
            "total_bytes = :totalBytes, progress_percent = :progressPercent, " +
            "speed_bytes_per_sec = :speedBytesPerSec, error_message = NULL, updated_at_ms = :updatedAtMs " +
            "WHERE download_id = :downloadId AND status NOT IN ('PAUSED', 'CANCELLED')"
    )
    suspend fun updateProgress(
        downloadId: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        progressPercent: Int,
        speedBytesPerSec: Long,
        updatedAtMs: Long
    )

    @Query(
        "UPDATE downloaded_tracks SET status = 'PAUSED', bytes_downloaded = :bytesDownloaded, " +
            "total_bytes = :totalBytes, progress_percent = :progressPercent, " +
            "speed_bytes_per_sec = 0, updated_at_ms = :updatedAtMs " +
            "WHERE download_id = :downloadId AND status != 'CANCELLED'"
    )
    suspend fun forceUpdatePausedProgress(
        downloadId: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        progressPercent: Int,
        updatedAtMs: Long
    )

    @Query(
        "UPDATE downloaded_tracks SET status = :status, speed_bytes_per_sec = 0, " +
            "error_message = :errorMessage, updated_at_ms = :updatedAtMs WHERE download_id = :downloadId"
    )
    suspend fun updateStatus(
        downloadId: String,
        status: String,
        errorMessage: String?,
        updatedAtMs: Long
    )

    @Query(
        "UPDATE downloaded_tracks SET status = 'COMPLETED', file_uri = :fileUri, local_file_path = :localFilePath, " +
            "relative_path = :relativePath, file_name = :fileName, mime_type = :mimeType, audio_format = :audioFormat, " +
            "local_cover_path = :localCoverPath, " +
            "bytes_downloaded = :bytesDownloaded, total_bytes = :totalBytes, progress_percent = 100, " +
            "speed_bytes_per_sec = 0, error_message = NULL, download_date = :completedAtMs, updated_at_ms = :completedAtMs " +
            "WHERE download_id = :downloadId"
    )
    suspend fun markCompleted(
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
    )

    @Query("DELETE FROM downloaded_tracks WHERE download_id = :downloadId")
    suspend fun deleteByDownloadId(downloadId: String)

    @Query("DELETE FROM downloaded_tracks WHERE download_id LIKE 'saf:%'")
    suspend fun deleteLegacySafImportRows()

    @Query("DELETE FROM downloaded_tracks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearHistory()
}
