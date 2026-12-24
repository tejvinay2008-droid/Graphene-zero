package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSRecursiveLock
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.preferredLanguages
import platform.Foundation.timeIntervalSince1970

actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual val echoIoDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V> =
    IosSynchronizedMutableMap(LinkedHashMap())

actual fun currentMonthKey(): String {
    return runCatching {
        val formatter = NSDateFormatter().apply {
            dateFormat = "yyyy-MM"
            locale = NSLocale("en_US_POSIX")
        }
        formatter.stringFromDate(NSDate())
    }.getOrDefault("2026-12")
}

actual fun formatTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return runCatching {
        val formatter = NSDateFormatter().apply {
            dateFormat = "MMM d, HH:mm"
            locale = NSLocale("en_US_POSIX")
        }
        formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(timestampMs / 1000.0))
    }.getOrDefault("")
}

actual fun localTimeParts(timestampMs: Long): LocalTimeParts {
    val date = if (timestampMs > 0L) {
        NSDate.dateWithTimeIntervalSince1970(timestampMs / 1000.0)
    } else {
        NSDate()
    }
    val calendar = NSCalendar.currentCalendar
    val comps = calendar.components(
        NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or NSCalendarUnitHour,
        fromDate = date
    )
    val y = comps.year.toInt()
    val m = comps.month.toInt().coerceIn(1, 12)
    val d = comps.day.toInt().coerceIn(1, 31)
    val h = comps.hour.toInt().coerceIn(0, 23)
    val isLeap = (y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)
    val cumDays = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val dayOfYear = cumDays[m - 1] + d + (if (isLeap && m > 2) 1 else 0)
    return LocalTimeParts(
        year = y,
        month = m,
        dayOfMonth = d,
        hourOfDay = h,
        dayOfYear = dayOfYear,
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

actual fun systemLanguageCode(): String {
    return runCatching {
        val preferred = NSLocale.preferredLanguages.firstOrNull() as? String
        preferred?.substringBefore('-')?.substringBefore('_')?.lowercase()?.ifBlank { "en" } ?: "en"
    }.getOrDefault("en")
}

private class IosSynchronizedMutableMap<K : Any, V : Any>(
    private val delegate: MutableMap<K, V>
) : MutableMap<K, V> {
    private val lock = NSRecursiveLock()

    private inline fun <T> withLock(block: () -> T): T {
        lock.lock()
        return try {
            block()
        } finally {
            lock.unlock()
        }
    }

    override val size: Int get() = withLock { delegate.size }
    override fun isEmpty(): Boolean = withLock { delegate.isEmpty() }
    override fun containsKey(key: K): Boolean = withLock { delegate.containsKey(key) }
    override fun containsValue(value: V): Boolean = withLock { delegate.containsValue(value) }
    override fun get(key: K): V? = withLock { delegate[key] }
    override fun put(key: K, value: V): V? = withLock { delegate.put(key, value) }
    override fun remove(key: K): V? = withLock { delegate.remove(key) }
    override fun putAll(from: Map<out K, V>) = withLock { delegate.putAll(from) }
    override fun clear() = withLock { delegate.clear() }
    override val keys: MutableSet<K> get() = withLock { delegate.keys.toMutableSet() }
    override val values: MutableCollection<V> get() = withLock { delegate.values.toMutableList() }
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() = withLock { delegate.entries.toMutableSet() }
}
