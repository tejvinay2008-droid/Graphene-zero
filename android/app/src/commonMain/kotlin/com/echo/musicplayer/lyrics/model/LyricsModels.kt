package com.echo.musicplayer.lyrics.model

/**
 * Status of retrieved lyrics completeness.
 * Distinguishes verified complete lyrics from partial or unavailable lyrics.
 */
enum class LyricsCompleteness(val label: String) {
    COMPLETE("Complete"),
    PARTIAL("Partial"),
    UNAVAILABLE("Unavailable")
}

/**
 * Single line in a timestamped synchronized or plain lyric sheet.
 */
data class LrcLine(
    val timestampSeconds: Int,
    val text: String,
    val translation: String? = null,
    val timestampMs: Long = timestampSeconds * 1000L
)

/**
 * Comprehensive lyrics container for a track.
 */
data class TrackLyrics(
    val trackId: String,
    val title: String,
    val artist: String,
    val lines: List<LrcLine>,
    val isSynchronized: Boolean = true,
    val source: String = "ECHO Local Cache",
    val isCached: Boolean = true,
    val completeness: LyricsCompleteness = LyricsCompleteness.COMPLETE,
    val statusDescription: String = "Complete lyrics retrieved",
    val plainText: String = lines.joinToString("\n") { it.text }
)
