package com.echo.musicplayer.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.local.dao.CachedMetadataDao
import com.echo.musicplayer.data.local.entity.CachedMetadataEntity
import com.echo.musicplayer.domain.model.LyricsMatch
import com.echo.musicplayer.domain.model.MetadataResolveRequest
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import com.echo.musicplayer.network.MusicBrainzClient
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.withContext

/**
 * Independent metadata, artwork, and lyrics repository composing:
 * - [MusicBrainzClient] (1 req/sec rate-limited + 503 exponential backoff)
 * - [CoverArtArchiveResolver]
 * - [ItunesMetadataResolver]
 * - [AuthorizedLyricsResolver]
 * - Room [CachedMetadataDao]
 *
 * Never fabricates metadata or generates fake cover images.
 */
class IndependentMetadataRepository(
    private val musicBrainzClient: MusicBrainzClient,
    private val coverArtArchiveResolver: CoverArtArchiveResolver,
    private val itunesMetadataResolver: ItunesMetadataResolver,
    private val authorizedLyricsResolver: AuthorizedLyricsResolver,
    private val cachedMetadataDao: CachedMetadataDao,
    private val dispatchers: DispatcherProvider
) : MetadataRepository {

    companion object {
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    }

    override suspend fun resolveTrackMetadata(request: MetadataResolveRequest): AppResult<TrackItem?> =
        withContext(dispatchers.io) {
            val cleanTitle = request.title.trim()
            if (cleanTitle.isEmpty()) return@withContext AppResult.Success(null)
            val cleanArtist = request.artist?.trim().orEmpty()
            val cacheKey = buildCacheKey(cleanTitle, cleanArtist)

            val cached = cachedMetadataDao.getByKey(cacheKey)
            val now = currentTimeMillis()
            if (cached != null && (now - cached.cachedAtMs) < CACHE_TTL_MS && cached.title.isNotBlank()) {
                return@withContext AppResult.Success(cached.toTrackItem())
            }

            // 1) MusicBrainz search (rate-limited 1 req/sec + HTTP 503 exponential backoff)
            val mbQuery = buildMusicBrainzQuery(cleanTitle, cleanArtist.takeIf { it.isNotBlank() })
            val mbResult = musicBrainzClient.searchRecordings(query = mbQuery, limit = 5, offset = 0)
            val mbBest = mbResult.getOrNull()?.recordings?.firstOrNull()

            val mbTitle = mbBest?.title?.trim().orEmpty()
            val mbArtist = mbBest?.artistCredit?.firstOrNull()?.name?.trim().orEmpty()
            val mbRelease = mbBest?.releases?.firstOrNull()
            val mbAlbum = mbRelease?.title?.trim().orEmpty()
            val mbReleaseId = mbRelease?.id?.trim().orEmpty()
            val mbYear = (mbRelease?.date ?: mbBest?.firstReleaseDate)
                ?.take(4)
                ?.toIntOrNull() ?: 0
            val mbGenre = mbBest?.tags
                ?.maxByOrNull { it.count }
                ?.name
                ?.trim()
                ?.replaceFirstChar { it.uppercase() }
                .orEmpty()
            val mbDurationMs = mbBest?.length ?: 0L

            // 2) Cross-verify and enrich artwork via iTunes Search API
            val itunesTerm = if (cleanArtist.isNotBlank()) "$cleanTitle $cleanArtist" else cleanTitle
            val itunesResult = itunesMetadataResolver.searchTracks(term = itunesTerm, limit = 3, offset = 0)
            val itunesBest = itunesResult.getOrNull()?.firstOrNull()

            if (mbResult is AppResult.Error && itunesResult is AppResult.Error) {
                return@withContext mbResult
            }

            val resolvedTitle = mbTitle.ifBlank { itunesBest?.title.orEmpty() }
            if (resolvedTitle.isBlank()) {
                return@withContext AppResult.Success(null)
            }

            val resolvedArtist = mbArtist.ifBlank { itunesBest?.artist.orEmpty() }
            val resolvedAlbum = mbAlbum.ifBlank { itunesBest?.album.orEmpty() }
            val resolvedYear = if (mbYear > 0) mbYear else (itunesBest?.releaseYear ?: 0)
            val resolvedGenre = mbGenre.ifBlank { itunesBest?.genre.orEmpty() }
            val resolvedDurationMs = when {
                mbDurationMs > 0L -> mbDurationMs
                (itunesBest?.durationMs ?: 0L) > 0L -> itunesBest!!.durationMs
                else -> request.durationSeconds.toLong() * 1000L
            }

            val coverUrl = resolveAlbumArtworkUrl(
                title = resolvedTitle,
                artist = resolvedArtist,
                album = resolvedAlbum.ifBlank { null },
                musicBrainzReleaseId = mbReleaseId.ifBlank { null }
            ).getOrNull().orEmpty()

            val resolvedItem = TrackItem(
                id = if (!mbBest?.id.isNullOrBlank()) "mb_${mbBest?.id}" else (itunesBest?.id ?: cacheKey),
                title = resolvedTitle,
                artist = resolvedArtist,
                album = resolvedAlbum,
                durationMs = resolvedDurationMs,
                trackNumber = itunesBest?.trackNumber ?: 0,
                releaseYear = resolvedYear,
                genre = resolvedGenre,
                artworkUrl = coverUrl,
                musicBrainzRecordingId = mbBest?.id.orEmpty(),
                musicBrainzReleaseId = mbReleaseId,
                playbackSource = PlaybackSource.AUTHORIZED_ONLINE,
                isExplicit = itunesBest?.isExplicit ?: false
            )

            cachedMetadataDao.upsert(
                CachedMetadataEntity(
                    cacheKey = cacheKey,
                    title = resolvedItem.title,
                    artist = resolvedItem.artist,
                    album = resolvedItem.album,
                    releaseYear = resolvedItem.releaseYear,
                    genre = resolvedItem.genre,
                    durationMs = resolvedItem.durationMs,
                    artworkUrl = resolvedItem.artworkUrl,
                    musicBrainzRecordingId = resolvedItem.musicBrainzRecordingId,
                    musicBrainzReleaseId = resolvedItem.musicBrainzReleaseId,
                    lyricsCompleteness = cached?.lyricsCompleteness ?: LyricsCompleteness.UNAVAILABLE.name,
                    syncedLrc = cached?.syncedLrc,
                    plainLyrics = cached?.plainLyrics,
                    sourceProvider = if (mbBest != null) "MusicBrainz+CoverArt" else "iTunesSearch",
                    cachedAtMs = now
                )
            )

            AppResult.Success(resolvedItem)
        }

    override suspend fun resolveAlbumArtworkUrl(
        title: String,
        artist: String,
        album: String?,
        musicBrainzReleaseId: String?
    ): AppResult<String?> = withContext(dispatchers.io) {
        val caaResult = coverArtArchiveResolver.resolveFrontCoverUrl(musicBrainzReleaseId)
        val caaUrl = caaResult.getOrNull()
        if (!caaUrl.isNullOrBlank()) {
            return@withContext AppResult.Success(caaUrl)
        }
        itunesMetadataResolver.resolveBestCoverUrl(title = title, artist = artist, album = album)
    }

    override suspend fun resolveLyrics(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int
    ): AppResult<LyricsMatch?> = withContext(dispatchers.io) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) {
            return@withContext AppResult.Success(null)
        }

        val cacheKey = buildCacheKey(cleanTitle, cleanArtist)
        val cached = cachedMetadataDao.getByKey(cacheKey)
        if (cached != null && (!cached.syncedLrc.isNullOrBlank() || !cached.plainLyrics.isNullOrBlank())) {
            return@withContext AppResult.Success(
                LyricsMatch(
                    trackTitle = cached.title,
                    artistName = cached.artist,
                    albumName = cached.album.ifBlank { null },
                    durationSeconds = (cached.durationMs / 1000L).toInt(),
                    syncedLrc = cached.syncedLrc,
                    plainText = cached.plainLyrics,
                    sourceProvider = "LRCLIB (Cached)",
                    completeness = runCatching {
                        LyricsCompleteness.valueOf(cached.lyricsCompleteness)
                    }.getOrDefault(LyricsCompleteness.PARTIAL)
                )
            )
        }

        val resolved = authorizedLyricsResolver.resolveLyrics(
            title = cleanTitle,
            artist = cleanArtist,
            album = album,
            durationSeconds = durationSeconds
        )
        val match = resolved.getOrNull()
        if (match != null) {
            cachedMetadataDao.upsert(
                CachedMetadataEntity(
                    cacheKey = cacheKey,
                    title = match.trackTitle,
                    artist = match.artistName,
                    album = match.albumName.orEmpty(),
                    releaseYear = cached?.releaseYear ?: 0,
                    genre = cached?.genre.orEmpty(),
                    durationMs = cached?.durationMs ?: (match.durationSeconds * 1000L),
                    artworkUrl = cached?.artworkUrl.orEmpty(),
                    musicBrainzRecordingId = cached?.musicBrainzRecordingId.orEmpty(),
                    musicBrainzReleaseId = cached?.musicBrainzReleaseId.orEmpty(),
                    syncedLrc = match.syncedLrc,
                    plainLyrics = match.plainText,
                    lyricsCompleteness = match.completeness.name,
                    sourceProvider = match.sourceProvider,
                    cachedAtMs = currentTimeMillis()
                )
            )
        }
        resolved
    }

    private fun buildMusicBrainzQuery(title: String, artist: String?): String {
        val escapedTitle = title.replace("\"", "\\\"")
        return if (!artist.isNullOrBlank()) {
            val escapedArtist = artist.replace("\"", "\\\"")
            "recording:\"$escapedTitle\" AND artist:\"$escapedArtist\""
        } else {
            "recording:\"$escapedTitle\""
        }
    }

    private fun buildCacheKey(title: String, artist: String): String =
        "${artist.lowercase().trim()}|${title.lowercase().trim()}"

    private fun CachedMetadataEntity.toTrackItem(): TrackItem = TrackItem(
        id = if (musicBrainzRecordingId.isNotBlank()) "mb_$musicBrainzRecordingId" else cacheKey,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        releaseYear = releaseYear,
        genre = genre,
        artworkUrl = artworkUrl,
        musicBrainzRecordingId = musicBrainzRecordingId,
        musicBrainzReleaseId = musicBrainzReleaseId,
        playbackSource = PlaybackSource.AUTHORIZED_ONLINE
    )
}
