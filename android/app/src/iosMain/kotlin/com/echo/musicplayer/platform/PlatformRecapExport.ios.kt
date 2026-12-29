package com.echo.musicplayer.platform

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Native SwiftUI/UIKit bridge implementing `UIActivityViewController` sharing and
 * `PHPhotoLibrary` poster export for [PlatformRecapExport].
 */
interface IosRecapExportBridge {
    fun savePosterToGallery(
        requestId: String,
        year: Int,
        topTrackTitles: List<String>,
        topArtistNames: List<String>,
        totalMinutes: Int,
        artistCount: Int,
        activeDays: Int,
        topAlbumTitle: String,
        archetypeTitle: String,
        brandName: String
    )

    fun sharePoster(
        requestId: String,
        year: Int,
        topTrackTitles: List<String>,
        topArtistNames: List<String>,
        totalMinutes: Int,
        artistCount: Int,
        activeDays: Int,
        topAlbumTitle: String,
        archetypeTitle: String,
        brandName: String
    )

    fun shareSummaryText(requestId: String, text: String)
}

object IosRecapExportRegistry {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pending = mutableMapOf<String, CancellableContinuation<Boolean>>()
    private var nextId: Long = 1L

    var bridge: IosRecapExportBridge? = null
        private set

    fun attachBridge(exportBridge: IosRecapExportBridge?) {
        bridge = exportBridge
    }

    internal suspend fun awaitRequest(block: (requestId: String, bridge: IosRecapExportBridge) -> Unit): Boolean {
        val activeBridge = bridge ?: return false
        return suspendCancellableCoroutine { continuation ->
            mainScope.launch {
                if (!continuation.isActive) return@launch
                val requestId = "recap_${nextId++}"
                pending[requestId] = continuation
                continuation.invokeOnCancellation {
                    pending.remove(requestId)
                }
                runCatching {
                    block(requestId, activeBridge)
                }.onFailure {
                    pending.remove(requestId)
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        }
    }

    fun complete(requestId: String, success: Boolean) {
        mainScope.launch {
            val cont = pending.remove(requestId) ?: return@launch
            if (cont.isActive) {
                cont.resume(success)
            }
        }
    }
}

actual object PlatformRecapExport {
    actual suspend fun savePosterToGallery(payload: RecapPosterPayload): Boolean =
        IosRecapExportRegistry.awaitRequest { requestId, bridge ->
            bridge.savePosterToGallery(
                requestId = requestId,
                year = payload.year,
                topTrackTitles = payload.topTrackTitles,
                topArtistNames = payload.topArtistNames,
                totalMinutes = payload.totalMinutes,
                artistCount = payload.artistCount,
                activeDays = payload.activeDays,
                topAlbumTitle = payload.topAlbumTitle,
                archetypeTitle = payload.archetypeTitle,
                brandName = payload.brandName
            )
        }

    actual suspend fun sharePoster(payload: RecapPosterPayload): Boolean =
        IosRecapExportRegistry.awaitRequest { requestId, bridge ->
            bridge.sharePoster(
                requestId = requestId,
                year = payload.year,
                topTrackTitles = payload.topTrackTitles,
                topArtistNames = payload.topArtistNames,
                totalMinutes = payload.totalMinutes,
                artistCount = payload.artistCount,
                activeDays = payload.activeDays,
                topAlbumTitle = payload.topAlbumTitle,
                archetypeTitle = payload.archetypeTitle,
                brandName = payload.brandName
            )
        }

    actual suspend fun shareSummaryText(text: String): Boolean {
        if (text.isBlank()) return false
        return IosRecapExportRegistry.awaitRequest { requestId, bridge ->
            bridge.shareSummaryText(requestId = requestId, text = text)
        }
    }
}
