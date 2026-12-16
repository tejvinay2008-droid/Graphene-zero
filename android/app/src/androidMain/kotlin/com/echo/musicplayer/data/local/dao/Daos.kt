package com.echo.musicplayer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.echo.musicplayer.data.local.entity.CachedMetadataEntity
import com.echo.musicplayer.data.local.entity.DownloadEntity
import com.echo.musicplayer.data.local.entity.SearchHistoryEntity
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY updated_at_ms DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY updated_at_ms DESC")
    fun observeCompletedHistory(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED') ORDER BY created_at_ms ASC")
    fun observeActiveQueue(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE track_id = :trackId LIMIT 1")
    fun observeById(trackId: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE track_id = :trackId LIMIT 1")
    suspend fun getById(trackId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, downloaded_bytes = :downloadedBytes, total_bytes = :totalBytes, " +
            "progress = :progress, supports_range_resume = :supportsRange, error_message = NULL, updated_at_ms = :updatedAtMs " +
            "WHERE track_id = :trackId"
    )
    suspend fun updateProgress(
        trackId: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        progress: Float,
        supportsRange: Boolean,
        updatedAtMs: Long
    )

    @Query(
        "UPDATE downloads SET status = :status, local_path = :localPath, content_uri = :contentUri, " +
            "metadata_tagged = :metadataTagged, progress = 1.0, error_message = NULL, updated_at_ms = :updatedAtMs WHERE track_id = :trackId"
    )
    suspend fun markCompleted(
        trackId: String,
        status: String,
        localPath: String,
        contentUri: String,
        metadataTagged: Boolean,
        updatedAtMs: Long
    )

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED'")
    suspend fun clearCompletedHistory()

    @Query(
        "UPDATE downloads SET status = :status, error_message = :errorMessage, updated_at_ms = :updatedAtMs " +
            "WHERE track_id = :trackId"
    )
    suspend fun updateStatus(
        trackId: String,
        status: String,
        errorMessage: String?,
        updatedAtMs: Long
    )

    @Query("DELETE FROM downloads WHERE track_id = :trackId")
    suspend fun deleteById(trackId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history WHERE scope = :scope ORDER BY searched_at_ms DESC LIMIT :limit")
    fun observeRecentByScope(scope: String, limit: Int): Flow<List<SearchHistoryEntity>>

    @Query(
        "SELECT * FROM search_history WHERE scope = :scope AND normalized_query LIKE :prefix || '%' " +
            "ORDER BY searched_at_ms DESC LIMIT :limit"
    )
    suspend fun suggestByPrefix(scope: String, prefix: String, limit: Int): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE scope = :scope")
    suspend fun clearByScope(scope: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface CachedMetadataDao {
    @Query("SELECT * FROM cached_metadata WHERE cache_key = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): CachedMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedMetadataEntity)

    @Query("DELETE FROM cached_metadata WHERE cached_at_ms < :olderThanMs")
    suspend fun evictExpired(olderThanMs: Long)
}

@Dao
interface TrackSourceDao {
    @Query("SELECT * FROM track_sources ORDER BY updated_at_ms DESC")
    fun observeAll(): Flow<List<TrackSourceEntity>>

    @Query("SELECT * FROM track_sources WHERE playback_source = :source ORDER BY updated_at_ms DESC")
    fun observeBySource(source: String): Flow<List<TrackSourceEntity>>

    @Query("SELECT * FROM track_sources WHERE track_id = :trackId OR legacy_track_id = :trackId LIMIT 1")
    suspend fun getByTrackOrLegacyId(trackId: String): TrackSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TrackSourceEntity>)
}
