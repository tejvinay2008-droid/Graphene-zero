package com.echo.musicplayer.music.search

import androidx.compose.ui.graphics.Color
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.RecentExclusionSnapshot
import com.echo.musicplayer.data.RecommendationSeed
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.image.ArtworkCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Dynamically refreshes Home recommendation shelves (For You, More Like Recent, Artist Mixes)
 * every time the user finishes/listens past threshold on 5 distinct tracks, seeded from the latest
 * 5 played songs while strictly excluding recently listened history.
 */
class HomeRecommendationService(
    private val ytmProvider: YouTubeMusicCatalogProvider,
    private val dispatchers: DispatcherProvider,
    private val repository: MusicRepository = MusicRepository.instance
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val refreshMutex = Mutex()
    private var observerJob: Job? = null
    @Volatile
    private var lastCompletedEpoch: Int = -1

    fun startObserving() {
        if (observerJob?.isActive == true) return
        observerJob = scope.launch {
            repository.isInitialLoadComplete.first { it }

            val initialEpoch = repository.recommendationBatchEpoch.value
            if (!repository.hasCachedRecommendationsForEpoch(initialEpoch)) {
                refreshForEpoch(initialEpoch)
            } else {
                lastCompletedEpoch = initialEpoch
                // Stale-while-revalidate: UI is already populated from persisted shelves;
                // silently revalidate recommendations in background once initial frame settles.
                kotlinx.coroutines.delay(1_200L)
                refreshForEpoch(initialEpoch, forceRefresh = true)
            }

            repository.recommendationBatchEpoch
                .collect { epoch ->
                    if (epoch != lastCompletedEpoch || !repository.hasCachedRecommendationsForEpoch(epoch)) {
                        refreshForEpoch(epoch)
                    }
                }
        }
    }

    suspend fun refreshForEpoch(epoch: Int, forceRefresh: Boolean = false) {
        refreshMutex.withLock {
            if (!forceRefresh && epoch == lastCompletedEpoch && repository.hasCachedRecommendationsForEpoch(epoch)) {
                return
            }

            val seeds = repository.getCurrentRecommendationSeeds(maxSeeds = 5)
            val exclusion = repository.buildRecentExclusionSnapshot(limit = 30)

            val radioResults = withTimeoutOrNull(8_000L) {
                if (seeds.isNotEmpty()) {
                    coroutineScope {
                        seeds.map { seed ->
                            async {
                                seed to fetchRadioOrFallbackTracks(seed)
                            }
                        }.awaitAll()
                    }
                } else {
                    fetchColdStartTracks()
                }
            }.orEmpty()

            val artistInputs = collectArtistSeeds(seeds)
            val prefs = EchoPreferencesManager.instance
            val preferredLanguages = prefs.preferredMusicLanguages.value
            val artistMixRaw = if (artistInputs.isNotEmpty()) {
                withTimeoutOrNull(8_000L) {
                    coroutineScope {
                        artistInputs.map { (artistId, artistName) ->
                            async {
                                when (val res = ytmProvider.fetchArtistTopTracks(artistId, artistName, limit = 8)) {
                                    is AppResult.Success -> res.data.second
                                    else -> emptyList()
                                }
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
            } else if (preferredLanguages.isNotEmpty()) {
                withTimeoutOrNull(7_000L) {
                    coroutineScope {
                        preferredLanguages.take(3).map { lang ->
                            async {
                                when (val res = ytmProvider.searchTracks(query = "$lang top hits", limit = 10)) {
                                    is AppResult.Success -> res.data.items
                                    else -> emptyList()
                                }
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
            } else {
                emptyList()
            }

            val seedArtistNames = (seeds.map { normalizeArtist(it.artistName) } +
                prefs.seedArtistNames.value.map { normalizeArtist(it) })
                .filter { it.isNotEmpty() && it != "unknown artist" }
                .toSet()

            val effectiveRadios = if (seeds.isEmpty() && preferredLanguages.isNotEmpty()) {
                val langRadios = withTimeoutOrNull(7_000L) {
                    coroutineScope {
                        preferredLanguages.take(3).map { lang ->
                            async {
                                when (val res = ytmProvider.searchTracks(query = "$lang popular music hits", limit = 12)) {
                                    is AppResult.Success -> res.data.items
                                    else -> emptyList()
                                }
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
                radioResults.map { it.second } + langRadios
            } else {
                radioResults.map { it.second }
            }

            val forYouOnline = blendCrossSeedTracks(
                seedRadios = effectiveRadios,
                seedArtists = seedArtistNames,
                exclusion = exclusion,
                limit = 25
            )

            val similarOnline = interleaveSeedRadios(
                seedRadios = effectiveRadios,
                exclusion = exclusion,
                limit = 20
            )

            val artistMixOnline = interleaveSeedRadios(
                seedRadios = artistMixRaw,
                exclusion = exclusion,
                limit = 20
            )

            if (forYouOnline.isNotEmpty() || similarOnline.isNotEmpty() || artistMixOnline.isNotEmpty()) {
                val forYouMapped = forYouOnline.map(::mapToRepoTrack)
                val similarMapped = similarOnline.map(::mapToRepoTrack)
                val artistMixMapped = artistMixOnline.map(::mapToRepoTrack)

                repository.updateBatchRecommendations(
                    epoch = epoch,
                    forYouTracks = forYouMapped,
                    similarTracks = similarMapped,
                    artistMixTracks = artistMixMapped
                )
                lastCompletedEpoch = epoch
            }
        }
    }

    private suspend fun fetchRadioOrFallbackTracks(seed: RecommendationSeed): List<OnlineTrack> {
        val vid = seed.videoId.trim().removePrefix("youtube_music_")
        if (vid.isNotEmpty()) {
            val radioRes = ytmProvider.fetchNextRelatedTracks(videoId = vid, limit = 12)
            if (radioRes is AppResult.Success && radioRes.data.isNotEmpty()) {
                return radioRes.data
            }
        }
        val query = "${seed.title} ${seed.artistName}".trim()
        if (query.isBlank()) return emptyList()
        return when (val searchRes = ytmProvider.searchTracks(query = query, limit = 10)) {
            is AppResult.Success -> searchRes.data.items
            else -> emptyList()
        }
    }

    private suspend fun fetchColdStartTracks(): List<Pair<RecommendationSeed?, List<OnlineTrack>>> {
        val queries = listOf("top 100 songs global", "youtube music charts trending hits")
        return coroutineScope {
            queries.map { q ->
                async {
                    val items = when (val res = ytmProvider.searchTracks(query = q, limit = 14)) {
                        is AppResult.Success -> res.data.items
                        else -> emptyList()
                    }
                    null to items
                }
            }.awaitAll()
        }
    }

    private fun collectArtistSeeds(seeds: List<RecommendationSeed>): List<Pair<String, String>> {
        val unique = linkedMapOf<String, Pair<String, String>>()
        for (seed in seeds) {
            val cleanName = seed.artistName.split(",", "&").firstOrNull()?.trim().orEmpty()
            if (cleanName.isBlank() || cleanName.equals("Unknown Artist", ignoreCase = true)) continue
            val key = cleanName.lowercase()
            if (!unique.containsKey(key)) {
                unique[key] = seed.artistBrowseId.trim() to cleanName
            }
            if (unique.size >= 3) break
        }
        if (unique.size < 3) {
            for (followed in repository.followedArtists.value) {
                val cleanName = followed.name.trim()
                if (cleanName.isBlank()) continue
                val key = cleanName.lowercase()
                if (!unique.containsKey(key)) {
                    val browseId = followed.id.removePrefix("youtube_music_").takeIf { it.startsWith("UC") }.orEmpty()
                    unique[key] = browseId to cleanName
                }
                if (unique.size >= 3) break
            }
        }
        if (unique.size < 3) {
            for (seedArtist in EchoPreferencesManager.instance.seedArtistNames.value) {
                val cleanName = seedArtist.trim()
                if (cleanName.isBlank()) continue
                val key = cleanName.lowercase()
                if (!unique.containsKey(key)) {
                    unique[key] = "" to cleanName
                }
                if (unique.size >= 4) break
            }
        }
        return unique.values.toList()
    }

    suspend fun searchArtistsForOnboarding(query: String, limit: Int = 18): List<OnlineArtist> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return withTimeoutOrNull(6_000L) {
            when (val res = ytmProvider.searchArtists(clean, limit = limit, offset = 0)) {
                is AppResult.Success -> res.data.items.distinctBy { normalizeArtist(it.name).ifEmpty { it.id } }
                else -> emptyList()
            }
        }.orEmpty()
    }

    suspend fun loadDefaultArtistsForLanguages(
        languages: List<String>,
        limit: Int = 18
    ): List<OnlineArtist> {
        val seedNames = buildDefaultArtistNamesForLanguages(languages)
        val fetched = withTimeoutOrNull(8_000L) {
            coroutineScope {
                seedNames.take(limit).map { name ->
                    async {
                        val items = when (val res = ytmProvider.searchArtists(name, limit = 3, offset = 0)) {
                            is AppResult.Success -> res.data.items
                            else -> emptyList()
                        }
                        items.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
                            ?: items.firstOrNull()
                            ?: OnlineArtist(
                                id = "seed_${normalizeArtist(name).replace(" ", "_")}",
                                provider = com.echo.musicplayer.music.domain.ProviderSource.YOUTUBE_MUSIC,
                                name = name
                            )
                    }
                }.awaitAll()
            }
        }.orEmpty()
        val deduped = fetched.distinctBy { normalizeArtist(it.name).ifEmpty { it.id } }
        val coverUris = deduped.mapNotNull { it.artworkUrl?.takeIf { u -> u.isNotBlank() } }
        if (coverUris.isNotEmpty()) {
            ArtworkCache.prefetchUris(coverUris, targetSizePx = ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX, maxItems = 24)
        }
        return deduped
    }

    suspend fun findSimilarArtistsForOnboarding(artist: OnlineArtist, limit: Int = 3): List<OnlineArtist> {
        val baseKey = normalizeArtist(artist.name)
        return withTimeoutOrNull(6_000L) {
            val topTracks = when (val topRes = ytmProvider.fetchArtistTopTracks(artist.id, artist.name, limit = 4)) {
                is AppResult.Success -> topRes.data.second
                else -> emptyList()
            }
            val seedVideoId = topTracks.firstOrNull()?.id?.trim().orEmpty()
            val candidateNames = linkedSetOf<String>()
            if (seedVideoId.isNotEmpty()) {
                val related = when (val relRes = ytmProvider.fetchNextRelatedTracks(seedVideoId, limit = 16)) {
                    is AppResult.Success -> relRes.data
                    else -> emptyList()
                }
                for (trk in related) {
                    val primary = trk.artistName.split(",", "&", "•", "·").firstOrNull()?.trim().orEmpty()
                    val norm = normalizeArtist(primary)
                    if (norm.isNotEmpty() && norm != baseKey && norm != "various artists" && norm != "unknown artist") {
                        candidateNames.add(primary)
                    }
                    if (candidateNames.size >= limit + 1) break
                }
            }
            if (candidateNames.isEmpty()) {
                val direct = when (val res = ytmProvider.searchArtists("${artist.name} mix", limit = limit + 3, offset = 0)) {
                    is AppResult.Success -> res.data.items
                    else -> emptyList()
                }
                val filtered = direct
                    .filter { normalizeArtist(it.name) != baseKey }
                    .distinctBy { normalizeArtist(it.name) }
                    .take(limit)
                if (filtered.isNotEmpty()) return@withTimeoutOrNull filtered
            }
            coroutineScope {
                candidateNames.take(limit).map { relatedName ->
                    async {
                        val found = when (val res = ytmProvider.searchArtists(relatedName, limit = 2, offset = 0)) {
                            is AppResult.Success -> res.data.items
                            else -> emptyList()
                        }
                        found.firstOrNull { normalizeArtist(it.name) != baseKey }
                            ?: OnlineArtist(
                                id = "seed_${normalizeArtist(relatedName).replace(" ", "_")}",
                                provider = com.echo.musicplayer.music.domain.ProviderSource.YOUTUBE_MUSIC,
                                name = relatedName
                            )
                    }
                }.awaitAll()
            }.filter { normalizeArtist(it.name) != baseKey }
                .distinctBy { normalizeArtist(it.name) }
                .take(limit)
        }.orEmpty()
    }

    suspend fun seedFromOnboarding(
        selectedArtists: List<OnlineArtist>,
        selectedLanguages: List<String>
    ) {
        val cleanArtists = selectedArtists.distinctBy { normalizeArtist(it.name).ifEmpty { it.id } }
        val cleanLanguages = selectedLanguages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        EchoPreferencesManager.instance.setTasteOnboardingSelections(
            languages = cleanLanguages,
            artistNames = cleanArtists.map { it.name }
        )
        if (cleanArtists.isNotEmpty()) {
            repository.seedOnboardingFollowedArtists(cleanArtists)
        }

        refreshMutex.withLock {
            val artistStreams = withTimeoutOrNull(10_000L) {
                coroutineScope {
                    cleanArtists.take(6).map { artist ->
                        async {
                            when (val res = ytmProvider.fetchArtistTopTracks(artist.id, artist.name, limit = 8)) {
                                is AppResult.Success -> res.data.second
                                else -> emptyList()
                            }
                        }
                    }.awaitAll()
                }
            }.orEmpty()

            val primaryRadioSeeds = artistStreams.mapNotNull { it.firstOrNull()?.id?.trim()?.takeIf(String::isNotEmpty) }.take(3)
            val similarRadios = if (primaryRadioSeeds.isNotEmpty()) {
                withTimeoutOrNull(7_000L) {
                    coroutineScope {
                        primaryRadioSeeds.map { vid ->
                            async {
                                when (val res = ytmProvider.fetchNextRelatedTracks(vid, limit = 12)) {
                                    is AppResult.Success -> res.data
                                    else -> emptyList()
                                }
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
            } else {
                emptyList()
            }

            val languageHits = if (cleanLanguages.isNotEmpty()) {
                withTimeoutOrNull(8_000L) {
                    coroutineScope {
                        cleanLanguages.take(4).map { lang ->
                            async {
                                when (val res = ytmProvider.searchTracks(query = "$lang top songs hits", limit = 10)) {
                                    is AppResult.Success -> res.data.items
                                    else -> emptyList()
                                }
                            }
                        }.awaitAll()
                    }
                }.orEmpty()
            } else {
                emptyList()
            }

            val exclusion = repository.buildRecentExclusionSnapshot(limit = 30)
            val pickedArtistKeys = cleanArtists.map { normalizeArtist(it.name) }.filter { it.isNotEmpty() }.toSet()

            val forYouRaw = blendCrossSeedTracks(
                seedRadios = artistStreams + languageHits,
                seedArtists = pickedArtistKeys,
                exclusion = exclusion,
                limit = 25
            ).ifEmpty {
                interleaveSeedRadios(artistStreams + languageHits, exclusion, 25)
            }

            val similarRaw = interleaveSeedRadios(
                seedRadios = similarRadios.ifEmpty { artistStreams },
                exclusion = exclusion,
                limit = 20
            )

            val artistMixRaw = interleaveSeedRadios(
                seedRadios = languageHits.ifEmpty { artistStreams },
                exclusion = exclusion,
                limit = 20
            )

            val fallbackRaw = if (forYouRaw.isEmpty() && similarRaw.isEmpty() && artistMixRaw.isEmpty()) {
                withTimeoutOrNull(7_000L) {
                    fetchColdStartTracks().flatMap { it.second }
                }.orEmpty()
            } else emptyList()

            val effectiveForYou = (if (forYouRaw.isNotEmpty()) forYouRaw else fallbackRaw).map(::mapToRepoTrack)
            val effectiveSimilar = if (similarRaw.isNotEmpty()) {
                similarRaw.map(::mapToRepoTrack)
            } else {
                effectiveForYou
            }
            val effectiveArtistMix = if (artistMixRaw.isNotEmpty()) {
                artistMixRaw.map(::mapToRepoTrack)
            } else {
                effectiveForYou
            }

            val primaryArtistName = cleanArtists.firstOrNull()?.name?.trim().orEmpty()
            val primaryLangName = cleanLanguages.firstOrNull()?.trim().orEmpty()
            repository.setOnboardingShelfLabels(
                similarLabel = if (primaryArtistName.isNotEmpty()) "More Like $primaryArtistName" else null,
                artistMixLabel = if (primaryLangName.isNotEmpty()) "$primaryLangName Hits" else null
            )

            val epoch = repository.recommendationBatchEpoch.value
            if (effectiveForYou.isNotEmpty() || effectiveSimilar.isNotEmpty() || effectiveArtistMix.isNotEmpty()) {
                repository.updateBatchRecommendations(
                    epoch = epoch,
                    forYouTracks = effectiveForYou,
                    similarTracks = effectiveSimilar,
                    artistMixTracks = effectiveArtistMix
                )
                lastCompletedEpoch = epoch
                repository.seedInitialCurrentTrackIfUnset(
                    topTrack = effectiveForYou.firstOrNull(),
                    queue = effectiveForYou
                )
            }
        }
    }

    suspend fun seedTrendingFallback() {
        EchoPreferencesManager.instance.setHasCompletedTasteOnboarding(true)
        repository.setOnboardingShelfLabels(similarLabel = null, artistMixLabel = null)
        val epoch = repository.recommendationBatchEpoch.value
        refreshForEpoch(epoch = epoch, forceRefresh = true)
        val currentForYou = repository.recommendedTracks.value
        repository.seedInitialCurrentTrackIfUnset(
            topTrack = currentForYou.firstOrNull(),
            queue = currentForYou
        )
    }

    private fun buildDefaultArtistNamesForLanguages(languages: List<String>): List<String> {
        val byLanguage = mapOf(
            "English" to listOf("The Weeknd", "Taylor Swift", "Billie Eilish", "Kendrick Lamar", "Drake", "Arctic Monkeys"),
            "Hindi" to listOf("Arijit Singh", "A.R. Rahman", "Pritam", "Shreya Ghoshal", "Atif Aslam", "Anuv Jain"),
            "Telugu" to listOf("Anirudh Ravichander", "Sid Sriram", "Devi Sri Prasad", "Thaman S", "Armaan Malik", "Shreya Ghoshal"),
            "Tamil" to listOf("Anirudh Ravichander", "A.R. Rahman", "Yuvan Shankar Raja", "Harris Jayaraj", "Sid Sriram", "G.V. Prakash Kumar"),
            "Punjabi" to listOf("Diljit Dosanjh", "AP Dhillon", "Sidhu Moose Wala", "Karan Aujla", "Shubh", "Guru Randhawa"),
            "Korean" to listOf("BTS", "BLACKPINK", "NewJeans", "Stray Kids", "IU", "Jungkook"),
            "Spanish" to listOf("Bad Bunny", "Karol G", "Shakira", "Feid", "Peso Pluma", "Rosalia"),
            "Japanese" to listOf("YOASOBI", "Kenshi Yonezu", "Ado", "Fujii Kaze", "LiSA", "King Gnu"),
            "Instrumental" to listOf("Hans Zimmer", "Ludwig Goransson", "Joep Beving", "Nujabes", "Yiruma", "Ólafur Arnalds")
        )
        val result = linkedSetOf<String>()
        for (lang in languages) {
            val normalized = lang.substringBefore("(").trim()
            byLanguage.entries.firstOrNull { it.key.equals(normalized, ignoreCase = true) }?.value?.forEach {
                result.add(it)
            }
        }
        if (result.isEmpty()) {
            listOf(
                "The Weeknd", "Arijit Singh", "Anirudh Ravichander", "Billie Eilish",
                "Diljit Dosanjh", "BTS", "Bad Bunny", "Taylor Swift", "YOASOBI",
                "Kendrick Lamar", "A.R. Rahman", "NewJeans"
            ).forEach { result.add(it) }
        }
        return result.toList()
    }

    private fun blendCrossSeedTracks(
        seedRadios: List<List<OnlineTrack>>,
        seedArtists: Set<String>,
        exclusion: RecentExclusionSnapshot,
        limit: Int
    ): List<OnlineTrack> {
        data class Scored(
            val track: OnlineTrack,
            var score: Int,
            val dedupeKey: String
        )

        val byKey = linkedMapOf<String, Scored>()
        seedRadios.forEachIndexed { radioIdx, list ->
            val seenInThisRadio = mutableSetOf<String>()
            list.forEachIndexed { pos, track ->
                if (repository.isRecentlyListenedCandidate(track.id, track.title, track.artistName, exclusion)) {
                    return@forEachIndexed
                }
                val key = dedupeKeyFor(track)
                if (!seenInThisRadio.add(key)) return@forEachIndexed

                val positionScore = (14 - pos).coerceAtLeast(1)
                val artistBoost = if (normalizeArtist(track.artistName) in seedArtists) 6 else 0
                val recencySeedBoost = (5 - radioIdx).coerceAtLeast(1)
                val existing = byKey[key]
                if (existing == null) {
                    byKey[key] = Scored(
                        track = track,
                        score = positionScore + artistBoost + recencySeedBoost,
                        dedupeKey = key
                    )
                } else {
                    // Cross-seed bonus when multiple seed radios agree on the same song
                    existing.score += 12 + positionScore
                }
            }
        }

        val sorted = byKey.values.sortedByDescending { it.score }
        val result = mutableListOf<OnlineTrack>()
        val perArtistCounts = mutableMapOf<String, Int>()
        val deferred = mutableListOf<OnlineTrack>()

        for (item in sorted) {
            val artistKey = normalizeArtist(item.track.artistName).ifEmpty { item.track.id }
            val count = perArtistCounts[artistKey] ?: 0
            if (count < 3) {
                result.add(item.track)
                perArtistCounts[artistKey] = count + 1
                if (result.size >= limit) break
            } else {
                deferred.add(item.track)
            }
        }
        if (result.size < limit && deferred.isNotEmpty()) {
            for (extra in deferred) {
                result.add(extra)
                if (result.size >= limit) break
            }
        }
        return result
    }

    private fun interleaveSeedRadios(
        seedRadios: List<List<OnlineTrack>>,
        exclusion: RecentExclusionSnapshot,
        limit: Int
    ): List<OnlineTrack> {
        val result = mutableListOf<OnlineTrack>()
        val seenKeys = mutableSetOf<String>()
        val seenIds = mutableSetOf<String>()
        val maxLen = seedRadios.maxOfOrNull { it.size } ?: 0

        for (index in 0 until maxLen) {
            for (list in seedRadios) {
                val track = list.getOrNull(index) ?: continue
                if (repository.isRecentlyListenedCandidate(track.id, track.title, track.artistName, exclusion)) {
                    continue
                }
                val key = dedupeKeyFor(track)
                if (seenIds.add(track.id) && seenKeys.add(key)) {
                    result.add(track)
                    if (result.size >= limit) return result
                }
            }
        }
        return result
    }

    private fun dedupeKeyFor(track: OnlineTrack): String {
        val cleanTitle = track.title.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val artist = normalizeArtist(track.artistName)
        return "$cleanTitle||$artist"
    }

    private fun normalizeArtist(raw: String): String =
        raw.split(",", "&", "•", "·").firstOrNull().orEmpty()
            .lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun mapToRepoTrack(item: OnlineTrack): Track {
        val itemId = "youtube_music_${item.id}"
        val albumTitle = item.albumName.orEmpty().ifBlank { "Online" }
        return Track(
            id = itemId,
            title = item.title,
            artist = item.artistName,
            album = albumTitle,
            durationSeconds = (item.durationMs / 1000L).toInt().coerceAtLeast(0),
            audioFormat = "M4A",
            filePath = "",
            primaryColor = Color(0xFF2D2328),
            secondaryColor = Color(0xFF4C4B4D),
            isFavorite = repository.isFavoriteId(itemId),
            isExplicit = false,
            artworkType = "online",
            contentUri = "graphene-stream://YOUTUBE_MUSIC/${item.id}",
            albumId = albumTitle.hashCode().toLong(),
            artworkUri = item.artworkUrl.orEmpty(),
            artistBrowseId = item.artistId.orEmpty()
        )
    }
}
