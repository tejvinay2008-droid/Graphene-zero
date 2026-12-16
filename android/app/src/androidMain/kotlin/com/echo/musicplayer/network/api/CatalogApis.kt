package com.echo.musicplayer.network.api

import com.echo.musicplayer.network.dto.AuthorizedCatalogSearchResponse
import com.echo.musicplayer.network.dto.AuthorizedTrackStreamDto
import com.echo.musicplayer.network.dto.CoverArtReleaseResponse
import com.echo.musicplayer.network.dto.ItunesSearchResponse
import com.echo.musicplayer.network.dto.LrclibTrackDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzRecordingDto
import com.echo.musicplayer.network.dto.MusicBrainzRecordingSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchDto
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchResponse
import retrofit2.http.GET
import retrofit2.http.HeaderMap
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface MusicBrainzApi {
    @GET("ws/2/recording/")
    suspend fun searchRecordings(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 10,
        @Query("offset") offset: Int = 0
    ): MusicBrainzRecordingSearchResponse

    @GET("ws/2/recording/{mbid}")
    suspend fun lookupRecording(
        @Path("mbid") mbid: String,
        @Query("inc") inc: String = "artists+releases+tags",
        @Query("fmt") format: String = "json"
    ): MusicBrainzRecordingDto

    @GET("ws/2/artist/")
    suspend fun searchArtists(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 10,
        @Query("offset") offset: Int = 0
    ): MusicBrainzArtistSearchResponse

    @GET("ws/2/artist/{mbid}")
    suspend fun lookupArtist(
        @Path("mbid") mbid: String,
        @Query("inc") inc: String = "tags+releases",
        @Query("fmt") format: String = "json"
    ): MusicBrainzArtistDto

    @GET("ws/2/release/")
    suspend fun searchReleases(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 10,
        @Query("offset") offset: Int = 0
    ): MusicBrainzReleaseSearchResponse

    @GET("ws/2/release/{mbid}")
    suspend fun lookupRelease(
        @Path("mbid") mbid: String,
        @Query("inc") inc: String = "artists+recordings",
        @Query("fmt") format: String = "json"
    ): MusicBrainzReleaseSearchDto
}

interface CoverArtArchiveApi {
    @GET("release/{mbid}")
    suspend fun getReleaseArtwork(
        @Path("mbid") releaseMbid: String
    ): CoverArtReleaseResponse
}

interface ItunesSearchApi {
    @GET("search")
    suspend fun search(
        @Query("term") term: String,
        @Query("media") media: String = "music",
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 20
    ): ItunesSearchResponse
}

interface LrclibApi {
    @GET("api/get")
    suspend fun getTrackLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") durationSeconds: Int? = null
    ): LrclibTrackDto

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("q") query: String
    ): List<LrclibTrackDto>
}

interface AuthorizedAudioCatalogApi {
    @GET
    suspend fun searchCatalog(
        @Url url: String,
        @Query("q") query: String,
        @Query("type") type: String = "all",
        @Query("limit") limit: Int = 25,
        @Query("offset") offset: Int = 0,
        @HeaderMap headers: Map<String, String> = emptyMap()
    ): AuthorizedCatalogSearchResponse

    @GET
    suspend fun resolveStream(
        @Url url: String,
        @HeaderMap headers: Map<String, String> = emptyMap()
    ): AuthorizedTrackStreamDto
}
