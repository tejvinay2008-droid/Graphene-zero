package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Calendar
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

actual fun localTimeParts(timestampMs: Long): LocalTimeParts {
    val cal = Calendar.getInstance()
    if (timestampMs > 0L) {
        cal.timeInMillis = timestampMs
    }
    return LocalTimeParts(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
        hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
        dayOfYear = cal.get(Calendar.DAY_OF_YEAR),
        daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceAtLeast(365)
    )
}

actual fun monthDisplayName(month1to12: Int): String =
    when (month1to12) {
        1 -> "January"
        2 -> "February"
        3 -> "March"
        4 -> "April"
        5 -> "May"
        6 -> "June"
        7 -> "July"
        8 -> "August"
        9 -> "September"
        10 -> "October"
        11 -> "November"
        12 -> "December"
        else -> "Month $month1to12"
    }

actual fun systemLanguageCode(): String =
    runCatching { Locale.getDefault().language.lowercase() }.getOrDefault("en")
