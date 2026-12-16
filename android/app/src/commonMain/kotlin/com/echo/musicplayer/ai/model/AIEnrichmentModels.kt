package com.echo.musicplayer.ai.model

import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import com.echo.musicplayer.model.Track

/**
 * Categorized metadata issues detected in the user's local music library.
 */
enum class EnrichmentIssueType(val label: String, val severity: String) {
    MISSING_TITLE("Missing Song Title", "HIGH"),
    MISSING_ARTIST("Unknown Artist", "HIGH"),
    MISSING_ALBUM("Unknown Album", "MEDIUM"),
    MISSING_ARTWORK("Missing Artwork", "HIGH"),
    MISSING_YEAR("Missing Release Year", "LOW"),
    MISSING_GENRE("Missing Genre", "LOW"),
    MISSING_TRACK_NUMBER("Missing Track #", "LOW"),
    SUSPICIOUS_FILENAME("Filename Used as Title", "MEDIUM"),
    LOW_CONFIDENCE_TAGS("Incomplete ID3 Tags", "MEDIUM"),
    MISSING_LYRICS("Missing Lyrics", "MEDIUM"),
    INCOMPLETE_LYRICS("Incomplete Lyrics", "LOW"),
    UNCERTAIN_ARTWORK("Uncertain Artwork Match", "MEDIUM"),
    PROVIDER_FAILED("Provider Lookup Failed", "MEDIUM")
}

/**
 * Status of an AI metadata suggestion.
 */
enum class SuggestionStatus {
    PENDING,
    APPROVED,
    REJECTED
}

/**
 * Candidate metadata returned by AI matching or metadata providers.
 */
data class CandidateMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val genre: String,
    val trackNumber: Int,
    val artworkUrl: String = "",
    val artworkType: String = "",
    val durationSeconds: Int = 0,
    val confidence: Float = 0.95f,
    val providerSource: String = "Echo AI Engine",
    val releaseMbid: String = "",
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val lyricsCompleteness: LyricsCompleteness = LyricsCompleteness.COMPLETE,
    val lyricsStatusText: String = "",
    val attemptedProviders: List<ProviderAttempt> = emptyList()
)

/**
 * Record of an attempted provider retrieval for audit, retry, and failure management.
 */
data class ProviderAttempt(
    val providerId: String,
    val providerName: String,
    val attemptType: String, // "ARTWORK" or "LYRICS"
    val timestamp: Long,
    val success: Boolean,
    val failureReason: String = ""
)

/**
 * Detailed unresolved song entry for user review and targeted retry.
 */
data class UnresolvedTrackRecord(
    val track: Track,
    val missingArtwork: Boolean = false,
    val missingLyrics: Boolean = false,
    val incompleteLyrics: Boolean = false,
    val uncertainArtwork: Boolean = false,
    val providerFailed: Boolean = false,
    val attemptedProviders: List<ProviderAttempt> = emptyList(),
    val failureReason: String = ""
)

/**
 * Suggestion presented to the user for explicit review and approval.
 */
data class MetadataSuggestion(
    val id: String,
    val originalTrack: Track,
    val candidate: CandidateMetadata,
    val detectedIssues: List<EnrichmentIssueType>,
    val confidenceScore: Float,
    val matchSource: String,
    val status: SuggestionStatus = SuggestionStatus.PENDING,
    val explanation: String = "",
    val attemptedProviders: List<ProviderAttempt> = emptyList()
)

/**
 * Enriched biography and contextual information for artists.
 */
data class ArtistBioInfo(
    val artistName: String,
    val bio: String,
    val origin: String,
    val genres: List<String>,
    val activeYears: String,
    val relatedArtists: List<String>,
    val imageUrl: String = "",
    val isEnriched: Boolean = true
)

/**
 * Library health and analysis summary metrics.
 */
data class AIAnalysisSummary(
    val totalTracks: Int = 0,
    val tracksWithIssues: Int = 0,
    val missingArtworkCount: Int = 0,
    val missingMetadataCount: Int = 0,
    val incompleteArtistCount: Int = 0,
    val missingLyricsCount: Int = 0,
    val incompleteLyricsCount: Int = 0,
    val uncertainMatchesCount: Int = 0,
    val failedProvidersCount: Int = 0,
    val suggestionsApprovedCount: Int = 0,
    val suggestionsPendingCount: Int = 0,
    val lyricsRetrievedCount: Int = 0,
    val healthScorePercent: Int = 100
)

/**
 * Reactive processing state of the AI Music Helper.
 */
sealed class AIEnrichmentStatus {
    object Idle : AIEnrichmentStatus()
    data class Analyzing(val progress: Float, val currentItemName: String) : AIEnrichmentStatus()
    data class Enriching(val progress: Float, val currentItemName: String, val provider: String) : AIEnrichmentStatus()
    data class Completed(val summary: AIAnalysisSummary) : AIEnrichmentStatus()
    object Paused : AIEnrichmentStatus()
    data class Error(val message: String) : AIEnrichmentStatus()
}

/**
 * Live execution state of the batch downloaders on the AI page.
 */
sealed class DownloaderStatus {
    object Idle : DownloaderStatus()
    data class Downloading(
        val currentItem: String,
        val currentIndex: Int,
        val totalCount: Int,
        val successCount: Int,
        val failedCount: Int,
        val message: String = ""
    ) : DownloaderStatus() {
        val progress: Float
            get() = if (totalCount > 0) currentIndex.toFloat() / totalCount.toFloat() else 0f
    }
    data class Completed(
        val totalCount: Int,
        val successCount: Int,
        val failedCount: Int,
        val message: String
    ) : DownloaderStatus()
    data class Error(val message: String) : DownloaderStatus()
}

/**
 * Recorded entry in the AI "What Changed" audit log (resolved names & applied covers).
 */
data class WhatChangedEntry(
    val id: String,
    val category: String, // "COVER", "MONOGRAM", or "NAME"
    val trackTitle: String,
    val artistName: String = "",
    val coverUri: String = "",
    val beforeText: String,
    val afterText: String,
    val source: String,
    val timestampMs: Long
)
