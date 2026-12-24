package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@JsFun("() => Date.now()")
private external fun jsDateNow(): Double

@JsFun("() => { const d = new Date(); const y = d.getFullYear(); const m = String(d.getMonth() + 1).padStart(2, '0'); return y + '-' + m; }")
private external fun jsCurrentMonthKey(): String

@JsFun("(ms) => { const d = new Date(ms); return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }); }")
private external fun jsFormatTimestamp(ms: Double): String

@JsFun("(ms) => { const d = new Date(ms); return d.getFullYear(); }")
private external fun jsYear(ms: Double): Int

@JsFun("(ms) => { const d = new Date(ms); return d.getMonth() + 1; }")
private external fun jsMonth(ms: Double): Int

@JsFun("(ms) => { const d = new Date(ms); return d.getDate(); }")
private external fun jsDayOfMonth(ms: Double): Int

@JsFun("(ms) => { const d = new Date(ms); return d.getHours(); }")
private external fun jsHour(ms: Double): Int

@JsFun("(ms) => { const d = new Date(ms); const start = new Date(d.getFullYear(), 0, 0); return Math.max(1, Math.floor((d - start) / 86400000)); }")
private external fun jsDayOfYear(ms: Double): Int

actual fun currentTimeMillis(): Long = jsDateNow().toLong()

actual fun currentMonthKey(): String = jsCurrentMonthKey()

actual fun formatTimestamp(timestampMs: Long): String =
    if (timestampMs <= 0L) "" else jsFormatTimestamp(timestampMs.toDouble())

actual fun localTimeParts(timestampMs: Long): LocalTimeParts {
    val safeMs = if (timestampMs > 0L) timestampMs.toDouble() else jsDateNow()
    val year = jsYear(safeMs)
    val isLeap = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    return LocalTimeParts(
        year = year,
        month = jsMonth(safeMs).coerceIn(1, 12),
        dayOfMonth = jsDayOfMonth(safeMs).coerceIn(1, 31),
        hourOfDay = jsHour(safeMs).coerceIn(0, 23),
        dayOfYear = jsDayOfYear(safeMs).coerceIn(1, if (isLeap) 366 else 365),
        daysInYear = if (isLeap) 366 else 365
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

actual fun systemLanguageCode(): String = "en"

actual val echoIoDispatcher: CoroutineDispatcher = Dispatchers.Default

actual fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V> = mutableMapOf()
