package com.echo.musicplayer.platform

actual object PlatformRecapExport {
    actual suspend fun savePosterToGallery(payload: RecapPosterPayload): Boolean = false
    actual suspend fun sharePoster(payload: RecapPosterPayload): Boolean = false
    actual suspend fun shareSummaryText(text: String): Boolean = false
}
