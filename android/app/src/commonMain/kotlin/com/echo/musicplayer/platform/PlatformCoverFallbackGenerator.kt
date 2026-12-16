package com.echo.musicplayer.platform

/**
 * Deterministic local monogram cover generator using ECHO's surface palette
 * (#2D2328, #4C4B4D, #ADA5A9). Used strictly as a fallback when no valid embedded
 * cover exists and free public music APIs find no match. Never performs AI generation.
 */
expect object PlatformCoverFallbackGenerator {
    fun generateMonogramCoverBytes(trackId: String, title: String, artist: String): ByteArray?
}
