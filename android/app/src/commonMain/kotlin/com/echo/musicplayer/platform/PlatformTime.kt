package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher

data class LocalTimeParts(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val hourOfDay: Int,
    val dayOfYear: Int,
    val daysInYear: Int
)

expect fun currentTimeMillis(): Long
expect fun currentMonthKey(): String
expect fun formatTimestamp(timestampMs: Long): String
expect fun localTimeParts(timestampMs: Long): LocalTimeParts
expect fun monthDisplayName(month1to12: Int): String
expect fun systemLanguageCode(): String
expect val echoIoDispatcher: CoroutineDispatcher
expect fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V>
