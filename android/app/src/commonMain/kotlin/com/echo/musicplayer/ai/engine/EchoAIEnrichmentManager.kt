package com.echo.musicplayer.ai.engine

import com.echo.musicplayer.ai.artist.ArtistImageRetrievalEngine
import com.echo.musicplayer.ai.artwork.ArtworkRetrievalEngine
import com.echo.musicplayer.ai.cache.AIEnrichmentCache
import com.echo.musicplayer.ai.model.AIAnalysisSummary
import com.echo.musicplayer.ai.model.AIEnrichmentStatus
import com.echo.musicplayer.ai.model.ArtistBioInfo
import com.echo.musicplayer.ai.model.CandidateMetadata
import com.echo.musicplayer.ai.model.DownloaderStatus
import com.echo.musicplayer.ai.model.EnrichmentIssueType
import com.echo.musicplayer.ai.model.MetadataSuggestion
import com.echo.musicplayer.ai.model.ProviderAttempt
import com.echo.musicplayer.ai.model.SuggestionStatus
import com.echo.musicplayer.ai.model.UnresolvedTrackRecord
import com.echo.musicplayer.ai.model.WhatChangedEntry
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.ai.provider.AcoustIdProvider
import com.echo.musicplayer.ai.provider.CoverArtArchiveProvider
import com.echo.musicplayer.ai.provider.EchoCuratedAIProvider
import com.echo.musicplayer.ai.provider.LocalHeuristicProvider
import com.echo.musicplayer.ai.provider.LrclibLyricsProvider
import com.echo.musicplayer.ai.provider.MusicBrainzProvider
import com.echo.musicplayer.ai.provider.MusicMetadataProvider
import com.echo.musicplayer.ai.provider.SpotifyMetadataProvider
import com.echo.musicplayer.ai.provider.WikipediaArtistProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.lyrics.model.LrcLine
import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import com.echo.musicplayer.lyrics.model.TrackLyrics
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.MediaStoreTrackUpdate
import com.echo.musicplayer.platform.PlatformCoverFallbackGenerator
import com.echo.musicplayer.platform.PlatformMediaStoreWriter
import com.echo.musicplayer.platform.echoIoDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/**
 * Central AI Music Helper & Library Enrichment Coordinator.
 * Manages live multi-provider fallback analysis, lyrics retrieval,
 * unresolved song tracking, automatic retry, and application-wide synchronization.
 */
class EchoAIEnrichmentManager(
    private val repository: MusicRepository = MusicRepository.instance,
    private val cache: AIEnrichmentCache = AIEnrichmentCache.instance
) {
    private val scope = CoroutineScope(echoIoDispatcher + SupervisorJob())
    private var analysisJob: Job? = null
    private val repoUpdateMutex = Mutex()
    private val statsMutex = Mutex()
    private val logMutex = Mutex()
    private var lastAutoCoverSignature: String = ""

    private val matchingEngine = MetadataMatchingEngine()
    private val lrclibProvider = LrclibLyricsProvider()
    private val musicBrainzProvider = MusicBrainzProvider(lrclibProvider)
    private val wikipediaProvider = WikipediaArtistProvider()
    private val coverArtArchiveProvider = CoverArtArchiveProvider()
    private val acoustIdProvider = AcoustIdProvider()
    private val spotifyProvider = SpotifyMetadataProvider()
    private val echoCuratedProvider = EchoCuratedAIProvider()
    private val localHeuristicProvider = LocalHeuristicProvider()

    val providers: List<MusicMetadataProvider> = listOf(
        musicBrainzProvider,
        coverArtArchiveProvider,
        spotifyProvider,
        lrclibProvider,
        wikipediaProvider,
        acoustIdProvider,
        echoCuratedProvider,
        localHeuristicProvider
    )

    private val _status = MutableStateFlow<AIEnrichmentStatus>(AIEnrichmentStatus.Idle)
    val status: StateFlow<AIEnrichmentStatus> = _status.asStateFlow()

    private val _suggestions = MutableStateFlow<List<MetadataSuggestion>>(emptyList())
    val suggestions: StateFlow<List<MetadataSuggestion>> = _suggestions.asStateFlow()

    private val _summary = MutableStateFlow(AIAnalysisSummary())
    val summary: StateFlow<AIAnalysisSummary> = _summary.asStateFlow()

    private val _unresolvedRecords = MutableStateFlow<List<UnresolvedTrackRecord>>(emptyList())
    val unresolvedRecords: StateFlow<List<UnresolvedTrackRecord>> = _unresolvedRecords.asStateFlow()

    private val _isNetworkAllowed = MutableStateFlow(true)
    val isNetworkAllowed: StateFlow<Boolean> = _isNetworkAllowed.asStateFlow()

    private val _artistBios = MutableStateFlow<Map<String, ArtistBioInfo>>(emptyMap())
    val artistBios: StateFlow<Map<String, ArtistBioInfo>> = _artistBios.asStateFlow()

    // Dedicated Batch Downloaders State
    private val _metadataResolutionStatus = MutableStateFlow<DownloaderStatus>(DownloaderStatus.Idle)
    val metadataResolutionStatus: StateFlow<DownloaderStatus> = _metadataResolutionStatus.asStateFlow()

    private val _coverDownloaderStatus = MutableStateFlow<DownloaderStatus>(DownloaderStatus.Idle)
    val coverDownloaderStatus: StateFlow<DownloaderStatus> = _coverDownloaderStatus.asStateFlow()

    private val _artistDownloaderStatus = MutableStateFlow<DownloaderStatus>(DownloaderStatus.Idle)
    val artistDownloaderStatus: StateFlow<DownloaderStatus> = _artistDownloaderStatus.asStateFlow()

    private val _lyricsDownloaderStatus = MutableStateFlow<DownloaderStatus>(DownloaderStatus.Idle)
    val lyricsDownloaderStatus: StateFlow<DownloaderStatus> = _lyricsDownloaderStatus.asStateFlow()

    private val _whatChangedLog = MutableStateFlow<List<WhatChangedEntry>>(emptyList())
    val whatChangedLog: StateFlow<List<WhatChangedEntry>> = _whatChangedLog.asStateFlow()

    private var metadataResolutionJob: Job? = null
    private var coverDownloadJob: Job? = null
    private var artistDownloadJob: Job? = null
    private var lyricsDownloadJob: Job? = null

    private val KEY_WHAT_CHANGED_LOG = "echo_ai_what_changed_v1"
    private val KEY_YT_BACKFILL_V1 = "echo_yt_backfill_done_v1"

    init {
        loadPersistedWhatChangedLog()
        scope.launch {
            val allTracks = repository.tracks.value
            if (allTracks.isNotEmpty()) {
                indexArtistBios(allTracks)
                updateSummaryMetrics()
            }
        }
        // Automatically ensure full-library cover coverage in background whenever tracks settle
        scope.launch {
            repository.tracks.collectLatest { tracks ->
                if (tracks.isEmpty()) return@collectLatest
                delay(1200) // Allow initial MediaStore scan + override merge to settle
                val latestTracks = repository.tracks.value
                if (latestTracks.isEmpty()) return@collectLatest
                if (coverDownloadJob?.isActive == true) return@collectLatest

                val needsYtBackfill = PlatformStorage.getString(KEY_YT_BACKFILL_V1, "") != "1" &&
                    latestTracks.any { it.artworkType == "monogram_file" || it.artworkUri.contains("_mono") }

                val needsCoverage = needsYtBackfill || latestTracks.any { trk ->
                    ArtworkRetrievalEngine.evaluateCurrentCoverState(
                        track = trk,
                        allTracks = latestTracks,
                        trackWasRenamedInStageA = false,
                        allowMonogramRetry = false
                    ) != ArtworkRetrievalEngine.CoverState.VALID_KEEP
                }
                val sig = "${latestTracks.size}:${latestTracks.count { it.artworkUri.isBlank() || it.artworkType == "monogram" }}:$needsYtBackfill"
                if (needsCoverage && sig != lastAutoCoverSignature) {
                    lastAutoCoverSignature = sig
                    launchCoverCoverageInternal(
                        runStageA = false,
                        allowMonogramRetry = needsYtBackfill,
                        markYtBackfillDone = needsYtBackfill
                    )
                }
            }
        }
    }

    private fun loadPersistedWhatChangedLog() {
        try {
            val raw = PlatformStorage.getString(KEY_WHAT_CHANGED_LOG, "")
            if (raw.isBlank()) return
            val entries = raw.split("\n").mapNotNull { line ->
                val p = line.split("\t")
                when {
                    p.size >= 9 -> WhatChangedEntry(
                        id = p[0],
                        category = p[1],
                        trackTitle = p[2],
                        artistName = p[3],
                        coverUri = p[4],
                        beforeText = p[5],
                        afterText = p[6],
                        source = p[7],
                        timestampMs = p[8].toLongOrNull() ?: 0L
                    )
                    p.size >= 7 -> WhatChangedEntry(
                        id = p[0],
                        category = p[1],
                        trackTitle = p[2],
                        beforeText = p[3],
                        afterText = p[4],
                        source = p[5],
                        timestampMs = p[6].toLongOrNull() ?: 0L
                    )
                    else -> null
                }
            }
            _whatChangedLog.value = entries
        } catch (_: Throwable) {}
    }

    private fun recordWhatChangedBatch(newEntries: List<WhatChangedEntry>) {
        if (newEntries.isEmpty()) return
        scope.launch {
            logMutex.withLock {
                try {
                    val merged = (newEntries + _whatChangedLog.value)
                        .distinctBy { "${it.category}_${it.trackTitle}_${it.source}_${it.afterText}" }
                        .take(80)
                    _whatChangedLog.value = merged
                    fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                    val encoded = merged.joinToString("\n") { e ->
                        listOf(
                            clean(e.id),
                            clean(e.category),
                            clean(e.trackTitle),
                            clean(e.artistName),
                            clean(e.coverUri),
                            clean(e.beforeText),
                            clean(e.afterText),
                            clean(e.source),
                            e.timestampMs.toString()
                        ).joinToString("\t")
                    }
                    PlatformStorage.setString(KEY_WHAT_CHANGED_LOG, encoded)
                } catch (_: Throwable) {}
            }
        }
    }

    fun clearWhatChangedLog() {
        _whatChangedLog.value = emptyList()
        scope.launch {
            try {
                PlatformStorage.setString(KEY_WHAT_CHANGED_LOG, "")
            } catch (_: Throwable) {}
        }
    }

    fun setNetworkAllowed(allowed: Boolean) {
        _isNetworkAllowed.value = allowed
    }

    fun startAnalysis(tracks: List<Track>) {
        analysisJob?.cancel()
        analysisJob = scope.launch {
            _status.value = AIEnrichmentStatus.Analyzing(0.05f, "Scanning library tags...")
            val detectedSuggestions = mutableListOf<MetadataSuggestion>()
            val unresolvedList = mutableListOf<UnresolvedTrackRecord>()
            val lyricsRepo = LyricsRepository.instance
            val total = tracks.size.coerceAtLeast(1)

            for ((index, track) in tracks.withIndex()) {
                if (!isActive) break

                val progress = (index + 1).toFloat() / total
                _status.value = AIEnrichmentStatus.Analyzing(progress, track.title)
                delay(40) // Smooth visual indicator

                // 1. Identify issues
                val issues = matchingEngine.identifyIssues(track).toMutableList()
                val cachedLyrics = lyricsRepo.getLyricsForTrack(track)
                val hasArtwork = track.artworkUri.isNotBlank() || track.artworkType.isNotBlank() ||
                        ArtworkRetrievalEngine.getKnownArtworkUri(track.title, track.artist).isNotBlank()

                if (!hasArtwork && !issues.contains(EnrichmentIssueType.MISSING_ARTWORK)) {
                    issues.add(EnrichmentIssueType.MISSING_ARTWORK)
                }

                if (cachedLyrics == null || cachedLyrics.lines.isEmpty()) {
                    if (!issues.contains(EnrichmentIssueType.MISSING_LYRICS)) {
                        issues.add(EnrichmentIssueType.MISSING_LYRICS)
                    }
                } else if (cachedLyrics.completeness == LyricsCompleteness.PARTIAL || cachedLyrics.lines.size in 1..4) {
                    if (!issues.contains(EnrichmentIssueType.INCOMPLETE_LYRICS)) {
                        issues.add(EnrichmentIssueType.INCOMPLETE_LYRICS)
                    }
                }

                // If track has any issue or artwork/lyrics missing:
                if (issues.isNotEmpty()) {
                    var candidates: List<CandidateMetadata> = emptyList()
                    val attempts = mutableListOf<ProviderAttempt>()

                    // Try live MusicBrainz provider if network is allowed
                    if (_isNetworkAllowed.value) {
                        try {
                            candidates = musicBrainzProvider.searchTrack(
                                track.title,
                                track.artist,
                                track.album,
                                track.durationSeconds
                            )
                            if (candidates.isNotEmpty()) {
                                attempts.add(ProviderAttempt("musicbrainz", "MusicBrainz", "METADATA", 0L, true))
                            }
                        } catch (e: Exception) {
                            attempts.add(ProviderAttempt("musicbrainz", "MusicBrainz", "METADATA", 0L, false, e.message ?: "Failed"))
                        }
                    }

                    // Fallback to EchoCuratedAIProvider (offline verified database)
                    if (candidates.isEmpty()) {
                        candidates = echoCuratedProvider.searchTrack(
                            track.title,
                            track.artist,
                            track.album,
                            track.durationSeconds
                        )
                    }

                    // Fallback to local heuristic pattern matching
                    if (candidates.isEmpty()) {
                        candidates = localHeuristicProvider.searchTrack(
                            track.title,
                            track.artist,
                            track.album,
                            track.durationSeconds
                        )
                    }

                    if (candidates.isNotEmpty()) {
                        var bestCandidate = candidates.maxByOrNull {
                            matchingEngine.calculateConfidence(track, it)
                        } ?: candidates.first()

                        // Multi-provider lyrics fallback (LRCLIB -> LyricsOVH -> Curated)
                        if (bestCandidate.syncedLyrics == null && bestCandidate.plainLyrics == null && _isNetworkAllowed.value) {
                            try {
                                val lyr = lrclibProvider.fetchLyrics(
                                    bestCandidate.title,
                                    bestCandidate.artist,
                                    bestCandidate.album,
                                    bestCandidate.durationSeconds
                                )
                                if (lyr != null) {
                                    bestCandidate = bestCandidate.copy(
                                        syncedLyrics = lyr.syncedLyrics,
                                        plainLyrics = lyr.plainLyrics,
                                        lyricsCompleteness = lyr.completeness,
                                        lyricsStatusText = lyr.statusDescription
                                    )
                                    attempts.addAll(lyr.attemptedProviders)
                                }
                            } catch (_: Exception) {}
                        }

                        // Multi-provider artwork lookup strictly from free APIs (Apple iTunes / Cover Art Archive)
                        if (bestCandidate.artworkUrl.startsWith("artwork/")) {
                            bestCandidate = bestCandidate.copy(artworkUrl = "")
                        }
                        if (bestCandidate.artworkUrl.isEmpty()) {
                            try {
                                val artCandidate = ArtworkRetrievalEngine.searchOriginalArtwork(
                                    bestCandidate.title,
                                    bestCandidate.artist,
                                    bestCandidate.album
                                )
                                if (artCandidate != null) {
                                    bestCandidate = bestCandidate.copy(
                                        artworkUrl = artCandidate.artworkUrl
                                    )
                                    attempts.addAll(artCandidate.attemptedProviders)
                                }
                            } catch (_: Exception) {}
                        }

                        val confidence = matchingEngine.calculateConfidence(track, bestCandidate)
                        if (confidence in 0.40f..0.74f && !issues.contains(EnrichmentIssueType.UNCERTAIN_ARTWORK)) {
                            issues.add(EnrichmentIssueType.UNCERTAIN_ARTWORK)
                        }

                        val suggestion = MetadataSuggestion(
                            id = "sug_${track.id}_${index}",
                            originalTrack = track,
                            candidate = bestCandidate,
                            detectedIssues = issues,
                            confidenceScore = confidence,
                            matchSource = bestCandidate.providerSource,
                            status = if (cache.isTrackRejected(track.id)) SuggestionStatus.REJECTED else SuggestionStatus.PENDING,
                            explanation = "Identified ${issues.joinToString(", ") { it.label }}. Candidate source: ${bestCandidate.providerSource}.",
                            attemptedProviders = attempts
                        )
                        detectedSuggestions.add(suggestion)

                        // Track unresolved items for targeted review and retry
                        val isStillMissingArt = bestCandidate.artworkUrl.isEmpty() && !hasArtwork
                        val isStillMissingLyrics = bestCandidate.syncedLyrics == null && bestCandidate.plainLyrics == null && cachedLyrics == null
                        val isPartialLyrics = bestCandidate.lyricsCompleteness == LyricsCompleteness.PARTIAL || (cachedLyrics?.completeness == LyricsCompleteness.PARTIAL)
                        val isUncertain = confidence < 0.75f

                        if (isStillMissingArt || isStillMissingLyrics || isPartialLyrics || isUncertain) {
                            unresolvedList.add(
                                UnresolvedTrackRecord(
                                    track = track,
                                    missingArtwork = isStillMissingArt,
                                    missingLyrics = isStillMissingLyrics,
                                    incompleteLyrics = isPartialLyrics,
                                    uncertainArtwork = isUncertain,
                                    providerFailed = attempts.any { !it.success },
                                    attemptedProviders = attempts,
                                    failureReason = if (isStillMissingArt) "No verified artwork with confidence >= 0.75" else if (isStillMissingLyrics) "No lyrics found across LRCLIB & OpenLyrics" else "Review required"
                                )
                            )
                        }
                    }
                }
            }

            _suggestions.value = detectedSuggestions
            _unresolvedRecords.value = unresolvedList

            // Index artist biographies
            val bios = mutableMapOf<String, ArtistBioInfo>()
            val artistNames = tracks.map { it.artist }
                .distinct()
                .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }

            for (artistName in artistNames) {
                var bio: ArtistBioInfo? = null
                if (_isNetworkAllowed.value) {
                    try {
                        bio = wikipediaProvider.getArtistInfo(artistName)
                    } catch (_: Exception) {}
                }
                if (bio == null) {
                    bio = echoCuratedProvider.getArtistInfo(artistName)
                }
                if (bio != null) {
                    bios[artistName.lowercase()] = bio
                    cache.cacheArtistBio(artistName, bio)
                }
            }
            _artistBios.value = bios

            // Health score computation
            var totalFieldScore = 0
            for (trk in tracks) {
                var trackScore = 0
                if (trk.title.isNotBlank() && !trk.title.startsWith("Unknown")) trackScore += 20
                if (trk.artist.isNotBlank() && !trk.artist.startsWith("Unknown")) trackScore += 20
                if (trk.album.isNotBlank() && !trk.album.startsWith("Unknown")) trackScore += 20
                if (trk.artworkType.isNotBlank() || trk.artworkUri.isNotBlank()) trackScore += 20
                if (lyricsRepo.getLyricsForTrack(trk) != null) trackScore += 20
                totalFieldScore += trackScore
            }
            val healthScore = if (tracks.isNotEmpty()) {
                (totalFieldScore / tracks.size).coerceIn(0, 100)
            } else 100

            val missingArtwork = detectedSuggestions.count { it.detectedIssues.contains(EnrichmentIssueType.MISSING_ARTWORK) }
            val missingMeta = detectedSuggestions.count {
                it.detectedIssues.any { i -> i == EnrichmentIssueType.MISSING_TITLE || i == EnrichmentIssueType.MISSING_ALBUM || i == EnrichmentIssueType.MISSING_YEAR }
            }
            val incompleteArtists = detectedSuggestions.count { it.detectedIssues.contains(EnrichmentIssueType.MISSING_ARTIST) }
            val missingLyrics = detectedSuggestions.count { it.detectedIssues.contains(EnrichmentIssueType.MISSING_LYRICS) }
            val incompleteLyrics = detectedSuggestions.count { it.detectedIssues.contains(EnrichmentIssueType.INCOMPLETE_LYRICS) }
            val uncertainMatches = detectedSuggestions.count { it.detectedIssues.contains(EnrichmentIssueType.UNCERTAIN_ARTWORK) }
            val failedProviders = unresolvedList.count { it.providerFailed }

            val summaryObj = AIAnalysisSummary(
                totalTracks = tracks.size,
                tracksWithIssues = detectedSuggestions.size,
                missingArtworkCount = missingArtwork,
                missingMetadataCount = missingMeta,
                incompleteArtistCount = incompleteArtists,
                missingLyricsCount = missingLyrics,
                incompleteLyricsCount = incompleteLyrics,
                uncertainMatchesCount = uncertainMatches,
                failedProvidersCount = failedProviders,
                suggestionsApprovedCount = detectedSuggestions.count { it.status == SuggestionStatus.APPROVED },
                suggestionsPendingCount = detectedSuggestions.count { it.status == SuggestionStatus.PENDING },
                lyricsRetrievedCount = detectedSuggestions.count { it.candidate.syncedLyrics != null || it.candidate.plainLyrics != null },
                healthScorePercent = healthScore
            )
            _summary.value = summaryObj
            _status.value = AIEnrichmentStatus.Completed(summaryObj)
        }
    }

    /**
     * Retry retrieval for unresolved songs using alternative providers and title variants.
     * Updates application state immediately without restart.
     */
    fun retryUnresolved(trackId: String? = null) {
        scope.launch {
            val allTracks = repository.tracks.value
            val targets = if (trackId != null) {
                allTracks.filter { it.id == trackId }
            } else {
                val unresolvedIds = _unresolvedRecords.value.map { it.track.id }.toSet()
                allTracks.filter { unresolvedIds.contains(it.id) }
            }

            if (targets.isEmpty()) return@launch

            _status.value = AIEnrichmentStatus.Enriching(0.1f, targets.first().title, "Multi-Provider Fallback")
            val lyricsRepo = LyricsRepository.instance

            for ((i, track) in targets.withIndex()) {
                val prog = (i + 1).toFloat() / targets.size
                _status.value = AIEnrichmentStatus.Enriching(prog, track.title, "Retrying Artwork & Lyrics")

                // 1. Force retry lyrics across LRCLIB and OpenLyrics
                val lyrResult = lyricsRepo.fetchLyricsForTrack(track, forceRefresh = true)

                // 2. Retry artwork across Spotify -> Apple Music -> Deezer -> MusicBrainz
                val artResult = ArtworkRetrievalEngine.searchOriginalArtwork(
                    track.title, track.artist, track.album
                )
                if (artResult != null && artResult.confidence >= 0.75f) {
                    repository.updateTrackArtwork(track.id, artResult.artworkUrl)
                }
            }

            // Refresh analysis state
            startAnalysis(allTracks)
        }
    }

    fun pauseAnalysis() {
        analysisJob?.cancel()
        _status.value = AIEnrichmentStatus.Paused
    }

    fun cancelAnalysis() {
        analysisJob?.cancel()
        _status.value = AIEnrichmentStatus.Idle
    }

    private fun applyApproval(item: MetadataSuggestion) {
        val orig = item.originalTrack
        val cand = item.candidate

        val enrichedTrack = orig.copy(
            title = cand.title,
            artist = cand.artist,
            album = cand.album,
            year = cand.year,
            trackNumber = cand.trackNumber,
            artworkType = if (cand.artworkType.isNotEmpty()) cand.artworkType else orig.artworkType,
            artworkUri = if (cand.artworkUrl.isNotEmpty()) cand.artworkUrl else orig.artworkUri
        )

        // 1. Save synced or plain lyrics to LyricsRepository
        if (!cand.syncedLyrics.isNullOrBlank()) {
            val parsed = LyricsRepository.instance.parseLrc(
                cand.syncedLyrics,
                orig.id,
                cand.title,
                cand.artist
            ).copy(
                source = "${cand.providerSource} (Synced)",
                completeness = cand.lyricsCompleteness,
                statusDescription = cand.lyricsStatusText.ifEmpty { "Verified complete lyrics" }
            )
            LyricsRepository.instance.saveLyrics(orig.id, parsed)
        } else if (!cand.plainLyrics.isNullOrBlank()) {
            val plainLines = cand.plainLyrics.lines().filter { it.isNotBlank() }.mapIndexed { idx, txt ->
                LrcLine(idx * 5, txt.trim(), null, idx * 5000L)
            }
            val plainTrackLyrics = TrackLyrics(
                trackId = orig.id,
                title = cand.title,
                artist = cand.artist,
                lines = plainLines,
                isSynchronized = false,
                source = "${cand.providerSource} (Plain Text)",
                completeness = cand.lyricsCompleteness,
                statusDescription = cand.lyricsStatusText.ifEmpty { "Verified plain lyrics" }
            )
            LyricsRepository.instance.saveLyrics(orig.id, plainTrackLyrics)
        }

        // 2. Persist to local AI cache
        cache.recordApproved(orig.id, enrichedTrack)

        // 3. Update MusicRepository (tracks, albums, artists, history, playlists)
        repository.applyMetadataCorrection(orig.id, enrichedTrack)

        // 4. Update Playback Manager immediately (currentTrack and queue)
        EchoPlaybackManager.instance.updateTrackMetadata(enrichedTrack)
    }

    fun approveSuggestion(suggestionId: String) {
        val currentList = _suggestions.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == suggestionId }
        if (index >= 0) {
            val item = currentList[index]
            val approved = item.copy(status = SuggestionStatus.APPROVED)
            currentList[index] = approved
            _suggestions.value = currentList

            applyApproval(item)
            updateSummaryMetrics()
        }
    }

    fun rejectSuggestion(suggestionId: String) {
        val currentList = _suggestions.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == suggestionId }
        if (index >= 0) {
            val item = currentList[index]
            val rejected = item.copy(status = SuggestionStatus.REJECTED)
            currentList[index] = rejected
            _suggestions.value = currentList

            cache.recordRejected(item.originalTrack.id)
            updateSummaryMetrics()
        }
    }

    fun approveAllHighConfidence(threshold: Float = 0.85f) {
        val currentList = _suggestions.value.toMutableList()
        for (i in currentList.indices) {
            val item = currentList[i]
            if (item.status == SuggestionStatus.PENDING && item.confidenceScore >= threshold) {
                currentList[i] = item.copy(status = SuggestionStatus.APPROVED)
                applyApproval(item)
            }
        }
        _suggestions.value = currentList
        updateSummaryMetrics()
    }

    private suspend fun downloadAndPersistSongCover(track: Track, artworkUrl: String): String? {
        if (!artworkUrl.startsWith("http://") && !artworkUrl.startsWith("https://")) return null
        return try {
            val bytes = ArtworkRetrievalEngine.downloadCoverBytesWithFallback(artworkUrl)
                ?: return null
            if (!com.echo.musicplayer.ui.image.ArtworkCache.isValidImageBytes(bytes)) return null
            val decoded = com.echo.musicplayer.ui.image.ArtworkImageDecoder.decode(bytes) ?: return null
            val savedPath = PlatformStorage.saveSongCoverFile(
                trackId = track.id,
                bytes = bytes,
                previousCoverPath = track.artworkUri,
                isMonogramFallback = false
            ) ?: return null
            if (track.artworkUri.isNotBlank()) {
                com.echo.musicplayer.ui.image.ArtworkCache.invalidate(track.artworkUri)
            }
            com.echo.musicplayer.ui.image.ArtworkCache.invalidate(track.id)
            com.echo.musicplayer.ui.image.ArtworkCache.invalidate(savedPath)
            com.echo.musicplayer.ui.image.ArtworkCache.putBitmap(savedPath, decoded)
            PlatformStorage.setCachedSongCoverPath(track.id, track.filePath, savedPath)
            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    private fun generateAndPersistMonogramFallback(track: Track): String? {
        return try {
            val bytes = PlatformCoverFallbackGenerator.generateMonogramCoverBytes(
                trackId = track.id,
                title = track.title,
                artist = track.artist
            ) ?: return null
            if (!com.echo.musicplayer.ui.image.ArtworkCache.isValidImageBytes(bytes)) return null
            val decoded = com.echo.musicplayer.ui.image.ArtworkImageDecoder.decode(bytes) ?: return null
            val savedPath = PlatformStorage.saveSongCoverFile(
                trackId = track.id,
                bytes = bytes,
                previousCoverPath = track.artworkUri,
                isMonogramFallback = true
            ) ?: return null
            if (track.artworkUri.isNotBlank()) {
                com.echo.musicplayer.ui.image.ArtworkCache.invalidate(track.artworkUri)
            }
            com.echo.musicplayer.ui.image.ArtworkCache.invalidate(track.id)
            com.echo.musicplayer.ui.image.ArtworkCache.invalidate(savedPath)
            com.echo.musicplayer.ui.image.ArtworkCache.putBitmap(savedPath, decoded)
            PlatformStorage.setCachedSongCoverPath(track.id, track.filePath, savedPath)
            savedPath
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Single-song cover lookup & download triggered from Player / song overflow menus.
     * Enforces free public APIs only (Apple iTunes / Cover Art Archive), never overwrites
     * a valid existing cover, and falls back to a deterministic local monogram PNG if unavailable.
     */
    suspend fun downloadCoverForSingleTrack(track: Track): Pair<Boolean, String> {
        val currentTracks = repository.tracks.value
        val liveTrack = currentTracks.firstOrNull { it.id == track.id } ?: track
        val coverState = ArtworkRetrievalEngine.evaluateCurrentCoverState(
            track = liveTrack,
            allTracks = currentTracks,
            trackWasRenamedInStageA = false,
            allowMonogramRetry = true
        )
        if (coverState == ArtworkRetrievalEngine.CoverState.VALID_KEEP) {
            return false to "Already has a valid cover (not overwritten)"
        }

        val candidate = ArtworkRetrievalEngine.searchOriginalArtwork(
            title = liveTrack.title,
            artist = liveTrack.artist,
            album = liveTrack.album
        )

        if (candidate != null && candidate.artworkUrl.isNotBlank()) {
            val persisted = downloadAndPersistSongCover(liveTrack, candidate.artworkUrl)
            if (!persisted.isNullOrBlank()) {
                repoUpdateMutex.withLock {
                    repository.updateTrackArtwork(liveTrack.id, persisted, "online")
                }
                cache.recordApproved(liveTrack.id, liveTrack.copy(artworkUri = persisted, artworkType = "online"))
                recordWhatChangedBatch(
                    listOf(
                        WhatChangedEntry(
                            id = "chg_cov_${liveTrack.id}_${currentTimeMillis()}",
                            category = "COVER",
                            trackTitle = liveTrack.title,
                            artistName = liveTrack.artist,
                            coverUri = persisted,
                            beforeText = if (coverState == ArtworkRetrievalEngine.CoverState.MISSING) "Missing cover" else "Generic / wrong cover",
                            afterText = persisted.substringAfterLast('/'),
                            source = candidate.provider,
                            timestampMs = currentTimeMillis()
                        )
                    )
                )
                return true to "Cover saved from ${candidate.provider}"
            }
        }

        // Fallback: keep readable existing monogram or generate deterministic ECHO-palette monogram PNG
        if (liveTrack.artworkUri.contains("_mono") && PlatformStorage.isLocalCoverReadable(liveTrack.artworkUri)) {
            return false to "No online match yet (keeping local monogram cover)"
        }
        val monoPath = generateAndPersistMonogramFallback(liveTrack)
        if (!monoPath.isNullOrBlank()) {
            repoUpdateMutex.withLock {
                repository.updateTrackArtwork(liveTrack.id, monoPath, "monogram_file")
            }
            return true to "No online match; saved local monogram cover"
        }
        return false to "No matching cover found on iTunes, Cover Art Archive, or YouTube"
    }

    /**
     * Direct YouTube thumbnail download triggered by double-tapping "Download Cover"
     * in Player song options. Always searches YouTube by cleaned title/artist for that single song
     * and replaces its cached cover (even if iTunes/local cover already existed), persisting to
     * context.cacheDir/song_covers/, busting ArtworkCache, and logging to "What Changed".
     */
    suspend fun downloadYouTubeCoverForSingleTrack(track: Track): Pair<Boolean, String> {
        val currentTracks = repository.tracks.value
        val liveTrack = currentTracks.firstOrNull { it.id == track.id } ?: track

        val candidate = ArtworkRetrievalEngine.searchYouTubeArtwork(
            title = liveTrack.title,
            artist = liveTrack.artist
        ) ?: return false to "No matching YouTube video found for ${liveTrack.title}"

        val persisted = downloadAndPersistSongCover(liveTrack, candidate.artworkUrl)
            ?: return false to "Failed to download YouTube thumbnail"

        repoUpdateMutex.withLock {
            repository.updateTrackArtwork(liveTrack.id, persisted, "online")
        }
        cache.recordApproved(liveTrack.id, liveTrack.copy(artworkUri = persisted, artworkType = "online"))

        val beforeLabel = when {
            liveTrack.artworkUri.isBlank() || liveTrack.artworkType == "monogram" -> "Missing cover"
            liveTrack.artworkUri.contains("_mono") || liveTrack.artworkType == "monogram_file" -> "Monogram fallback"
            else -> "Previous cover"
        }
        val sourceLabel = candidate.provider.ifBlank { "YouTube" }
        recordWhatChangedBatch(
            listOf(
                WhatChangedEntry(
                    id = "chg_yt_${liveTrack.id}_${currentTimeMillis()}",
                    category = "COVER",
                    trackTitle = liveTrack.title,
                    artistName = liveTrack.artist,
                    coverUri = persisted,
                    beforeText = beforeLabel,
                    afterText = persisted.substringAfterLast('/'),
                    source = sourceLabel,
                    timestampMs = currentTimeMillis()
                )
            )
        )
        return true to "YouTube cover applied ($sourceLabel)"
    }

    fun refreshArtwork(trackId: String) {
        val track = repository.tracks.value.firstOrNull { it.id == trackId } ?: return
        scope.launch {
            downloadCoverForSingleTrack(track)
        }
    }

    fun getArtistBio(artistName: String): ArtistBioInfo? {
        return _artistBios.value[artistName.lowercase()] ?: cache.getCachedArtistBio(artistName)
    }

    // ==========================================
    // Stage A: Standalone Metadata & Unknown Artist Resolution
    // ==========================================
    fun startMetadataResolution() {
        metadataResolutionJob?.cancel()
        metadataResolutionJob = scope.launch {
            val allTracks = repository.tracks.value
            val total = allTracks.size
            if (total == 0) {
                _metadataResolutionStatus.value = DownloaderStatus.Error("No tracks found in library to resolve.")
                return@launch
            }

            var success = 0
            var failed = 0
            var offlineFallbacks = 0
            val modifiedTracks = mutableListOf<Track>()

            _metadataResolutionStatus.value = DownloaderStatus.Downloading(
                currentItem = "Starting metadata resolution...",
                currentIndex = 0,
                totalCount = total,
                successCount = 0,
                failedCount = 0,
                message = "Cleaning filenames, looking up accurate titles & resolving <unknown> artists"
            )

            for ((index, track) in allTracks.withIndex()) {
                if (!isActive) break

                _metadataResolutionStatus.value = DownloaderStatus.Downloading(
                    currentItem = "${track.title} — ${track.artist}",
                    currentIndex = index + 1,
                    totalCount = total,
                    successCount = success,
                    failedCount = failed,
                    message = "Looking up song & artist metadata (online + local fallback)..."
                )

                try {
                    val orig = repository.getOriginalTrackMeta(track.id)
                    val res = MetadataResolutionEngine.resolveTrack(
                        track = track,
                        originalTitleOverride = orig?.originalTitle,
                        originalArtistOverride = orig?.originalArtist
                    )
                    if (!res.networkLookupSucceeded) {
                        offlineFallbacks++
                    }
                    if (res.isModified &&
                        !MetadataResolutionEngine.isPureModifierOrInvalidTitle(res.resolvedTitle)
                    ) {
                        val updated = track.copy(
                            title = res.resolvedTitle,
                            artist = res.resolvedArtist
                        )
                        modifiedTracks.add(updated)
                        success++
                    }
                } catch (_: Exception) {
                    failed++
                }

                delay(15)
            }

            var mediaStoreUpdated = 0
            var mediaStorePendingPerm = 0

            // Persist all Stage A resolved tracks in ECHO library + sync MediaStore safely
            if (modifiedTracks.isNotEmpty()) {
                val beforeMap = allTracks.associateBy { it.id }
                val nameChanges = modifiedTracks.mapNotNull { after ->
                    val before = beforeMap[after.id] ?: return@mapNotNull null
                    WhatChangedEntry(
                        id = "chg_name_${after.id}_${currentTimeMillis()}",
                        category = "NAME",
                        trackTitle = after.title,
                        artistName = after.artist,
                        beforeText = "${before.title} — ${before.artist}",
                        afterText = "${after.title} — ${after.artist}",
                        source = "Metadata Resolve",
                        timestampMs = currentTimeMillis()
                    )
                }
                recordWhatChangedBatch(nameChanges)
                repository.saveBatchMetadataOverrides(modifiedTracks)

                val mediaUpdates = modifiedTracks
                    .filter { it.contentUri.startsWith("content://") }
                    .map { trk ->
                        MediaStoreTrackUpdate(
                            trackId = trk.id,
                            contentUri = trk.contentUri,
                            filePath = trk.filePath,
                            newTitle = trk.title,
                            newArtist = trk.artist,
                            updateDisplayName = true
                        )
                    }

                if (mediaUpdates.isNotEmpty()) {
                    _metadataResolutionStatus.value = DownloaderStatus.Downloading(
                        currentItem = "Updating MediaStore audio metadata (${mediaUpdates.size} tracks)...",
                        currentIndex = total,
                        totalCount = total,
                        successCount = success,
                        failedCount = failed,
                        message = "Syncing TITLE, ARTIST & safe DISPLAY_NAME to MediaStore..."
                    )
                    val msResult = PlatformMediaStoreWriter.updateTracksMetadata(mediaUpdates)
                    mediaStoreUpdated = msResult.updatedTrackIds.size
                    mediaStorePendingPerm = msResult.permissionPendingCount
                    if (msResult.updatedFilePaths.isNotEmpty()) {
                        repository.applyUpdatedFilePaths(msResult.updatedFilePaths)
                    }
                }
            }

            val summaryMsg = buildString {
                if (success == 0) {
                    append("All $total track titles & artists are already clean")
                } else {
                    append("Resolved $success track names in library")
                    if (mediaStoreUpdated > 0) append(" • $mediaStoreUpdated updated in MediaStore")
                    if (mediaStorePendingPerm > 0) append(" • $mediaStorePendingPerm skipped MediaStore write permission")
                }
                if (offlineFallbacks > 0) append(" (used offline filename fallback when catalog unreachable)")
            }

            _metadataResolutionStatus.value = DownloaderStatus.Completed(
                totalCount = total,
                successCount = success,
                failedCount = failed,
                message = summaryMsg
            )
            updateSummaryMetrics()
        }
    }

    fun revertMetadataResolution() {
        metadataResolutionJob?.cancel()
        metadataResolutionJob = scope.launch {
            val reverted = repository.revertResolvedMetadataNames()
            if (reverted.isEmpty()) {
                _metadataResolutionStatus.value = DownloaderStatus.Completed(
                    totalCount = repository.tracks.value.size,
                    successCount = 0,
                    failedCount = 0,
                    message = "No resolved title or artist changes to revert."
                )
                return@launch
            }

            _metadataResolutionStatus.value = DownloaderStatus.Downloading(
                currentItem = "Reverting ${reverted.size} tracks to original tags...",
                currentIndex = 0,
                totalCount = reverted.size,
                successCount = 0,
                failedCount = 0,
                message = "Restoring original MediaStore titles and artists..."
            )

            val mediaUpdates = reverted
                .filter { it.contentUri.startsWith("content://") }
                .map { trk ->
                    MediaStoreTrackUpdate(
                        trackId = trk.id,
                        contentUri = trk.contentUri,
                        filePath = trk.filePath,
                        newTitle = trk.title,
                        newArtist = trk.artist,
                        updateDisplayName = false
                    )
                }

            var msRestored = 0
            if (mediaUpdates.isNotEmpty()) {
                val res = PlatformMediaStoreWriter.updateTracksMetadata(mediaUpdates)
                msRestored = res.updatedTrackIds.size
            }

            _metadataResolutionStatus.value = DownloaderStatus.Completed(
                totalCount = reverted.size,
                successCount = reverted.size,
                failedCount = 0,
                message = "Reverted ${reverted.size} tracks to original metadata" +
                    if (msRestored > 0) " • $msRestored restored in MediaStore" else ""
            )
            updateSummaryMetrics()
        }
    }

    fun cancelMetadataResolution() {
        metadataResolutionJob?.cancel()
        _metadataResolutionStatus.value = DownloaderStatus.Idle
    }

    // ==========================================
    // 1. Song Cover Downloader (Stage A -> Stage B, Bounded IO Workers + Monogram Fallback)
    // ==========================================
    fun startSongCoverDownload() {
        launchCoverCoverageInternal(
            runStageA = true,
            allowMonogramRetry = true
        )
    }

    private fun launchCoverCoverageInternal(
        runStageA: Boolean,
        allowMonogramRetry: Boolean,
        markYtBackfillDone: Boolean = false
    ) {
        coverDownloadJob?.cancel()
        coverDownloadJob = scope.launch {
            val initialTracks = repository.tracks.value
            val total = initialTracks.size
            if (total == 0) {
                if (runStageA) {
                    _coverDownloaderStatus.value = DownloaderStatus.Error("No tracks found to download covers for. Please scan your library.")
                }
                return@launch
            }

            val stageAModified = mutableListOf<Track>()
            var stageAResolvedCount = 0

            if (runStageA) {
                // -------------------------------------------------------------
                // STAGE A (RUN FIRST): CLEAN NOISY TITLES & RESOLVE <UNKNOWN> ARTISTS
                // -------------------------------------------------------------
                _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                    currentItem = "Stage A: Metadata Cleaning & Unknown Artist Resolution",
                    currentIndex = 0,
                    totalCount = total,
                    successCount = 0,
                    failedCount = 0,
                    message = "Stage A: Cleaning noisy titles & resolving <unknown> artists"
                )

                for ((index, track) in initialTracks.withIndex()) {
                    if (!isActive) break

                    _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                        currentItem = "[Stage A] ${track.title} (${track.artist})",
                        currentIndex = index + 1,
                        totalCount = total,
                        successCount = stageAResolvedCount,
                        failedCount = 0,
                        message = "Stage A: Cleaning cluttered titles & resolving <unknown> artists..."
                    )

                    try {
                        val orig = repository.getOriginalTrackMeta(track.id)
                        val res = MetadataResolutionEngine.resolveTrack(
                            track = track,
                            originalTitleOverride = orig?.originalTitle,
                            originalArtistOverride = orig?.originalArtist
                        )
                        if (res.isModified &&
                            !MetadataResolutionEngine.isPureModifierOrInvalidTitle(res.resolvedTitle)
                        ) {
                            val updated = track.copy(
                                title = res.resolvedTitle,
                                artist = res.resolvedArtist
                            )
                            stageAModified.add(updated)
                            stageAResolvedCount++
                        }
                    } catch (_: Throwable) {}

                    delay(12)
                }

                // Persist all Stage A overrides & sync MediaStore before Stage B cover lookup starts
                if (stageAModified.isNotEmpty()) {
                    repoUpdateMutex.withLock {
                        repository.saveBatchMetadataOverrides(stageAModified)
                    }
                    val mediaUpdates = stageAModified
                        .filter { it.contentUri.startsWith("content://") }
                        .map { trk ->
                            MediaStoreTrackUpdate(
                                trackId = trk.id,
                                contentUri = trk.contentUri,
                                filePath = trk.filePath,
                                newTitle = trk.title,
                                newArtist = trk.artist,
                                updateDisplayName = true
                            )
                        }
                    if (mediaUpdates.isNotEmpty()) {
                        val msResult = PlatformMediaStoreWriter.updateTracksMetadata(mediaUpdates)
                        if (msResult.updatedFilePaths.isNotEmpty()) {
                            repoUpdateMutex.withLock {
                                repository.applyUpdatedFilePaths(msResult.updatedFilePaths)
                            }
                        }
                    }
                }
            }

            // -------------------------------------------------------------
            // STAGE B (BOUNDED CONCURRENCY ON Dispatchers.IO):
            // Keep valid covers; otherwise download from iTunes / Cover Art Archive;
            // if unavailable, generate deterministic non-AI ECHO-palette monogram PNG.
            // -------------------------------------------------------------
            val stageARenamedIds = stageAModified.map { it.id }.toSet()
            val effectiveTracks = repository.tracks.value.ifEmpty { initialTracks }
            val effectiveTotal = effectiveTracks.size
            var processedCount = 0
            var downloadedCount = 0
            var keptValidCount = 0
            var monogramCount = 0
            var failed = 0
            var lastError: String? = null

            val coverChangeEntries = mutableListOf<WhatChangedEntry>()
            val stageABeforeMap = initialTracks.associateBy { it.id }
            if (stageAModified.isNotEmpty()) {
                val stageAChanges = stageAModified.mapNotNull { after ->
                    val before = stageABeforeMap[after.id] ?: return@mapNotNull null
                    WhatChangedEntry(
                        id = "chg_name_${after.id}_${currentTimeMillis()}",
                        category = "NAME",
                        trackTitle = after.title,
                        artistName = after.artist,
                        beforeText = "${before.title} — ${before.artist}",
                        afterText = "${after.title} — ${after.artist}",
                        source = "Stage A Resolve",
                        timestampMs = currentTimeMillis()
                    )
                }
                recordWhatChangedBatch(stageAChanges)
            }

            _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                currentItem = "Checking existing covers & querying free APIs...",
                currentIndex = 0,
                totalCount = effectiveTotal,
                successCount = 0,
                failedCount = 0,
                message = "Preserving valid art • iTunes, Cover Art Archive & YouTube • Monogram fallback"
            )

            // Bounded concurrency (3 workers on echoIoDispatcher) with gentle pacing
            val semaphore = Semaphore(3)
            coroutineScope {
                val tasks = effectiveTracks.map { track ->
                    async(echoIoDispatcher) {
                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            try {
                                val coverState = ArtworkRetrievalEngine.evaluateCurrentCoverState(
                                    track = track,
                                    allTracks = effectiveTracks,
                                    trackWasRenamedInStageA = track.id in stageARenamedIds,
                                    allowMonogramRetry = allowMonogramRetry
                                )

                                if (coverState == ArtworkRetrievalEngine.CoverState.VALID_KEEP) {
                                    statsMutex.withLock {
                                        keptValidCount++
                                        processedCount++
                                        _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                                            currentItem = "${track.title} — ${track.artist}",
                                            currentIndex = processedCount,
                                            totalCount = effectiveTotal,
                                            successCount = downloadedCount + keptValidCount + monogramCount,
                                            failedCount = failed,
                                            message = "Online: $downloadedCount • Preserved: $keptValidCount • Monogram: $monogramCount"
                                        )
                                    }
                                    return@withPermit
                                }

                                // Gentle pacing between free public API calls
                                delay(120)

                                var candidate = ArtworkRetrievalEngine.searchOriginalArtwork(
                                    title = track.title,
                                    artist = track.artist,
                                    album = track.album
                                )

                                if (candidate == null) {
                                    val cleanTitle = track.title
                                        .replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
                                        .replace(Regex("""(?i)\s*(ultra\s+slowed|super\s+slowed|over\s+slowed|slowed|reverb|sped up|remix|feat\..*)"""), "")
                                        .trim()
                                    if (cleanTitle != track.title && cleanTitle.isNotBlank()) {
                                        delay(90)
                                        candidate = ArtworkRetrievalEngine.searchOriginalArtwork(
                                            title = cleanTitle,
                                            artist = track.artist,
                                            album = track.album
                                        )
                                    }
                                }

                                val persistedOnline = if (candidate != null && candidate.artworkUrl.isNotBlank()) {
                                    downloadAndPersistSongCover(track, candidate.artworkUrl)
                                } else {
                                    null
                                }

                                if (!persistedOnline.isNullOrBlank() && candidate != null) {
                                    repoUpdateMutex.withLock {
                                        repository.updateTrackArtwork(track.id, persistedOnline, "online")
                                    }
                                    cache.recordApproved(track.id, track.copy(artworkUri = persistedOnline, artworkType = "online"))
                                    val entry = WhatChangedEntry(
                                        id = "chg_cov_${track.id}_${currentTimeMillis()}",
                                        category = "COVER",
                                        trackTitle = track.title,
                                        artistName = track.artist,
                                        coverUri = persistedOnline,
                                        beforeText = when {
                                            track.artworkUri.contains("_mono") -> "Monogram fallback"
                                            coverState == ArtworkRetrievalEngine.CoverState.MISSING -> "Missing cover"
                                            else -> "Generic / wrong cover"
                                        },
                                        afterText = persistedOnline.substringAfterLast('/'),
                                        source = candidate.provider,
                                        timestampMs = currentTimeMillis()
                                    )
                                    statsMutex.withLock {
                                        coverChangeEntries.add(entry)
                                        downloadedCount++
                                        processedCount++
                                        _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                                            currentItem = "${track.title} — ${track.artist}",
                                            currentIndex = processedCount,
                                            totalCount = effectiveTotal,
                                            successCount = downloadedCount + keptValidCount + monogramCount,
                                            failedCount = failed,
                                            message = "Online: $downloadedCount • Preserved: $keptValidCount • Monogram: $monogramCount"
                                        )
                                    }
                                    recordWhatChangedBatch(listOf(entry))
                                } else {
                                    // Online cover unavailable: reuse existing readable monogram or generate deterministic ECHO-palette PNG
                                    val existingMonoOk = track.artworkUri.contains("_mono") &&
                                        PlatformStorage.isLocalCoverReadable(track.artworkUri)
                                    val monoPath = if (existingMonoOk && track.id !in stageARenamedIds) {
                                        track.artworkUri
                                    } else {
                                        generateAndPersistMonogramFallback(track)
                                    }

                                    if (!monoPath.isNullOrBlank()) {
                                        if (monoPath != track.artworkUri || track.artworkType != "monogram_file") {
                                            repoUpdateMutex.withLock {
                                                repository.updateTrackArtwork(track.id, monoPath, "monogram_file")
                                            }
                                        }
                                        statsMutex.withLock {
                                            monogramCount++
                                            processedCount++
                                            _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                                                currentItem = "${track.title} — ${track.artist}",
                                                currentIndex = processedCount,
                                                totalCount = effectiveTotal,
                                                successCount = downloadedCount + keptValidCount + monogramCount,
                                                failedCount = failed,
                                                message = "Online: $downloadedCount • Preserved: $keptValidCount • Monogram: $monogramCount"
                                            )
                                        }
                                    } else {
                                        statsMutex.withLock {
                                            failed++
                                            processedCount++
                                            _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                                                currentItem = "${track.title} — ${track.artist}",
                                                currentIndex = processedCount,
                                                totalCount = effectiveTotal,
                                                successCount = downloadedCount + keptValidCount + monogramCount,
                                                failedCount = failed,
                                                message = "Online: $downloadedCount • Preserved: $keptValidCount • Monogram: $monogramCount"
                                            )
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                // Even on network failure, fill missing slots cleanly with deterministic local monogram PNG
                                val fallbackPath = if (track.artworkUri.isBlank() ||
                                    ArtworkRetrievalEngine.evaluateCurrentCoverState(track, effectiveTracks, false, allowMonogramRetry = false) != ArtworkRetrievalEngine.CoverState.VALID_KEEP
                                ) {
                                    generateAndPersistMonogramFallback(track)
                                } else null

                                if (!fallbackPath.isNullOrBlank()) {
                                    repoUpdateMutex.withLock {
                                        repository.updateTrackArtwork(track.id, fallbackPath, "monogram_file")
                                    }
                                }
                                statsMutex.withLock {
                                    if (!fallbackPath.isNullOrBlank()) monogramCount++ else failed++
                                    processedCount++
                                    lastError = e.message ?: e::class.simpleName
                                    _coverDownloaderStatus.value = DownloaderStatus.Downloading(
                                        currentItem = "${track.title} — ${track.artist}",
                                        currentIndex = processedCount,
                                        totalCount = effectiveTotal,
                                        successCount = downloadedCount + keptValidCount + monogramCount,
                                        failedCount = failed,
                                        message = "Online: $downloadedCount • Preserved: $keptValidCount • Monogram: $monogramCount"
                                    )
                                }
                            }
                        }
                    }
                }
                tasks.awaitAll()
            }

            if (coverChangeEntries.isNotEmpty()) {
                recordWhatChangedBatch(coverChangeEntries)
            }
            if (markYtBackfillDone && isActive) {
                PlatformStorage.setString(KEY_YT_BACKFILL_V1, "1")
            }

            val totalCovered = downloadedCount + keptValidCount + monogramCount
            val prefix = if (runStageA && stageAResolvedCount > 0) "$stageAResolvedCount names cleaned • " else ""
            val summaryMsg = "${prefix}$downloadedCount online • $keptValidCount valid kept • $monogramCount monogram fallbacks (all $totalCovered/$effectiveTotal tracks covered)"
            _coverDownloaderStatus.value = DownloaderStatus.Completed(
                totalCount = effectiveTotal,
                successCount = totalCovered,
                failedCount = failed,
                message = summaryMsg
            )
            updateSummaryMetrics()
        }
    }

    fun cancelSongCoverDownload() {
        coverDownloadJob?.cancel()
        _coverDownloaderStatus.value = DownloaderStatus.Idle
    }

    // ==========================================
    // 2. Artist Cover Art Downloader
    // ==========================================
    fun startArtistCoverDownload() {
        artistDownloadJob?.cancel()
        artistDownloadJob = scope.launch {
            val currentArtists = repository.artists.value
            val trackArtists = repository.tracks.value.map { it.artist }.distinct()
            val uniqueArtistNames = (currentArtists.map { it.name } + trackArtists)
                .distinct()
                .filter { it.isNotBlank() && !MetadataResolutionEngine.isUnknownArtist(it) }
            val total = uniqueArtistNames.size
            if (total == 0) {
                _artistDownloaderStatus.value = DownloaderStatus.Error("No artists found to download portraits for. Please scan your library.")
                return@launch
            }
            var success = 0
            var failed = 0
            var lastError: String? = null

            _artistDownloaderStatus.value = DownloaderStatus.Downloading(
                currentItem = "Starting artist cover downloader...",
                currentIndex = 0,
                totalCount = total,
                successCount = 0,
                failedCount = 0,
                message = "Downloading portraits in 5-provider order for $total artists"
            )

            for ((index, artistName) in uniqueArtistNames.withIndex()) {
                if (!isActive) break

                _artistDownloaderStatus.value = DownloaderStatus.Downloading(
                    currentItem = artistName,
                    currentIndex = index + 1,
                    totalCount = total,
                    successCount = success,
                    failedCount = failed,
                    message = "1) iTunes  2) Cover Art Archive  3) Deezer  4) Fanart.tv  5) TheAudioDB"
                )

                try {
                    val photoUrl = ArtistImageRetrievalEngine.searchArtistPhoto(artistName)
                    if (photoUrl != null && photoUrl.isNotBlank()) {
                        var persistedPhotoUri = photoUrl
                        if (photoUrl.startsWith("http://") || photoUrl.startsWith("https://")) {
                            val bytes = com.echo.musicplayer.ai.network.PlatformHttpClient.getBytes(photoUrl)
                            if (bytes != null &&
                                com.echo.musicplayer.ui.image.ArtworkCache.isValidImageBytes(bytes) &&
                                com.echo.musicplayer.ui.image.ArtworkImageDecoder.decode(bytes) != null
                            ) {
                                val savedPath = com.echo.musicplayer.platform.PlatformStorage.saveArtistCoverFile(
                                    artistName = artistName,
                                    bytes = bytes
                                )
                                if (!savedPath.isNullOrBlank()) {
                                    persistedPhotoUri = savedPath
                                }
                            }
                        }
                        repository.updateArtistPhotoByName(artistName, persistedPhotoUri)
                        com.echo.musicplayer.ui.image.ArtworkCache.loadArtwork(persistedPhotoUri)
                        success++
                    } else {
                        failed++
                    }
                } catch (e: Exception) {
                    failed++
                    lastError = e.message ?: e::class.simpleName
                }

                delay(35)
            }

            if (success == 0 && failed > 0 && lastError != null && (lastError.contains("host", ignoreCase = true) || lastError.contains("network", ignoreCase = true) || lastError.contains("permission", ignoreCase = true) || lastError.contains("connect", ignoreCase = true))) {
                _artistDownloaderStatus.value = DownloaderStatus.Error("Network error: $lastError. Please check device internet connection.")
            } else {
                val summaryMsg = if (failed == 0) {
                    "All $total artist portraits downloaded and verified successfully!"
                } else {
                    "Completed: $success artist portraits applied, $failed unavailable"
                }

                _artistDownloaderStatus.value = DownloaderStatus.Completed(
                    totalCount = total,
                    successCount = success,
                    failedCount = failed,
                    message = summaryMsg
                )
            }
        }
    }

    fun cancelArtistCoverDownload() {
        artistDownloadJob?.cancel()
        _artistDownloaderStatus.value = DownloaderStatus.Idle
    }

    // ==========================================
    // 3. Lyrics Downloader
    // ==========================================
    fun startLyricsDownload() {
        lyricsDownloadJob?.cancel()
        lyricsDownloadJob = scope.launch {
            val allTracks = repository.tracks.value
            val total = allTracks.size
            if (total == 0) {
                _lyricsDownloaderStatus.value = DownloaderStatus.Error("No tracks found to download lyrics for. Please scan your library.")
                return@launch
            }
            var success = 0
            var failed = 0
            var lastError: String? = null
            val lyricsRepo = LyricsRepository.instance

            _lyricsDownloaderStatus.value = DownloaderStatus.Downloading(
                currentItem = "Starting lyrics downloader...",
                currentIndex = 0,
                totalCount = total,
                successCount = 0,
                failedCount = 0,
                message = "Retrieving complete synchronized LRC & plain lyrics for $total songs"
            )

            for ((index, track) in allTracks.withIndex()) {
                if (!isActive) break

                _lyricsDownloaderStatus.value = DownloaderStatus.Downloading(
                    currentItem = "${track.title} - ${track.artist}",
                    currentIndex = index + 1,
                    totalCount = total,
                    successCount = success,
                    failedCount = failed,
                    message = "Searching LRCLIB & OpenLyrics fallback APIs..."
                )

                try {
                    val res = lyricsRepo.fetchLyricsForTrack(track, forceRefresh = true)
                    when (res) {
                        is com.echo.musicplayer.lyrics.repository.LyricsFetchResult.Success -> {
                            if (res.lyrics.completeness == LyricsCompleteness.COMPLETE && res.lyrics.lines.size >= 5) {
                                success++
                            } else {
                                failed++
                            }
                        }
                        else -> {
                            failed++
                        }
                    }
                } catch (e: Exception) {
                    failed++
                    lastError = e.message ?: e::class.simpleName
                }

                delay(40)
            }

            if (success == 0 && failed > 0 && lastError != null && (lastError.contains("host", ignoreCase = true) || lastError.contains("network", ignoreCase = true) || lastError.contains("permission", ignoreCase = true) || lastError.contains("connect", ignoreCase = true))) {
                _lyricsDownloaderStatus.value = DownloaderStatus.Error("Network error: $lastError. Please check device internet connection.")
            } else {
                val summaryMsg = if (failed == 0) {
                    "All $total songs have complete verified lyrics cached locally!"
                } else {
                    "Completed: $success full lyrics cached, $failed unavailable or partial"
                }

                _lyricsDownloaderStatus.value = DownloaderStatus.Completed(
                    totalCount = total,
                    successCount = success,
                    failedCount = failed,
                    message = summaryMsg
                )
            }
            updateSummaryMetrics()
        }
    }

    fun cancelLyricsDownload() {
        lyricsDownloadJob?.cancel()
        _lyricsDownloaderStatus.value = DownloaderStatus.Idle
    }

    fun startAllDownloads() {
        startSongCoverDownload()
        startArtistCoverDownload()
        startLyricsDownload()
    }

    private suspend fun indexArtistBios(tracks: List<Track>) {
        val bios = mutableMapOf<String, ArtistBioInfo>()
        val artistNames = (tracks.map { it.artist } + listOf("Drake", "Fujii Kaze", "Izzamuzzic", "Kordhell", "Manu Chao", "The Weeknd", "Dua Lipa", "Mr.Kitty", "M83", "HOME"))
            .distinct()
            .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }

        for (artistName in artistNames) {
            var bio: ArtistBioInfo? = null
            if (_isNetworkAllowed.value) {
                try {
                    bio = wikipediaProvider.getArtistInfo(artistName)
                } catch (_: Exception) {}
            }
            if (bio == null) {
                bio = echoCuratedProvider.getArtistInfo(artistName)
            }
            if (bio != null) {
                bios[artistName.lowercase()] = bio
                cache.cacheArtistBio(artistName, bio)
            }
        }
        _artistBios.value = bios
    }

    private fun updateSummaryMetrics() {
        val s = _suggestions.value
        val current = _summary.value
        val approved = s.count { it.status == SuggestionStatus.APPROVED }
        val pending = s.count { it.status == SuggestionStatus.PENDING }

        val allTracks = repository.tracks.value
        val lyricsRepo = LyricsRepository.instance
        var totalFieldScore = 0
        for (trk in allTracks) {
            var trackScore = 0
            if (trk.title.isNotBlank() && !trk.title.startsWith("Unknown")) trackScore += 20
            if (trk.artist.isNotBlank() && !trk.artist.startsWith("Unknown")) trackScore += 20
            if (trk.album.isNotBlank() && !trk.album.startsWith("Unknown")) trackScore += 20
            if (trk.artworkType.isNotBlank() || trk.artworkUri.isNotBlank()) trackScore += 20
            if (lyricsRepo.getLyricsForTrack(trk) != null) trackScore += 20
            totalFieldScore += trackScore
        }
        val health = if (allTracks.isNotEmpty()) {
            (totalFieldScore / allTracks.size).coerceIn(0, 100)
        } else 100

        val remainingMissingArtwork = allTracks.count { it.artworkType.isBlank() && it.artworkUri.isBlank() }
        val remainingMissingMeta = allTracks.count { it.year <= 0 || it.album.isBlank() || it.title.isBlank() }

        _summary.value = current.copy(
            totalTracks = allTracks.size,
            suggestionsApprovedCount = approved,
            suggestionsPendingCount = pending,
            missingArtworkCount = remainingMissingArtwork,
            missingMetadataCount = remainingMissingMeta,
            healthScorePercent = health
        )
    }

    private fun loadInitialDemoAnalysis() {
        val allTracks = repository.tracks.value
        if (allTracks.isNotEmpty()) {
            startAnalysis(allTracks)
        }
    }

    companion object {
        val instance by lazy { EchoAIEnrichmentManager() }
    }
}
