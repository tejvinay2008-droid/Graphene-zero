package com.echo.musicplayer.music.playback

import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.player.RepeatModeState
import kotlinx.serialization.Serializable

/**
 * Origin of any track queued in Graphene Zero's unified Media3 player.
 */
@Serializable
enum class PlayableSourceType {
    LOCAL,
    DOWNLOADED,
    AUTHORIZED_ONLINE
}

/**
 * Unified track model supporting offline local files, downloaded tracks,
 * and full-track authorized online streams inside a single queue.
 */
@Serializable
data class PlayableTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
    val sourceType: PlayableSourceType = PlayableSourceType.LOCAL,
    val localUriOrPath: String = "",
    val provider: ProviderSource? = null,
    val providerTrackId: String? = null,
    val isFullTrackStreamAllowed: Boolean = true,
    val streamUrl: String = "",
    val licenseLabel: String? = null,
    val isExplicit: Boolean = false,
    val isFavorite: Boolean = false,
    val hasVideoStream: Boolean = false,
    val artistBrowseId: String = "",
    val audioTrackId: String? = null,
    val videoTrackId: String? = null,
    val isVideoSource: Boolean = false
) {
    val isVideoTrack: Boolean
        get() = hasVideoStream ||
            isVideoSource ||
            videoTrackId != null ||
            localUriOrPath.endsWith(".mp4", ignoreCase = true) ||
            localUriOrPath.endsWith(".mkv", ignoreCase = true) ||
            streamUrl.endsWith(".mp4", ignoreCase = true) ||
            streamUrl.endsWith(".mkv", ignoreCase = true)

    val resolvedMediaUri: String
        get() = when (sourceType) {
            PlayableSourceType.LOCAL,
            PlayableSourceType.DOWNLOADED -> localUriOrPath
            PlayableSourceType.AUTHORIZED_ONLINE -> streamUrl
        }

    fun toTrackItem(): TrackItem {
        val playbackSource = when (sourceType) {
            PlayableSourceType.LOCAL -> PlaybackSource.LOCAL
            PlayableSourceType.DOWNLOADED -> PlaybackSource.DOWNLOADED
            PlayableSourceType.AUTHORIZED_ONLINE -> PlaybackSource.AUTHORIZED_ONLINE
        }
        return TrackItem(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            localPath = if (sourceType != PlayableSourceType.AUTHORIZED_ONLINE && localUriOrPath.startsWith("/")) {
                localUriOrPath
            } else "",
            contentUri = resolvedMediaUri,
            streamUrl = if (sourceType == PlayableSourceType.AUTHORIZED_ONLINE) streamUrl else "",
            mimeType = if (hasVideoStream || isVideoTrack) "video/mp4" else "audio/*",
            playbackSource = playbackSource,
            isExplicit = isExplicit,
            isFavorite = isFavorite,
            legacyTrackId = id,
            artistBrowseId = artistBrowseId
        )
    }

    fun toLegacyTrack(): Track = toTrackItem().toLegacyTrack()
}

const val GRAPHENE_STREAM_SCHEME = "graphene-stream://"

fun buildGrapheneStreamUri(
    provider: ProviderSource,
    trackId: String,
    preferVideo: Boolean = false
): String = if (preferVideo) {
    "$GRAPHENE_STREAM_SCHEME${provider.name}/$trackId?video=1"
} else {
    "$GRAPHENE_STREAM_SCHEME${provider.name}/$trackId"
}

fun parseGrapheneStreamUri(uri: String): Pair<ProviderSource, String>? {
    if (!uri.startsWith(GRAPHENE_STREAM_SCHEME)) return null
    val rest = uri.removePrefix(GRAPHENE_STREAM_SCHEME)
    val slash = rest.indexOf('/')
    if (slash <= 0 || slash >= rest.lastIndex) return null
    val provider = runCatching { ProviderSource.valueOf(rest.substring(0, slash)) }.getOrNull() ?: return null
    val rawTail = rest.substring(slash + 1)
    val trackId = rawTail.substringBefore('?')
    return if (trackId.isNotBlank()) provider to trackId else null
}

fun parseGrapheneStreamVideoFlag(uri: String): Boolean? {
    if (!uri.startsWith(GRAPHENE_STREAM_SCHEME)) return null
    val query = uri.substringAfter('?', "")
    return when {
        query.contains("video=1") -> true
        query.contains("video=0") -> false
        else -> null
    }
}

fun OnlineTrack.toPlayableTrack(): PlayableTrack = PlayableTrack(
    id = stableCompositeId,
    title = title,
    artist = artistName,
    album = albumName.orEmpty(),
    artworkUrl = artworkUrl.orEmpty(),
    durationMs = durationMs,
    sourceType = PlayableSourceType.AUTHORIZED_ONLINE,
    provider = provider,
    providerTrackId = id,
    isFullTrackStreamAllowed = isFullTrackStreamAllowed,
    streamUrl = if (isFullTrackStreamAllowed) {
        streamUrl.ifBlank { buildGrapheneStreamUri(provider, id, preferVideo = isVideo) }
    } else "",
    licenseLabel = licenseLabel,
    hasVideoStream = isVideo,
    artistBrowseId = artistId.orEmpty(),
    audioTrackId = if (!isVideo) id else null,
    videoTrackId = if (isVideo) id else null,
    isVideoSource = isVideo
)

fun TrackItem.toPlayableTrack(): PlayableTrack {
    val rawOnlineUri = if (playbackSource == PlaybackSource.AUTHORIZED_ONLINE) {
        streamUrl.ifBlank { contentUri }
    } else ""
    val parsed = parseGrapheneStreamUri(rawOnlineUri)
    val explicitVideoFlag = parseGrapheneStreamVideoFlag(rawOnlineUri)
    val inferredVideo = explicitVideoFlag ?: (
        mimeType.startsWith("video/", ignoreCase = true) ||
            contentUri.endsWith(".mp4", ignoreCase = true) ||
            contentUri.endsWith(".mkv", ignoreCase = true)
        )
    val rawTrackId = parsed?.second
    return PlayableTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        sourceType = when (playbackSource) {
            PlaybackSource.LOCAL -> PlayableSourceType.LOCAL
            PlaybackSource.DOWNLOADED -> PlayableSourceType.DOWNLOADED
            PlaybackSource.AUTHORIZED_ONLINE -> PlayableSourceType.AUTHORIZED_ONLINE
        },
        localUriOrPath = when {
            contentUri.isNotBlank() && playbackSource != PlaybackSource.AUTHORIZED_ONLINE -> contentUri
            localPath.isNotBlank() -> localPath
            else -> contentUri
        },
        provider = parsed?.first,
        providerTrackId = rawTrackId,
        streamUrl = rawOnlineUri,
        isFullTrackStreamAllowed = playbackSource != PlaybackSource.AUTHORIZED_ONLINE ||
            streamUrl.startsWith("http") ||
            contentUri.startsWith("http") ||
            rawOnlineUri.startsWith(GRAPHENE_STREAM_SCHEME),
        isExplicit = isExplicit,
        isFavorite = isFavorite,
        hasVideoStream = inferredVideo,
        artistBrowseId = artistBrowseId,
        audioTrackId = if (!inferredVideo) rawTrackId else null,
        videoTrackId = if (inferredVideo) rawTrackId else null,
        isVideoSource = inferredVideo
    )
}

fun Track.toPlayableTrack(): PlayableTrack {
    val hasVerifiedLocalUri = contentUri.startsWith("content://") ||
        contentUri.startsWith("file://") ||
        (filePath.startsWith("/") && !contentUri.startsWith("http://") &&
            !contentUri.startsWith("https://") && !contentUri.startsWith(GRAPHENE_STREAM_SCHEME))
    val isOnline = !hasVerifiedLocalUri && (
        contentUri.startsWith("http://") ||
            contentUri.startsWith("https://") ||
            contentUri.startsWith(GRAPHENE_STREAM_SCHEME) ||
            artworkType == "online"
        )
    val isDownloaded = id.startsWith("dl_") ||
        artworkType == "downloaded" ||
        hasVerifiedLocalUri ||
        filePath.contains("/saved_songs/") ||
        filePath.contains("/Graphene")
    val source = when {
        isOnline -> PlayableSourceType.AUTHORIZED_ONLINE
        isDownloaded -> PlayableSourceType.DOWNLOADED
        else -> PlayableSourceType.LOCAL
    }
    val parsed = parseGrapheneStreamUri(contentUri)
    val explicitVideoFlag = parseGrapheneStreamVideoFlag(contentUri)
    val inferredVideo = explicitVideoFlag ?: (
        mimeType.startsWith("video/", ignoreCase = true) ||
            audioFormat.equals("MP4", ignoreCase = true) ||
            audioFormat.equals("MKV", ignoreCase = true) ||
            contentUri.endsWith(".mp4", ignoreCase = true) ||
            contentUri.endsWith(".mkv", ignoreCase = true) ||
            filePath.endsWith(".mp4", ignoreCase = true) ||
            filePath.endsWith(".mkv", ignoreCase = true)
        )
    val rawTrackId = parsed?.second ?: when {
        isOnline && id.startsWith("yt_") -> id.removePrefix("yt_").takeIf { it.isNotBlank() }
        isOnline && id.startsWith("youtube_music_") -> id.removePrefix("youtube_music_").takeIf { it.isNotBlank() }
        else -> null
    }
    return PlayableTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUri,
        durationMs = durationSeconds.toLong() * 1000L,
        sourceType = source,
        localUriOrPath = if (!isOnline) contentUri.ifBlank { filePath } else "",
        provider = parsed?.first,
        providerTrackId = rawTrackId,
        streamUrl = if (isOnline) contentUri else "",
        isFullTrackStreamAllowed = !isOnline || contentUri.isNotBlank(),
        isExplicit = isExplicit,
        isFavorite = isFavorite,
        hasVideoStream = inferredVideo,
        artistBrowseId = artistBrowseId,
        audioTrackId = if (!inferredVideo) rawTrackId else null,
        videoTrackId = if (inferredVideo) rawTrackId else null,
        isVideoSource = inferredVideo
    )
}

/**
 * Reactive playback UI snapshot combining transport, buffering, network recovery, and queue state.
 */
data class PlaybackUiState(
    val currentTrack: PlayableTrack? = null,
    val queue: List<PlayableTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val currentPositionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val videoAspectRatio: Float = 16f / 9f,
    val errorMessage: String? = null,
    val canRetry: Boolean = false
) {
    val bufferedPercent: Int
        get() = if (durationMs > 0L) {
            ((bufferedPositionMs.toFloat() / durationMs.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } else 0
}
