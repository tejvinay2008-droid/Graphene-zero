package com.echo.musicplayer.recap

import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.HistoryItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.platform.localTimeParts
import com.echo.musicplayer.platform.monthDisplayName
import kotlin.math.roundToInt

data class RecapPlayEvent(
    val trackId: String,
    val playedAtMs: Long,
    val durationSec: Int
)

data class RecapTrackRank(
    val track: Track,
    val playCount: Int,
    val totalMinutes: Int
)

data class RecapArtistRank(
    val artistName: String,
    val artworkUri: String,
    val playCount: Int,
    val totalSeconds: Int
) {
    val durationLabel: String
        get() {
            val mins = (totalSeconds / 60).coerceAtLeast(1)
            val hrs = mins / 60
            val rem = mins % 60
            return if (hrs > 0) "${hrs}h ${rem}m" else "${mins}m"
        }
}

data class RecapAlbumRank(
    val albumTitle: String,
    val artistName: String,
    val artworkUri: String,
    val playCount: Int
)

data class MonthlyRecapSummary(
    val year: Int,
    val month: Int,
    val monthName: String,
    val trackCount: Int,
    val totalPlays: Int,
    val totalMinutes: Int,
    val rankedTracks: List<RecapTrackRank>,
    val gradientStartHex: Long,
    val gradientEndHex: Long
)

data class WrappedArchetype(
    val title: String,
    val headlineInsight: String
)

data class WrappedRecapSummary(
    val year: Int,
    val totalPlays: Int,
    val totalMinutes: Int,
    val uniqueArtistsCount: Int,
    val activeDaysCount: Int,
    val daysInYear: Int,
    val topTracks: List<RecapTrackRank>,
    val topArtists: List<RecapArtistRank>,
    val topAlbums: List<RecapAlbumRank>,
    val hourlyCounts: List<Int>, // always 24 entries (0..23)
    val peakHour: Int,
    val peakWindowLabel: String,
    val peakWindowPersona: String,
    val peakWindowPercent: Int,
    val radarConsistency: Float,
    val radarDiscovery: Float,
    val radarDiversity: Float,
    val radarConcentration: Float,
    val radarReplay: Float,
    val archetype: WrappedArchetype,
    val monthlyRecaps: List<MonthlyRecapSummary>,
    val collageArtUris: List<String>
) {
    val hasListeningData: Boolean get() = totalPlays > 0 && topTracks.isNotEmpty()
}

object RecapAnalyticsEngine {

    private val MONTH_GRADIENTS = listOf(
        0xFF2820D8L to 0xFF3E68FFL, // Deep electric indigo
        0xFF6B24E6L to 0xFF5A52F2L, // Violet pulse
        0xFF009B8DL to 0xFF7BE82EL, // Aurora emerald-lime
        0xFF008862L to 0xFFA2EA65L, // Spring moss
        0xFFF6AE90L to 0xFFD93F87L, // Peach rose
        0xFFDA7A36L to 0xFF19958CL, // Sunset teal
        0xFF3C6E9AL to 0xFF2D436BL  // Dusk ocean
    )

    fun buildSummary(
        events: List<RecapPlayEvent>,
        historyItems: List<HistoryItem>,
        mostListened: List<MusicRepository.MostListenedTrackEntry>,
        libraryTracks: List<Track>,
        nowMs: Long = currentTimeMillis()
    ): WrappedRecapSummary {
        val nowParts = localTimeParts(nowMs)
        val currentYear = nowParts.year

        // Build canonical lookup pool for track metadata & artwork
        val trackById = linkedMapOf<String, Track>()
        libraryTracks.forEach { if (it.id.isNotBlank() && it.id != "none") trackById[it.id] = it }
        mostListened.forEach { if (it.track.id.isNotBlank() && it.track.id != "none") trackById[it.track.id] = it.track }
        historyItems.forEach { if (it.track.id.isNotBlank() && it.track.id != "none") trackById[it.track.id] = it.track }

        // Combine persisted timed events with synthetic fallback events for pre-existing plays
        val recordedIdsCount = mutableMapOf<String, Int>()
        events.forEach { ev ->
            if (ev.trackId.isNotBlank()) {
                recordedIdsCount[ev.trackId] = (recordedIdsCount[ev.trackId] ?: 0) + 1
            }
        }

        val combinedEvents = ArrayList<RecapPlayEvent>(events.size + historyItems.size * 2)
        combinedEvents.addAll(events)

        historyItems.forEach { item ->
            val trackId = item.track.id
            if (trackId.isBlank() || trackId == "none") return@forEach
            val existingForTrack = recordedIdsCount[trackId] ?: 0
            val missingPlays = (item.playCount.coerceAtLeast(1) - existingForTrack).coerceAtLeast(0)
            val baseTs = if (item.playedAtMs > 0L) item.playedAtMs else nowMs
            val dur = item.track.durationSeconds.coerceAtLeast(60)
            repeat(missingPlays.coerceAtMost(40)) { idx ->
                val offsetMs = idx * (dur.toLong() * 1000L + 15_000L)
                combinedEvents.add(
                    RecapPlayEvent(
                        trackId = trackId,
                        playedAtMs = (baseTs - offsetMs).coerceAtLeast(1L),
                        durationSec = dur
                    )
                )
            }
            if (missingPlays > 0) {
                recordedIdsCount[trackId] = existingForTrack + missingPlays
            }
        }

        mostListened.forEach { entry ->
            val trackId = entry.track.id
            if (trackId.isBlank() || trackId == "none") return@forEach
            val existingForTrack = recordedIdsCount[trackId] ?: 0
            val missingPlays = (entry.playCount.coerceAtLeast(1) - existingForTrack).coerceAtLeast(0)
            val baseTs = if (entry.lastPlayedAtMs > 0L) entry.lastPlayedAtMs else nowMs
            val dur = entry.track.durationSeconds.coerceAtLeast(60)
            repeat(missingPlays.coerceAtMost(40)) { idx ->
                combinedEvents.add(
                    RecapPlayEvent(
                        trackId = trackId,
                        playedAtMs = (baseTs - idx * 3600_000L).coerceAtLeast(1L),
                        durationSec = dur
                    )
                )
            }
            if (missingPlays > 0) {
                recordedIdsCount[trackId] = existingForTrack + missingPlays
            }
        }

        // Filter to target year events (fall back to all events if year slice empty)
        val yearEvents = combinedEvents
            .filter { ev ->
                val parts = localTimeParts(ev.playedAtMs)
                parts.year == currentYear && trackById.containsKey(ev.trackId)
            }
            .ifEmpty {
                combinedEvents.filter { ev -> trackById.containsKey(ev.trackId) }
            }

        val totalPlays = yearEvents.size
        val totalSeconds = yearEvents.sumOf { ev ->
            val t = trackById[ev.trackId]
            ev.durationSec.coerceAtLeast(t?.durationSeconds ?: 0).coerceAtLeast(30)
        }
        val totalMinutes = (totalSeconds / 60).coerceAtLeast(if (totalPlays > 0) 1 else 0)

        val uniqueDaysSet = mutableSetOf<String>()
        val hourBuckets = IntArray(24)
        val trackPlayCounts = mutableMapOf<String, Int>()
        val trackSeconds = mutableMapOf<String, Int>()
        val artistPlayCounts = mutableMapOf<String, Int>()
        val artistSeconds = mutableMapOf<String, Int>()
        val artistArt = mutableMapOf<String, String>()
        val albumPlayCounts = mutableMapOf<String, Int>()
        val albumMeta = mutableMapOf<String, Pair<String, String>>() // albumKey -> (artist, artwork)
        val albumDisplayName = mutableMapOf<String, String>()

        // Month bucket maps: (year, month) -> list of events
        val monthBuckets = linkedMapOf<Pair<Int, Int>, MutableList<RecapPlayEvent>>()

        yearEvents.forEach { ev ->
            val trk = trackById[ev.trackId] ?: return@forEach
            val parts = localTimeParts(ev.playedAtMs)
            uniqueDaysSet.add("${parts.year}-${parts.month}-${parts.dayOfMonth}")
            val h = parts.hourOfDay.coerceIn(0, 23)
            hourBuckets[h] = hourBuckets[h] + 1

            val sec = ev.durationSec.coerceAtLeast(trk.durationSeconds).coerceAtLeast(30)
            trackPlayCounts[trk.id] = (trackPlayCounts[trk.id] ?: 0) + 1
            trackSeconds[trk.id] = (trackSeconds[trk.id] ?: 0) + sec

            val artistKey = trk.artist.trim().ifBlank { "Unknown Artist" }
            artistPlayCounts[artistKey] = (artistPlayCounts[artistKey] ?: 0) + 1
            artistSeconds[artistKey] = (artistSeconds[artistKey] ?: 0) + sec
            if (artistArt[artistKey].isNullOrBlank() && trk.artworkUri.isNotBlank()) {
                artistArt[artistKey] = trk.artworkUri
            }

            val rawAlbum = trk.album.trim().ifBlank { trk.title.trim() }
            val albumKey = rawAlbum.lowercase()
            if (rawAlbum.isNotBlank()) {
                if (!albumDisplayName.containsKey(albumKey)) {
                    albumDisplayName[albumKey] = rawAlbum
                }
                albumPlayCounts[albumKey] = (albumPlayCounts[albumKey] ?: 0) + 1
                val curMeta = albumMeta[albumKey]
                if (curMeta == null || (curMeta.second.isBlank() && trk.artworkUri.isNotBlank())) {
                    albumMeta[albumKey] = artistKey to trk.artworkUri
                }
            }

            monthBuckets.getOrPut(parts.year to parts.month) { mutableListOf() }.add(ev)
        }

        val topTracks = trackPlayCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { trackSeconds[it.key] ?: 0 })
            .mapNotNull { entry ->
                val trk = trackById[entry.key] ?: return@mapNotNull null
                RecapTrackRank(
                    track = trk,
                    playCount = entry.value,
                    totalMinutes = ((trackSeconds[entry.key] ?: 0) / 60).coerceAtLeast(1)
                )
            }
            .take(5)

        val topArtists = artistPlayCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { artistSeconds[it.key] ?: 0 })
            .map { entry ->
                RecapArtistRank(
                    artistName = entry.key,
                    artworkUri = artistArt[entry.key].orEmpty(),
                    playCount = entry.value,
                    totalSeconds = artistSeconds[entry.key] ?: 0
                )
            }
            .take(5)

        val topAlbums = albumPlayCounts.entries
            .sortedByDescending { it.value }
            .map { entry ->
                val meta = albumMeta[entry.key]
                RecapAlbumRank(
                    albumTitle = albumDisplayName[entry.key] ?: "Top Selection",
                    artistName = meta?.first ?: "Various Artists",
                    artworkUri = meta?.second.orEmpty(),
                    playCount = entry.value
                )
            }
            .take(5)

        // Peak hour & listening window analysis
        var peakHour = 21
        var peakCount = -1
        for (h in 0 until 24) {
            if (hourBuckets[h] > peakCount) {
                peakCount = hourBuckets[h]
                peakHour = h
            }
        }
        val (peakWindowPersona, peakWindowLabel, windowHours) = when (peakHour) {
            in 5..11 -> Triple("a morning listener", "5 AM and 12 PM", (5..11).toList())
            in 12..17 -> Triple("an afternoon listener", "12 PM and 6 PM", (12..17).toList())
            in 18..23 -> Triple("an evening listener", "6 PM and 12 AM", (18..23).toList())
            else -> Triple("a late-night listener", "12 AM and 5 AM", (0..4).toList())
        }
        val windowSum = windowHours.sumOf { hourBuckets[it] }
        val peakWindowPercent = if (totalPlays > 0) {
            ((windowSum.toFloat() / totalPlays.toFloat()) * 100f).roundToInt().coerceIn(1, 100)
        } else 0

        // 5-axis radar dimensions (0.18f..1.0f normalized for balanced visual pentagon)
        val uniqueTracksCount = trackPlayCounts.size
        val uniqueArtistsCount = artistPlayCounts.size
        val activeDaysCount = uniqueDaysSet.size

        val consistencyScore = ((activeDaysCount.toFloat() / 30f).coerceIn(0.15f, 1f))
        val discoveryScore = if (totalPlays > 0) {
            (uniqueTracksCount.toFloat() / totalPlays.toFloat() * 1.35f).coerceIn(0.2f, 1f)
        } else 0.25f
        val diversityScore = if (uniqueTracksCount > 0) {
            (uniqueArtistsCount.toFloat() / uniqueTracksCount.toFloat()).coerceIn(0.2f, 1f)
        } else 0.25f
        val top1ArtistShare = if (totalPlays > 0 && topArtists.isNotEmpty()) {
            topArtists.first().playCount.toFloat() / totalPlays.toFloat()
        } else 0f
        val concentrationScore = (top1ArtistShare * 2.2f).coerceIn(0.18f, 1f)
        val avgPlaysPerTrack = if (uniqueTracksCount > 0) totalPlays.toFloat() / uniqueTracksCount.toFloat() else 1f
        val replayScore = ((avgPlaysPerTrack - 1f) / 6f + 0.28f).coerceIn(0.2f, 1f)

        val archetype = resolveArchetype(
            consistency = consistencyScore,
            discovery = discoveryScore,
            diversity = diversityScore,
            concentration = concentrationScore,
            replay = replayScore,
            uniqueArtistsCount = uniqueArtistsCount,
            topArtistName = topArtists.firstOrNull()?.artistName.orEmpty(),
            peakHour = peakHour
        )

        // Monthly Recap cards: current month backwards (include active months + recent fallback months up to 7 cards)
        val orderedMonths = buildList {
            for (offset in 0 until 7) {
                var m = nowParts.month - offset
                var y = nowParts.year
                while (m <= 0) {
                    m += 12
                    y -= 1
                }
                add(y to m)
            }
            monthBuckets.keys
                .sortedWith(compareByDescending<Pair<Int, Int>> { it.first }.thenByDescending { it.second })
                .forEach { key ->
                    if (!contains(key)) add(key)
                }
        }.take(7)

        val monthlyRecaps = orderedMonths.mapIndexed { idx, (y, m) ->
            val monthEvents = monthBuckets[y to m].orEmpty()
            val mCounts = mutableMapOf<String, Int>()
            val mSecs = mutableMapOf<String, Int>()
            monthEvents.forEach { ev ->
                val trk = trackById[ev.trackId] ?: return@forEach
                mCounts[trk.id] = (mCounts[trk.id] ?: 0) + 1
                mSecs[trk.id] = (mSecs[trk.id] ?: 0) + ev.durationSec.coerceAtLeast(trk.durationSeconds).coerceAtLeast(30)
            }
            val ranked = mCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { mSecs[it.key] ?: 0 })
                .mapNotNull { entry ->
                    val trk = trackById[entry.key] ?: return@mapNotNull null
                    RecapTrackRank(
                        track = trk,
                        playCount = entry.value,
                        totalMinutes = ((mSecs[entry.key] ?: 0) / 60).coerceAtLeast(1)
                    )
                }
            val grad = MONTH_GRADIENTS[idx % MONTH_GRADIENTS.size]
            val monthMinutes = (mSecs.values.sum() / 60).coerceAtLeast(if (monthEvents.isNotEmpty()) 1 else 0)
            MonthlyRecapSummary(
                year = y,
                month = m,
                monthName = monthDisplayName(m),
                trackCount = ranked.size,
                totalPlays = monthEvents.size,
                totalMinutes = monthMinutes,
                rankedTracks = ranked,
                gradientStartHex = grad.first,
                gradientEndHex = grad.second
            )
        }

        val collageArtUris = (topTracks.map { it.track.artworkUri } +
            historyItems.map { it.track.artworkUri } +
            libraryTracks.map { it.artworkUri })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(12)

        return WrappedRecapSummary(
            year = currentYear,
            totalPlays = totalPlays,
            totalMinutes = totalMinutes,
            uniqueArtistsCount = uniqueArtistsCount,
            activeDaysCount = activeDaysCount,
            daysInYear = nowParts.daysInYear,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums,
            hourlyCounts = hourBuckets.toList(),
            peakHour = peakHour,
            peakWindowLabel = peakWindowLabel,
            peakWindowPersona = peakWindowPersona,
            peakWindowPercent = peakWindowPercent,
            radarConsistency = consistencyScore,
            radarDiscovery = discoveryScore,
            radarDiversity = diversityScore,
            radarConcentration = concentrationScore,
            radarReplay = replayScore,
            archetype = archetype,
            monthlyRecaps = monthlyRecaps,
            collageArtUris = collageArtUris
        )
    }

    private fun resolveArchetype(
        consistency: Float,
        discovery: Float,
        diversity: Float,
        concentration: Float,
        replay: Float,
        uniqueArtistsCount: Int,
        topArtistName: String,
        peakHour: Int
    ): WrappedArchetype {
        return when {
            discovery >= 0.72f && diversity >= 0.65f -> WrappedArchetype(
                title = "THE EXPLORER",
                headlineInsight = "You spanned $uniqueArtistsCount artists and kept discovering new sounds across your queue."
            )
            concentration >= 0.68f && topArtistName.isNotBlank() -> WrappedArchetype(
                title = "THE DEVOTEE",
                headlineInsight = "$topArtistName anchored your heavy rotation with focused, loyal replay sessions."
            )
            replay >= 0.70f -> WrappedArchetype(
                title = "THE REPEATER",
                headlineInsight = "When a track hits right, you keep it spinning back-to-back until you know every second."
            )
            peakHour >= 22 || peakHour <= 4 -> WrappedArchetype(
                title = "THE NIGHT OWL",
                headlineInsight = "Your best listening rituals come alive late at night when everything else winds down."
            )
            consistency >= 0.70f -> WrappedArchetype(
                title = "THE DAILY RITUALIST",
                headlineInsight = "Music is part of your everyday cadence — steady, intentional, and always queued."
            )
            else -> WrappedArchetype(
                title = "THE CURATOR",
                headlineInsight = "You balance trusted favourites with fresh tracks to craft a signature personal rotation."
            )
        }
    }
}
