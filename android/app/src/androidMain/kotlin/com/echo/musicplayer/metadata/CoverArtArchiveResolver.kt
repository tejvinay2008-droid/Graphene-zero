package com.echo.musicplayer.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.network.api.CoverArtArchiveApi
import com.echo.musicplayer.network.executeSafeApiCall

/**
 * Resolves verified front album cover URLs directly from Cover Art Archive by MusicBrainz Release MBID.
 * Returns null cleanly when no release cover exists — never synthesizes placeholder artwork URLs.
 */
class CoverArtArchiveResolver(
    private val coverArtArchiveApi: CoverArtArchiveApi
) {
    suspend fun resolveFrontCoverUrl(releaseMbid: String?): AppResult<String?> {
        val cleanMbid = releaseMbid?.trim().orEmpty()
        if (cleanMbid.isEmpty()) return AppResult.Success(null)

        return when (val res = executeSafeApiCall { coverArtArchiveApi.getReleaseArtwork(cleanMbid) }) {
            is AppResult.Success -> {
                val front = res.data.images.firstOrNull { it.front }
                    ?: res.data.images.firstOrNull()
                val resolvedUrl = front?.thumbnails?.large1200
                    ?: front?.thumbnails?.medium500
                    ?: front?.thumbnails?.large
                    ?: front?.image?.takeIf { it.isNotBlank() }
                AppResult.Success(resolvedUrl)
            }
            is AppResult.Error -> {
                // HTTP 404 on Cover Art Archive means no uploaded artwork exists for that MBID.
                if (res.error is com.echo.musicplayer.core.NetworkError.HttpError && res.error.statusCode == 404) {
                    AppResult.Success(null)
                } else {
                    res
                }
            }
            AppResult.Loading -> AppResult.Loading
        }
    }
}
