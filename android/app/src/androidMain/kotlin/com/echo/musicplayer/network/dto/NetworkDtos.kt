package com.echo.musicplayer.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- MusicBrainz WS/2 DTOs ---

@Serializable
data class MusicBrainzRecordingSearchResponse(
    val count: Int = 0,
    val offset: Int = 0,
    val recordings: List<MusicBrainzRecordingDto> = emptyList()
)

@Serializable
data class MusicBrainzRecordingDto(
    val id: String = "",
    val score: Int = 0,
    val title: String = "",
    val length: Long? = null,
    @SerialName("first-release-date") val firstReleaseDate: String? = null,
    @SerialName("artist-credit") val artistCredit: List<MusicBrainzArtistCreditDto> = emptyList(),
    val releases: List<MusicBrainzReleaseDto> = emptyList(),
    val tags: List<MusicBrainzTagDto> = emptyList()
)

@Serializable
data class MusicBrainzArtistCreditDto(
    val name: String = "",
    val artist: MusicBrainzArtistRefDto? = null
)

@Serializable
data class MusicBrainzArtistRefDto(
    val id: String = "",
    val name: String = ""
)

@Serializable
data class MusicBrainzReleaseDto(
    val id: String = "",
    val title: String = "",
    val status: String? = null,
    val date: String? = null,
    val country: String? = null
)

@Serializable
data class MusicBrainzTagDto(
    val count: Int = 0,
    val name: String = ""
)

@Serializable
data class MusicBrainzArtistSearchResponse(
    val count: Int = 0,
    val offset: Int = 0,
    val artists: List<MusicBrainzArtistDto> = emptyList()
)

@Serializable
data class MusicBrainzArtistDto(
    val id: String = "",
    val name: String = "",
    val type: String? = null,
    val country: String? = null,
    val disambiguation: String? = null,
    val score: Int = 0,
    val tags: List<MusicBrainzTagDto> = emptyList()
)

@Serializable
data class MusicBrainzReleaseSearchResponse(
    val count: Int = 0,
    val offset: Int = 0,
    val releases: List<MusicBrainzReleaseSearchDto> = emptyList()
)

@Serializable
data class MusicBrainzReleaseSearchDto(
    val id: String = "",
    val title: String = "",
    val score: Int = 0,
    val status: String? = null,
    val date: String? = null,
    val country: String? = null,
    @SerialName("track-count") val trackCount: Int = 0,
    @SerialName("artist-credit") val artistCredit: List<MusicBrainzArtistCreditDto> = emptyList()
)

// --- Cover Art Archive DTOs ---

@Serializable
data class CoverArtReleaseResponse(
    val release: String? = null,
    val images: List<CoverArtImageDto> = emptyList()
)

@Serializable
data class CoverArtImageDto(
    val front: Boolean = false,
    val back: Boolean = false,
    val image: String = "",
    val approved: Boolean = false,
    val thumbnails: CoverArtThumbnailsDto? = null
)

@Serializable
data class CoverArtThumbnailsDto(
    @SerialName("250") val small250: String? = null,
    @SerialName("500") val medium500: String? = null,
    @SerialName("1200") val large1200: String? = null,
    val small: String? = null,
    val large: String? = null
)

// --- iTunes Search API DTOs ---

@Serializable
data class ItunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ItunesTrackDto> = emptyList()
)

@Serializable
data class ItunesTrackDto(
    val wrapperType: String? = null,
    val kind: String? = null,
    val artistId: Long? = null,
    val collectionId: Long? = null,
    val trackId: Long? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val trackName: String? = null,
    val artworkUrl60: String? = null,
    val artworkUrl100: String? = null,
    val releaseDate: String? = null,
    val trackExplicitness: String? = null,
    val trackNumber: Int? = null,
    val trackTimeMillis: Long? = null,
    val primaryGenreName: String? = null,
    val previewUrl: String? = null
)

// --- LRCLIB Authorized Open Lyrics API DTOs ---

@Serializable
data class LrclibTrackDto(
    val id: Long = 0L,
    val trackName: String = "",
    val artistName: String = "",
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

// --- Configurable Authorized Audio Stream Catalog DTOs ---

@Serializable
data class AuthorizedCatalogSearchResponse(
    val tracks: List<AuthorizedTrackStreamDto> = emptyList(),
    val artists: List<AuthorizedArtistDto> = emptyList(),
    val albums: List<AuthorizedAlbumDto> = emptyList(),
    val playlists: List<AuthorizedPlaylistDto> = emptyList(),
    val totalCount: Int = 0,
    val hasMore: Boolean = false
)

@Serializable
data class AuthorizedAlbumDto(
    val id: String,
    val title: String,
    val artist: String,
    val releaseYear: Int = 0,
    val trackCount: Int = 0,
    val artworkUrl: String = ""
)

@Serializable
data class AuthorizedPlaylistDto(
    val id: String,
    val title: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val ownerName: String = "",
    val isPublicPermitted: Boolean = false
)

@Serializable
data class AuthorizedTrackStreamDto(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val mimeType: String = "audio/mpeg",
    val bitrateKbps: Int = 0,
    val releaseYear: Int = 0,
    val genre: String = "",
    val isExplicit: Boolean = false
)

@Serializable
data class AuthorizedArtistDto(
    val id: String,
    val name: String,
    val genre: String = "",
    val bio: String = "",
    val artworkUrl: String = ""
)
