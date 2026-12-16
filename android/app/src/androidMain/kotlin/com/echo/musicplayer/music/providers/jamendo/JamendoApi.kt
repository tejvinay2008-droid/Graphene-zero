package com.echo.musicplayer.music.providers.jamendo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class JamendoHeadersDto(
    val status: String = "",
    val code: Int = 0,
    @SerialName("results_count") val resultsCount: Int = 0
)

@Serializable
data class JamendoTracksResponse(
    val headers: JamendoHeadersDto = JamendoHeadersDto(),
    val results: List<JamendoTrackDto> = emptyList()
)

@Serializable
data class JamendoTrackDto(
    val id: String = "",
    val name: String = "",
    val duration: Long = 0L,
    @SerialName("artist_id") val artistId: String = "",
    @SerialName("artist_name") val artistName: String = "",
    @SerialName("album_name") val albumName: String? = null,
    @SerialName("album_id") val albumId: String? = null,
    val releasedate: String? = null,
    val audio: String = "",
    val audiodownload: String? = null,
    @SerialName("audiodownload_allowed") val audioDownloadAllowed: Boolean = false,
    val image: String? = null,
    @SerialName("album_image") val albumImage: String? = null,
    @SerialName("license_ccurl") val licenseCcUrl: String? = null
)

@Serializable
data class JamendoArtistsResponse(
    val headers: JamendoHeadersDto = JamendoHeadersDto(),
    val results: List<JamendoArtistDto> = emptyList()
)

@Serializable
data class JamendoArtistDto(
    val id: String = "",
    val name: String = "",
    val image: String? = null
)

@Serializable
data class JamendoAlbumsResponse(
    val headers: JamendoHeadersDto = JamendoHeadersDto(),
    val results: List<JamendoAlbumDto> = emptyList()
)

@Serializable
data class JamendoAlbumDto(
    val id: String = "",
    val name: String = "",
    @SerialName("artist_name") val artistName: String = "",
    val releasedate: String? = null,
    val image: String? = null
)

@Serializable
data class JamendoPlaylistsResponse(
    val headers: JamendoHeadersDto = JamendoHeadersDto(),
    val results: List<JamendoPlaylistDto> = emptyList()
)

@Serializable
data class JamendoPlaylistDto(
    val id: String = "",
    val name: String = "",
    @SerialName("user_name") val userName: String? = null,
    val creationdate: String? = null
)

interface JamendoApi {
    @GET("v3.0/tracks/")
    suspend fun searchTracks(
        @Query("client_id") clientId: String,
        @Query("namesearch") nameSearch: String? = null,
        @Query("id") trackId: String? = null,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("audioformat") audioFormat: String = "mp32",
        @Query("audiodlformat") audioDlFormat: String = "mp32",
        @Query("imagesize") imageSize: Int = 400
    ): JamendoTracksResponse

    @GET("v3.0/artists/")
    suspend fun searchArtists(
        @Query("client_id") clientId: String,
        @Query("namesearch") nameSearch: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 15,
        @Query("offset") offset: Int = 0
    ): JamendoArtistsResponse

    @GET("v3.0/albums/")
    suspend fun searchAlbums(
        @Query("client_id") clientId: String,
        @Query("namesearch") nameSearch: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 15,
        @Query("offset") offset: Int = 0,
        @Query("imagesize") imageSize: Int = 400
    ): JamendoAlbumsResponse

    @GET("v3.0/playlists/")
    suspend fun searchPlaylists(
        @Query("client_id") clientId: String,
        @Query("namesearch") nameSearch: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 15,
        @Query("offset") offset: Int = 0
    ): JamendoPlaylistsResponse
}
