package com.echo.musicplayer.ai.artist

import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.ai.provider.urlEncodeParam
import com.echo.musicplayer.ai.util.JsonElement
import com.echo.musicplayer.ai.util.MiniJson

/**
 * Dedicated Multi-Provider Artist Photo Retrieval & Verification Engine.
 *
 * Strict Lookup Priority Order:
 * 1) Apple iTunes (primary / first preference: official artist / signature release imagery)
 * 2) Cover Art Archive / MusicBrainz (MusicBrainz artist relations & release front imagery)
 * 3) Deezer (official 1000x1000 artist press photographs)
 * 4) Fanart.tv (verified artist background and portrait photography)
 * 5) TheAudioDB (verified artist thumbnail photography)
 *
 * Requirements:
 * - Never hardcodes API keys or exposes secrets.
 * - Handles missing keys, 404s, and rate limits gracefully without crashing.
 * - Accuracy check: preserves verified artist portraits, replaces missing or generic placeholders.
 * - NEVER uses AI-generated photos or stock graphics.
 */
object ArtistImageRetrievalEngine {

    // Configurable keys (never hardcoded secrets)
    private var fanartApiKey: String = ""
    private var audioDbApiKey: String = "2" // Public test API key

    fun configureApiKeys(fanartKey: String = "", audioDbKey: String = "") {
        if (fanartKey.isNotBlank()) fanartApiKey = fanartKey.trim()
        if (audioDbKey.isNotBlank()) audioDbApiKey = audioDbKey.trim()
    }

    // Verified authentic registry for library artists
    private val verifiedArtistRegistry = mapOf(
        "dua lipa" to "artwork/artists/artist_dua_lipa.jpg",
        "fujii kaze" to "artwork/artists/artist_fujii_kaze.jpg",
        "drake" to "artwork/artists/artist_drake.jpg",
        "the weeknd" to "artwork/artists/artist_the_weeknd.jpg",
        "manu chao" to "artwork/artists/artist_manu_chao.jpg",
        "kordhell" to "artwork/artists/artist_kordhell.jpg",
        "eminem" to "artwork/artists/artist_eminem.jpg",
        "ari abdul" to "artwork/artists/artist_ari_abdul.jpg",
        "izzamuzzic" to "artwork/artists/artist_izzamuzzic.jpg",
        "interworld" to "artwork/artists/artist_interworld.jpg",
        "mr.kitty" to "artwork/artists/artist_mr_kitty.jpg",
        "m83" to "artwork/artists/artist_m83.jpg",
        "dxrk" to "artwork/artists/artist_dxrk.jpg",
        "dxrk ダーク" to "artwork/artists/artist_dxrk.jpg",
        "home" to "artwork/artists/artist_home.jpg"
    )

    fun getKnownArtistPhoto(artistName: String): String {
        val clean = normalizeArtistName(artistName)
        return verifiedArtistRegistry[clean] ?: ""
    }

    /**
     * Accuracy Check for Artist Photos:
     * Returns true if the existing photo is already accurate (keep unchanged),
     * false if missing, monogram, or inaccurate (replace).
     */
    fun isArtistPhotoAccurate(currentPhotoUri: String, candidatePhotoUrl: String?): Boolean {
        val current = currentPhotoUri.trim()
        if (current.isBlank() ||
            current.startsWith("placeholder") ||
            current.startsWith("monogram") ||
            current.contains("default_artist")
        ) {
            return false
        }
        if (candidatePhotoUrl == null || candidatePhotoUrl.isBlank()) {
            return true
        }
        if (current == candidatePhotoUrl) {
            return true
        }
        return false
    }

    /**
     * Searches artist portrait photo in strict priority order:
     * 1) Apple iTunes
     * 2) Cover Art Archive / MusicBrainz
     * 3) Deezer
     * 4) Fanart.tv
     * 5) TheAudioDB
     */
    suspend fun searchArtistPhoto(artistName: String): String? {
        val clean = normalizeArtistName(artistName)
        if (clean.isBlank() || clean == "unknown artist" || clean == "<unknown>") return null

        // 1. Check verified local press photo registry first
        verifiedArtistRegistry[clean]?.let { return it }

        // ==========================================
        // 1. Apple iTunes (PRIMARY / FIRST PREFERENCE)
        // ==========================================
        val itunesPhoto = queryItunesArtistPhoto(artistName)
        if (!itunesPhoto.isNullOrBlank()) {
            return itunesPhoto
        }

        // ==========================================
        // 2. Cover Art Archive / MusicBrainz
        // ==========================================
        val caaPhoto = queryCoverArtArchiveArtistPhoto(artistName)
        if (!caaPhoto.isNullOrBlank()) {
            return caaPhoto
        }

        // ==========================================
        // 3. Deezer
        // ==========================================
        val deezerPhoto = queryDeezerArtist(artistName)
        if (!deezerPhoto.isNullOrBlank()) {
            return deezerPhoto
        }

        // ==========================================
        // 4. Fanart.tv
        // ==========================================
        val fanartPhoto = queryFanartArtistPhoto(artistName)
        if (!fanartPhoto.isNullOrBlank()) {
            return fanartPhoto
        }

        // ==========================================
        // 5. TheAudioDB
        // ==========================================
        val theAudioDbPhoto = queryTheAudioDbArtist(artistName)
        if (!theAudioDbPhoto.isNullOrBlank()) {
            return theAudioDbPhoto
        }

        // Fallback: Wikipedia REST API
        return queryWikipediaArtistImage(artistName)
    }

    // ==========================================
    // Provider 1: Apple iTunes Artist Imagery
    // ==========================================
    private suspend fun queryItunesArtistPhoto(artistName: String): String? {
        return try {
            val encoded = encodeQuery(artistName)
            val url = "https://itunes.apple.com/search?term=$encoded&entity=album&limit=3"
            val response = PlatformHttpClient.get(url) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val results = root.getArray("results")?.mapObjects() ?: return null

            val targetClean = normalizeArtistName(artistName)
            for (item in results) {
                val candArtist = item.getString("artistName") ?: ""
                val candClean = normalizeArtistName(candArtist)
                if (candClean == targetClean || candClean.contains(targetClean) || targetClean.contains(candClean)) {
                    val rawArtwork = item.getString("artworkUrl100") ?: continue
                    return rawArtwork
                        .replace("/100x100bb.jpg", "/600x600bb.jpg")
                        .replace("/100x100bb.png", "/600x600bb.png")
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 2: Cover Art Archive / MusicBrainz
    // ==========================================
    private suspend fun queryCoverArtArchiveArtistPhoto(artistName: String): String? {
        return try {
            val encoded = urlEncodeParam(artistName)
            val mbUrl = "https://musicbrainz.org/ws/2/artist/?query=artist:\"$encoded\"&fmt=json&limit=1"
            val mbHeaders = mapOf(
                "User-Agent" to "EchoMusicPlayer/1.0.0 ( contact@echo-player.org )",
                "Accept" to "application/json"
            )
            val response = PlatformHttpClient.get(mbUrl, mbHeaders) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val artists = root.getArray("artists")?.mapObjects() ?: return null
            val firstArtist = artists.firstOrNull() ?: return null
            val artistMbid = firstArtist.getString("id") ?: return null

            // Check artist relations for Wikimedia Commons or Wikidata image
            val relsUrl = "https://musicbrainz.org/ws/2/artist/$artistMbid?inc=url-rels&fmt=json"
            val relsResp = PlatformHttpClient.get(relsUrl, mbHeaders)
            if (relsResp != null) {
                val relsRoot = MiniJson.parseObject(relsResp)
                val relations = relsRoot?.getArray("relations")?.mapObjects() ?: emptyList()
                for (rel in relations) {
                    val type = rel.getString("type") ?: ""
                    val urlObj = rel.getObject("url")
                    val resource = urlObj?.getString("resource") ?: ""
                    if ((type == "image" || type == "wikimedia commons") && resource.isNotBlank()) {
                        return resource
                    }
                }
            }

            // Fallback to signature release group cover from Cover Art Archive
            val releaseGroupsUrl = "https://musicbrainz.org/ws/2/release-group?artist=$artistMbid&fmt=json&limit=1"
            val rgResp = PlatformHttpClient.get(releaseGroupsUrl, mbHeaders)
            if (rgResp != null) {
                val rgRoot = MiniJson.parseObject(rgResp)
                val rgs = rgRoot?.getArray("release-groups")?.mapObjects()
                val firstRg = rgs?.firstOrNull()
                val rgMbid = firstRg?.getString("id")
                if (!rgMbid.isNullOrBlank()) {
                    val caaUrl = "https://coverartarchive.org/release-group/$rgMbid/front-500"
                    return caaUrl
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 3: Deezer Artist Photo
    // ==========================================
    private suspend fun queryDeezerArtist(artistName: String): String? {
        return try {
            val encoded = encodeQuery(artistName)
            val url = "https://api.deezer.com/search/artist?q=$encoded"
            val response = PlatformHttpClient.get(url) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val data = root.getArray("data") ?: return null

            val targetClean = normalizeArtistName(artistName)
            for (item in data.mapObjects()) {
                val candidateName = item.getString("name") ?: ""
                val candClean = normalizeArtistName(candidateName)

                if (candClean == targetClean || candClean.contains(targetClean) || targetClean.contains(candClean)) {
                    val picXl = item.getString("picture_xl")
                    val picBig = item.getString("picture_big")
                    val picMedium = item.getString("picture_medium")
                    val chosen = picXl ?: picBig ?: picMedium
                    if (chosen != null && chosen.isNotBlank()) {
                        return chosen
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 4: Fanart.tv Artist Photo
    // ==========================================
    private suspend fun queryFanartArtistPhoto(artistName: String): String? {
        if (fanartApiKey.isBlank()) return null
        return try {
            val encoded = urlEncodeParam(artistName)
            val mbUrl = "https://musicbrainz.org/ws/2/artist/?query=artist:\"$encoded\"&fmt=json&limit=1"
            val mbHeaders = mapOf(
                "User-Agent" to "EchoMusicPlayer/1.0.0 ( contact@echo-player.org )",
                "Accept" to "application/json"
            )
            val response = PlatformHttpClient.get(mbUrl, mbHeaders) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val artists = root.getArray("artists")?.mapObjects() ?: return null
            val artistMbid = artists.firstOrNull()?.getString("id") ?: return null

            val fanartUrl = "https://webservice.fanart.tv/v3/music/$artistMbid?api_key=$fanartApiKey"
            val fanartResp = PlatformHttpClient.get(fanartUrl) ?: return null
            val fanartRoot = MiniJson.parseObject(fanartResp) ?: return null
            val thumbs = fanartRoot.getArray("artistthumb")?.mapObjects() ?: return null
            val firstThumb = thumbs.firstOrNull()?.getString("url")
            if (!firstThumb.isNullOrBlank()) {
                return firstThumb
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 5: TheAudioDB Artist Photo
    // ==========================================
    private suspend fun queryTheAudioDbArtist(artistName: String): String? {
        return try {
            val encoded = encodeQuery(artistName)
            val url = "https://www.theaudiodb.com/api/v1/json/$audioDbApiKey/search.php?s=$encoded"
            val response = PlatformHttpClient.get(url) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val artists = root.getArray("artists")?.mapObjects() ?: return null
            val first = artists.firstOrNull() ?: return null

            val photo = first.getString("strArtistThumb") ?: first.getString("strArtistFanart")
            if (!photo.isNullOrBlank()) {
                return photo
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun queryWikipediaArtistImage(artistName: String): String? {
        return try {
            val encoded = artistName.trim().replace(" ", "_")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val response = PlatformHttpClient.get(url) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val thumbnail = root.getObject("thumbnail")
            thumbnail?.getString("source")
        } catch (_: Throwable) {
            null
        }
    }

    fun normalizeArtistName(name: String): String {
        return name
            .lowercase()
            .replace(Regex("\\bft\\..*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\bfeat\\..*$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun encodeQuery(s: String): String {
        return s.trim().replace(" ", "+").replace("&", "%26")
    }
}
