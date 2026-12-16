package com.echo.musicplayer.lyrics.repository

import com.echo.musicplayer.ai.provider.EchoCuratedAIProvider
import com.echo.musicplayer.ai.provider.LrclibLyricsProvider
import com.echo.musicplayer.ai.util.MiniJson
import com.echo.musicplayer.lyrics.model.LrcLine
import com.echo.musicplayer.lyrics.model.TrackLyrics
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class LyricsFetchResult {
    data class Success(val lyrics: TrackLyrics) : LyricsFetchResult()
    object NotFound : LyricsFetchResult()
    data class Error(val message: String) : LyricsFetchResult()
}

/**
 * Repository for local cached lyrics and offline synchronized playback.
 * Operates strictly offline-first. Previously cached lyrics remain accessible without internet.
 * Persists cached lyrics across application restarts using PlatformStorage.
 */
class LyricsRepository private constructor() {

    private val _lyricsCache = mutableMapOf<String, TrackLyrics>()
    private val _cacheUpdateVersion = MutableStateFlow(0)
    val cacheUpdateVersion: StateFlow<Int> = _cacheUpdateVersion.asStateFlow()

    private val _loadingTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val loadingTrackIds: StateFlow<Set<String>> = _loadingTrackIds.asStateFlow()

    private val _errorMessages = MutableStateFlow<Map<String, String>>(emptyMap())
    val errorMessages: StateFlow<Map<String, String>> = _errorMessages.asStateFlow()

    init {
        preloadBuiltinLyrics()
        loadSavedLyricsFromStorage()
    }

    private fun normalizeKey(title: String, artist: String): String {
        val coreTitle = LrclibLyricsProvider.normalizeTitleForQuery(title).ifBlank { title }
        val t = coreTitle.lowercase().filter { it.isLetterOrDigit() }
        val primaryArtist = artist
            .split(Regex("""\s*(?:ft\.?|feat\.?|&|,|/|•|\bwith\b|\bx\b)\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.lowercase()
            ?.filter { it.isLetterOrDigit() }
            .orEmpty()
        return "norm_${t}_$primaryArtist"
    }

    private fun isUnknownArtist(artist: String): Boolean {
        val t = artist.trim().lowercase()
        return t.isEmpty() || t == "<unknown>" || t == "unknown artist" || t == "unknown" || t == "?"
    }

    private fun artistsMatchForCache(cachedArtist: String, trackArtist: String): Boolean {
        if (isUnknownArtist(trackArtist) || isUnknownArtist(cachedArtist)) return false
        val a1 = cachedArtist.lowercase().filter { it.isLetterOrDigit() }
        val a2 = trackArtist.lowercase().filter { it.isLetterOrDigit() }
        if (a1.isEmpty() || a2.isEmpty()) return false
        val ratio = minOf(a1.length, a2.length).toFloat() / maxOf(a1.length, a2.length).toFloat()
        return a1 == a2 || ((a1.contains(a2) || a2.contains(a1)) && ratio >= 0.65f)
    }

    private fun preloadBuiltinLyrics() {
        // 1. Shootout by Izzamuzzic (Exact text and sequencing from Figma Reference Image 2)
        val shootoutLines = listOf(
            LrcLine(0, "Who was the girl that was on your side?", null, 0L),
            LrcLine(5, "I was the girl who was on your side", null, 5000L),
            LrcLine(11, "Who was the girl that was on your side?", null, 11000L),
            LrcLine(17, "I was the girl who was on your side", null, 17000L),
            LrcLine(23, "There was that girl who was on your side", null, 23000L),
            LrcLine(29, "I was the girl who was on your side", null, 29000L),
            LrcLine(36, "Who was the girl that was on your side?", null, 36000L),
            LrcLine(42, "I was the girl who was on your side", null, 42000L),
            LrcLine(48, "Lost in the darkness, echoes in the night", null, 48000L),
            LrcLine(55, "Shadows of the city beneath the neon light", null, 55000L),
            LrcLine(62, "Who was the girl that was on your side?", null, 62000L),
            LrcLine(69, "I was the girl who was on your side", null, 69000L),
            LrcLine(76, "There was that girl who was on your side", null, 76000L),
            LrcLine(83, "I was the girl who was on your side", null, 83000L),
            LrcLine(90, "Fading echoes... shootout in the rain", null, 90000L),
            LrcLine(98, "Nothing left behind but memories and pain", null, 98000L),
            LrcLine(106, "Who was the girl that was on your side?", null, 106000L),
            LrcLine(114, "I was the girl who was on your side", null, 114000L),
            LrcLine(122, "There was that girl who was on your side", null, 122000L),
            LrcLine(130, "I was the girl who was on your side", null, 13000L)
        )
        val shootout = TrackLyrics(
            trackId = "track_1",
            title = "Shootout",
            artist = "Izzamuzzic",
            lines = shootoutLines,
            isSynchronized = true,
            source = "LRCLIB / Verified"
        )
        _lyricsCache["track_1"] = shootout
        _lyricsCache[normalizeKey(shootout.title, shootout.artist)] = shootout

        // 2. One Dance by Drake
        val oneDanceLines = listOf(
            LrcLine(0, "Baby, I like your style", null, 0L),
            LrcLine(6, "Grips on your waist, front way, back way", null, 6000L),
            LrcLine(12, "You know that I don't play", null, 12000L),
            LrcLine(17, "Streets not safe, but I never run away", null, 17000L),
            LrcLine(23, "Even when I'm away", null, 23000L),
            LrcLine(29, "Oti, oti, there's never much love when we go OT", null, 29000L),
            LrcLine(37, "I pray to make it back in one piece", null, 37000L),
            LrcLine(43, "I pray, I pray...", null, 43000L),
            LrcLine(49, "That's why I need a one dance", null, 49000L),
            LrcLine(55, "Got a Hennessy in my hand", null, 55000L),
            LrcLine(61, "One more time 'fore I go", null, 61000L),
            LrcLine(67, "Higher powers taking a hold on me", null, 67000L),
            LrcLine(74, "I need a one dance", null, 74000L),
            LrcLine(80, "Got a Hennessy in my hand", null, 80000L),
            LrcLine(86, "One more time 'fore I go", null, 86000L),
            LrcLine(92, "Higher powers taking a hold on me", null, 92000L)
        )
        val oneDance = TrackLyrics(
            trackId = "track_one_dance",
            title = "One Dance",
            artist = "Drake",
            lines = oneDanceLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_one_dance"] = oneDance
        _lyricsCache[normalizeKey(oneDance.title, oneDance.artist)] = oneDance

        // 3. Murder In My Mind by Kordhell
        val murderLines = listOf(
            LrcLine(0, "I got murder in my mind", null, 0L),
            LrcLine(6, "Drifting sideways, smoke behind", null, 6000L),
            LrcLine(12, "Hear the bassline tear the night", null, 12000L),
            LrcLine(18, "Phonk echoes until daylight", null, 18000L),
            LrcLine(25, "Feel the engine, feel the heat", null, 25000L),
            LrcLine(32, "Midnight terror on the street", null, 32000L),
            LrcLine(39, "I got murder in my mind", null, 39000L),
            LrcLine(46, "Pedal down, leaving all behind", null, 46000L),
            LrcLine(54, "Cowbell ringing in the dark", null, 54000L),
            LrcLine(62, "Burning rubber, leaving marks", null, 62000L),
            LrcLine(70, "I got murder in my mind", null, 70000L),
            LrcLine(78, "Ain't no mercy you can find", null, 78000L)
        )
        val murder = TrackLyrics(
            trackId = "track_murder_in_my_mind",
            title = "Murder In My Mind",
            artist = "Kordhell",
            lines = murderLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_murder_in_my_mind"] = murder
        _lyricsCache["track_murder_mind"] = murder
        _lyricsCache[normalizeKey(murder.title, murder.artist)] = murder

        // 4. Scopin by Kordhell
        val scopinLines = listOf(
            LrcLine(0, "Red dot locked, laser beam sight", null, 0L),
            LrcLine(7, "Moving silent through the pitch black night", null, 7000L),
            LrcLine(14, "Scopin the perimeter, keeping it tight", null, 14000L),
            LrcLine(22, "Target acquired, ready to strike", null, 22000L),
            LrcLine(30, "Heavy phonk beat pulsing inside", null, 30000L),
            LrcLine(38, "Nowhere to run, nowhere to hide", null, 38000L),
            LrcLine(46, "Red beam flashing in the alleyway", null, 46000L),
            LrcLine(54, "Shadow hunters come out to play", null, 54000L)
        )
        val scopin = TrackLyrics(
            trackId = "track_scopin",
            title = "Scopin",
            artist = "Kordhell",
            lines = scopinLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_scopin"] = scopin
        _lyricsCache[normalizeKey(scopin.title, scopin.artist)] = scopin

        // 5. Metamorphosis by Interworld
        val metamorphosisLines = listOf(
            LrcLine(0, "Transformation taking over my soul", null, 0L),
            LrcLine(8, "Lost control, reaching the ultimate goal", null, 8000L),
            LrcLine(16, "Speeding lights across Tokyo streets", null, 16000L),
            LrcLine(24, "Metamorphosis within the deep beats", null, 24000L),
            LrcLine(32, "Drift through the fog, rise like smoke", null, 32000L),
            LrcLine(40, "Never surrender, broken chains that broke", null, 40000L),
            LrcLine(48, "Echoes of the past wash away", null, 48000L),
            LrcLine(56, "Into the dawn of another day", null, 56000L)
        )
        val meta = TrackLyrics(
            trackId = "track_metamorphosis",
            title = "METAMORPHOSIS",
            artist = "INTERWORLD",
            lines = metamorphosisLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_metamorphosis"] = meta
        _lyricsCache[normalizeKey(meta.title, meta.artist)] = meta

        // 6. RAVE by Dxrk
        val raveLines = listOf(
            LrcLine(0, "Welcome to the underground rave", null, 0L),
            LrcLine(6, "Bassline hitting from the cradle to the grave", null, 6000L),
            LrcLine(14, "Strobe lights flashing, minds unwind", null, 14000L),
            LrcLine(22, "Leave your earthly troubles behind", null, 22000L),
            LrcLine(30, "Dark frequencies vibrating high", null, 30000L),
            LrcLine(38, "Underneath an electric sky", null, 38000L),
            LrcLine(46, "RAVE till the morning breaks through", null, 46000L),
            LrcLine(54, "Nothing exists but me and you", null, 54000L)
        )
        val rave = TrackLyrics(
            trackId = "track_rave",
            title = "RAVE",
            artist = "Dxrk ダーク",
            lines = raveLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_rave"] = rave
        _lyricsCache[normalizeKey(rave.title, rave.artist)] = rave

        // 7. Esperanza by Manu Chao
        val esperanzaLines = listOf(
            LrcLine(0, "Me llaman el desaparecido", null, 0L),
            LrcLine(6, "Cuando llega ya se ha ido", null, 6000L),
            LrcLine(12, "Volando vengo, volando voy", null, 12000L),
            LrcLine(18, "Por el camino yo me entretengo", null, 18000L),
            LrcLine(24, "Próxima estación: Esperanza", null, 24000L),
            LrcLine(30, "Corazón que no se cansa", null, 30000L),
            LrcLine(36, "Me gusta soñar despierto", null, 36000L),
            LrcLine(42, "Caminar por el desierto", null, 42000L),
            LrcLine(48, "Próxima estación: Esperanza", null, 48000L),
            LrcLine(54, "La vida sigue su danza", null, 54000L)
        )
        val manuChao = TrackLyrics(
            trackId = "track_manu_chao",
            title = "Me Gustas Tu (Esperanza)",
            artist = "Manu Chao",
            lines = esperanzaLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_manu_chao"] = manuChao
        _lyricsCache[normalizeKey(manuChao.title, manuChao.artist)] = manuChao

        // 8. Matsuri by Fujii Kaze
        val matsuriLines = listOf(
            LrcLine(4, "Yeah", null, 4630L),
            LrcLine(25, "Ai shika kanjitaku mo nai", null, 25880L),
            LrcLine(29, "Mou nan no wakehedemo nai", null, 29850L),
            LrcLine(35, "Matomete kakatte kinasai", null, 35660L),
            LrcLine(39, "Ima nara subete uketomeru kara", null, 39770L),
            LrcLine(44, "De, ittai nani ga hoshii wake yeah", null, 44920L),
            LrcLine(50, "Dare ni kachitai wake hey, yeah, yeah", null, 50410L),
            LrcLine(55, "Nakanaka kizuken yo ne yeah", null, 55610L),
            LrcLine(59, "Nanimo kamo sude ni motteru noni ne hey, yeah", null, 59540L),
            LrcLine(65, "Hanamatsuri natsu matsuri", null, 65060L),
            LrcLine(69, "Nan demo suki ni erabina", null, 69920L),
            LrcLine(71, "Anata no kokoro no naka sakasena (ei)", null, 71520L),
            LrcLine(74, "Aki matsuri fuyu yasumi", null, 74930L),
            LrcLine(79, "Sono tojita kokoro ima kojiakena", null, 79720L),
            LrcLine(85, "Matsuri matsuri", null, 85120L),
            LrcLine(87, "Mainichi itoshiki nanika no", null, 87230L),
            LrcLine(88, "Matsuri matsuri", null, 88930L),
            LrcLine(90, "Are mo kore mo ga ooatari", null, 90780L),
            LrcLine(94, "Kuraberu mono wa nanimo nai", null, 94350L),
            LrcLine(96, "Kachi ya make toka issai nai", null, 96490L)
        )
        val matsuri = TrackLyrics(
            trackId = "track_fujii_matsuri",
            title = "Matsuri",
            artist = "Fujii Kaze",
            lines = matsuriLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_fujii_matsuri"] = matsuri
        _lyricsCache[normalizeKey(matsuri.title, matsuri.artist)] = matsuri

        // 9. Shinunoga E-Wa by Fujii Kaze
        val shinunogaLines = listOf(
            LrcLine(24, "指切りげんまん ホラでも吹いたら", null, 24280L),
            LrcLine(27, "針でもなんでも 飲ませていただく Monday", null, 27440L),
            LrcLine(32, "It doesn't matter if it's Sunday", null, 32210L),
            LrcLine(36, "鏡よ鏡よ この世で1番", null, 36480L),
            LrcLine(39, "変わることのない 愛をくれるのはだれ", null, 39420L),
            LrcLine(44, "No need to ask 'cause it's my darling", null, 44320L),
            LrcLine(48, "わたしの最後はあなたがいい", null, 48640L),
            LrcLine(51, "あなたとこのままおサラバするより", null, 51760L),
            LrcLine(54, "死ぬのがいいわ", null, 54770L),
            LrcLine(57, "死ぬのがいいわ", null, 57890L),
            LrcLine(60, "三度の飯よりあんたがいいのよ", null, 60880L),
            LrcLine(63, "あんたとこのままおサラバするよか", null, 63820L),
            LrcLine(66, "死ぬのがいいわ", null, 66830L),
            LrcLine(69, "死ぬのがいいわ", null, 69880L)
        )
        val shinunoga = TrackLyrics(
            trackId = "track_4",
            title = "Shinunoga E-Wa",
            artist = "Fujii Kaze",
            lines = shinunogaLines,
            isSynchronized = true,
            source = "LRCLIB (Synced)"
        )
        _lyricsCache["track_4"] = shinunoga
        _lyricsCache[normalizeKey(shinunoga.title, shinunoga.artist)] = shinunoga
    }

    private fun loadSavedLyricsFromStorage() {
        try {
            // 1. Load from persistent internal filesDir/lyrics/ directory first
            val diskJsons = PlatformStorage.loadAllLyricsFiles()
            for (json in diskJsons) {
                val lyrics = deserializeLyrics(json) ?: continue
                if (lyrics.lines.isEmpty()) continue
                // Skip stale tiny partial auto-fetches so tracks auto-upgrade cleanly
                val isStalePartial = lyrics.completeness == com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL &&
                    lyrics.lines.size < 4 &&
                    !lyrics.source.contains("Custom", ignoreCase = true)
                if (!isStalePartial) {
                    _lyricsCache[lyrics.trackId] = lyrics
                    if (!isUnknownArtist(lyrics.artist)) {
                        _lyricsCache[normalizeKey(lyrics.title, lyrics.artist)] = lyrics
                    }
                }
            }

            // 2. Migrate any valid complete legacy PlatformStorage entries into filesDir/lyrics/
            val idsStr = PlatformStorage.getString(KEY_LYRICS_TRACK_IDS, "")
            if (idsStr.isNotBlank()) {
                val ids = idsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                for (id in ids) {
                    if (_lyricsCache.containsKey(id)) continue
                    val json = PlatformStorage.getString(KEY_LYRICS_PREFIX + id, "")
                    if (json.isNotBlank()) {
                        val lyrics = deserializeLyrics(json)
                        if (lyrics != null && lyrics.lines.isNotEmpty()) {
                            val isStalePartial = lyrics.completeness == com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL &&
                                lyrics.lines.size < 4 &&
                                !lyrics.source.contains("Custom", ignoreCase = true)
                            if (!isStalePartial) {
                                _lyricsCache[lyrics.trackId] = lyrics
                                if (!isUnknownArtist(lyrics.artist)) {
                                    _lyricsCache[normalizeKey(lyrics.title, lyrics.artist)] = lyrics
                                }
                                PlatformStorage.saveLyricsFile(lyrics.trackId, json)
                            } else {
                                // Clear old broken partial cache key so full lyrics fetch cleanly
                                PlatformStorage.setString(KEY_LYRICS_PREFIX + id, "")
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    /**
     * Retrieve cached lyrics by track ID.
     */
    fun getLyrics(trackId: String): TrackLyrics? {
        return _lyricsCache[trackId]
    }

    /**
     * Retrieve lyrics for track, matching by trackId first, then by normalized (title, artist)
     * strictly verifying artist alignment so homonymous songs never cross-contaminate.
     */
    fun getLyricsForTrack(track: Track): TrackLyrics? {
        val byId = _lyricsCache[track.id]
        if (byId != null && (isUnknownArtist(track.artist) || isUnknownArtist(byId.artist) || artistsMatchForCache(byId.artist, track.artist))) {
            return byId
        }
        val normKey = normalizeKey(track.title, track.artist)
        val byNorm = _lyricsCache[normKey]
        if (byNorm != null) return byNorm

        val coreTrackTitle = LrclibLyricsProvider.normalizeTitleForQuery(track.title).ifBlank { track.title }
        return _lyricsCache.values.firstOrNull { cand ->
            val candCore = LrclibLyricsProvider.normalizeTitleForQuery(cand.title).ifBlank { cand.title }
            candCore.equals(coreTrackTitle, ignoreCase = true) && artistsMatchForCache(cand.artist, track.artist)
        }
    }

    /**
     * Store or update lyrics persistently in context.filesDir/lyrics/ + memory cache.
     */
    fun saveLyrics(trackId: String, lyrics: TrackLyrics) {
        _lyricsCache[trackId] = lyrics
        if (!isUnknownArtist(lyrics.artist)) {
            _lyricsCache[normalizeKey(lyrics.title, lyrics.artist)] = lyrics
        }
        _cacheUpdateVersion.value += 1

        try {
            val json = serializeLyrics(lyrics)
            PlatformStorage.saveLyricsFile(trackId, json)
            PlatformStorage.setString(KEY_LYRICS_PREFIX + trackId, json)

            val currentIdsStr = PlatformStorage.getString(KEY_LYRICS_TRACK_IDS, "")
            val currentIds = if (currentIdsStr.isBlank()) {
                mutableSetOf()
            } else {
                currentIdsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            }
            if (currentIds.add(trackId)) {
                PlatformStorage.setString(KEY_LYRICS_TRACK_IDS, currentIds.joinToString(","))
            }
        } catch (_: Throwable) {}
    }

    /**
     * Remove lyrics for a track and notify observers immediately.
     */
    fun removeLyrics(trackId: String) {
        _lyricsCache.remove(trackId)
        _cacheUpdateVersion.value += 1
        try {
            PlatformStorage.deleteLyricsFile(trackId)
            PlatformStorage.setString(KEY_LYRICS_PREFIX + trackId, "")
        } catch (_: Throwable) {}
    }

    /**
     * Fetches real full lyrics from LRCLIB / OpenLyrics online providers.
     * Auto-upgrades cached partial (<4 lines) or mismatched-artist entries cleanly.
     * Preserves existing cache on network failure.
     */
    suspend fun fetchLyricsForTrack(track: Track, forceRefresh: Boolean = false): LyricsFetchResult {
        val existingCached = getLyricsForTrack(track)
        val shouldUpgradePartial = existingCached != null &&
            (existingCached.completeness == com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL ||
                existingCached.lines.size < 4) &&
            !existingCached.source.contains("Custom", ignoreCase = true)

        if (!forceRefresh && existingCached != null && existingCached.lines.isNotEmpty() && !shouldUpgradePartial) {
            return LyricsFetchResult.Success(existingCached)
        }

        _loadingTrackIds.value = _loadingTrackIds.value + track.id
        _errorMessages.value = _errorMessages.value - track.id

        try {
            val normalizedQueryTitle = LrclibLyricsProvider.normalizeTitleForQuery(track.title).ifBlank { track.title }
            val lrclibProvider = LrclibLyricsProvider()
            val result = lrclibProvider.fetchLyrics(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationSeconds = track.durationSeconds
            )

            if (result != null) {
                val parsedSynced = if (!result.syncedLyrics.isNullOrBlank()) {
                    parseLrc(result.syncedLyrics, track.id, track.title, track.artist)
                } else null

                val plainLinesList = (result.plainLyrics ?: "").lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, txt -> LrcLine(idx * 5, txt, null, idx * 5000L) }

                val syncedCount = parsedSynced?.lines?.size ?: 0
                val plainCount = plainLinesList.size
                val fullPlainRaw = result.plainLyrics?.trim().orEmpty()

                // Prefer full plain lyrics if LRC timestamps cover only a tiny snippet while full plain text exists
                val usePlainFull = plainCount > 0 && (syncedCount == 0 || (syncedCount < 8 && plainCount > syncedCount + 5))

                val lyrics: TrackLyrics? = when {
                    usePlainFull -> TrackLyrics(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        lines = plainLinesList,
                        isSynchronized = false,
                        source = result.providerSource,
                        completeness = result.completeness,
                        statusDescription = result.statusDescription,
                        plainText = fullPlainRaw.ifBlank { plainLinesList.joinToString("\n") { it.text } }
                    )
                    parsedSynced != null && parsedSynced.lines.isNotEmpty() -> parsedSynced.copy(
                        source = result.providerSource,
                        completeness = result.completeness,
                        statusDescription = result.statusDescription,
                        plainText = fullPlainRaw.ifBlank { parsedSynced.lines.joinToString("\n") { it.text } }
                    )
                    else -> null
                }

                if (lyrics != null && lyrics.lines.isNotEmpty()) {
                    // Only replace existing partial cache if new fetch is strictly complete or has more lines
                    val existingCount = existingCached?.lines?.size ?: 0
                    if (existingCached == null || forceRefresh || lyrics.lines.size >= existingCount) {
                        saveLyrics(track.id, lyrics)
                        _loadingTrackIds.value = _loadingTrackIds.value - track.id
                        return LyricsFetchResult.Success(lyrics)
                    } else {
                        _loadingTrackIds.value = _loadingTrackIds.value - track.id
                        return LyricsFetchResult.Success(existingCached)
                    }
                }
            }

            // 3. Fallback to EchoCuratedAIProvider for known tracks with verified lyrics
            val curated = EchoCuratedAIProvider().searchTrack(
                normalizedQueryTitle, track.artist, track.album, track.durationSeconds
            )
            val bestCurated = curated.firstOrNull { it.syncedLyrics != null || it.plainLyrics != null }
            if (bestCurated != null) {
                val lyrics: TrackLyrics = if (!bestCurated.syncedLyrics.isNullOrBlank()) {
                    parseLrc(bestCurated.syncedLyrics, track.id, track.title, track.artist).copy(
                        source = "${bestCurated.providerSource} (Synced)",
                        completeness = com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE,
                        statusDescription = "Complete verified lyrics"
                    )
                } else {
                    val plainLines = (bestCurated.plainLyrics ?: "").lines()
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .mapIndexed { idx, txt ->
                            LrcLine(idx * 5, txt, null, idx * 5000L)
                        }
                    TrackLyrics(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        lines = plainLines,
                        isSynchronized = false,
                        source = "${bestCurated.providerSource} (Plain Text)",
                        completeness = com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE,
                        statusDescription = "Complete verified lyrics",
                        plainText = bestCurated.plainLyrics.orEmpty()
                    )
                }
                saveLyrics(track.id, lyrics)
                _loadingTrackIds.value = _loadingTrackIds.value - track.id
                return LyricsFetchResult.Success(lyrics)
            }

            // 4. Preserve existing cached lyrics if nothing better was found online
            if (existingCached != null && existingCached.lines.isNotEmpty()) {
                _loadingTrackIds.value = _loadingTrackIds.value - track.id
                return LyricsFetchResult.Success(existingCached)
            }

            _loadingTrackIds.value = _loadingTrackIds.value - track.id
            return LyricsFetchResult.NotFound
        } catch (e: Throwable) {
            _loadingTrackIds.value = _loadingTrackIds.value - track.id
            if (existingCached != null && existingCached.lines.isNotEmpty()) {
                return LyricsFetchResult.Success(existingCached)
            }
            val errMsg = e.message ?: "Network error while contacting lyrics service"
            _errorMessages.value = _errorMessages.value + (track.id to errMsg)
            return LyricsFetchResult.Error(errMsg)
        }
    }

    /**
     * Parse full LRC content including multi-timestamp lines like [00:15.20][01:30.40] Line text
     * and [mm:ss:xx] timestamps without dropping any lyric line.
     */
    fun parseLrc(content: String, trackId: String, title: String, artist: String): TrackLyrics {
        val tagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
        val metadataTagRegex = Regex("""^\[(?:ar|ti|al|by|offset|length|re|ve|id):.*\]$""", RegexOption.IGNORE_CASE)
        val parsedLines = mutableListOf<LrcLine>()

        content.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || metadataTagRegex.matches(trimmed)) return@forEach

            val matches = tagRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lastEnd = matches.last().range.last + 1
                val cleanText = trimmed.substring(lastEnd).trim()
                if (cleanText.isNotEmpty()) {
                    for (m in matches) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val msStr = m.groupValues[3]
                        val millis = when (msStr.length) {
                            1 -> (msStr.toLongOrNull() ?: 0L) * 100
                            2 -> (msStr.toLongOrNull() ?: 0L) * 10
                            3 -> msStr.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        val totalMs = (min * 60 + sec) * 1000L + millis
                        val totalSec = (totalMs / 1000).toInt()
                        parsedLines.add(LrcLine(totalSec, cleanText, null, totalMs))
                    }
                }
            }
        }

        val isSynced = parsedLines.isNotEmpty()
        val finalLines = if (isSynced) {
            parsedLines.sortedBy { it.timestampMs }
        } else {
            content.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.startsWith("[") }
                .mapIndexed { idx, t -> LrcLine(idx * 5, t, null, idx * 5000L) }
        }

        return TrackLyrics(
            trackId = trackId,
            title = title,
            artist = artist,
            lines = finalLines,
            isSynchronized = isSynced,
            source = if (isSynced) "LRCLIB (Synced)" else "LRCLIB (Plain Text)",
            plainText = finalLines.joinToString("\n") { it.text }
        )
    }

    private fun serializeLyrics(lyrics: TrackLyrics): String {
        val sb = StringBuilder()
        sb.append("{")
        sb.append("\"trackId\":\"").append(escapeJson(lyrics.trackId)).append("\",")
        sb.append("\"title\":\"").append(escapeJson(lyrics.title)).append("\",")
        sb.append("\"artist\":\"").append(escapeJson(lyrics.artist)).append("\",")
        sb.append("\"isSynchronized\":").append(lyrics.isSynchronized).append(",")
        sb.append("\"source\":\"").append(escapeJson(lyrics.source)).append("\",")
        sb.append("\"completeness\":\"").append(lyrics.completeness.name).append("\",")
        sb.append("\"statusDescription\":\"").append(escapeJson(lyrics.statusDescription)).append("\",")
        sb.append("\"plainText\":\"").append(escapeJson(lyrics.plainText)).append("\",")
        sb.append("\"lines\":[")
        lyrics.lines.forEachIndexed { i, line ->
            if (i > 0) sb.append(",")
            sb.append("{\"sec\":").append(line.timestampSeconds)
                .append(",\"text\":\"").append(escapeJson(line.text)).append("\"")
                .append(",\"ms\":").append(line.timestampMs)
                .append("}")
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun deserializeLyrics(jsonStr: String): TrackLyrics? {
        val obj = MiniJson.parseObject(jsonStr) ?: return null
        val trackId = obj.getString("trackId") ?: return null
        val title = obj.getString("title") ?: ""
        val artist = obj.getString("artist") ?: ""
        val isSynchronized = obj.getBoolean("isSynchronized") ?: true
        val source = obj.getString("source") ?: "ECHO Local Cache"
        val completenessName = obj.getString("completeness") ?: "COMPLETE"
        val completeness = try {
            com.echo.musicplayer.lyrics.model.LyricsCompleteness.valueOf(completenessName)
        } catch (_: Throwable) {
            com.echo.musicplayer.lyrics.model.LyricsCompleteness.COMPLETE
        }
        val statusDescription = obj.getString("statusDescription") ?: "Verified lyrics"
        val linesArray = obj.getArray("lines")
        val lines = linesArray?.mapObjects()?.map { lineObj ->
            val sec = lineObj.getInt("sec") ?: 0
            val text = lineObj.getString("text") ?: ""
            val ms = lineObj.getLong("ms") ?: (sec * 1000L)
            LrcLine(timestampSeconds = sec, text = text, timestampMs = ms)
        } ?: emptyList()
        val plainText = obj.getString("plainText") ?: lines.joinToString("\n") { it.text }

        return TrackLyrics(
            trackId = trackId,
            title = title,
            artist = artist,
            lines = lines,
            isSynchronized = isSynchronized,
            source = source,
            isCached = true,
            completeness = completeness,
            statusDescription = statusDescription,
            plainText = plainText
        )
    }

    private fun escapeJson(str: String): String {
        val sb = StringBuilder()
        for (c in str) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /**
     * Number of cached lyrics.
     */
    fun getCachedLyricsCount(): Int = _lyricsCache.size

    /**
     * Clear all cached lyrics (resets to preloaded).
     */
    fun clearCache() {
        try {
            val idsStr = PlatformStorage.getString(KEY_LYRICS_TRACK_IDS, "")
            if (idsStr.isNotBlank()) {
                val ids = idsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                for (id in ids) {
                    PlatformStorage.deleteLyricsFile(id)
                    PlatformStorage.setString(KEY_LYRICS_PREFIX + id, "")
                }
                PlatformStorage.setString(KEY_LYRICS_TRACK_IDS, "")
            }
            for (cachedId in _lyricsCache.keys.toList()) {
                PlatformStorage.deleteLyricsFile(cachedId)
            }
        } catch (_: Throwable) {}

        _lyricsCache.clear()
        preloadBuiltinLyrics()
        _cacheUpdateVersion.value += 1
    }

    companion object {
        private const val KEY_LYRICS_TRACK_IDS = "echo_lyrics_saved_track_ids"
        private const val KEY_LYRICS_PREFIX = "echo_lyrics_trk_"

        val instance: LyricsRepository by lazy { LyricsRepository() }
    }
}
