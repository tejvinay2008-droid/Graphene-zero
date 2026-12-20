package com.echo.musicplayer.music.download

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import kotlinx.coroutines.flow.Flow

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class AudioFormat(val extension: String, val defaultMimeType: String) {
    MP3("mp3", "audio/mpeg"),
    M4A("m4a", "audio/mp4"),
    OGG("ogg", "audio/ogg"),
    OPUS("opus", "audio/opus"),
    MP4("mp4", "video/mp4"),
    MKV("mkv", "video/x-matroska");

    val isVideo: Boolean
        get() = this == MP4 || this == MKV
}

data class DownloadedTrackRecord(
    val downloadId: String,
    val provider: ProviderSource,
    val remoteTrackId: String,
    val originalTitle: String,
    val artist: String,
    val album: String,
    val artworkUri: String,
    val localCoverPath: String = "",
    val durationMs: Long = 0L,
    val fileUri: String = "",
    val localFilePath: String = "",
    val relativePath: String = DownloadHelpers.RELATIVE_MUSIC_PATH,
    val fileName: String = "",
    val mimeType: String = "audio/mpeg",
    val audioFormat: AudioFormat = AudioFormat.MP3,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val progressPercent: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val downloadDate: Long = 0L
) {
    val formattedSpeed: String
        get() = DownloadHelpers.formatSpeedBytesPerSec(speedBytesPerSec)
}

/**
 * Phase 4 real download manager contract operating exclusively on explicitly authorized
 * [OnlineTrack] records (`isDownloadAuthorized == true`), persisting state in Room and
 * writing verified audio files to `Music/Graphene Zero/`.
 */
interface MusicDownloadManager {
    val downloads: Flow<List<DownloadedTrackRecord>>
    val activeQueue: Flow<List<DownloadedTrackRecord>>
    val downloadHistory: Flow<List<DownloadedTrackRecord>>
    val completedDownloads: Flow<List<DownloadedTrackRecord>>

    suspend fun enqueueDownload(track: OnlineTrack): AppResult<DownloadedTrackRecord>
    suspend fun pauseDownload(downloadId: String): AppResult<Unit>
    suspend fun resumeDownload(downloadId: String): AppResult<Unit>
    suspend fun cancelDownload(downloadId: String): AppResult<Unit>
    suspend fun retryDownload(downloadId: String): AppResult<Unit>
    suspend fun deleteDownloadRecord(downloadId: String): AppResult<Unit>
    suspend fun deleteDownloadedMediaUri(fileUri: String, filePath: String = ""): AppResult<Unit> =
        AppResult.Success(Unit)
    suspend fun clearDownloadHistory(): AppResult<Unit>
    suspend fun isAlreadyDownloaded(provider: ProviderSource, remoteTrackId: String): Boolean
    suspend fun syncSafFolderDownloads() {}
}

object DownloadHelpers {
    const val RELATIVE_MUSIC_PATH = "Music/Graphene Zero/"
    const val RELATIVE_MOVIES_PATH = "Movies/Graphene Zero/"

    fun buildDownloadId(provider: ProviderSource, remoteTrackId: String): String =
        "${provider.name.lowercase()}:${remoteTrackId.trim()}"

    fun computeProgressPercent(bytesDownloaded: Long, totalBytes: Long): Int {
        if (totalBytes <= 0L) return 0
        return ((bytesDownloaded.toDouble() / totalBytes.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }

    fun formatSpeedBytesPerSec(bytesPerSec: Long): String = when {
        bytesPerSec <= 0L -> ""
        bytesPerSec >= 1024L * 1024L -> {
            val tenths = ((bytesPerSec * 10L) / (1024L * 1024L)).coerceAtLeast(1L)
            "${tenths / 10L}.${tenths % 10L} MB/s"
        }
        bytesPerSec >= 1024L -> "${bytesPerSec / 1024L} KB/s"
        else -> "$bytesPerSec B/s"
    }

    fun inferAudioFormat(
        mimeType: String?,
        url: String,
        isVideoSong: Boolean = false
    ): AudioFormat {
        val mime = mimeType?.lowercase().orEmpty()
        val path = url.substringBefore('?').lowercase()
        val query = url.substringAfter('?', "").lowercase()
            .replace("%2f", "/")
        return when {
            mime.contains("matroska") || mime.contains("x-mkv") || path.endsWith(".mkv") ||
                query.contains("mime=video/x-matroska") ||
                (isVideoSong && (mime.contains("video/webm") || path.endsWith(".webm") || query.contains("mime=video/webm"))) -> AudioFormat.MKV
            mime.contains("video/mp4") || path.endsWith(".mp4") ||
                query.contains("mime=video/mp4") -> AudioFormat.MP4
            mime.contains("mpeg") || mime.contains("audio/mp3") || path.endsWith(".mp3") ||
                query.contains("mime=audio/mpeg") -> AudioFormat.MP3
            mime.contains("opus") || mime.contains("webm") || path.endsWith(".opus") ||
                query.contains("mime=audio/webm") || query.contains("mime=audio/opus") -> AudioFormat.OPUS
            mime.contains("ogg") || mime.contains("vorbis") || path.endsWith(".ogg") ||
                query.contains("mime=audio/ogg") -> AudioFormat.OGG
            mime.contains("mp4") || mime.contains("aac") || path.endsWith(".m4a") ||
                query.contains("mime=audio/mp4") -> if (isVideoSong) AudioFormat.MP4 else AudioFormat.M4A
            isVideoSong -> AudioFormat.MP4
            else -> AudioFormat.MP3
        }
    }

    fun sanitizeFileBaseName(artist: String, title: String, fallback: String): String {
        val raw = listOf(artist.trim(), title.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" - ")
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
        return cleaned.ifBlank { fallback.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "track" } }
    }
}
