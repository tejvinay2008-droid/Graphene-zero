package com.echo.musicplayer.music.health

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.echo.musicplayer.R
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.domain.ProviderCapabilityStatus
import com.echo.musicplayer.music.domain.ProviderDiagnosticLogEntry
import com.echo.musicplayer.music.domain.ProviderDiagnosticsBridge
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderHealthStatus
import com.echo.musicplayer.music.domain.PublicProviderReleaseNotice
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Self-contained, local Room-persisted Provider Health Monitor & Diagnostic Logger.
 *
 * Tracks per-provider / per-InnerTube-client operational state, error taxonomy, exponential backoff
 * cooldowns (never permanently blacklisting a client after a single transient error), log sanitization
 * (zero tokens, cookies, signatures, or query secrets stored), connectivity-restoration checks,
 * non-spammy degradation notifications, and optional public repository release checks.
 */
class ProviderHealthMonitor(
    context: Context?,
    private val dao: ProviderHealthDao?,
    private val dispatchers: DispatcherProvider,
    private val publicRepoUpdateChecker: PublicRepoUpdateChecker? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val notificationDispatcher: ((providerId: String, title: String, message: String) -> Unit)? = null
) : ProviderDiagnosticsBridge {

    data class HealthProbeDefinition(
        val providerId: String,
        val displayName: String,
        val searchSupported: Boolean,
        val streamSupported: Boolean,
        val downloadSupported: Boolean,
        val enabledByConfig: () -> Boolean = { true },
        val disabledReason: () -> String = { "" },
        val probe: suspend () -> ProbeOutcome
    )

    sealed class ProbeOutcome {
        data class Healthy(val note: String = "") : ProbeOutcome()
        data class Failed(
            val category: ProviderErrorCategory,
            val httpStatusCode: Int? = null,
            val detail: String = ""
        ) : ProbeOutcome()
        data class SkippedDisabled(val reason: String) : ProbeOutcome()
    }

    companion object {
        const val CHANNEL_ID = "graphene_zero_provider_health"
        private const val CHANNEL_NAME = "Provider Health Alerts"
        private const val LOG_RETENTION_LIMIT = 250
        private const val BASE_TRANSIENT_COOLDOWN_MS = 15_000L
        private const val MAX_TRANSIENT_COOLDOWN_MS = 120_000L
        private const val BASE_RATE_LIMIT_COOLDOWN_MS = 60_000L
        private const val MAX_COOLDOWN_MS = 5L * 60L * 1000L
        private const val NOTIFY_MIN_INTERVAL_MS = 15L * 60L * 1000L

        private val SECRET_QUERY_REGEX = Regex(
            """(?i)([?&](?:pot|sig|s|lsig|signature|token|access_token|api_key|key|cookie|auth|authorization)=)[^&\s]+"""
        )
        private val SECRET_HEADER_REGEX = Regex(
            """(?i)\b(Authorization|Cookie|Set-Cookie|X-Goog-Visitor-Id|X-Goog-Api-Key)\s*[:=]\s*(?:(?:Bearer|Basic|OAuth)\s+)?[^\s,;]+"""
        )
        private val AUTH_SCHEME_TOKEN_REGEX = Regex(
            """(?i)\b(Bearer|Basic|OAuth)\s+[A-Za-z0-9._\-~+/]+=*"""
        )
        private val RAW_KEY_REGEX = Regex("""AIza[0-9A-Za-z\-_]{12,}""")
        private val VIDEO_CDN_QUERY_REGEX = Regex("""https?://[^\s/]*googlevideo\.com/videoplayback\?[^\s]+""")

        fun sanitizeLogMessage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return ""
            return trimmed
                .replace(VIDEO_CDN_QUERY_REGEX, "https://[cdn]/videoplayback?[redacted]")
                .replace(SECRET_QUERY_REGEX, "$1[redacted]")
                .replace(SECRET_HEADER_REGEX, "$1: [redacted]")
                .replace(AUTH_SCHEME_TOKEN_REGEX, "$1 [redacted]")
                .replace(RAW_KEY_REGEX, "[redacted_key]")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(220)
        }

        fun classifyNetworkError(error: NetworkError?, throwable: Throwable? = null): Pair<ProviderErrorCategory, Int?> {
            return when (error) {
                is NetworkError.Offline -> ProviderErrorCategory.NetworkUnavailable to null
                is NetworkError.Timeout -> ProviderErrorCategory.Timeout to null
                is NetworkError.RateLimited -> ProviderErrorCategory.Http429 to 429
                is NetworkError.HttpError -> {
                    val cat = when (error.statusCode) {
                        401 -> ProviderErrorCategory.Http401
                        403 -> ProviderErrorCategory.Http403
                        404 -> ProviderErrorCategory.Http404
                        429 -> ProviderErrorCategory.Http429
                        in 500..599 -> ProviderErrorCategory.Http5xx
                        else -> ProviderErrorCategory.ConnectionFailure
                    }
                    cat to error.statusCode
                }
                is NetworkError.SerializationError -> ProviderErrorCategory.InvalidJson to null
                is NetworkError.NotConfigured -> ProviderErrorCategory.ApiFormatMismatch to null
                is NetworkError.Unknown, null -> classifyThrowable(throwable)
            }
        }

        fun classifyThrowable(t: Throwable?): Pair<ProviderErrorCategory, Int?> {
            if (t == null) return ProviderErrorCategory.Unknown to null
            val msg = t.message?.lowercase().orEmpty()
            return when {
                t is UnknownHostException -> ProviderErrorCategory.NetworkUnavailable to null
                t is SocketTimeoutException || msg.contains("timed out") -> ProviderErrorCategory.Timeout to null
                t is ConnectException -> ProviderErrorCategory.ConnectionFailure to null
                t is IOException && msg.contains("401") -> ProviderErrorCategory.Http401 to 401
                t is IOException && msg.contains("403") -> ProviderErrorCategory.Http403 to 403
                t is IOException && msg.contains("404") -> ProviderErrorCategory.Http404 to 404
                t is IOException && msg.contains("429") -> ProviderErrorCategory.Http429 to 429
                msg.contains("json") -> ProviderErrorCategory.InvalidJson to null
                msg.contains("expired") || msg.contains("410") -> ProviderErrorCategory.ExpiredStreamUrl to 410
                t is IOException -> ProviderErrorCategory.ConnectionFailure to null
                else -> ProviderErrorCategory.Unknown to null
            }
        }
    }

    private val appContext = context?.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val stateMutex = Mutex()
    private val stateMap = ConcurrentHashMap<String, ProviderCapabilityStatus>()
    private val probes = mutableListOf<HealthProbeDefinition>()
    private val lastNotifiedAtMs = ConcurrentHashMap<String, Long>()
    private val notifiedCurrentOutage = ConcurrentHashMap.newKeySet<String>()
    private var networkCallbackRegistered = false
    private var deferredLaunchCheckJob: Job? = null

    private val _providerStatuses = MutableStateFlow<List<ProviderCapabilityStatus>>(emptyList())
    override val providerStatuses: StateFlow<List<ProviderCapabilityStatus>> = _providerStatuses.asStateFlow()

    private val _diagnosticLogs = MutableStateFlow<List<ProviderDiagnosticLogEntry>>(emptyList())
    override val diagnosticLogs: StateFlow<List<ProviderDiagnosticLogEntry>> = _diagnosticLogs.asStateFlow()

    private val _isRunningDiagnostics = MutableStateFlow(false)
    override val isRunningDiagnostics: StateFlow<Boolean> = _isRunningDiagnostics.asStateFlow()

    private val _lastDiagnosticRunMs = MutableStateFlow(0L)
    override val lastDiagnosticRunMs: StateFlow<Long> = _lastDiagnosticRunMs.asStateFlow()

    private val _publicNotices = MutableStateFlow<List<PublicProviderReleaseNotice>>(emptyList())
    override val publicNotices: StateFlow<List<PublicProviderReleaseNotice>> = _publicNotices.asStateFlow()

    private val _isCheckingPublicNotices = MutableStateFlow(false)
    override val isCheckingPublicNotices: StateFlow<Boolean> = _isCheckingPublicNotices.asStateFlow()

    init {
        if (dao != null) {
            scope.launch {
                hydrateFromPersistence()
            }
        }
    }

    private suspend fun hydrateFromPersistence() {
        val persistedStates = runCatching { dao?.getAllStates().orEmpty() }.getOrDefault(emptyList())
        val persistedLogs = runCatching { dao?.getRecentLogs(LOG_RETENTION_LIMIT).orEmpty() }.getOrDefault(emptyList())
        stateMutex.withLock {
            persistedStates.forEach { entity ->
                val domain = entity.toDomain()
                // Clear stale transient outages, checking badges, and expired cooldowns across app restarts
                val normalizedStatus = when (domain.status) {
                    ProviderHealthStatus.Checking,
                    ProviderHealthStatus.TemporarilyUnavailable,
                    ProviderHealthStatus.Degraded,
                    ProviderHealthStatus.RateLimited -> ProviderHealthStatus.Operational
                    else -> domain.status
                }
                val normalized = domain.copy(
                    status = normalizedStatus,
                    consecutiveFailures = 0,
                    cooldownUntilMs = 0L,
                    searchAvailable = normalizedStatus != ProviderHealthStatus.Disabled,
                    streamAvailable = normalizedStatus != ProviderHealthStatus.Disabled,
                    downloadAvailable = normalizedStatus != ProviderHealthStatus.Disabled,
                    statusNote = ""
                )
                stateMap.putIfAbsent(domain.providerId, normalized)
            }
            publishStatesLocked()
        }
        _diagnosticLogs.value = persistedLogs.map { it.toDomain() }
    }

    fun registerDefaultProviders(definitions: List<HealthProbeDefinition>) {
        scope.launch {
            stateMutex.withLock {
                probes.clear()
                probes.addAll(definitions)
                definitions.forEach { def ->
                    val enabled = def.enabledByConfig()
                    val existing = stateMap[def.providerId]
                    val initialStatus = if (!enabled) {
                        ProviderHealthStatus.Disabled
                    } else {
                        ProviderHealthStatus.Operational
                    }
                    stateMap[def.providerId] = existing?.copy(
                        displayName = def.displayName,
                        status = initialStatus,
                        searchAvailable = enabled && def.searchSupported,
                        streamAvailable = enabled && def.streamSupported,
                        downloadAvailable = enabled && def.downloadSupported,
                        consecutiveFailures = 0,
                        cooldownUntilMs = 0L,
                        statusNote = if (!enabled) def.disabledReason() else ""
                    ) ?: ProviderCapabilityStatus(
                        providerId = def.providerId,
                        displayName = def.displayName,
                        status = initialStatus,
                        searchAvailable = enabled && def.searchSupported,
                        streamAvailable = enabled && def.streamSupported,
                        downloadAvailable = enabled && def.downloadSupported,
                        statusNote = if (!enabled) def.disabledReason() else ""
                    )
                }
                publishStatesLocked()
            }
        }
    }

    /**
     * Registers a baseline state synchronously (helpful in tests or immediate reads).
     */
    fun seedProviderStatus(status: ProviderCapabilityStatus) {
        stateMap[status.providerId] = status
        _providerStatuses.value = stateMap.values.sortedBy { it.providerId }
    }

    fun startMonitoring() {
        registerConnectivityCallbackIfNeeded()
        if (deferredLaunchCheckJob?.isActive == true) return
        deferredLaunchCheckJob = scope.launch {
            delay(2_500L) // Keep cold startup & Frame-0 completely unblocked
            if (isNetworkOnline()) {
                runDiagnosticsInternal(includePublicNotices = false)
            }
        }
    }

    fun isInCooldown(providerId: String): Boolean {
        val current = stateMap[providerId] ?: return false
        return current.cooldownUntilMs > clockMs() &&
            (current.status == ProviderHealthStatus.RateLimited ||
                current.status == ProviderHealthStatus.TemporarilyUnavailable)
    }

    fun clearProviderCooldownImmediate(providerId: String, includeYtmClients: Boolean = false) {
        val now = clockMs()
        val targets = stateMap.keys.filter { key ->
            key == providerId ||
                (providerId == "YOUTUBE_MUSIC" && key == "YOUTUBE_MUSIC_STREAM") ||
                (includeYtmClients && (key.startsWith("YTM_CLIENT_") || key.startsWith("YTM_STREAM_")))
        }
        var changed = false
        targets.forEach { key ->
            val cur = stateMap[key] ?: return@forEach
            if (cur.status != ProviderHealthStatus.Disabled &&
                (cur.cooldownUntilMs > now || cur.consecutiveFailures > 0 || cur.status != ProviderHealthStatus.Operational)
            ) {
                stateMap[key] = cur.copy(
                    status = ProviderHealthStatus.Operational,
                    searchAvailable = key != "YOUTUBE_MUSIC_STREAM" && !key.startsWith("YTM_STREAM_"),
                    streamAvailable = true,
                    downloadAvailable = true,
                    consecutiveFailures = 0,
                    cooldownUntilMs = 0L,
                    statusNote = "Manual retry"
                )
                changed = true
            }
        }
        if (changed) {
            _providerStatuses.value = stateMap.values.sortedBy { statusSortOrder(it.providerId) }
        }
    }

    suspend fun clearProviderCooldown(providerId: String, includeYtmClients: Boolean = false) {
        stateMutex.withLock {
            val targets = stateMap.keys.filter { key ->
                key == providerId ||
                    (providerId == "YOUTUBE_MUSIC" && key == "YOUTUBE_MUSIC_STREAM") ||
                    (includeYtmClients && (key.startsWith("YTM_CLIENT_") || key.startsWith("YTM_STREAM_")))
            }
            targets.forEach { key ->
                val cur = stateMap[key] ?: return@forEach
                if (cur.status != ProviderHealthStatus.Disabled) {
                    stateMap[key] = cur.copy(
                        status = ProviderHealthStatus.Operational,
                        searchAvailable = key != "YOUTUBE_MUSIC_STREAM" && !key.startsWith("YTM_STREAM_"),
                        streamAvailable = true,
                        downloadAvailable = true,
                        consecutiveFailures = 0,
                        cooldownUntilMs = 0L,
                        statusNote = "Manual retry"
                    )
                }
            }
            if (targets.isNotEmpty()) {
                publishStatesLocked()
            }
        }
    }

    fun getStatus(providerId: String): ProviderCapabilityStatus? = stateMap[providerId]

    suspend fun recordSuccess(
        providerId: String,
        displayName: String = providerId,
        operation: String,
        searchSupported: Boolean = true,
        streamSupported: Boolean = true,
        downloadSupported: Boolean = true,
        note: String = ""
    ) {
        val now = clockMs()
        stateMutex.withLock {
            val prev = stateMap[providerId]
            val updated = ProviderCapabilityStatus(
                providerId = providerId,
                displayName = prev?.displayName ?: displayName,
                status = ProviderHealthStatus.Operational,
                searchAvailable = searchSupported,
                streamAvailable = streamSupported,
                downloadAvailable = downloadSupported,
                lastSuccessMs = now,
                lastFailureMs = prev?.lastFailureMs ?: 0L,
                lastErrorCategory = ProviderErrorCategory.None,
                lastErrorMessage = "",
                consecutiveFailures = 0,
                successCount = (prev?.successCount ?: 0) + 1,
                failureCount = prev?.failureCount ?: 0,
                cooldownUntilMs = 0L,
                statusNote = note.ifBlank { if ((prev?.consecutiveFailures ?: 0) > 0) "Recovered" else "" }
            )
            stateMap[providerId] = updated
            notifiedCurrentOutage.remove(providerId)
            publishStatesLocked()
            runCatching { dao?.upsertState(ProviderHealthStateEntity.fromDomain(updated)) }
        }
    }

    suspend fun recordFailure(
        providerId: String,
        displayName: String = providerId,
        operation: String,
        category: ProviderErrorCategory,
        httpStatusCode: Int? = null,
        rawMessage: String? = null,
        retryCount: Int = 0,
        fallbackSucceeded: Boolean = false,
        retryAfterSeconds: Long? = null,
        searchSupported: Boolean = true,
        streamSupported: Boolean = true,
        downloadSupported: Boolean = true
    ) {
        val now = clockMs()
        val sanitized = sanitizeLogMessage(rawMessage).ifBlank { category.displayName }

        // Local device offline state should log cleanly without tripping remote provider cooldowns
        val isDeviceOffline = category == ProviderErrorCategory.NetworkUnavailable
        var transitionToNotify: ProviderCapabilityStatus? = null

        stateMutex.withLock {
            val prev = stateMap[providerId]
            val nextConsecutive = if (isDeviceOffline || fallbackSucceeded) {
                prev?.consecutiveFailures ?: 0
            } else {
                (prev?.consecutiveFailures ?: 0) + 1
            }

            val nextStatus = when {
                isDeviceOffline -> prev?.status ?: ProviderHealthStatus.Degraded
                fallbackSucceeded -> if (prev?.status == ProviderHealthStatus.Operational || prev == null) {
                    ProviderHealthStatus.Degraded
                } else {
                    prev.status
                }
                category == ProviderErrorCategory.Http401 -> ProviderHealthStatus.AuthenticationRequired
                category == ProviderErrorCategory.Http429 -> ProviderHealthStatus.RateLimited
                category == ProviderErrorCategory.ApiFormatMismatch ->
                    if (nextConsecutive >= 2) ProviderHealthStatus.Incompatible else ProviderHealthStatus.Degraded
                nextConsecutive >= 3 -> ProviderHealthStatus.TemporarilyUnavailable
                else -> ProviderHealthStatus.Degraded
            }

            val cooldownMs = when {
                isDeviceOffline || fallbackSucceeded -> 0L
                category == ProviderErrorCategory.Http429 -> {
                    val explicitMs = retryAfterSeconds?.coerceIn(10L, 300L)?.times(1000L)
                    explicitMs ?: min(BASE_RATE_LIMIT_COOLDOWN_MS * (1L shl (nextConsecutive - 1).coerceAtMost(3)), MAX_COOLDOWN_MS)
                }
                nextConsecutive >= 2 -> {
                    min(BASE_TRANSIENT_COOLDOWN_MS * (1L shl (nextConsecutive - 2).coerceAtMost(3)), MAX_TRANSIENT_COOLDOWN_MS)
                }
                else -> 0L
            }

            val isSearchBroken = !fallbackSucceeded &&
                nextStatus != ProviderHealthStatus.Operational &&
                operation.contains("search", ignoreCase = true) &&
                nextConsecutive >= 3
            val isStreamBroken = !fallbackSucceeded &&
                nextStatus != ProviderHealthStatus.Operational &&
                (operation.contains("stream", ignoreCase = true) || operation.contains("player", ignoreCase = true)) &&
                nextConsecutive >= 3

            val updated = ProviderCapabilityStatus(
                providerId = providerId,
                displayName = prev?.displayName ?: displayName,
                status = nextStatus,
                searchAvailable = (prev?.searchAvailable ?: searchSupported) && !isSearchBroken,
                streamAvailable = (prev?.streamAvailable ?: streamSupported) && !isStreamBroken,
                downloadAvailable = (prev?.downloadAvailable ?: downloadSupported) && !isStreamBroken,
                lastSuccessMs = prev?.lastSuccessMs ?: 0L,
                lastFailureMs = now,
                lastErrorCategory = category,
                lastErrorMessage = sanitized,
                consecutiveFailures = nextConsecutive,
                successCount = prev?.successCount ?: 0,
                failureCount = (prev?.failureCount ?: 0) + if (isDeviceOffline || fallbackSucceeded) 0 else 1,
                cooldownUntilMs = if (cooldownMs > 0L) now + cooldownMs else 0L,
                statusNote = if (fallbackSucceeded) "Fallback succeeded" else ""
            )
            stateMap[providerId] = updated
            if (!isDeviceOffline && !fallbackSucceeded) {
                notifiedCurrentOutage.remove(providerId)
            }
            publishStatesLocked()
            runCatching { dao?.upsertState(ProviderHealthStateEntity.fromDomain(updated)) }

            val severeStatus = nextStatus == ProviderHealthStatus.TemporarilyUnavailable ||
                nextStatus == ProviderHealthStatus.RateLimited ||
                nextStatus == ProviderHealthStatus.AuthenticationRequired
            if (!isDeviceOffline &&
                !fallbackSucceeded &&
                !providerId.startsWith("YTM_CLIENT_") &&
                !providerId.startsWith("YTM_STREAM_") &&
                providerId != "YOUTUBE_MUSIC_STREAM" &&
                severeStatus &&
                nextConsecutive >= 2 &&
                notifiedCurrentOutage.add(providerId)
            ) {
                transitionToNotify = updated
            }
        }

        val logEntry = ProviderDiagnosticLogEntry(
            providerId = providerId,
            operation = operation,
            timestampMs = now,
            httpStatusCode = httpStatusCode,
            errorCategory = category,
            sanitizedMessage = sanitized,
            retryCount = retryCount,
            fallbackSucceeded = fallbackSucceeded
        )
        appendDiagnosticLog(logEntry)

        transitionToNotify?.let { degraded ->
            maybeEmitDegradationNotification(degraded)
        }
    }

    private suspend fun appendDiagnosticLog(entry: ProviderDiagnosticLogEntry) {
        val localDao = dao
        if (localDao != null) {
            runCatching {
                localDao.insertLog(ProviderDiagnosticLogEntity.fromDomain(entry))
                localDao.trimLogsTo(LOG_RETENTION_LIMIT)
                _diagnosticLogs.value = localDao.getRecentLogs(LOG_RETENTION_LIMIT).map { it.toDomain() }
                return
            }
        }
        val nextId = (_diagnosticLogs.value.firstOrNull()?.id ?: 0L) + 1L
        _diagnosticLogs.value = (listOf(entry.copy(id = nextId)) + _diagnosticLogs.value).take(LOG_RETENTION_LIMIT)
    }

    override fun runDiagnostics() {
        scope.launch {
            runDiagnosticsInternal(
                includePublicNotices = EchoPreferencesManager.instance.publicRepoUpdateCheckEnabled.value
            )
        }
    }

    suspend fun runDiagnosticsNow(includePublicNotices: Boolean = false) {
        runDiagnosticsInternal(includePublicNotices = includePublicNotices)
    }

    private suspend fun runDiagnosticsInternal(includePublicNotices: Boolean) {
        if (_isRunningDiagnostics.value) return
        _isRunningDiagnostics.value = true
        try {
            val activeProbes = stateMutex.withLock {
                val snapshot = probes.toList()
                snapshot.forEach { def ->
                    val prev = stateMap[def.providerId]
                    if (prev != null && def.enabledByConfig()) {
                        stateMap[def.providerId] = prev.copy(status = ProviderHealthStatus.Checking)
                    }
                }
                publishStatesLocked()
                snapshot
            }

            if (!isNetworkOnline()) {
                stateMutex.withLock {
                    activeProbes.forEach { def ->
                        val prev = stateMap[def.providerId] ?: return@forEach
                        val offlineStatus = if (!def.enabledByConfig()) {
                            ProviderHealthStatus.Disabled
                        } else {
                            ProviderHealthStatus.TemporarilyUnavailable
                        }
                        stateMap[def.providerId] = prev.copy(
                            status = offlineStatus,
                            lastErrorCategory = ProviderErrorCategory.NetworkUnavailable,
                            lastErrorMessage = "Device offline during diagnostic check"
                        )
                    }
                    publishStatesLocked()
                }
                _lastDiagnosticRunMs.value = clockMs()
                return
            }

            coroutineScope {
                activeProbes.map { def ->
                    async {
                        if (!def.enabledByConfig()) {
                            stateMutex.withLock {
                                val prev = stateMap[def.providerId]
                                val disabled = ProviderCapabilityStatus(
                                    providerId = def.providerId,
                                    displayName = def.displayName,
                                    status = ProviderHealthStatus.Disabled,
                                    searchAvailable = false,
                                    streamAvailable = false,
                                    downloadAvailable = false,
                                    lastSuccessMs = prev?.lastSuccessMs ?: 0L,
                                    lastFailureMs = prev?.lastFailureMs ?: 0L,
                                    lastErrorCategory = ProviderErrorCategory.None,
                                    statusNote = def.disabledReason()
                                )
                                stateMap[def.providerId] = disabled
                                publishStatesLocked()
                                runCatching { dao?.upsertState(ProviderHealthStateEntity.fromDomain(disabled)) }
                            }
                            return@async
                        }

                        when (val outcome = runCatching { def.probe() }.getOrElse { t ->
                            val (cat, code) = classifyThrowable(t)
                            ProbeOutcome.Failed(cat, code, t.message.orEmpty())
                        }) {
                            is ProbeOutcome.Healthy -> {
                                recordSuccess(
                                    providerId = def.providerId,
                                    displayName = def.displayName,
                                    operation = "diagnostics_probe",
                                    searchSupported = def.searchSupported,
                                    streamSupported = def.streamSupported,
                                    downloadSupported = def.downloadSupported,
                                    note = outcome.note
                                )
                            }
                            is ProbeOutcome.Failed -> {
                                recordFailure(
                                    providerId = def.providerId,
                                    displayName = def.displayName,
                                    operation = "diagnostics_probe",
                                    category = outcome.category,
                                    httpStatusCode = outcome.httpStatusCode,
                                    rawMessage = outcome.detail,
                                    searchSupported = def.searchSupported,
                                    streamSupported = def.streamSupported,
                                    downloadSupported = def.downloadSupported
                                )
                            }
                            is ProbeOutcome.SkippedDisabled -> {
                                stateMutex.withLock {
                                    val disabled = ProviderCapabilityStatus(
                                        providerId = def.providerId,
                                        displayName = def.displayName,
                                        status = ProviderHealthStatus.Disabled,
                                        searchAvailable = false,
                                        streamAvailable = false,
                                        downloadAvailable = false,
                                        statusNote = outcome.reason
                                    )
                                    stateMap[def.providerId] = disabled
                                    publishStatesLocked()
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val checker = publicRepoUpdateChecker
            if (includePublicNotices && checker != null) {
                _isCheckingPublicNotices.value = true
                _publicNotices.value = runCatching { checker.fetchNotices(forceRefresh = false) }
                    .getOrDefault(emptyList())
                _isCheckingPublicNotices.value = false
            }
            _lastDiagnosticRunMs.value = clockMs()
        } finally {
            _isRunningDiagnostics.value = false
        }
    }

    override fun checkPublicUpdates() {
        val checker = publicRepoUpdateChecker ?: return
        if (_isCheckingPublicNotices.value) return
        scope.launch {
            _isCheckingPublicNotices.value = true
            try {
                _publicNotices.value = runCatching { checker.fetchNotices(forceRefresh = true) }
                    .getOrDefault(emptyList())
            } finally {
                _isCheckingPublicNotices.value = false
            }
        }
    }

    override fun exportSanitizedLogs(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("=== Graphene Zero Provider Diagnostics ===")
            appendLine("Exported: ${sdf.format(Date(clockMs()))}")
            appendLine()
            appendLine("-- Provider States --")
            _providerStatuses.value.forEach { st ->
                appendLine(
                    "[${st.providerId}] ${st.displayName}: ${st.status.displayName} " +
                        "(success=${st.successCount}, fail=${st.failureCount}, consec=${st.consecutiveFailures}, " +
                        "rate=${st.successRatePercent}%, err=${st.lastErrorCategory.displayName})"
                )
            }
            appendLine()
            appendLine("-- Diagnostic Log Entries (Sanitized) --")
            val logs = _diagnosticLogs.value
            if (logs.isEmpty()) {
                appendLine("(No diagnostic errors recorded)")
            } else {
                logs.forEach { entry ->
                    val ts = sdf.format(Date(entry.timestampMs))
                    val codePart = entry.httpStatusCode?.let { " HTTP $it" }.orEmpty()
                    val fbPart = if (entry.fallbackSucceeded) " [fallback_ok]" else ""
                    appendLine(
                        "$ts | ${entry.providerId} | ${entry.operation} | ${entry.errorCategory.displayName}$codePart$fbPart | ${sanitizeLogMessage(entry.sanitizedMessage)}"
                    )
                }
            }
        }
    }

    override fun clearDiagnosticLogs() {
        scope.launch {
            runCatching { dao?.clearLogs() }
            _diagnosticLogs.value = emptyList()
        }
    }

    private fun publishStatesLocked() {
        _providerStatuses.value = stateMap.values.sortedBy { statusSortOrder(it.providerId) }
    }

    private fun statusSortOrder(id: String): String = when {
        id == "YOUTUBE_MUSIC" -> "00_$id"
        id == "YOUTUBE_MUSIC_STREAM" -> "00b_$id"
        id.startsWith("YTM_CLIENT_") -> "01_$id"
        id.startsWith("YTM_STREAM_") -> "01b_$id"
        id == "AUDIUS" -> "02_$id"
        id == "INTERNET_ARCHIVE" -> "03_$id"
        id == "JAMENDO" -> "04_$id"
        else -> "05_$id"
    }

    private fun isNetworkOnline(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    private fun registerConnectivityCallbackIfNeeded() {
        if (networkCallbackRegistered) return
        val ctx = appContext ?: return
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    private var hadLostConnection = false

                    override fun onLost(network: Network) {
                        hadLostConnection = true
                    }

                    override fun onAvailable(network: Network) {
                        if (hadLostConnection) {
                            hadLostConnection = false
                            scope.launch {
                                delay(1_200L)
                                runDiagnosticsInternal(includePublicNotices = false)
                            }
                        }
                    }
                }
            )
            networkCallbackRegistered = true
        }
    }

    private fun maybeEmitDegradationNotification(status: ProviderCapabilityStatus) {
        val enabled = runCatching {
            EchoPreferencesManager.instance.providerHealthNotificationsEnabled.value
        }.getOrDefault(true)
        if (!enabled) return
        val now = clockMs()
        val lastSent = lastNotifiedAtMs[status.providerId] ?: 0L
        if (now - lastSent < NOTIFY_MIN_INTERVAL_MS) return
        lastNotifiedAtMs[status.providerId] = now

        val title = "${status.displayName}: ${status.status.displayName}"
        val body = "${status.lastErrorCategory.displayName}. Open Settings → Provider Diagnostics for details."
        if (notificationDispatcher != null) {
            notificationDispatcher.invoke(status.providerId, title, body)
            return
        }
        if (!com.echo.musicplayer.BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS) return
        val ctx = appContext ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW)
                )
            }
            val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(ctx).notify(status.providerId.hashCode(), notif)
        }
    }
}
