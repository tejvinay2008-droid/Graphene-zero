package com.echo.musicplayer.music.providers.audius

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class AudiusArtworkDto(
    @SerialName("150x150") val small150: String? = null,
    @SerialName("480x480") val medium480: String? = null,
    @SerialName("1000x1000") val large1000: String? = null
)

@Serializable
data class AudiusUserDto(
    val id: String = "",
    val name: String = "",
    val handle: String = "",
    val bio: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("profile_picture") val profilePicture: AudiusArtworkDto? = null
)

@Serializable
data class AudiusDownloadDto(
    @SerialName("is_downloadable") val isDownloadable: Boolean = false
)

@Serializable
data class AudiusTrackDto(
    val id: String = "",
    val title: String = "",
    val duration: Long = 0L,
    val genre: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val license: String? = null,
    @SerialName("is_streamable") val isStreamable: Boolean? = null,
    @SerialName("is_downloadable") val isDownloadable: Boolean = false,
    val download: AudiusDownloadDto? = null,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null
)

@Serializable
data class AudiusPlaylistDto(
    val id: String = "",
    @SerialName("playlist_name") val playlistName: String = "",
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null,
    @SerialName("track_count") val trackCount: Int? = null
)

@Serializable
data class AudiusTracksResponse(
    val data: List<AudiusTrackDto> = emptyList()
)

@Serializable
data class AudiusSingleTrackResponse(
    val data: AudiusTrackDto? = null
)

@Serializable
data class AudiusUsersResponse(
    val data: List<AudiusUserDto> = emptyList()
)

@Serializable
data class AudiusPlaylistsResponse(
    val data: List<AudiusPlaylistDto> = emptyList()
)

interface AudiusApi {
    @GET("v1/tracks/search")
    suspend fun searchTracks(
        @Query("query") query: String,
        @Query("app_name") appName: String = "GrapheneZero",
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): AudiusTracksResponse

    @GET("v1/tracks/{trackId}")
    suspend fun getTrack(
        @Path("trackId") trackId: String,
        @Query("app_name") appName: String = "GrapheneZero"
    ): AudiusSingleTrackResponse

    @GET("v1/users/search")
    suspend fun searchUsers(
        @Query("query") query: String,
        @Query("app_name") appName: String = "GrapheneZero",
        @Query("limit") limit: Int = 15,
        @Query("offset") offset: Int = 0
    ): AudiusUsersResponse

    @GET("v1/playlists/search")
    suspend fun searchPlaylists(
        @Query("query") query: String,
        @Query("app_name") appName: String = "GrapheneZero",
        @Query("limit") limit: Int = 15,
        @Query("offset") offset: Int = 0
    ): AudiusPlaylistsResponse
}
