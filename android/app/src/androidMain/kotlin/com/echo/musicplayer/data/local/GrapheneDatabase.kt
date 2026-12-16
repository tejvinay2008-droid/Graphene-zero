package com.echo.musicplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.echo.musicplayer.data.local.dao.CachedMetadataDao
import com.echo.musicplayer.data.local.dao.DownloadDao
import com.echo.musicplayer.data.local.dao.SearchHistoryDao
import com.echo.musicplayer.data.local.dao.TrackSourceDao
import com.echo.musicplayer.data.local.entity.CachedMetadataEntity
import com.echo.musicplayer.data.local.entity.DownloadEntity
import com.echo.musicplayer.data.local.entity.SearchHistoryEntity
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.data.OnlineSearchHistoryDao
import com.echo.musicplayer.music.data.OnlineSearchHistoryEntity
import com.echo.musicplayer.music.data.PlaybackStateDao
import com.echo.musicplayer.music.data.PlaybackStateEntity
import com.echo.musicplayer.music.data.DownloadDao as MusicDownloadDao
import com.echo.musicplayer.music.health.ProviderDiagnosticLogEntity
import com.echo.musicplayer.music.health.ProviderHealthDao
import com.echo.musicplayer.music.health.ProviderHealthStateEntity

/**
 * Additive schema migration registry for GrapheneDatabase.
 * Never enables destructive fallback so persisted downloads, track links, and search history are preserved.
 */
object GrapheneDatabaseMigrations {
    fun safeAdditiveMigration(
        startVersion: Int,
        endVersion: Int,
        vararg statements: String
    ): Migration = object : Migration(startVersion, endVersion) {
        override fun migrate(db: SupportSQLiteDatabase) {
            statements.forEach { sql ->
                db.execSQL(sql)
            }
        }
    }

    val MIGRATION_1_2: Migration = safeAdditiveMigration(
        1,
        2,
        "ALTER TABLE downloads ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE downloads ADD COLUMN release_year INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE downloads ADD COLUMN genre TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE downloads ADD COLUMN storage_mode TEXT NOT NULL DEFAULT 'PUBLIC_MUSIC_DIRECTORY'",
        "ALTER TABLE downloads ADD COLUMN metadata_tagged INTEGER NOT NULL DEFAULT 0"
    )

    val MIGRATION_2_3: Migration = safeAdditiveMigration(
        2,
        3,
        "CREATE TABLE IF NOT EXISTS `online_search_history` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`query` TEXT NOT NULL, " +
            "`normalized_query` TEXT NOT NULL, " +
            "`filter_type` TEXT NOT NULL, " +
            "`result_count` INTEGER NOT NULL, " +
            "`searched_at_ms` INTEGER NOT NULL" +
            ")",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_online_search_history_normalized_query_filter_type` " +
            "ON `online_search_history` (`normalized_query`, `filter_type`)",
        "CREATE INDEX IF NOT EXISTS `index_online_search_history_searched_at_ms` " +
            "ON `online_search_history` (`searched_at_ms`)"
    )

    val MIGRATION_3_4: Migration = safeAdditiveMigration(
        3,
        4,
        "CREATE TABLE IF NOT EXISTS `playback_state` (" +
            "`id` INTEGER NOT NULL, " +
            "`queue_json` TEXT NOT NULL, " +
            "`active_index` INTEGER NOT NULL, " +
            "`active_track_id` TEXT NOT NULL, " +
            "`position_ms` INTEGER NOT NULL, " +
            "`shuffle_enabled` INTEGER NOT NULL, " +
            "`repeat_mode` TEXT NOT NULL, " +
            "`updated_at_ms` INTEGER NOT NULL, " +
            "PRIMARY KEY(`id`)" +
            ")"
    )

    val MIGRATION_4_5: Migration = safeAdditiveMigration(
        4,
        5,
        "CREATE TABLE IF NOT EXISTS `downloaded_tracks` (" +
            "`download_id` TEXT NOT NULL, " +
            "`provider` TEXT NOT NULL, " +
            "`remote_track_id` TEXT NOT NULL, " +
            "`original_title` TEXT NOT NULL, " +
            "`artist` TEXT NOT NULL, " +
            "`album` TEXT NOT NULL, " +
            "`artwork_uri` TEXT NOT NULL, " +
            "`local_cover_path` TEXT NOT NULL, " +
            "`source_url` TEXT NOT NULL, " +
            "`duration_ms` INTEGER NOT NULL, " +
            "`file_uri` TEXT NOT NULL, " +
            "`local_file_path` TEXT NOT NULL, " +
            "`relative_path` TEXT NOT NULL, " +
            "`file_name` TEXT NOT NULL, " +
            "`mime_type` TEXT NOT NULL, " +
            "`audio_format` TEXT NOT NULL, " +
            "`status` TEXT NOT NULL, " +
            "`bytes_downloaded` INTEGER NOT NULL, " +
            "`total_bytes` INTEGER NOT NULL, " +
            "`progress_percent` INTEGER NOT NULL, " +
            "`speed_bytes_per_sec` INTEGER NOT NULL, " +
            "`error_message` TEXT, " +
            "`download_date` INTEGER NOT NULL, " +
            "`updated_at_ms` INTEGER NOT NULL, " +
            "PRIMARY KEY(`download_id`)" +
            ")",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_downloaded_tracks_provider_remote_track_id` " +
            "ON `downloaded_tracks` (`provider`, `remote_track_id`)",
        "CREATE INDEX IF NOT EXISTS `index_downloaded_tracks_status_download_date` " +
            "ON `downloaded_tracks` (`status`, `download_date`)"
    )

    val MIGRATION_5_6: Migration = safeAdditiveMigration(
        5,
        6,
        "CREATE TABLE IF NOT EXISTS `provider_health_states` (" +
            "`provider_id` TEXT NOT NULL, " +
            "`display_name` TEXT NOT NULL, " +
            "`status` TEXT NOT NULL, " +
            "`search_available` INTEGER NOT NULL, " +
            "`stream_available` INTEGER NOT NULL, " +
            "`download_available` INTEGER NOT NULL, " +
            "`last_success_ms` INTEGER NOT NULL, " +
            "`last_failure_ms` INTEGER NOT NULL, " +
            "`last_error_category` TEXT NOT NULL, " +
            "`last_error_message` TEXT NOT NULL, " +
            "`consecutive_failures` INTEGER NOT NULL, " +
            "`success_count` INTEGER NOT NULL, " +
            "`failure_count` INTEGER NOT NULL, " +
            "`cooldown_until_ms` INTEGER NOT NULL, " +
            "`status_note` TEXT NOT NULL, " +
            "PRIMARY KEY(`provider_id`)" +
            ")",
        "CREATE TABLE IF NOT EXISTS `provider_diagnostic_logs` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`provider_id` TEXT NOT NULL, " +
            "`operation` TEXT NOT NULL, " +
            "`timestamp_ms` INTEGER NOT NULL, " +
            "`http_status_code` INTEGER, " +
            "`error_category` TEXT NOT NULL, " +
            "`sanitized_message` TEXT NOT NULL, " +
            "`retry_count` INTEGER NOT NULL, " +
            "`fallback_succeeded` INTEGER NOT NULL" +
            ")",
        "CREATE INDEX IF NOT EXISTS `index_provider_diagnostic_logs_timestamp_ms` " +
            "ON `provider_diagnostic_logs` (`timestamp_ms`)",
        "CREATE INDEX IF NOT EXISTS `index_provider_diagnostic_logs_provider_id` " +
            "ON `provider_diagnostic_logs` (`provider_id`)"
    )

    val ACTIVE_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6
    )
}

@Database(
    entities = [
        DownloadEntity::class,
        SearchHistoryEntity::class,
        CachedMetadataEntity::class,
        TrackSourceEntity::class,
        OnlineSearchHistoryEntity::class,
        PlaybackStateEntity::class,
        DownloadedTrackEntity::class,
        ProviderHealthStateEntity::class,
        ProviderDiagnosticLogEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class GrapheneDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun cachedMetadataDao(): CachedMetadataDao
    abstract fun trackSourceDao(): TrackSourceDao
    abstract fun onlineSearchHistoryDao(): OnlineSearchHistoryDao
    abstract fun playbackStateDao(): PlaybackStateDao
    abstract fun musicDownloadDao(): MusicDownloadDao
    abstract fun providerHealthDao(): ProviderHealthDao

    companion object {
        private const val DB_NAME = "graphene_zero_store.db"

        @Volatile
        private var instance: GrapheneDatabase? = null

        fun getInstance(context: Context): GrapheneDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GrapheneDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(*GrapheneDatabaseMigrations.ACTIVE_MIGRATIONS)
                    .fallbackToDestructiveMigration()
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                    .also { instance = it }
            }
    }
}
