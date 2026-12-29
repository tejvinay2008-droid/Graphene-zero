package com.echo.musicplayer.platform

import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.PickedCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSData

/**
 * SwiftUI / UIKit image-picker delegate registered at launch when running inside `iosApp`.
 * Swift presents `PHPickerViewController` and returns the selected bytes via
 * [IosImagePickerRegistry.completePick].
 */
interface IosImagePickerHost {
    fun pickImageData(requestId: String)
}

object IosImagePickerRegistry {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pendingCallbacks = mutableMapOf<String, (bytes: ByteArray?, error: String?) -> Unit>()
    private var nextRequestId: Long = 1L

    var host: IosImagePickerHost? = null
        private set

    fun attachHost(pickerHost: IosImagePickerHost?) {
        host = pickerHost
    }

    internal fun dispatchPick(onResult: (bytes: ByteArray?, error: String?) -> Unit) {
        mainScope.launch {
            val activeHost = host
            if (activeHost == null) {
                onResult(null, "iOS image picker delegate not attached.")
                return@launch
            }
            val requestId = "pick_${nextRequestId++}"
            pendingCallbacks[requestId] = onResult
            activeHost.pickImageData(requestId)
        }
    }

    fun completePick(requestId: String, data: NSData?, error: String?) {
        mainScope.launch {
            val callback = pendingCallbacks.remove(requestId) ?: return@launch
            callback(data?.toByteArray(), error)
        }
    }
}

actual object PlatformImagePicker {
    actual fun pickImage(onResult: (bytes: ByteArray?, error: String?) -> Unit) {
        IosImagePickerRegistry.dispatchPick(onResult)
    }

    actual fun pickCoverMedia(onResult: (media: PickedCoverMedia?, error: String?) -> Unit) {
        pickImage { bytes, error ->
            if (bytes != null && bytes.isNotEmpty()) {
                val mediaType = detectCoverMediaType("", bytes)
                val ext = when (mediaType) {
                    CoverMediaType.GIF -> "gif"
                    CoverMediaType.VIDEO -> "mp4"
                    CoverMediaType.IMAGE -> "jpg"
                }
                val staged = PlatformStorage.saveCustomCoverBytes(
                    category = "picked",
                    entityId = "cover_${currentTimeMillis()}",
                    bytes = bytes,
                    extension = ext
                )
                onResult(
                    PickedCoverMedia(
                        stagedFilePath = staged,
                        bytes = bytes,
                        mediaType = mediaType
                    ),
                    null
                )
            } else {
                onResult(null, error)
            }
        }
    }
}
