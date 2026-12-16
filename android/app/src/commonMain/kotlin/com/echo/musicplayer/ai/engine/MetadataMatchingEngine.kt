package com.echo.musicplayer.ai.engine

import com.echo.musicplayer.ai.model.CandidateMetadata
import com.echo.musicplayer.ai.model.EnrichmentIssueType
import com.echo.musicplayer.model.Track
import kotlin.math.abs

/**
 * Metadata matching and issue detection engine.
 * Full Unicode, multilingual (Japanese, Hindi, Arabic, Chinese, etc.),
 * multi-artist, remix, and tolerance-aware matching.
 */
class MetadataMatchingEngine {

    fun identifyIssues(track: Track): List<EnrichmentIssueType> {
        val issues = mutableListOf<EnrichmentIssueType>()

        if (track.title.isBlank() || track.title.equals("Unknown Track", ignoreCase = true) || track.title.equals("Unknown", ignoreCase = true)) {
            issues.add(EnrichmentIssueType.MISSING_TITLE)
        } else if (track.title.contains(".mp3", ignoreCase = true) ||
            track.title.contains(".flac", ignoreCase = true) ||
            track.title.contains(".wav", ignoreCase = true) ||
            track.title.contains("_")
        ) {
            issues.add(EnrichmentIssueType.SUSPICIOUS_FILENAME)
        }

        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", ignoreCase = true) || track.artist.equals("Unknown", ignoreCase = true)) {
            issues.add(EnrichmentIssueType.MISSING_ARTIST)
        }

        if (track.album.isBlank() || track.album.equals("Unknown Album", ignoreCase = true) || track.album.equals("Unknown", ignoreCase = true)) {
            issues.add(EnrichmentIssueType.MISSING_ALBUM)
        }

        if (track.artworkType.isBlank() && track.artworkUri.isBlank()) {
            issues.add(EnrichmentIssueType.MISSING_ARTWORK)
        }

        if (track.year <= 0) {
            issues.add(EnrichmentIssueType.MISSING_YEAR)
        }

        if (track.trackNumber <= 0) {
            issues.add(EnrichmentIssueType.MISSING_TRACK_NUMBER)
        }

        return issues
    }

    fun calculateConfidence(original: Track, candidate: CandidateMetadata): Float {
        // 1. Title Similarity (Weight: 40) - compares title variants
        val origTitleVariants = extractTitleVariants(original.title)
        val candTitleVariants = extractTitleVariants(candidate.title)
        var maxTitleSim = 0.0f
        for (ot in origTitleVariants) {
            for (ct in candTitleVariants) {
                val sim = stringSimilarity(cleanForComparison(ot), cleanForComparison(ct))
                if (sim > maxTitleSim) maxTitleSim = sim
            }
        }
        if (maxTitleSim < 0.25f) return 0.0f // Title must match

        // 2. Artist Similarity (Weight: 35) - compares multi-artist splits
        val origArtists = splitArtists(original.artist)
        val candArtists = splitArtists(candidate.artist)
        var maxArtistSim = 0.0f
        if (original.artist.isNotBlank() && !original.artist.equals("Unknown Artist", ignoreCase = true)) {
            for (oa in origArtists) {
                for (ca in candArtists) {
                    val sim = stringSimilarity(cleanForComparison(oa), cleanForComparison(ca))
                    if (sim > maxArtistSim) maxArtistSim = sim
                }
            }
            if (maxArtistSim < 0.25f) return 0.0f // Artist must match
        } else {
            maxArtistSim = 0.5f // Neutral if original artist is completely missing
        }

        // 3. Album Similarity (Weight: 15)
        var albumSim = 0.5f
        if (original.album.isNotBlank() && !original.album.equals("Unknown Album", ignoreCase = true)) {
            albumSim = stringSimilarity(cleanForComparison(original.album), cleanForComparison(candidate.album))
        }

        // 4. Track Duration Check (Weight: 10)
        var durationSim = 0.5f
        if (original.durationSeconds > 0 && candidate.durationSeconds > 0) {
            val diff = abs(original.durationSeconds - candidate.durationSeconds)
            durationSim = when {
                diff <= 3 -> 1.0f
                diff <= 6 -> 0.85f
                diff <= 12 -> 0.60f
                diff <= 25 -> 0.35f
                else -> 0.10f
            }
        }

        val totalScore = (maxTitleSim * 0.40f) + (maxArtistSim * 0.35f) + (albumSim * 0.15f) + (durationSim * 0.10f)
        return totalScore.coerceIn(0.0f, 1.0f)
    }

    fun extractTitleVariants(raw: String): List<String> {
        val list = mutableListOf<String>()
        val trimmed = raw.trim()
        if (trimmed.isNotEmpty()) list.add(trimmed)

        // Without parentheses or brackets: e.g. "Hana (花)" -> "Hana"
        val withoutParen = trimmed.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").trim()
        if (withoutParen.isNotEmpty() && !list.contains(withoutParen)) {
            list.add(withoutParen)
        }

        // Extract inside parentheses: e.g. "Hana (花)" -> "花"
        val parenMatch = Regex("""[\(\[](.*?)[\)\]]""").find(trimmed)
        if (parenMatch != null) {
            val inside = parenMatch.groupValues[1].trim()
            if (inside.isNotEmpty() && !list.contains(inside)) {
                list.add(inside)
            }
        }

        // Strip file extensions and delimiters
        val stripped = trimmed
            .replace(".mp3", "", ignoreCase = true)
            .replace(".flac", "", ignoreCase = true)
            .replace(".wav", "", ignoreCase = true)
            .replace(".m4a", "", ignoreCase = true)
            .replace("_", " ")
            .trim()
        if (stripped.isNotEmpty() && !list.contains(stripped)) {
            list.add(stripped)
        }

        return list
    }

    fun splitArtists(artist: String): List<String> {
        val list = mutableListOf<String>()
        val trimmed = artist.trim()
        if (trimmed.isNotEmpty()) list.add(trimmed)

        val parts = trimmed.split(Regex("""\s*(?:ft\.|feat\.|&|,|/|with)\s*""", RegexOption.IGNORE_CASE))
        for (p in parts) {
            val pt = p.trim()
            if (pt.isNotEmpty() && !list.contains(pt)) {
                list.add(pt)
            }
        }
        return list
    }

    private fun cleanForComparison(str: String): String {
        return str.lowercase()
            .replace(".mp3", "")
            .replace(".flac", "")
            .replace(".wav", "")
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ") // Preserves Unicode letters & digits across all scripts!
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun stringSimilarity(s1: String, s2: String): Float {
        if (s1 == s2) return 1.0f
        if (s1.isEmpty() || s2.isEmpty()) return 0.0f
        if (s1.contains(s2) || s2.contains(s1)) return 0.90f

        val longer = if (s1.length > s2.length) s1 else s2
        val shorter = if (s1.length > s2.length) s2 else s1
        val maxLen = longer.length.toFloat()
        if (maxLen == 0f) return 1.0f

        val distance = levenshteinDistance(longer, shorter)
        return (maxLen - distance) / maxLen
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,       // deletion
                    dp[i][j - 1] + 1,       // insertion
                    dp[i - 1][j - 1] + cost // substitution
                )
            }
        }
        return dp[s1.length][s2.length]
    }
}
