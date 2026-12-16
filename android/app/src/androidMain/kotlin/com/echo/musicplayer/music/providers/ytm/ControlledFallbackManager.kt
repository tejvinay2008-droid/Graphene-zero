package com.echo.musicplayer.music.providers.ytm

import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.domain.ProviderErrorCategory

/**
 * Separates **Search Fallback Policy** from **Playback Fallback Policy** so that:
 * - Permanent/non-recoverable errors (`Offline`, `RateLimited`) stop retry storms cleanly.
 * - Playback fallback never silently plays an unrelated song: secondary source or alternate
 *   recording resolution must satisfy normalized title + artist (and optional duration tolerance) checks.
 */
object ControlledFallbackManager {

    private val DECORATION_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]""")
    private val NOISE_WORDS_REGEX = Regex(
        """\b(?:official|video|audio|lyrics?|lyric|mv|hd|4k|uhd|full song|feat\.?|ft\.?|explicit|remastered)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PUNCT_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun shouldStopSearchFallback(error: NetworkError): Boolean = when (error) {
        is NetworkError.Offline -> true
        is NetworkError.RateLimited -> true
        is NetworkError.HttpError -> error.statusCode == 401 || error.statusCode == 429
        else -> false
    }

    fun shouldSkipClientRetryOnStreamError(category: ProviderErrorCategory): Boolean =
        category == ProviderErrorCategory.NetworkUnavailable || category == ProviderErrorCategory.Http429

    fun normalizeTitleOrArtist(raw: String): String = raw.lowercase()
        .replace(DECORATION_REGEX, " ")
        .replace(NOISE_WORDS_REGEX, " ")
        .replace(PUNCT_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

    /**
     * Strict equality guard for secondary/alternative-source playback fallbacks.
     * Prevents silently substituting a different track when the intended artist or title mismatches.
     */
    fun isStrictTrackMatch(
        expectedTitle: String,
        expectedArtist: String,
        candidateTitle: String,
        candidateArtist: String,
        expectedDurationMs: Long = 0L,
        candidateDurationMs: Long = 0L
    ): Boolean {
        val expTitle = normalizeTitleOrArtist(expectedTitle)
        val candTitle = normalizeTitleOrArtist(candidateTitle)
        if (expTitle.isBlank() || candTitle.isBlank()) return false

        val titleMatches = expTitle == candTitle ||
            (expTitle.length >= 4 && candTitle.startsWith(expTitle)) ||
            (candTitle.length >= 4 && expTitle.startsWith(candTitle))
        if (!titleMatches) return false

        val expArtist = normalizeTitleOrArtist(expectedArtist)
        val candArtist = normalizeTitleOrArtist(candidateArtist)
        if (expArtist.isNotBlank() && expArtist != "unknown artist" && expArtist != "youtube music") {
            if (candArtist.isBlank()) return false
            val expFirst = expArtist.split(",", "&", " and ").firstOrNull()?.trim().orEmpty()
            val candFirst = candArtist.split(",", "&", " and ").firstOrNull()?.trim().orEmpty()
            val artistMatches = candArtist == expArtist ||
                candArtist.contains(expArtist) ||
                expArtist.contains(candArtist) ||
                (expFirst.length >= 3 && (candArtist.contains(expFirst) || expArtist.contains(candFirst)))
            if (!artistMatches) return false
        }

        if (expectedDurationMs > 15_000L && candidateDurationMs > 15_000L) {
            val delta = kotlin.math.abs(expectedDurationMs - candidateDurationMs)
            if (delta > 15_000L) return false
        }
        return true
    }
}
