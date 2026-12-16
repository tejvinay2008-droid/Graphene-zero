package com.echo.musicplayer.music.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Operational state for a catalog provider or InnerTube client profile.
 */
enum class ProviderHealthStatus(val displayName: String) {
    Operational("Operational"),
    Degraded("Degraded"),
    Checking("Checking"),
    TemporarilyUnavailable("Temporarily Unavailable"),
    AuthenticationRequired("Auth Required"),
    RateLimited("Rate Limited"),
    Incompatible("Incompatible"),
    Disabled("Disabled")
}

/**
 * Normalized failure taxonomy used for cooldown policy, diagnostics, and user messaging.
 */
enum class ProviderErrorCategory(val displayName: String) {
    None("None"),
    NetworkUnavailable("Network Unavailable"),
    ConnectionFailure("Connection Failure"),
    Timeout("Timeout"),
    Http401("HTTP 401 Unauthorized"),
    Http403("HTTP 403 Forbidden"),
    Http404("HTTP 404 Not Found"),
    Http429("HTTP 429 Rate Limited"),
    Http5xx("HTTP 5xx Server Error"),
    InvalidJson("Invalid JSON"),
    MissingRequiredFields("Missing Required Fields"),
    ApiFormatMismatch("API Format Mismatch"),
    ExpiredStreamUrl("Expired Stream URL"),
    StreamResolutionFailure("Stream Resolution Failure"),
    PlaybackInitFailure("Playback Initialization Failure"),
    PlaybackError("Playback Error"),
    Unknown("Unexpected Error")
}

/**
 * Current health & capability snapshot exposed to Settings -> Provider Diagnostics.
 */
data class ProviderCapabilityStatus(
    val providerId: String,
    val displayName: String,
    val status: ProviderHealthStatus,
    val searchAvailable: Boolean,
    val streamAvailable: Boolean,
    val downloadAvailable: Boolean,
    val lastSuccessMs: Long = 0L,
    val lastFailureMs: Long = 0L,
    val lastErrorCategory: ProviderErrorCategory = ProviderErrorCategory.None,
    val lastErrorMessage: String = "",
    val consecutiveFailures: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val cooldownUntilMs: Long = 0L,
    val statusNote: String = ""
) {
    val successRatePercent: Int
        get() {
            val total = successCount + failureCount
            return if (total <= 0) 100 else ((successCount * 100f) / total).toInt().coerceIn(0, 100)
        }
}

/**
 * Sanitized diagnostic log entry (never stores tokens, cookies, signatures, or query secrets).
 */
data class ProviderDiagnosticLogEntry(
    val id: Long = 0L,
    val providerId: String,
    val operation: String,
    val timestampMs: Long,
    val httpStatusCode: Int? = null,
    val errorCategory: ProviderErrorCategory,
    val sanitizedMessage: String,
    val retryCount: Int = 0,
    val fallbackSucceeded: Boolean = false
)

/**
 * Optional public upstream changelog/release notice stored separately from runtime errors.
 */
data class PublicProviderReleaseNotice(
    val repoSlug: String,
    val latestTag: String,
    val publishedAt: String,
    val summary: String,
    val htmlUrl: String,
    val checkedAtMs: Long,
    val errorNote: String = ""
)

/**
 * KMP-clean bridge implemented by `ProviderHealthMonitor` in `androidMain`
 * and consumed inside `SettingsScreen` in `commonMain`.
 */
interface ProviderDiagnosticsBridge {
    val providerStatuses: StateFlow<List<ProviderCapabilityStatus>>
    val diagnosticLogs: StateFlow<List<ProviderDiagnosticLogEntry>>
    val isRunningDiagnostics: StateFlow<Boolean>
    val lastDiagnosticRunMs: StateFlow<Long>
    val publicNotices: StateFlow<List<PublicProviderReleaseNotice>>
    val isCheckingPublicNotices: StateFlow<Boolean>

    fun runDiagnostics()
    fun exportSanitizedLogs(): String
    fun clearDiagnosticLogs()
    fun checkPublicUpdates()
}
