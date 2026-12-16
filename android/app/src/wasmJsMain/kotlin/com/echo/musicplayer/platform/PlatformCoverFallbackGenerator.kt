package com.echo.musicplayer.platform

actual object PlatformCoverFallbackGenerator {
    actual fun generateMonogramCoverBytes(trackId: String, title: String, artist: String): ByteArray? = null
}
