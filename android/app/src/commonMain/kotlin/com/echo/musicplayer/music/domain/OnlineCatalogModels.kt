package com.echo.musicplayer.music.domain

import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem

/**
 * Authorized open/CC online music catalog providers.
 */
enum class ProviderSource(val displayName: String) {
    YOUTUBE_MUSIC("YT Music"),
    JAMENDO("Jamendo"),
    AUDIUS("Audius"),
    INTERNET_ARCHIVE("Internet Archive")
}

/**
 * Online catalog search filter categories.
 */
enum class SearchFilterType(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    VIDEOS("Videos"),
    ARTISTS("Artist"),
    ALBUMS("Album"),
    PLAYLISTS("Playlist");

    companion object {
        val SEARCH_TABS: List<SearchFilterType> = listOf(SONGS, VIDEOS, PLAYLISTS, ALBUMS, ARTISTS)
    }
}

/**
 * Explicit streaming, download, and open-license rights reported by a provider.
 */
data class TrackRights(
    val isFullTrackStreamAllowed: Boolean,
    val isDownloadAuthorized: Boolean,
    val licenseLabel: String,
    val licenseUrl: String = ""
)

/**
 * Provider-sourced track representation enforcing explicit download authorization.
 */
data class OnlineTrack(
    val id: String,
    val provider: ProviderSource,
    val title: String,
    val artistName: String,
    val albumName: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val isFullTrackStreamAllowed: Boolean = false,
    val streamUrl: String = "",
    val isDownloadAuthorized: Boolean = false,
    val downloadUrl: String? = null,
    val licenseLabel: String = "Unspecified",
    val licenseUrl: String = "",
    val genre: String? = null,
    val releaseYear: Int? = null,
    val isVideo: Boolean = false,
    val artistId: String? = null,
    val rights: TrackRights = TrackRights(
        isFullTrackStreamAllowed = isFullTrackStreamAllowed,
        isDownloadAuthorized = isDownloadAuthorized,
        licenseLabel = licenseLabel,
        licenseUrl = licenseUrl
    )
) {
    val stableCompositeId: String
        get() = "${provider.name.lowercase()}_$id"

    fun toTrackItem(): TrackItem {
        val effectiveUri = if (isFullTrackStreamAllowed) {
            streamUrl.ifBlank {
                if (isVideo) "graphene-stream://${provider.name}/$id?video=1"
                else "graphene-stream://${provider.name}/$id"
            }
        } else ""
        return TrackItem(
            id = stableCompositeId,
            title = title,
            artist = artistName,
            artistBrowseId = artistId.orEmpty(),
            album = albumName.orEmpty(),
            durationMs = durationMs,
            releaseYear = releaseYear ?: 0,
            genre = genre.orEmpty(),
            artworkUrl = artworkUrl.orEmpty(),
            streamUrl = effectiveUri,
            contentUri = effectiveUri,
            mimeType = if (isVideo) "video/mp4" else "audio/*",
            playbackSource = PlaybackSource.AUTHORIZED_ONLINE
        )
    }
}

data class OnlineArtist(
    val id: String,
    val provider: ProviderSource,
    val name: String,
    val artworkUrl: String? = null,
    val bio: String? = null,
    val trackCount: Int = 0
) {
    val stableCompositeId: String
        get() = "${provider.name.lowercase()}_artist_$id"
}

data class OnlineAlbum(
    val id: String,
    val provider: ProviderSource,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val releaseDate: String? = null,
    val trackCount: Int = 0
) {
    val stableCompositeId: String
        get() = "${provider.name.lowercase()}_album_$id"
}

data class OnlinePlaylist(
    val id: String,
    val provider: ProviderSource,
    val title: String,
    val creatorName: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int = 0
) {
    val stableCompositeId: String
        get() = "${provider.name.lowercase()}_playlist_$id"
}

data class SearchPageResult<out T>(
    val items: List<T>,
    val nextOffset: Int? = null,
    val hasMore: Boolean = false,
    val providerStatusNote: String? = null
)

data class SearchSuggestion(
    val text: String,
    val isFromHistory: Boolean = false,
    val filterType: SearchFilterType = SearchFilterType.ALL
)
