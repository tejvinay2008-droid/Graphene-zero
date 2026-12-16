package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
actual val echoIoDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V> = ConcurrentHashMap()

actual fun currentMonthKey(): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        sdf.format(Date())
    } catch (_: Throwable) {
        "2026-11"
    }
}

actual fun formatTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return try {
        val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.US)
        sdf.format(Date(timestampMs))
    } catch (_: Throwable) {
        ""
    }
}

actual fun systemLanguageCode(): String =
    runCatching { Locale.getDefault().language.lowercase() }.getOrDefault("en")
