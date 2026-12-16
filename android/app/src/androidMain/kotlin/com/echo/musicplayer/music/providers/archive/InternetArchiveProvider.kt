package com.echo.musicplayer.music.providers.archive

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchPageResult
import com.echo.musicplayer.music.domain.SearchSuggestion
import com.echo.musicplayer.music.providers.MusicProvider
import com.echo.musicplayer.network.executeSafeApiCall
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * Authorized Public Domain & Creative Commons open audio catalog via Internet Archive (`archive.org`).
 * Inspects `/metadata/{identifier}` to resolve verified `.mp3` / `.ogg` / `.flac` audio files
 * and real cover artwork strictly under explicit open license flags.
 */
class InternetArchiveProvider(
    private val archiveApi: InternetArchiveApi,
    private val dispatchers: DispatcherProvider
) : MusicProvider {

    companion object {
        const val BASE_URL = "https://archive.org/"
        private const val METADATA_CONCURRENCY = 4
        private val PLAYABLE_EXTENSIONS = listOf(".mp3", ".ogg", ".flac", ".m4a")
        private val COVER_EXTENSIONS = listOf(".jpg", ".jpeg", ".png")
    }

    override val source: ProviderSource = ProviderSource.INTERNET_ARCHIVE
    override val displayName: String = "Internet Archive (Public Domain / CC)"
    override val isConfigured: Boolean = true
    override val configurationNotice: String? = null

    private val metadataSemaphore = Semaphore(METADATA_CONCURRENCY)

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineTrack>> = withContext(dispatchers.io) {
        val cleanQuery = query.trim().replace("\"", " ")
        if (cleanQuery.isEmpty()) {
            return@withContext AppResult.Success(SearchPageResult(emptyList(), null, false))
        }

        val rows = limit.coerceIn(1, 10)
        val safeOffset = offset.coerceAtLeast(0)
        val page = (safeOffset / rows) + 1
        val lucene = "(title:($cleanQuery) OR creator:($cleanQuery)) AND mediatype:(audio) " +
            "AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"

        val searchRes = executeSafeApiCall {
            archiveApi.searchAudioItems(query = lucene, rows = rows, page = page)
        }
        val body = when (searchRes) {
            is AppResult.Success -> searchRes.data.response
            is AppResult.Error -> return@withContext searchRes
            AppResult.Loading -> return@withContext AppResult.Loading
        }

        val resolvedTracks = coroutineScope {
            body.docs.map { doc ->
                async {
                    resolveDocToTrack(doc)
                }
            }.awaitAll().filterNotNull()
        }

        val hasMore = (safeOffset + body.docs.size) < body.numFound
        AppResult.Success(
            SearchPageResult(
                items = resolvedTracks,
                nextOffset = if (hasMore) safeOffset + rows else null,
                hasMore = hasMore
            )
        )
    }

    override suspend fun searchArtists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineArtist>> =
        AppResult.Success(SearchPageResult(emptyList(), null, false))

    override suspend fun searchAlbums(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineAlbum>> = withContext(dispatchers.io) {
        val cleanQuery = query.trim().replace("\"", " ")
        if (cleanQuery.isEmpty()) return@withContext AppResult.Success(SearchPageResult(emptyList()))
        val rows = limit.coerceIn(1, 15)
        val safeOffset = offset.coerceAtLeast(0)
        val page = (safeOffset / rows) + 1
        val lucene = "(title:($cleanQuery) OR creator:($cleanQuery)) AND mediatype:(audio) " +
            "AND (licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"

        val res = executeSafeApiCall {
            archiveApi.searchAudioItems(query = lucene, rows = rows, page = page)
        }
        when (res) {
            is AppResult.Success -> {
                val albums = res.data.response.docs.mapNotNull { doc ->
                    val title = doc.title?.trim().orEmpty()
                    if (doc.identifier.isBlank() || title.isBlank()) return@mapNotNull null
                    OnlineAlbum(
                        id = doc.identifier,
                        provider = ProviderSource.INTERNET_ARCHIVE,
                        title = title,
                        artistName = doc.creator?.trim()?.ifBlank { "Archive Contributor" } ?: "Archive Contributor",
                        artworkUrl = "https://archive.org/services/img/${doc.identifier}",
                        releaseDate = doc.date
                    )
                }
                val hasMore = (safeOffset + res.data.response.docs.size) < res.data.response.numFound
                AppResult.Success(
                    SearchPageResult(
                        items = albums,
                        nextOffset = if (hasMore) safeOffset + rows else null,
                        hasMore = hasMore
                    )
                )
            }
            is AppResult.Error -> res
            AppResult.Loading -> AppResult.Loading
        }
    }

    override suspend fun searchPlaylists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlinePlaylist>> =
        AppResult.Success(SearchPageResult(emptyList(), null, false))

    override suspend fun getSuggestions(query: String, limit: Int): List<SearchSuggestion> =
        emptyList()

    override suspend fun resolveStreamUrl(trackId: String): AppResult<String?> =
        resolveTrackFileUrl(trackId)

    override suspend fun resolveDownloadUrl(trackId: String): AppResult<String?> =
        resolveTrackFileUrl(trackId)

    private suspend fun resolveTrackFileUrl(compositeOrId: String): AppResult<String?> =
        withContext(dispatchers.io) {
            val identifier = compositeOrId.substringBefore("::")
            val requestedFile = compositeOrId.substringAfter("::", "")
            executeSafeApiCall {
                archiveApi.getItemMetadata(identifier)
            }.let { result ->
                when (result) {
                    is AppResult.Success -> {
                        val metaResp = result.data
                        val licenseUrl = metaResp.metadata?.licenseurl.orEmpty()
                        if (!isOpenLicenseUrl(licenseUrl)) return@let AppResult.Success(null)
                        val match = if (requestedFile.isNotBlank()) {
                            metaResp.files.firstOrNull { it.name == requestedFile }
                        } else {
                            pickBestAudioFile(metaResp.files)
                        }
                        val url = match?.name?.let { buildDownloadFileUrl(identifier, it) }
                        AppResult.Success(url)
                    }
                    is AppResult.Error -> result
                    AppResult.Loading -> AppResult.Loading
                }
            }
        }

    private suspend fun resolveDocToTrack(doc: ArchiveDocDto): OnlineTrack? {
        if (doc.identifier.isBlank()) return null
        val metaResp = metadataSemaphore.withPermit {
            executeSafeApiCall { archiveApi.getItemMetadata(doc.identifier) }.getOrNull()
        } ?: return null

        val licenseUrl = metaResp.metadata?.licenseurl ?: doc.licenseurl.orEmpty()
        if (!isOpenLicenseUrl(licenseUrl)) return null

        val audioFile = pickBestAudioFile(metaResp.files) ?: return null
        val fileUrl = buildDownloadFileUrl(doc.identifier, audioFile.name)
        val coverFile = metaResp.files.firstOrNull { file ->
            val lower = file.name.lowercase()
            COVER_EXTENSIONS.any { ext -> lower.endsWith(ext) } &&
                !lower.contains("_thumb")
        }
        val coverUrl = coverFile?.let { buildDownloadFileUrl(doc.identifier, it.name) }

        val title = audioFile.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: metaResp.metadata?.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.title?.trim()
            ?: doc.identifier
        val artist = metaResp.metadata?.creator?.trim()?.takeIf { it.isNotEmpty() }
            ?: doc.creator?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Public Domain / CC Artist"

        return OnlineTrack(
            id = "${doc.identifier}::${audioFile.name}",
            provider = ProviderSource.INTERNET_ARCHIVE,
            title = title,
            artistName = artist,
            albumName = metaResp.metadata?.title?.takeIf { it.isNotBlank() && it != title },
            artworkUrl = coverUrl,
            durationMs = parseArchiveDurationMs(audioFile.length),
            isFullTrackStreamAllowed = true,
            streamUrl = fileUrl,
            isDownloadAuthorized = true,
            downloadUrl = fileUrl,
            licenseLabel = formatArchiveLicenseLabel(licenseUrl),
            licenseUrl = licenseUrl,
            genre = metaResp.metadata?.subject?.takeIf { it.isNotBlank() },
            releaseYear = (metaResp.metadata?.date ?: doc.date)?.take(4)?.toIntOrNull()
        )
    }

    private fun pickBestAudioFile(files: List<ArchiveFileDto>): ArchiveFileDto? {
        val candidates = files.filter { f ->
            val lower = f.name.lowercase()
            PLAYABLE_EXTENSIONS.any { ext -> lower.endsWith(ext) } &&
                !lower.contains("64kb")
        }
        return candidates.firstOrNull { it.name.lowercase().endsWith(".mp3") }
            ?: candidates.firstOrNull { it.name.lowercase().endsWith(".m4a") }
            ?: candidates.firstOrNull { it.name.lowercase().endsWith(".ogg") }
            ?: candidates.firstOrNull()
    }

    private fun isOpenLicenseUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("creativecommons.org") || lower.contains("publicdomain")
    }

    private fun formatArchiveLicenseLabel(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("publicdomain/zero") -> "CC0 Public Domain"
            lower.contains("publicdomain") -> "Public Domain"
            lower.contains("creativecommons") -> "Creative Commons"
            else -> "Open Archive License"
        }
    }

    private fun buildDownloadFileUrl(identifier: String, fileName: String): String {
        val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        return "https://archive.org/download/$identifier/$encodedName"
    }

    private fun parseArchiveDurationMs(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0L
        return if (value.contains(":")) {
            val parts = value.split(":").mapNotNull { it.toLongOrNull() }
            when (parts.size) {
                2 -> ((parts[0] * 60L) + parts[1]) * 1000L
                3 -> ((parts[0] * 3600L) + (parts[1] * 60L) + parts[2]) * 1000L
                else -> 0L
            }
        } else {
            ((value.toDoubleOrNull() ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
        }
    }
}
