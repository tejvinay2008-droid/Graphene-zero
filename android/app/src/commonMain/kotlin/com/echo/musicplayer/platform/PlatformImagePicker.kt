package com.echo.musicplayer.platform

import com.echo.musicplayer.ui.image.PickedCoverMedia

/**
 * Platform media picker abstraction for choosing playlist/song/artist cover art
 * (images, animated GIFs, and looping videos).
 */
expect object PlatformImagePicker {
    fun pickImage(onResult: (bytes: ByteArray?, error: String?) -> Unit)
    fun pickCoverMedia(onResult: (media: PickedCoverMedia?, error: String?) -> Unit)
}
