package com.echo.musicplayer.platform

data class RecapPosterPayload(
    val year: Int,
    val topTrackTitles: List<String>,
    val topArtistNames: List<String>,
    val totalMinutes: Int,
    val artistCount: Int,
    val activeDays: Int,
    val topAlbumTitle: String,
    val archetypeTitle: String,
    val collageArtPaths: List<String> = emptyList(),
    val brandName: String = "Graphene Zero"
)

expect object PlatformRecapExport {
    suspend fun savePosterToGallery(payload: RecapPosterPayload): Boolean
    suspend fun sharePoster(payload: RecapPosterPayload): Boolean
    suspend fun shareSummaryText(text: String): Boolean
}
