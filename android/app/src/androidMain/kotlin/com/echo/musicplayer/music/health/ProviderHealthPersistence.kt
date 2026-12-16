package com.echo.musicplayer.music.health

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.echo.musicplayer.music.domain.ProviderCapabilityStatus
import com.echo.musicplayer.music.domain.ProviderDiagnosticLogEntry
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderHealthStatus
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "provider_health_states")
data class ProviderHealthStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "provider_id")
    val providerId: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "status")
    val status: String = ProviderHealthStatus.Operational.name,
    @ColumnInfo(name = "search_available")
    val searchAvailable: Boolean = true,
    @ColumnInfo(name = "stream_available")
    val streamAvailable: Boolean = true,
    @ColumnInfo(name = "download_available")
    val downloadAvailable: Boolean = true,
    @ColumnInfo(name = "last_success_ms")
    val lastSuccessMs: Long = 0L,
    @ColumnInfo(name = "last_failure_ms")
    val lastFailureMs: Long = 0L,
    @ColumnInfo(name = "last_error_category")
    val lastErrorCategory: String = ProviderErrorCategory.None.name,
    @ColumnInfo(name = "last_error_message")
    val lastErrorMessage: String = "",
    @ColumnInfo(name = "consecutive_failures")
    val consecutiveFailures: Int = 0,
    @ColumnInfo(name = "success_count")
    val successCount: Int = 0,
    @ColumnInfo(name = "failure_count")
    val failureCount: Int = 0,
    @ColumnInfo(name = "cooldown_until_ms")
    val cooldownUntilMs: Long = 0L,
    @ColumnInfo(name = "status_note")
    val statusNote: String = ""
) {
    fun toDomain(): ProviderCapabilityStatus = ProviderCapabilityStatus(
        providerId = providerId,
        displayName = displayName,
        status = runCatching { ProviderHealthStatus.valueOf(status) }.getOrDefault(ProviderHealthStatus.Operational),
        searchAvailable = searchAvailable,
        streamAvailable = streamAvailable,
        downloadAvailable = downloadAvailable,
        lastSuccessMs = lastSuccessMs,
        lastFailureMs = lastFailureMs,
        lastErrorCategory = runCatching { ProviderErrorCategory.valueOf(lastErrorCategory) }
            .getOrDefault(ProviderErrorCategory.None),
        lastErrorMessage = lastErrorMessage,
        consecutiveFailures = consecutiveFailures,
        successCount = successCount,
        failureCount = failureCount,
        cooldownUntilMs = cooldownUntilMs,
        statusNote = statusNote
    )

    companion object {
        fun fromDomain(model: ProviderCapabilityStatus): ProviderHealthStateEntity = ProviderHealthStateEntity(
            providerId = model.providerId,
            displayName = model.displayName,
            status = model.status.name,
            searchAvailable = model.searchAvailable,
            streamAvailable = model.streamAvailable,
            downloadAvailable = model.downloadAvailable,
            lastSuccessMs = model.lastSuccessMs,
            lastFailureMs = model.lastFailureMs,
            lastErrorCategory = model.lastErrorCategory.name,
            lastErrorMessage = model.lastErrorMessage,
            consecutiveFailures = model.consecutiveFailures,
            successCount = model.successCount,
            failureCount = model.failureCount,
            cooldownUntilMs = model.cooldownUntilMs,
            statusNote = model.statusNote
        )
    }
}

@Entity(
    tableName = "provider_diagnostic_logs",
    indices = [
        Index(value = ["timestamp_ms"]),
        Index(value = ["provider_id"])
    ]
)
data class ProviderDiagnosticLogEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "provider_id")
    val providerId: String,
    @ColumnInfo(name = "operation")
    val operation: String,
    @ColumnInfo(name = "timestamp_ms")
    val timestampMs: Long,
    @ColumnInfo(name = "http_status_code")
    val httpStatusCode: Int? = null,
    @ColumnInfo(name = "error_category")
    val errorCategory: String,
    @ColumnInfo(name = "sanitized_message")
    val sanitizedMessage: String,
    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,
    @ColumnInfo(name = "fallback_succeeded")
    val fallbackSucceeded: Boolean = false
) {
    fun toDomain(): ProviderDiagnosticLogEntry = ProviderDiagnosticLogEntry(
        id = id,
        providerId = providerId,
        operation = operation,
        timestampMs = timestampMs,
        httpStatusCode = httpStatusCode,
        errorCategory = runCatching { ProviderErrorCategory.valueOf(errorCategory) }
            .getOrDefault(ProviderErrorCategory.Unknown),
        sanitizedMessage = sanitizedMessage,
        retryCount = retryCount,
        fallbackSucceeded = fallbackSucceeded
    )

    companion object {
        fun fromDomain(entry: ProviderDiagnosticLogEntry): ProviderDiagnosticLogEntity = ProviderDiagnosticLogEntity(
            id = entry.id,
            providerId = entry.providerId,
            operation = entry.operation,
            timestampMs = entry.timestampMs,
            httpStatusCode = entry.httpStatusCode,
            errorCategory = entry.errorCategory.name,
            sanitizedMessage = entry.sanitizedMessage,
            retryCount = entry.retryCount,
            fallbackSucceeded = entry.fallbackSucceeded
        )
    }
}

@Dao
interface ProviderHealthDao {
    @Query("SELECT * FROM provider_health_states ORDER BY provider_id ASC")
    suspend fun getAllStates(): List<ProviderHealthStateEntity>

    @Query("SELECT * FROM provider_health_states ORDER BY provider_id ASC")
    fun observeAllStates(): Flow<List<ProviderHealthStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: ProviderHealthStateEntity)

    @Query("SELECT * FROM provider_diagnostic_logs ORDER BY timestamp_ms DESC, id DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int = 200): List<ProviderDiagnosticLogEntity>

    @Query("SELECT * FROM provider_diagnostic_logs ORDER BY timestamp_ms DESC, id DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 200): Flow<List<ProviderDiagnosticLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ProviderDiagnosticLogEntity)

    @Query(
        "DELETE FROM provider_diagnostic_logs WHERE id NOT IN (" +
            "SELECT id FROM provider_diagnostic_logs ORDER BY timestamp_ms DESC, id DESC LIMIT :keepCount" +
            ")"
    )
    suspend fun trimLogsTo(keepCount: Int = 250)

    @Query("DELETE FROM provider_diagnostic_logs")
    suspend fun clearLogs()
}
