package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher

expect fun currentTimeMillis(): Long
expect fun currentMonthKey(): String
expect fun formatTimestamp(timestampMs: Long): String
expect fun systemLanguageCode(): String
expect val echoIoDispatcher: CoroutineDispatcher
expect fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V>
