package com.echo.musicplayer.ui.image

enum class CoverMediaType {
    IMAGE,
    GIF,
    VIDEO
}

const val PREVIEW_URI_SPATIAL_AUDIO_GIF = "graphene-asset://drawable/spatial_audio_preview.gif"
const val PREVIEW_URI_LOSSLESS_AUDIO_GIF = "graphene-asset://drawable/lossless_audio_preview.gif"

data class PickedCoverMedia(
    val stagedFilePath: String? = null,
    val bytes: ByteArray? = null,
    val mediaType: CoverMediaType = CoverMediaType.IMAGE,
    val extension: String = "jpg"
)

private val VIDEO_COVER_EXTENSIONS = setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi")

fun isVideoCoverPath(pathOrUri: String): Boolean {
    val clean = pathOrUri.trim().lowercase().substringBefore('?').substringBefore('#')
    val ext = clean.substringAfterLast('.', "")
    return ext in VIDEO_COVER_EXTENSIONS || (clean.startsWith("content://") && clean.contains("/video/"))
}

fun isGifCoverBytes(bytes: ByteArray?): Boolean =
    bytes != null &&
        bytes.size >= 6 &&
        bytes[0] == 'G'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte()

fun detectCoverMediaType(pathOrUri: String, bytes: ByteArray? = null): CoverMediaType {
    if (isGifCoverBytes(bytes)) return CoverMediaType.GIF
    val clean = pathOrUri.trim().lowercase().substringBefore('?').substringBefore('#')
    val ext = clean.substringAfterLast('.', "")
    return when {
        ext == "gif" -> CoverMediaType.GIF
        ext in VIDEO_COVER_EXTENSIONS || (clean.startsWith("content://") && clean.contains("/video/")) -> CoverMediaType.VIDEO
        bytes != null && bytes.size >= 12 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte() -> CoverMediaType.VIDEO
        bytes != null && bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0x1A &&
            (bytes[1].toInt() and 0xFF) == 0x45 &&
            (bytes[2].toInt() and 0xFF) == 0xDF &&
            (bytes[3].toInt() and 0xFF) == 0xA3 -> CoverMediaType.VIDEO
        else -> CoverMediaType.IMAGE
    }
}
