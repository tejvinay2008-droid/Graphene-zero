package com.echo.musicplayer.platform

import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.PickedCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType

/**
 * SwiftUI / UIKit image-picker delegate registered at launch when running inside `iosApp`.
 */
interface IosImagePickerHost {
    fun pickImageData(callback: (bytes: ByteArray?, error: String?) -> Unit)
}

object IosImagePickerRegistry {
    var host: IosImagePickerHost? = null
}

actual object PlatformImagePicker {
    actual fun pickImage(onResult: (bytes: ByteArray?, error: String?) -> Unit) {
        val activeHost = IosImagePickerRegistry.host
        if (activeHost == null) {
            onResult(null, "iOS image picker delegate not attached.")
            return
        }
        activeHost.pickImageData(onResult)
    }

    actual fun pickCoverMedia(onResult: (media: PickedCoverMedia?, error: String?) -> Unit) {
        pickImage { bytes, error ->
            if (bytes != null) {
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
