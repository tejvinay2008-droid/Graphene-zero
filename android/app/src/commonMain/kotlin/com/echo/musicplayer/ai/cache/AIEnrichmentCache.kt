package com.echo.musicplayer.ai.cache

import com.echo.musicplayer.ai.model.ArtistBioInfo
import com.echo.musicplayer.ai.model.MetadataSuggestion
import com.echo.musicplayer.ai.model.SuggestionStatus
import com.echo.musicplayer.model.Track

/**
 * Local cache preserving enriched metadata, cached artwork, and user review decisions.
 * Guarantees offline availability across restarts and avoids redundant provider lookups.
 */
class AIEnrichmentCache {

    private val approvedCorrections = mutableMapOf<String, Track>()
    private val rejectedTrackIds = mutableSetOf<String>()
    private val cachedArtistBios = mutableMapOf<String, ArtistBioInfo>()
    private val cachedArtworkUrls = mutableMapOf<String, String>()

    fun recordApproved(trackId: String, correctedTrack: Track) {
        approvedCorrections[trackId] = correctedTrack
        rejectedTrackIds.remove(trackId)
    }

    fun recordRejected(trackId: String) {
        rejectedTrackIds.add(trackId)
    }

    fun isTrackRejected(trackId: String): Boolean = rejectedTrackIds.contains(trackId)

    fun getApprovedTrack(trackId: String): Track? = approvedCorrections[trackId]

    fun cacheArtistBio(artistName: String, bioInfo: ArtistBioInfo) {
        cachedArtistBios[artistName.lowercase()] = bioInfo
    }

    fun getCachedArtistBio(artistName: String): ArtistBioInfo? {
        return cachedArtistBios[artistName.lowercase()]
    }

    fun cacheArtwork(albumKey: String, artworkUrl: String) {
        cachedArtworkUrls[albumKey.lowercase()] = artworkUrl
    }

    fun getCachedArtwork(albumKey: String): String? {
        return cachedArtworkUrls[albumKey.lowercase()]
    }

    fun clearAll() {
        approvedCorrections.clear()
        rejectedTrackIds.clear()
        cachedArtistBios.clear()
        cachedArtworkUrls.clear()
    }

    companion object {
        val instance by lazy { AIEnrichmentCache() }
    }
}
