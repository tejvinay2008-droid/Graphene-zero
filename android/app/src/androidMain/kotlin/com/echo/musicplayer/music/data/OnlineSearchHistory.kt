package com.echo.musicplayer.music.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.search.OnlineSearchHistoryRecord
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "online_search_history",
    indices = [
        Index(value = ["normalized_query", "filter_type"], unique = true),
        Index(value = ["searched_at_ms"])
    ]
)
data class OnlineSearchHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "query")
    val query: String,
    @ColumnInfo(name = "normalized_query")
    val normalizedQuery: String,
    @ColumnInfo(name = "filter_type")
    val filterType: String = SearchFilterType.ALL.name,
    @ColumnInfo(name = "result_count")
    val resultCount: Int = 0,
    @ColumnInfo(name = "searched_at_ms")
    val searchedAtMs: Long = 0L
) {
    fun toRecord(): OnlineSearchHistoryRecord = OnlineSearchHistoryRecord(
        id = id,
        query = query,
        filterType = runCatching { SearchFilterType.valueOf(filterType) }
            .getOrDefault(SearchFilterType.ALL),
        resultCount = resultCount,
        searchedAtMs = searchedAtMs
    )
}

@Dao
interface OnlineSearchHistoryDao {
    @Query("SELECT * FROM online_search_history ORDER BY searched_at_ms DESC LIMIT :limit")
    fun observeHistory(limit: Int = 25): Flow<List<OnlineSearchHistoryEntity>>

    @Query(
        "SELECT * FROM online_search_history WHERE normalized_query LIKE :prefix || '%' " +
            "ORDER BY searched_at_ms DESC LIMIT :limit"
    )
    suspend fun suggestByPrefix(prefix: String, limit: Int = 8): List<OnlineSearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OnlineSearchHistoryEntity)

    @Query("DELETE FROM online_search_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM online_search_history")
    suspend fun clearAll()
}
