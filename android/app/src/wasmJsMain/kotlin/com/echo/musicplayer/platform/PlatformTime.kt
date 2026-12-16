package com.echo.musicplayer.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@JsFun("() => Date.now()")
private external fun jsDateNow(): Double

@JsFun("() => { const d = new Date(); const y = d.getFullYear(); const m = String(d.getMonth() + 1).padStart(2, '0'); return y + '-' + m; }")
private external fun jsCurrentMonthKey(): String

@JsFun("(ms) => { const d = new Date(ms); return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }); }")
private external fun jsFormatTimestamp(ms: Double): String

actual fun currentTimeMillis(): Long = jsDateNow().toLong()

actual fun currentMonthKey(): String = jsCurrentMonthKey()

actual fun formatTimestamp(timestampMs: Long): String =
    if (timestampMs <= 0L) "" else jsFormatTimestamp(timestampMs.toDouble())

actual fun systemLanguageCode(): String = "en"

actual val echoIoDispatcher: CoroutineDispatcher = Dispatchers.Default

actual fun <K : Any, V : Any> createThreadSafeMap(): MutableMap<K, V> = mutableMapOf()
