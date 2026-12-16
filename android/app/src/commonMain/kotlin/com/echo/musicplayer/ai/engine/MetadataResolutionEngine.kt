package com.echo.musicplayer.ai.engine

import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.ai.provider.urlEncodeParam
import com.echo.musicplayer.ai.util.MiniJson
import com.echo.musicplayer.model.Track

data class ResolvedTrackMetadata(
    val trackId: String,
    val originalTitle: String,
    val resolvedTitle: String,
    val originalArtist: String,
    val resolvedArtist: String,
    val isModified: Boolean,
    val versionModifier: String = "",
    val networkLookupSucceeded: Boolean = true
)

/**
 * Stage A: Metadata Resolution & Track Name Cleaner Engine.
 *
 * Responsibilities:
 * 1. Reads library tracks (and untouched original tags / filenames when healing prior renames).
 * 2. Detects balanced version/style modifiers ONLY when genuinely present in the track or filename
 *    ("Ultra Slowed", "Super Slowed + Reverb", "Slowed + Reverb", "Sped Up", "Remix", etc.)
 *    without ever injecting or overwriting unrelated titles with "slowed".
 * 3. Resolves <unknown> / blank artists from filename delimiters, trailing parenthetical credits,
 *    or online catalog lookups (Apple iTunes + MusicBrainz fallback with offline resilience).
 * 4. Preserves multilingual scripts (Japanese, Hindi, Tamil, Telugu, Arabic, Russian, Korean, etc.).
 */
object MetadataResolutionEngine {

    // Balanced bracketed modifiers e.g. "(Super Slowed + Reverb)", "[Ultra Slowed]", "(Sped Up)"
    private val bracketedModifierRegex = Regex(
        """(?i)(?:[-–—]\s*)?[\(\[]\s*([^()\[\]]*?\b(?:ultra\s+slowed|over\s+slowed|super\s+slowed|slowed\s*(?:\+|and|&)?\s*reverb(?:ed)?|slowed\s+down|slowed|slow\s*(?:\+|and|&)\s*reverb(?:ed)?|reverbed|reverb|sped\s*up|speed\s*up|nightcore|remix|acoustic|instrumental|live|vip)\b[^()\[\]]*?)\s*[\)\]]"""
    )

    // Trailing or hyphen-separated unbracketed modifiers ONLY (never matches inside parentheses)
    private val standaloneModifierRegex = Regex(
        """(?i)\b(ultra\s+slowed(?:\s*(?:\+|and|&)\s*reverb(?:ed)?)?|over\s+slowed(?:\s*(?:\+|and|&)\s*reverb(?:ed)?)?|super\s+slowed(?:\s*(?:\+|and|&)\s*reverb(?:ed)?)?|slowed\s*(?:\+|and|&)\s*reverb(?:ed)?|slow\s*(?:\+|and|&)\s*reverb(?:ed)?|slowed\s+down|slowed|reverbed|reverb|sped\s*up|speed\s*up|nightcore)\b"""
    )

    private val pureModifierSet = setOf(
        "slowed", "slow", "super slowed", "ultra slowed", "over slowed",
        "slowed reverb", "slowed + reverb", "slowed and reverb", "slowed and reverbed",
        "slowed & reverb", "slowed down", "slow reverb", "slow + reverb",
        "reverb", "reverbed", "sped up", "speed up", "remix", "nightcore",
        "acoustic", "instrumental", "live", "vip", "edit", "version",
        "down", "part", "audio", "unknown", "unknown track"
    )

    private data class OnlineLookupOutcome(
        val title: String?,
        val artist: String?,
        val networkSucceeded: Boolean
    )

    fun isUnknownArtist(artist: String): Boolean {
        val trimmed = artist.trim().lowercase()
        return trimmed.isEmpty() ||
                trimmed == "<unknown>" ||
                trimmed == "unknown artist" ||
                trimmed == "unknown" ||
                trimmed == "?" ||
                trimmed == "null" ||
                trimmed == "various artists"
    }

    fun isPureModifierOrInvalidTitle(candidate: String): Boolean {
        val core = candidate
            .replace(Regex("""[\(\)\[\]{}\-_—–.,!?:;+'"`~]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase()
        if (core.isEmpty()) return true
        if (core in pureModifierSet) return true
        // Reject combinations made exclusively of modifier keywords (e.g., "ultra slowed + reverb")
        val tokens = core.split(" ").filter { it.isNotBlank() }
        val modifierWords = setOf(
            "slowed", "slow", "super", "ultra", "over", "reverb", "reverbed",
            "sped", "speed", "up", "down", "and", "remix", "version", "part",
            "edit", "best", "vip", "instrumental", "acoustic", "live", "nightcore"
        )
        return tokens.isNotEmpty() && tokens.all { it in modifierWords }
    }

    /**
     * Resolves and cleans a single track's title and artist name.
     * Optional originalTitleOverride/originalArtistOverride recover true tags if a prior
     * resolution run produced corrupted overrides.
     */
    suspend fun resolveTrack(
        track: Track,
        originalTitleOverride: String? = null,
        originalArtistOverride: String? = null
    ): ResolvedTrackMetadata {
        val currentTitle = track.title.trim()
        val currentArtist = track.artist.trim()
        val rawTitle = originalTitleOverride?.trim()?.takeIf { it.isNotBlank() } ?: currentTitle
        val rawArtist = originalArtistOverride?.trim()?.takeIf { it.isNotBlank() } ?: currentArtist
        val rawFileName = track.filePath
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .trim()

        // Prefer uncorrupted filename/original tag when current title looks truncated or modifier-only
        val filenameCleanPreview = cleanNoiseFromTitle(rawFileName, "")
        val currentLooksCorrupted = isPureModifierOrInvalidTitle(currentTitle) ||
                currentTitle.contains("Down)", ignoreCase = true) ||
                (filenameCleanPreview.length > currentTitle.length + 10 && rawFileName.isNotBlank())

        val sourceTitle = when {
            rawTitle.isEmpty() || rawTitle.equals("Unknown Track", ignoreCase = true) || isPureModifierOrInvalidTitle(rawTitle) ->
                rawFileName.ifEmpty { rawTitle }
            currentLooksCorrupted && rawFileName.isNotBlank() -> rawFileName
            else -> rawTitle
        }

        // Normalize triple/double underscores in downloaded filenames before delimiter parsing
        val normalizedSource = normalizeFilenameDelimiters(sourceTitle)
        val normalizedFileName = normalizeFilenameDelimiters(rawFileName)

        // 1. Extract genuine version/style modifier from the track's actual title or filename
        val versionModifier = extractVersionModifier(normalizedSource).ifEmpty {
            extractVersionModifier(normalizedFileName)
        }

        // 2. Separate artist & title cleanly ONLY when appropriate
        var candidateArtist = rawArtist
        var candidateTitle = normalizedSource
        val needsArtistResolution = isUnknownArtist(rawArtist)

        // Strip trailing parenthetical artist tag when filename uses "Song Name (Artist Name)" convention
        val trailingArtistMatch = Regex("""^(.*?)\s*\(([^()]+)\)\s*$""").find(candidateTitle)
        if (trailingArtistMatch != null) {
            val left = trailingArtistMatch.groupValues[1].trim()
            val insideParen = trailingArtistMatch.groupValues[2].trim()
            val insideIsModifier = isPureModifierOrInvalidTitle(insideParen) || extractVersionModifier("($insideParen)").isNotBlank()
            val insideIsJunk = insideParen.matches(Regex("""^\d{2,4}k(?:bps)?$""", RegexOption.IGNORE_CASE)) ||
                    insideParen.contains("official", ignoreCase = true) ||
                    insideParen.contains("video", ignoreCase = true) ||
                    insideParen.contains("audio", ignoreCase = true) ||
                    insideParen.equals("Background Score", ignoreCase = true)

            if (!insideIsModifier && !insideIsJunk && left.isNotBlank()) {
                if (needsArtistResolution) {
                    candidateArtist = insideParen
                    candidateTitle = left
                } else if (artistsRoughlyMatch(insideParen, rawArtist)) {
                    candidateTitle = left
                }
            }
        }

        // Split on top-level " - " ONLY outside parentheses/brackets
        val topLevelParts = splitTopLevelDelimited(candidateTitle)
        if (topLevelParts.size >= 2) {
            val cleanedParts = topLevelParts.map { cleanDelimitedSegment(it) }.filter { it.isNotBlank() }
            if (cleanedParts.size >= 2) {
                val p0 = cleanedParts.first()
                val rest = cleanedParts.drop(1).joinToString(" - ")
                val p0Core = cleanNoiseFromTitle(p0, "")
                val pLast = cleanedParts.last()
                val pLastCore = cleanNoiseFromTitle(pLast, "")

                if (needsArtistResolution) {
                    when {
                        isPureModifierOrInvalidTitle(rest) && !isPureModifierOrInvalidTitle(p0Core) -> {
                            // e.g., "Bero 02 - Slowed": p0 is the song title; artist stays unknown for online lookup
                            candidateTitle = p0
                        }
                        isPureModifierOrInvalidTitle(p0) && !isPureModifierOrInvalidTitle(pLastCore) -> {
                            candidateTitle = rest
                        }
                        else -> {
                            // Standard "Artist - Title" filename format
                            candidateArtist = p0
                            candidateTitle = rest
                        }
                    }
                } else {
                    // Artist is ALREADY known: only strip segment that actually matches known artist or pure modifier!
                    when {
                        artistsRoughlyMatch(p0, candidateArtist) && !isPureModifierOrInvalidTitle(rest) -> {
                            candidateTitle = rest
                        }
                        artistsRoughlyMatch(pLast, candidateArtist) && cleanedParts.size >= 2 -> {
                            candidateTitle = cleanedParts.dropLast(1).joinToString(" - ")
                        }
                        isPureModifierOrInvalidTitle(pLast) -> {
                            candidateTitle = cleanedParts.dropLast(1).joinToString(" - ")
                        }
                        cleanedParts.size >= 3 && artistsRoughlyMatch(pLast, candidateArtist) -> {
                            candidateTitle = cleanedParts.dropLast(1).joinToString(" - ")
                        }
                        // Otherwise keep compound song title intact (e.g., "MTG - VINGANÇA", "The Automotivo Infernal 1.0 - Purple")
                    }
                }
            }
        }

        // 3. Clean noise tags (bitrates, YT video IDs, rip tags, download "(1)") while keeping balanced structure
        var cleanedTitle = cleanNoiseFromTitle(candidateTitle, versionModifier)
        if (isPureModifierOrInvalidTitle(cleanedTitle)) {
            cleanedTitle = cleanNoiseFromTitle(normalizedSource, versionModifier)
        }
        if (isPureModifierOrInvalidTitle(cleanedTitle) && normalizedFileName.isNotBlank()) {
            cleanedTitle = cleanNoiseFromTitle(normalizedFileName, versionModifier)
        }
        // Final fallback: never end up empty or modifier-only
        if (isPureModifierOrInvalidTitle(cleanedTitle)) {
            val safeFallback = sourceTitle
                .replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg|aac|opus)$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""[\(\[]\s*\d{2,3}k(?:bps)?\s*[\)\]]""", RegexOption.IGNORE_CASE), "")
                .replace("_", " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            cleanedTitle = safeFallback
        }

        var cleanedArtist = cleanNoiseFromArtist(candidateArtist)
        // Guard: never let artist accidentally become identical to the title when artist was unknown
        if (needsArtistResolution && cleanedArtist.equals(cleanedTitle, ignoreCase = true)) {
            cleanedArtist = ""
        }

        // 4. Online lookup for canonical song title & artist (Apple iTunes + MusicBrainz fallback)
        val lookupOutcome = lookupOfficialTrack(
            cleanTitle = cleanedTitle,
            cleanArtist = cleanedArtist,
            hasLocalModifier = versionModifier.isNotBlank()
        )

        val finalTitle: String
        val finalArtist: String

        if (!lookupOutcome.title.isNullOrBlank()) {
            val verifiedBaseTitle = lookupOutcome.title
            finalTitle = if (versionModifier.isNotBlank() &&
                !titleAlreadyHasModifier(verifiedBaseTitle, versionModifier)
            ) {
                formatWithModifier(verifiedBaseTitle, versionModifier)
            } else {
                verifiedBaseTitle
            }

            finalArtist = when {
                needsArtistResolution && !lookupOutcome.artist.isNullOrBlank() && !isUnknownArtist(lookupOutcome.artist) ->
                    lookupOutcome.artist
                cleanedArtist.isNotBlank() && !isUnknownArtist(cleanedArtist) ->
                    cleanedArtist
                !lookupOutcome.artist.isNullOrBlank() && !isUnknownArtist(lookupOutcome.artist) ->
                    lookupOutcome.artist
                else -> rawArtist
            }
        } else {
            // Offline / local heuristic clean title preserving non-Latin scripts and exact casing balance
            val formattedBase = toCleanTitleCase(cleanedTitle)
            val safeBase = if (!isPureModifierOrInvalidTitle(formattedBase)) {
                formattedBase
            } else {
                val safeOrig = currentTitle.ifBlank { rawTitle }
                if (!isPureModifierOrInvalidTitle(safeOrig)) safeOrig else cleanedTitle
            }

            finalTitle = if (versionModifier.isNotBlank() &&
                !isPureModifierOrInvalidTitle(safeBase) &&
                !titleAlreadyHasModifier(safeBase, versionModifier)
            ) {
                formatWithModifier(safeBase, versionModifier)
            } else {
                safeBase
            }

            finalArtist = when {
                !needsArtistResolution -> if (cleanedArtist.isNotBlank()) cleanedArtist else rawArtist
                cleanedArtist.isNotBlank() && !isUnknownArtist(cleanedArtist) -> toCleanTitleCase(cleanedArtist)
                else -> rawArtist
            }
        }

        val resolvedTitleSafe = if (!isPureModifierOrInvalidTitle(finalTitle) && finalTitle.isNotBlank()) {
            finalTitle
        } else if (!isPureModifierOrInvalidTitle(currentTitle) && currentTitle.isNotBlank()) {
            currentTitle
        } else {
            rawTitle
        }

        val resolvedArtistSafe = if (finalArtist.isNotBlank() && !isUnknownArtist(finalArtist)) {
            finalArtist
        } else {
            currentArtist.ifBlank { rawArtist }
        }

        val isModified = (resolvedTitleSafe != currentTitle && resolvedTitleSafe.isNotBlank()) ||
                (resolvedArtistSafe != currentArtist && resolvedArtistSafe.isNotBlank())

        return ResolvedTrackMetadata(
            trackId = track.id,
            originalTitle = rawTitle,
            resolvedTitle = resolvedTitleSafe,
            originalArtist = rawArtist,
            resolvedArtist = resolvedArtistSafe,
            isModified = isModified,
            versionModifier = versionModifier,
            networkLookupSucceeded = lookupOutcome.networkSucceeded
        )
    }

    private fun normalizeFilenameDelimiters(input: String): String {
        if (input.isBlank()) return input
        return input
            .replace("___", " - ")
            .replace("__", " ")
            .replace("_-_", " - ")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Splits text on top-level delimiters (" - ", " — ", " – ", " -- ") ONLY when outside
     * parentheses and square brackets, preventing destruction of titles like
     * "New Jeans (Jersey Club - Slowed Down)".
     */
    private fun splitTopLevelDelimited(text: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var i = 0
        var lastSplit = 0
        while (i < text.length) {
            when (val ch = text[i]) {
                '(', '[' -> depth++
                ')', ']' -> if (depth > 0) depth--
                else -> if (depth == 0) {
                    val remaining = text.substring(i)
                    val delimLen = when {
                        remaining.startsWith(" - ") -> 3
                        remaining.startsWith(" — ") -> 3
                        remaining.startsWith(" – ") -> 3
                        remaining.startsWith(" -- ") -> 4
                        else -> 0
                    }
                    if (delimLen > 0) {
                        result.add(text.substring(lastSplit, i))
                        i += delimLen
                        lastSplit = i
                        continue
                    }
                }
            }
            i++
        }
        result.add(text.substring(lastSplit))
        return result
    }

    private fun artistsRoughlyMatch(a: String, b: String): Boolean {
        val normA = a.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
        val normB = b.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        // Split multi-artist credits on comma, &, ft., feat.
        val tokensA = a.split(Regex("""[,&•/]|\b(?:ft\.?|feat\.?|x)\b""", RegexOption.IGNORE_CASE))
            .map { it.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "") }
            .filter { it.length >= 2 }
        val tokensB = b.split(Regex("""[,&•/]|\b(?:ft\.?|feat\.?|x)\b""", RegexOption.IGNORE_CASE))
            .map { it.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "") }
            .filter { it.length >= 2 }
        return tokensA.any { ta -> tokensB.any { tb -> ta == tb || (ta.length >= 4 && tb.length >= 4 && (ta.contains(tb) || tb.contains(ta))) } }
    }

    private fun titleAlreadyHasModifier(baseTitle: String, formattedModifier: String): Boolean {
        val modWords = formattedModifier
            .replace(Regex("""[()\[\]+&]"""), " ")
            .split(" ")
            .map { it.trim().lowercase() }
            .filter { it.length >= 3 && it != "and" }
        val lowerTitle = baseTitle.lowercase()
        return modWords.isNotEmpty() && modWords.all { lowerTitle.contains(it) }
    }

    /**
     * Extracts genuine version/style modifiers while preserving Super/Ultra/Slowed + Reverb nuances.
     */
    fun extractVersionModifier(text: String): String {
        val rawMatch = bracketedModifierRegex.find(text)?.groupValues?.getOrNull(1)
            ?: findTopLevelModifier(text)
            ?: return ""

        val cleaned = rawMatch.trim().replace(Regex("""^[-–—\s\(\[]+|[\)\]]+$"""), "").trim()
        if (cleaned.isEmpty()) return ""

        val hasReverb = cleaned.contains("reverb", ignoreCase = true)
        return when {
            cleaned.contains("over slowed", ignoreCase = true) ->
                if (hasReverb) "(Over Slowed + Reverb)" else "(Over Slowed)"
            cleaned.contains("ultra slowed", ignoreCase = true) ->
                if (hasReverb) "(Ultra Slowed + Reverb)" else "(Ultra Slowed)"
            cleaned.contains("super slowed", ignoreCase = true) ->
                if (hasReverb) "(Super Slowed + Reverb)" else "(Super Slowed)"
            cleaned.contains("slowed down", ignoreCase = true) ->
                if (hasReverb) "(Slowed Down + Reverb)" else "(Slowed Down)"
            cleaned.contains("slowed", ignoreCase = true) ->
                if (hasReverb) "(Slowed + Reverb)" else "(Slowed)"
            cleaned.contains("slow", ignoreCase = true) && hasReverb ->
                "(Slow + Reverb)"
            cleaned.contains("reverb", ignoreCase = true) -> "(Reverb)"
            cleaned.contains("sped up", ignoreCase = true) || cleaned.contains("speed up", ignoreCase = true) -> "(Sped Up)"
            cleaned.contains("nightcore", ignoreCase = true) -> "(Nightcore)"
            cleaned.contains("remix", ignoreCase = true) -> {
                if (cleaned.length > 5 && cleaned.length <= 28) "(${toCleanTitleCase(cleaned)})" else "(Remix)"
            }
            cleaned.contains("acoustic", ignoreCase = true) -> "(Acoustic)"
            cleaned.contains("instrumental", ignoreCase = true) -> "(Instrumental)"
            cleaned.contains("live", ignoreCase = true) -> "(Live)"
            cleaned.contains("vip", ignoreCase = true) -> "(VIP)"
            else -> ""
        }
    }

    private fun findTopLevelModifier(text: String): String? {
        // Check outside parentheses only so mixed text inside (...) doesn't get sliced halfway
        val strippedParens = text.replace(Regex("""[\(\[][^()\[\]]*[\)\]]"""), " ")
        return standaloneModifierRegex.find(strippedParens)?.value
    }

    private fun cleanDelimitedSegment(segment: String): String {
        return segment
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    /**
     * Cleans noise such as bitrates, file extensions, YouTube IDs, rip tags, and duplicate suffixes,
     * while preserving valid track words and never slicing unbalanced parentheses.
     */
    fun cleanNoiseFromTitle(title: String, preservedModifier: String): String {
        var s = normalizeFilenameDelimiters(title)

        // 1. Remove audio extensions
        s = s.replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg|aac|opus)\b""", RegexOption.IGNORE_CASE), "")

        // 2. Remove YouTube 11-char video ID tags like [8of5w7RgcTc] or [htXY770KDdk]
        s = s.replace(Regex("""\s*\[[A-Za-z0-9_-]{11}\]\s*$"""), "")

        // 3. Remove bitrate tags e.g. (128k), [256k], (320k), 128kbps
        s = s.replace(Regex("""[\(\[]\s*\d{2,3}k(?:bps)?\b[^()\[\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""\b\d{2,3}k(?:bps)?\b""", RegexOption.IGNORE_CASE), "")

        // 4. Remove duplicate download suffixes: e.g. " (1)", " [2]"
        s = s.replace(Regex("""\s*[\(\[]\d+[\)\]]"""), "")

        // 5. Remove rip/video/producer clutter tags
        s = s.replace(
            Regex("""[\(\[]\s*(?:clipe\s+oficial|official\s+music\s+video|official\s+video|official\s+audio|music\s+video|video\s+clip|lyric\s+video|8d\s+audio|lyrics?|audio|hd|hq|4k|mv|visualizer|full\s+song|video,?\s*[^)\]]*)\s*[\)\]]""", RegexOption.IGNORE_CASE),
            ""
        )
        s = s.replace(Regex("""\bProd\.\s*@\S+""", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""\b(?:8D_SONG___|8D\s+SONG\s*-\s*|8D\s*-\s*)""", RegexOption.IGNORE_CASE), "")

        // 6. Remove WhatsApp audio prefixes
        s = s.replace(Regex("""^AUD-\d+-WA\d+""", RegexOption.IGNORE_CASE), "")

        // 7. Remove whole balanced version-modifier parentheses first, then trailing unbracketed modifiers
        s = s.replace(bracketedModifierRegex, "")
        s = s.replace(Regex("""\s*[-–—]?\s*${standaloneModifierRegex.pattern}\s*$""", RegexOption.IGNORE_CASE), "")

        // 8. Remove emojis & clean spacing while keeping multilingual letters intact
        s = s.replace(Regex("""[\p{So}\p{Cn}]"""), "")
        s = s.replace(Regex("""\s+"""), " ")
        s = s.trim().trim('-', '–', '—', '_', ',', '.')

        // Strip trailing unmatched empty parens if any remained
        if (s.endsWith("()")) s = s.removeSuffix("()").trim()

        return s
    }

    fun cleanNoiseFromArtist(artist: String): String {
        if (isUnknownArtist(artist)) return ""

        var a = normalizeFilenameDelimiters(artist)
            .replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg|aac|opus)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[\(\[]\s*\d{2,3}k(?:bps)?\b[^()\[\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^Video,\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[\p{So}\p{Cn}]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        a = a.replace(Regex("""\s+e\s+""", RegexOption.IGNORE_CASE), " & ")
        return a
    }

    /**
     * Catalog lookup using Apple iTunes Search API + MusicBrainz fallback.
     * Strips modifiers from candidate titles, rejects modifier mismatches, and uses strict similarity
     * so normal songs are never renamed to "slowed" or mismatched tracks.
     */
    private suspend fun lookupOfficialTrack(
        cleanTitle: String,
        cleanArtist: String,
        hasLocalModifier: Boolean
    ): OnlineLookupOutcome {
        if (cleanTitle.isBlank() || isPureModifierOrInvalidTitle(cleanTitle)) {
            return OnlineLookupOutcome(null, null, true)
        }

        // 1. Apple iTunes Search API
        var networkOk = false
        try {
            val queryText = if (cleanArtist.isNotBlank() && !isUnknownArtist(cleanArtist)) {
                "$cleanTitle $cleanArtist"
            } else {
                cleanTitle
            }
            val encodedTerm = urlEncodeParam(queryText)
            val url = "https://itunes.apple.com/search?term=$encodedTerm&entity=song&limit=8"
            val response = PlatformHttpClient.get(url)
            if (response != null) {
                networkOk = true
                val root = MiniJson.parseObject(response)
                val results = root?.getArray("results")?.mapObjects() ?: emptyList()

                var bestMatch: Pair<String, String>? = null
                var bestScore = 0f

                for (item in results) {
                    val rawTrackName = item.getString("trackName")?.trim() ?: continue
                    val rawArtistName = item.getString("artistName")?.trim() ?: ""
                    if (rawTrackName.isBlank()) continue

                    // Reject speed/version variants from online results if local track is normal (no modifier)
                    val onlineModifier = extractVersionModifier(rawTrackName)
                    if (!hasLocalModifier && onlineModifier.isNotBlank()) continue

                    val candidateBase = cleanNoiseFromTitle(rawTrackName, "").ifBlank { rawTrackName }
                    if (isPureModifierOrInvalidTitle(candidateBase)) continue

                    val titleScore = calculateTitleConfidence(cleanTitle, candidateBase)
                    val artistScore = if (cleanArtist.isNotBlank() && !isUnknownArtist(cleanArtist)) {
                        if (artistsRoughlyMatch(cleanArtist, rawArtistName)) 1.0f
                        else calculateTitleConfidence(cleanArtist, rawArtistName)
                    } else {
                        0.75f
                    }

                    if (titleScore >= 0.78f && artistScore >= 0.60f) {
                        val combined = titleScore * 0.65f + artistScore * 0.35f
                        if (combined > bestScore) {
                            bestScore = combined
                            bestMatch = candidateBase to rawArtistName
                        }
                    }
                }

                if (bestMatch != null) {
                    return OnlineLookupOutcome(bestMatch.first, bestMatch.second, true)
                }
            }
        } catch (_: Throwable) {}

        // 2. MusicBrainz fallback when iTunes returns no confident match
        try {
            val mbQuery = buildString {
                append("recording:\"").append(cleanTitle).append("\"")
                if (cleanArtist.isNotBlank() && !isUnknownArtist(cleanArtist)) {
                    append(" AND artist:\"").append(cleanArtist).append("\"")
                }
            }
            val mbUrl = "https://musicbrainz.org/ws/2/recording/?query=${urlEncodeParam(mbQuery)}&fmt=json&limit=5"
            val mbResp = PlatformHttpClient.get(mbUrl)
            if (mbResp != null) {
                networkOk = true
                val root = MiniJson.parseObject(mbResp)
                val recordings = root?.getArray("recordings")?.mapObjects() ?: emptyList()
                for (rec in recordings) {
                    val recTitle = rec.getString("title")?.trim() ?: continue
                    val creditArr = rec.getArray("artist-credit")?.mapObjects()
                    val recArtist = creditArr?.firstOrNull()?.getString("name")?.trim() ?: ""

                    val recModifier = extractVersionModifier(recTitle)
                    if (!hasLocalModifier && recModifier.isNotBlank()) continue

                    val candidateBase = cleanNoiseFromTitle(recTitle, "").ifBlank { recTitle }
                    if (isPureModifierOrInvalidTitle(candidateBase)) continue

                    val titleScore = calculateTitleConfidence(cleanTitle, candidateBase)
                    val artistScore = if (cleanArtist.isNotBlank() && !isUnknownArtist(cleanArtist)) {
                        if (artistsRoughlyMatch(cleanArtist, recArtist)) 1.0f
                        else calculateTitleConfidence(cleanArtist, recArtist)
                    } else {
                        0.75f
                    }

                    if (titleScore >= 0.78f && artistScore >= 0.60f && recArtist.isNotBlank()) {
                        return OnlineLookupOutcome(candidateBase, recArtist, true)
                    }
                }
            }
        } catch (_: Throwable) {}

        return OnlineLookupOutcome(null, null, networkOk)
    }

    private fun calculateTitleConfidence(s1: String, s2: String): Float {
        val a = s1.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
        val b = s2.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
        if (a.length < 2 || b.length < 2) return 0f
        if (a == b) return 1.0f

        // Length-guarded containment prevents 3-char tokens (e.g. "mtg") or "slowed" from hijacking long titles
        val minLen = minOf(a.length, b.length)
        val maxLen = maxOf(a.length, b.length)
        if ((a.contains(b) || b.contains(a)) && minLen.toFloat() / maxLen.toFloat() >= 0.72f) {
            return 0.88f
        }

        // Token Jaccard similarity for slightly punctuated titles
        val words1 = s1.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 2 }.toSet()
        val words2 = s2.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 2 }.toSet()
        if (words1.isEmpty() || words2.isEmpty()) return 0f
        val overlap = words1.intersect(words2).size.toFloat()
        val union = words1.union(words2).size.toFloat()
        return if (union > 0f) overlap / union else 0f
    }

    private fun formatWithModifier(title: String, modifier: String): String {
        val trimmed = title.trim()
        val modTrimmed = modifier.trim()
        if (modTrimmed.isEmpty() || isPureModifierOrInvalidTitle(trimmed)) return trimmed
        return if (trimmed.endsWith(modTrimmed, ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed $modTrimmed"
        }
    }

    /**
     * Capitalizes words nicely while preserving special casing (like DJ, Phonk, acronyms).
     */
    fun toCleanTitleCase(text: String): String {
        if (text.isBlank()) return text
        val words = text.split(" ")
        return words.joinToString(" ") { word ->
            val w = word.trim()
            when {
                w.isEmpty() -> ""
                w.equals("dj", ignoreCase = true) -> "DJ"
                w.equals("mc", ignoreCase = true) -> "MC"
                w.equals("dvrst", ignoreCase = true) -> "DVRST"
                w.equals("kordhell", ignoreCase = true) -> "Kordhell"
                w.equals("mtg", ignoreCase = true) -> "MTG"
                w.equals("phonk", ignoreCase = true) -> "Phonk"
                w.length <= 3 && w.all { it.isUpperCase() } -> w
                w.any { it.isUpperCase() } && w.any { it.isLowerCase() } -> w
                else -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
    }
}
