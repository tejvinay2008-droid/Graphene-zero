package com.echo.musicplayer.core

import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Enforces a minimum spacing between sequential outbound requests to a given API host
 * (e.g., 1,100 ms for MusicBrainz's strict 1 request/second guideline).
 */
class ApiRateLimiter(
    private val minIntervalMs: Long = 1_100L,
    private val nowMs: () -> Long = { currentTimeMillis() }
) {
    private val mutex = Mutex()
    private var lastRequestTimestampMs: Long = -1L

    suspend fun <T> throttle(block: suspend () -> T): T {
        mutex.withLock {
            val now = nowMs()
            val elapsed = now - lastRequestTimestampMs
            if (lastRequestTimestampMs >= 0L && elapsed in 0 until minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            lastRequestTimestampMs = nowMs()
            return block()
        }
    }
}
