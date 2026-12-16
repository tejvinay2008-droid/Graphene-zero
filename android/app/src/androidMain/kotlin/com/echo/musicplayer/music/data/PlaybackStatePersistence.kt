package com.echo.musicplayer.music.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Single-row Room persistence for active playback queue, track index, seek position,
 * shuffle, and repeat flags so playback state survives restarts without auto-playing.
 */
@Entity(tableName = "playback_state")
data class PlaybackStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ROW_ID,
    @ColumnInfo(name = "queue_json")
    val queueJson: String = "[]",
    @ColumnInfo(name = "active_index")
    val activeIndex: Int = 0,
    @ColumnInfo(name = "active_track_id")
    val activeTrackId: String = "",
    @ColumnInfo(name = "position_ms")
    val positionMs: Long = 0L,
    @ColumnInfo(name = "shuffle_enabled")
    val shuffleEnabled: Boolean = false,
    @ColumnInfo(name = "repeat_mode")
    val repeatMode: String = "OFF",
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val SINGLETON_ROW_ID = 1
    }
}

@Dao
interface PlaybackStateDao {
    @Query("SELECT * FROM playback_state WHERE id = 1 LIMIT 1")
    suspend fun getSavedState(): PlaybackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveState(entity: PlaybackStateEntity)
}
