package com.echo.musicplayer.music.providers.archive

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class ArchiveAdvancedSearchResponse(
    val response: ArchiveSearchResponseBody = ArchiveSearchResponseBody()
)

@Serializable
data class ArchiveSearchResponseBody(
    val numFound: Int = 0,
    val start: Int = 0,
    val docs: List<ArchiveDocDto> = emptyList()
)

@Serializable
data class ArchiveDocDto(
    val identifier: String = "",
    val title: String? = null,
    val creator: String? = null,
    val licenseurl: String? = null,
    val date: String? = null
)

@Serializable
data class ArchiveItemMetadataResponse(
    val files: List<ArchiveFileDto> = emptyList(),
    val metadata: ArchiveItemMetadataDto? = null
)

@Serializable
data class ArchiveItemMetadataDto(
    val identifier: String? = null,
    val title: String? = null,
    val creator: String? = null,
    val licenseurl: String? = null,
    val date: String? = null,
    val subject: String? = null
)

@Serializable
data class ArchiveFileDto(
    val name: String = "",
    val source: String? = null,
    val format: String? = null,
    val length: String? = null,
    val title: String? = null
)

interface InternetArchiveApi {
    @GET("advancedsearch.php")
    suspend fun searchAudioItems(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "creator", "licenseurl", "date"),
        @Query("rows") rows: Int = 10,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): ArchiveAdvancedSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getItemMetadata(
        @Path("identifier") identifier: String
    ): ArchiveItemMetadataResponse
}
