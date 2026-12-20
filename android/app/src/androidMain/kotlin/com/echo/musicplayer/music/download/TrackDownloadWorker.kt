package com.echo.musicplayer.music.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.GrapheneDatabase
import com.echo.musicplayer.di.GrapheneContainer
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.data.DownloadDao
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.library.UnifiedLibraryDeduplicator
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.network.NetworkConfig
import com.echo.musicplayer.network.OkHttpClientFactory
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * WorkManager [CoroutineWorker] implementing authorized track and video downloads with:
 * - Foreground `dataSync` service compliance across Android 8–17 (API 26–37)
 * - HTTP `Range: bytes=<offset>-` pause/resume + HTTP 403/410 client rotation & transient retries
 * - Adaptive separate video+audio muxing via [AdaptiveMediaMuxer] into `.mp4` / `.mkv` with sound
 * - Clean partial file deletion on failure or cancellation and SAF/MediaStore commit
 */
class TrackDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_DOWNLOAD_ID = "music_dl_id"
        const val KEY_PROGRESS_PERCENT = "music_dl_progress"
        const val KEY_SPEED_BPS = "music_dl_speed_bps"

        private const val CHANNEL_ID = "graphene_zero_downloads"
        private const val CHANNEL_NAME = "Music Downloads"
        private const val BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 350L
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val LOG_TAG = "GrapheneDownload"
    }

    private data class ResolvedDownloadTarget(
        val url: String,
        val userAgent: String,
        val mimeType: String? = null,
        val contentLength: Long = -1L,
        val extraHeaders: Map<String, String> = emptyMap(),
        val clientLabel: String = "unknown",
        val companionAudioUrl: String? = null,
        val companionAudioUserAgent: String? = null,
        val companionAudioMimeType: String? = null,
        val companionAudioHeaders: Map<String, String> = emptyMap()
    )

    private sealed class StreamTransferResult {
        data class Completed(
            val downloadedBytes: Long,
            val totalBytes: Long,
            val detectedMimeType: String?,
            val updatedTarget: ResolvedDownloadTarget
        ) : StreamTransferResult()

        data object PausedOrStopped : StreamTransferResult()
        data object RetryLater : StreamTransferResult()
        data class Failed(val errorMessage: String) : StreamTransferResult()
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID)?.trim().orEmpty()
        if (downloadId.isEmpty()) return@withContext Result.failure()

        ensureNotificationChannel()
        PlatformStorage.init(applicationContext.filesDir, applicationContext)
        GrapheneContainer.init(applicationContext)

        val db = GrapheneDatabase.getInstance(applicationContext)
        val dao = db.musicDownloadDao()
        val entity = dao.getByDownloadId(downloadId) ?: return@withContext Result.failure()

        if (entity.status == DownloadStatus.CANCELLED.name) {
            ScopedAudioStorageWriter.deleteAllPartialDownloadFiles(applicationContext, downloadId)
            return@withContext Result.success()
        }
        if (entity.status == DownloadStatus.PAUSED.name) {
            return@withContext Result.success()
        }

        val notifId = progressNotificationId(downloadId)
        runCatching {
            setForeground(buildForegroundInfo(notifId, entity.originalTitle, entity.progressPercent, "Preparing download"))
        }

        val isVideoDownload = entity.mimeType.startsWith("video/", ignoreCase = true) ||
            entity.audioFormat == AudioFormat.MP4.name ||
            entity.audioFormat == AudioFormat.MKV.name

        val initialTarget = resolveFreshDownloadTarget(
            providerName = entity.provider,
            remoteTrackId = entity.remoteTrackId,
            cachedUrl = entity.sourceUrl,
            preferVideo = isVideoDownload
        )?.takeIf { isAuthorizedHttpUrl(it.url) } ?: run {
            return@withContext failAndCleanup(
                dao = dao,
                downloadId = downloadId,
                title = entity.originalTitle,
                errorMessage = "Track download is not authorized by provider"
            )
        }

        val partialFile = ScopedAudioStorageWriter.resolvePartialDownloadFile(applicationContext, downloadId)
        val companionAudioFile = ScopedAudioStorageWriter.resolvePartialCompanionAudioFile(applicationContext, downloadId)
        val muxTempFile = ScopedAudioStorageWriter.resolvePartialMuxFile(applicationContext, downloadId)
        val existingBytes = if (partialFile.exists()) partialFile.length().coerceAtLeast(0L) else 0L
        val client = OkHttpClientFactory.createDownloadClient(applicationContext)

        var activeTarget: ResolvedDownloadTarget = initialTarget
        val needsAdaptiveMux = isVideoDownload &&
            !activeTarget.companionAudioUrl.isNullOrBlank() &&
            isAuthorizedHttpUrl(activeTarget.companionAudioUrl.orEmpty())

        try {
            val primaryResult = downloadStreamToFile(
                dao = dao,
                client = client,
                downloadId = downloadId,
                trackTitle = entity.originalTitle,
                providerName = entity.provider,
                remoteTrackId = entity.remoteTrackId,
                preferVideo = isVideoDownload,
                initialTarget = activeTarget,
                isCompanionAudio = false,
                destFile = partialFile,
                initialKnownTotalBytes = when {
                    activeTarget.contentLength > 0L -> activeTarget.contentLength
                    !needsAdaptiveMux && entity.totalBytes > 0L -> entity.totalBytes
                    else -> -1L
                },
                progressMinPct = 0,
                progressMaxPct = if (needsAdaptiveMux) 82 else 100,
                notifId = notifId
            )

            val completedPrimary = when (primaryResult) {
                is StreamTransferResult.Completed -> primaryResult
                StreamTransferResult.PausedOrStopped -> return@withContext Result.success()
                StreamTransferResult.RetryLater -> return@withContext Result.retry()
                is StreamTransferResult.Failed -> {
                    return@withContext failAndCleanup(
                        dao = dao,
                        downloadId = downloadId,
                        title = entity.originalTitle,
                        errorMessage = primaryResult.errorMessage
                    )
                }
            }

            activeTarget = completedPrimary.updatedTarget
            var finalBytes = completedPrimary.downloadedBytes
            var finalTotalBytes = completedPrimary.totalBytes
            val detectedMimeType = completedPrimary.detectedMimeType
            var muxedFormat: AudioFormat? = null

            val companionUrl = activeTarget.companionAudioUrl?.trim().orEmpty()
            val primaryIsVideoStream = (detectedMimeType ?: activeTarget.mimeType)
                ?.startsWith("video/", ignoreCase = true) == true
            if (isVideoDownload && primaryIsVideoStream && isAuthorizedHttpUrl(companionUrl)) {
                val companionResult = downloadStreamToFile(
                    dao = dao,
                    client = client,
                    downloadId = downloadId,
                    trackTitle = entity.originalTitle,
                    providerName = entity.provider,
                    remoteTrackId = entity.remoteTrackId,
                    preferVideo = true,
                    initialTarget = activeTarget,
                    isCompanionAudio = true,
                    destFile = companionAudioFile,
                    initialKnownTotalBytes = -1L,
                    progressMinPct = 82,
                    progressMaxPct = 96,
                    notifId = notifId
                )

                when (companionResult) {
                    is StreamTransferResult.Completed -> Unit
                    StreamTransferResult.PausedOrStopped -> return@withContext Result.success()
                    StreamTransferResult.RetryLater -> return@withContext Result.retry()
                    is StreamTransferResult.Failed -> {
                        return@withContext failAndCleanup(
                            dao = dao,
                            downloadId = downloadId,
                            title = entity.originalTitle,
                            errorMessage = companionResult.errorMessage
                        )
                    }
                }

                setForegroundAsync(
                    buildForegroundInfo(notifId, entity.originalTitle, 96, "Merging video & audio")
                )
                muxedFormat = AdaptiveMediaMuxer.muxVideoAndAudio(
                    videoFile = partialFile,
                    audioFile = companionAudioFile,
                    outputFile = muxTempFile,
                    videoMimeHint = detectedMimeType ?: activeTarget.mimeType,
                    audioMimeHint = companionResult.detectedMimeType ?: activeTarget.companionAudioMimeType
                )
                if (partialFile.exists()) partialFile.delete()
                val moved = muxTempFile.renameTo(partialFile)
                if (!moved) {
                    muxTempFile.copyTo(partialFile, overwrite = true)
                    muxTempFile.delete()
                }
                if (companionAudioFile.exists()) companionAudioFile.delete()
                finalBytes = partialFile.length().coerceAtLeast(1L)
                finalTotalBytes = finalBytes
            } else if (companionAudioFile.exists()) {
                companionAudioFile.delete()
            }

            val verifiedFormat = if (isVideoDownload) {
                muxedFormat ?: DownloadHelpers.inferAudioFormat(
                    mimeType = detectedMimeType ?: entity.mimeType,
                    url = activeTarget.url,
                    isVideoSong = true
                ).let { inferred ->
                    when {
                        inferred == AudioFormat.MKV -> AudioFormat.MKV
                        (detectedMimeType ?: activeTarget.mimeType)
                            ?.startsWith("audio/", ignoreCase = true) == true -> AudioFormat.MP3
                        else -> AudioFormat.MP4
                    }
                }
            } else {
                // Audio songs are consistently stored as .mp3 in the selected SAF folder / MediaStore
                AudioFormat.MP3
            }

            val baseOutName = entity.fileName.substringBeforeLast('.').ifBlank { "track" }
            val verifiedFileName = "$baseOutName.${verifiedFormat.extension}"
            val verifiedMimeType = verifiedFormat.defaultMimeType

            val localCoverPath = ScopedAudioStorageWriter.cacheRealCoverArtwork(
                context = applicationContext,
                okHttpClient = client,
                downloadId = downloadId,
                artworkUrl = entity.artworkUri
            )

            val committed = ScopedAudioStorageWriter.commitAudioToPermanentStorage(
                context = applicationContext,
                stagingFile = partialFile,
                fileName = verifiedFileName,
                mimeType = verifiedMimeType,
                title = entity.originalTitle,
                artist = entity.artist,
                album = entity.album,
                durationMs = entity.durationMs
            ) ?: return@withContext failAndCleanup(
                dao = dao,
                downloadId = downloadId,
                title = entity.originalTitle,
                errorMessage = "Failed writing to selected folder or MediaStore"
            )

            ScopedAudioStorageWriter.deleteAllPartialDownloadFiles(applicationContext, downloadId)

            val completedAt = currentTimeMillis()
            val reportedTotal = if (finalTotalBytes > 0L) finalTotalBytes else finalBytes
            dao.markCompleted(
                downloadId = downloadId,
                fileUri = committed.fileUri,
                localFilePath = committed.localFilePath,
                relativePath = committed.relativePath,
                fileName = committed.fileName,
                mimeType = verifiedMimeType,
                audioFormat = verifiedFormat.name,
                localCoverPath = localCoverPath,
                bytesDownloaded = finalBytes,
                totalBytes = reportedTotal,
                completedAtMs = completedAt
            )

            runCatching {
                val repo = MusicRepository.instance
                val resolvedId = "dl_$downloadId"
                val completedTrack = Track(
                    id = resolvedId,
                    title = entity.originalTitle,
                    artist = entity.artist.ifBlank { "Unknown Artist" },
                    album = entity.album.ifBlank { "Graphene Zero" },
                    durationSeconds = (entity.durationMs / 1000L).toInt().coerceAtLeast(1),
                    audioFormat = verifiedFormat.name,
                    filePath = committed.localFilePath,
                    artworkType = "downloaded",
                    contentUri = committed.fileUri,
                    mimeType = verifiedMimeType,
                    artworkUri = localCoverPath.ifBlank { entity.artworkUri },
                    isFavorite = repo.isFavoriteId(entity.remoteTrackId) ||
                        repo.isFavoriteId("yt_${entity.remoteTrackId}") ||
                        repo.isFavoriteId("youtube_music_${entity.remoteTrackId}") ||
                        repo.isFavoriteId("youtube_music:${entity.remoteTrackId}") ||
                        repo.isFavoriteId("dl_youtube_music:${entity.remoteTrackId}") ||
                        repo.isFavoriteId(resolvedId)
                )
                repo.registerSavedTrack(completedTrack)
                GrapheneContainer.init(applicationContext)
                GrapheneContainer.unifiedLibraryRepository.onDownloadCompleted(downloadId)
            }

            setProgress(workDataOf(KEY_PROGRESS_PERCENT to 100, KEY_SPEED_BPS to 0L))
            postCompletionNotification(downloadId, entity.originalTitle, success = true)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            handleWorkerStopped(
                dao = dao,
                downloadId = downloadId,
                downloaded = if (partialFile.exists()) partialFile.length() else existingBytes,
                totalLength = activeTarget.contentLength
            )
            throw cancelled
        } catch (t: Throwable) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                dao.updateStatus(
                    downloadId = downloadId,
                    status = DownloadStatus.QUEUED.name,
                    errorMessage = t.message ?: "Network error — retrying",
                    updatedAtMs = currentTimeMillis()
                )
                Result.retry()
            } else {
                failAndCleanup(
                    dao = dao,
                    downloadId = downloadId,
                    title = entity.originalTitle,
                    errorMessage = t.message ?: "Download failed"
                )
            }
        }
    }

    private suspend fun downloadStreamToFile(
        dao: DownloadDao,
        client: OkHttpClient,
        downloadId: String,
        trackTitle: String,
        providerName: String,
        remoteTrackId: String,
        preferVideo: Boolean,
        initialTarget: ResolvedDownloadTarget,
        isCompanionAudio: Boolean,
        destFile: File,
        initialKnownTotalBytes: Long,
        progressMinPct: Int,
        progressMaxPct: Int,
        notifId: Int
    ): StreamTransferResult {
        var activeTarget = initialTarget
        var downloaded = if (destFile.exists()) destFile.length().coerceAtLeast(0L) else 0L
        var knownTotalBytes = initialKnownTotalBytes
        var detectedMimeType: String? = if (isCompanionAudio) {
            activeTarget.companionAudioMimeType
        } else {
            activeTarget.mimeType
        }
        var hasRefreshedOn403 = false
        var hasResetRangeOn416 = false
        var windowStartBytes = downloaded
        var windowStartAt = currentTimeMillis()
        var lastEmitAt = 0L

        fun scalePct(chunkPct: Int): Int {
            val span = (progressMaxPct - progressMinPct).coerceAtLeast(1)
            return (progressMinPct + ((chunkPct.coerceIn(0, 100) * span) / 100)).coerceIn(0, 100)
        }

        while (true) {
            coroutineContext.ensureActive()
            if (isStopped) {
                handleWorkerStopped(dao, downloadId, downloaded, knownTotalBytes)
                return StreamTransferResult.PausedOrStopped
            }
            val latestPreChunkStatus = dao.getByDownloadId(downloadId)?.status
            if (latestPreChunkStatus == DownloadStatus.PAUSED.name ||
                latestPreChunkStatus == DownloadStatus.CANCELLED.name
            ) {
                handleWorkerStopped(dao, downloadId, downloaded, knownTotalBytes)
                return StreamTransferResult.PausedOrStopped
            }

            if (knownTotalBytes > 0L && downloaded >= knownTotalBytes) {
                break
            }

            val currentUrl = if (isCompanionAudio) {
                activeTarget.companionAudioUrl?.trim().orEmpty()
            } else {
                activeTarget.url
            }
            val currentUa = if (isCompanionAudio) {
                activeTarget.companionAudioUserAgent ?: activeTarget.userAgent
            } else {
                activeTarget.userAgent
            }
            val currentHeaders = if (isCompanionAudio) {
                activeTarget.companionAudioHeaders.ifEmpty { activeTarget.extraHeaders }
            } else {
                activeTarget.extraHeaders
            }
            if (!isAuthorizedHttpUrl(currentUrl)) {
                return StreamTransferResult.Failed("Stream URL unavailable (${activeTarget.clientLabel})")
            }

            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", currentUa)
                .header("Range", "bytes=$downloaded-")
            currentHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
            val streamRequest = requestBuilder.build()

            var completedViaStreamEnd = false
            var retryLoopAfterRefresh = false

            client.newCall(streamRequest).execute().use { response ->
                val code = response.code
                val isPartial = code == 206

                if (code == 416) {
                    val rangeTotal = parseTotalFromContentRange(response.header("Content-Range"))
                    if (rangeTotal > 0L) {
                        knownTotalBytes = rangeTotal
                    }
                    if (knownTotalBytes > 0L && downloaded >= knownTotalBytes) {
                        completedViaStreamEnd = true
                        return@use
                    }
                    if (!hasResetRangeOn416 && downloaded > 0L) {
                        hasResetRangeOn416 = true
                        if (destFile.exists()) destFile.delete()
                        downloaded = 0L
                        windowStartBytes = 0L
                        retryLoopAfterRefresh = true
                        return@use
                    }
                    if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        if (destFile.exists()) destFile.delete()
                        dao.updateStatus(
                            downloadId = downloadId,
                            status = DownloadStatus.QUEUED.name,
                            errorMessage = "Resetting range offset (${activeTarget.clientLabel}) — retrying",
                            updatedAtMs = currentTimeMillis()
                        )
                        return StreamTransferResult.RetryLater
                    }
                    return StreamTransferResult.Failed("HTTP 416 range error (${activeTarget.clientLabel})")
                }

                if (code == 403 || code == 410) {
                    android.util.Log.w(
                        LOG_TAG,
                        "HTTP $code on $downloadId (${activeTarget.clientLabel}) companion=$isCompanionAudio offset=$downloaded"
                    )
                    invalidateProviderSession(
                        providerName = providerName,
                        remoteTrackId = remoteTrackId,
                        failedClientLabel = activeTarget.clientLabel
                    )
                    if (!hasRefreshedOn403) {
                        val refreshed = resolveRefreshedTargetForPart(
                            providerName = providerName,
                            remoteTrackId = remoteTrackId,
                            preferVideo = preferVideo,
                            isCompanionAudio = isCompanionAudio,
                            previousTarget = activeTarget
                        )
                        if (refreshed != null) {
                            hasRefreshedOn403 = true
                            activeTarget = refreshed
                            if (!isCompanionAudio && refreshed.contentLength > 0L) {
                                knownTotalBytes = refreshed.contentLength
                            }
                            retryLoopAfterRefresh = true
                            return@use
                        }
                    }
                    if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        dao.updateStatus(
                            downloadId = downloadId,
                            status = DownloadStatus.QUEUED.name,
                            errorMessage = "HTTP $code (${activeTarget.clientLabel}) — retrying",
                            updatedAtMs = currentTimeMillis()
                        )
                        return StreamTransferResult.RetryLater
                    }
                    return StreamTransferResult.Failed("Blocked by stream CDN: HTTP $code (${activeTarget.clientLabel})")
                }

                if (!response.isSuccessful && !isPartial) {
                    android.util.Log.w(LOG_TAG, "HTTP $code on $downloadId (${activeTarget.clientLabel})")
                    val retryable = code >= 500 || code == 429 || code == 408
                    if (retryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        dao.updateStatus(
                            downloadId = downloadId,
                            status = DownloadStatus.QUEUED.name,
                            errorMessage = "HTTP $code (${activeTarget.clientLabel}) — retrying",
                            updatedAtMs = currentTimeMillis()
                        )
                        return StreamTransferResult.RetryLater
                    }
                    return StreamTransferResult.Failed("Download failed: HTTP $code (${activeTarget.clientLabel})")
                }

                val headerMime = response.header("Content-Type")?.substringBefore(';')?.trim()
                if (!headerMime.isNullOrBlank() &&
                    (headerMime.startsWith("audio/", ignoreCase = true) ||
                        headerMime.startsWith("video/", ignoreCase = true))
                ) {
                    detectedMimeType = headerMime
                }

                val parsedTotal = parseTotalFromContentRange(response.header("Content-Range"))
                if (parsedTotal > 0L) {
                    knownTotalBytes = parsedTotal
                }

                val body = response.body
                    ?: return StreamTransferResult.Failed("Empty server response (${activeTarget.clientLabel})")

                if (!isPartial) {
                    downloaded = 0L
                    windowStartBytes = 0L
                    val bodyLen = body.contentLength()
                    if (bodyLen > 0L) knownTotalBytes = bodyLen
                } else if (knownTotalBytes <= 0L && downloaded == 0L) {
                    val bodyLen = body.contentLength()
                    if (bodyLen > 0L) knownTotalBytes = bodyLen
                }

                val appendToFile = isPartial && downloaded > 0L
                FileOutputStream(destFile, appendToFile).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            coroutineContext.ensureActive()
                            if (isStopped) {
                                out.flush()
                                handleWorkerStopped(dao, downloadId, downloaded, knownTotalBytes)
                                return StreamTransferResult.PausedOrStopped
                            }

                            val read = input.read(buffer)
                            if (read == -1) {
                                if (knownTotalBytes <= 0L || downloaded >= knownTotalBytes) {
                                    completedViaStreamEnd = true
                                }
                                break
                            }
                            out.write(buffer, 0, read)
                            downloaded += read

                            val now = currentTimeMillis()
                            val elapsedMs = now - lastEmitAt
                            if (elapsedMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                lastEmitAt = now
                                val latestStatus = dao.getByDownloadId(downloadId)?.status
                                if (latestStatus == DownloadStatus.PAUSED.name ||
                                    latestStatus == DownloadStatus.CANCELLED.name
                                ) {
                                    out.flush()
                                    handleWorkerStopped(dao, downloadId, downloaded, knownTotalBytes)
                                    return StreamTransferResult.PausedOrStopped
                                }
                                val windowElapsedMs = (now - windowStartAt).coerceAtLeast(1L)
                                val speedBps = (((downloaded - windowStartBytes).coerceAtLeast(0L) * 1000L) / windowElapsedMs)
                                windowStartBytes = downloaded
                                windowStartAt = now

                                val pct = scalePct(DownloadHelpers.computeProgressPercent(downloaded, knownTotalBytes))
                                dao.updateProgress(
                                    downloadId = downloadId,
                                    status = DownloadStatus.DOWNLOADING.name,
                                    bytesDownloaded = downloaded,
                                    totalBytes = knownTotalBytes,
                                    progressPercent = pct,
                                    speedBytesPerSec = speedBps,
                                    updatedAtMs = now
                                )
                                setProgress(
                                    workDataOf(
                                        KEY_PROGRESS_PERCENT to pct,
                                        KEY_SPEED_BPS to speedBps
                                    )
                                )
                                val label = if (isCompanionAudio) {
                                    "Audio track • ${DownloadHelpers.formatSpeedBytesPerSec(speedBps)}"
                                } else {
                                    DownloadHelpers.formatSpeedBytesPerSec(speedBps)
                                }
                                setForegroundAsync(buildForegroundInfo(notifId, trackTitle, pct, label))
                            }
                        }
                        out.flush()
                    }
                }

                val chunkNow = currentTimeMillis()
                val pctNow = scalePct(DownloadHelpers.computeProgressPercent(downloaded, knownTotalBytes))
                val windowElapsedMs = (chunkNow - windowStartAt).coerceAtLeast(1L)
                val speedBps = (((downloaded - windowStartBytes).coerceAtLeast(0L) * 1000L) / windowElapsedMs)
                dao.updateProgress(
                    downloadId = downloadId,
                    status = DownloadStatus.DOWNLOADING.name,
                    bytesDownloaded = downloaded,
                    totalBytes = knownTotalBytes,
                    progressPercent = pctNow,
                    speedBytesPerSec = speedBps,
                    updatedAtMs = chunkNow
                )
                setProgress(workDataOf(KEY_PROGRESS_PERCENT to pctNow, KEY_SPEED_BPS to speedBps))
                setForegroundAsync(
                    buildForegroundInfo(notifId, trackTitle, pctNow, DownloadHelpers.formatSpeedBytesPerSec(speedBps))
                )
            }

            if (retryLoopAfterRefresh) continue
            if (completedViaStreamEnd) break
            if (knownTotalBytes > 0L && downloaded >= knownTotalBytes) break

            if (!hasRefreshedOn403 && downloaded < knownTotalBytes) {
                hasRefreshedOn403 = true
                invalidateProviderSession(
                    providerName = providerName,
                    remoteTrackId = remoteTrackId,
                    failedClientLabel = activeTarget.clientLabel
                )
                val refreshed = resolveRefreshedTargetForPart(
                    providerName = providerName,
                    remoteTrackId = remoteTrackId,
                    preferVideo = preferVideo,
                    isCompanionAudio = isCompanionAudio,
                    previousTarget = activeTarget
                )
                if (refreshed != null) {
                    activeTarget = refreshed
                    continue
                }
            }
            break
        }

        if (downloaded <= 0L || (knownTotalBytes > 0L && downloaded < knownTotalBytes)) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                val pct = scalePct(DownloadHelpers.computeProgressPercent(downloaded, knownTotalBytes))
                dao.updateProgress(
                    downloadId = downloadId,
                    status = DownloadStatus.QUEUED.name,
                    bytesDownloaded = downloaded,
                    totalBytes = knownTotalBytes,
                    progressPercent = pct,
                    speedBytesPerSec = 0L,
                    updatedAtMs = currentTimeMillis()
                )
                return StreamTransferResult.RetryLater
            }
            return StreamTransferResult.Failed("Incomplete download ($downloaded / $knownTotalBytes bytes)")
        }

        return StreamTransferResult.Completed(
            downloadedBytes = downloaded,
            totalBytes = knownTotalBytes,
            detectedMimeType = detectedMimeType,
            updatedTarget = activeTarget
        )
    }

    private suspend fun resolveRefreshedTargetForPart(
        providerName: String,
        remoteTrackId: String,
        preferVideo: Boolean,
        isCompanionAudio: Boolean,
        previousTarget: ResolvedDownloadTarget
    ): ResolvedDownloadTarget? {
        if (!isCompanionAudio) {
            return resolveFreshDownloadTarget(
                providerName = providerName,
                remoteTrackId = remoteTrackId,
                cachedUrl = "",
                preferVideo = preferVideo
            )?.takeIf { isAuthorizedHttpUrl(it.url) }
        }
        val audioOnlyFresh = resolveFreshDownloadTarget(
            providerName = providerName,
            remoteTrackId = remoteTrackId,
            cachedUrl = "",
            preferVideo = false
        )?.takeIf { isAuthorizedHttpUrl(it.url) } ?: return null
        return previousTarget.copy(
            companionAudioUrl = audioOnlyFresh.url,
            companionAudioUserAgent = audioOnlyFresh.userAgent,
            companionAudioMimeType = audioOnlyFresh.mimeType,
            companionAudioHeaders = audioOnlyFresh.extraHeaders
        )
    }

    private suspend fun failAndCleanup(
        dao: DownloadDao,
        downloadId: String,
        title: String,
        errorMessage: String
    ): Result {
        ScopedAudioStorageWriter.deleteAllPartialDownloadFiles(applicationContext, downloadId)
        dao.updateStatus(
            downloadId = downloadId,
            status = DownloadStatus.FAILED.name,
            errorMessage = errorMessage,
            updatedAtMs = currentTimeMillis()
        )
        postCompletionNotification(downloadId, title, success = false)
        return Result.failure()
    }

    private suspend fun resolveFreshDownloadTarget(
        providerName: String,
        remoteTrackId: String,
        cachedUrl: String,
        preferVideo: Boolean
    ): ResolvedDownloadTarget? {
        val providerSource = runCatching { ProviderSource.valueOf(providerName) }.getOrNull()
        GrapheneContainer.init(applicationContext)
        val provider = providerSource?.let { GrapheneContainer.musicProviderRegistry.getProvider(it) }

        if (provider is YouTubeMusicCatalogProvider) {
            val fresh = provider.resolveFreshAudioStream(remoteTrackId, preferVideo = preferVideo).getOrNull()
                ?: return null
            android.util.Log.d(
                LOG_TAG,
                "Resolved $remoteTrackId via ${fresh.clientLabel} itag=${fresh.itag} len=${fresh.contentLength} merged=${!fresh.companionAudioUrl.isNullOrBlank()}"
            )
            return ResolvedDownloadTarget(
                url = fresh.url,
                userAgent = fresh.userAgent,
                mimeType = fresh.mimeType,
                contentLength = fresh.contentLength,
                extraHeaders = fresh.extraHeaders,
                clientLabel = fresh.clientLabel,
                companionAudioUrl = fresh.companionAudioUrl,
                companionAudioUserAgent = fresh.companionAudioUserAgent,
                companionAudioMimeType = fresh.companionAudioMimeType,
                companionAudioHeaders = fresh.companionAudioHeaders
            )
        }

        val resolvedUrl = if (isAuthorizedHttpUrl(cachedUrl)) {
            cachedUrl.trim()
        } else {
            provider?.resolveDownloadUrl(remoteTrackId)?.getOrNull()?.trim().orEmpty()
        }
        if (!isAuthorizedHttpUrl(resolvedUrl)) return null
        return ResolvedDownloadTarget(
            url = resolvedUrl,
            userAgent = NetworkConfig.USER_AGENT
        )
    }

    private fun invalidateProviderSession(
        providerName: String,
        remoteTrackId: String,
        failedClientLabel: String = ""
    ) {
        val providerSource = runCatching { ProviderSource.valueOf(providerName) }.getOrNull() ?: return
        val provider = GrapheneContainer.musicProviderRegistry.getProvider(providerSource)
        if (provider is YouTubeMusicCatalogProvider) {
            if (failedClientLabel.isNotBlank()) {
                provider.markClientFailed(remoteTrackId, failedClientLabel)
            }
            provider.invalidateCachedStream(remoteTrackId)
        }
    }

    private fun parseTotalFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        val totalPart = header.substringAfter('/', "").trim()
        return totalPart.toLongOrNull()?.takeIf { it > 0L } ?: -1L
    }

    private suspend fun handleWorkerStopped(
        dao: DownloadDao,
        downloadId: String,
        downloaded: Long,
        totalLength: Long
    ) = withContext(NonCancellable + Dispatchers.IO) {
        val latest = dao.getByDownloadId(downloadId)
        NotificationManagerCompat.from(applicationContext).cancel(progressNotificationId(downloadId))
        if (latest?.status == DownloadStatus.CANCELLED.name) {
            ScopedAudioStorageWriter.deleteAllPartialDownloadFiles(applicationContext, downloadId)
        } else {
            val pct = DownloadHelpers.computeProgressPercent(downloaded, totalLength)
            dao.forceUpdatePausedProgress(
                downloadId = downloadId,
                bytesDownloaded = downloaded,
                totalBytes = totalLength,
                progressPercent = pct,
                updatedAtMs = currentTimeMillis()
            )
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Authorized offline download progress and completion"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundInfo(
        notificationId: Int,
        title: String,
        progressPercent: Int,
        speedText: String
    ): ForegroundInfo {
        val contentText = buildString {
            append("$progressPercent%")
            if (speedText.isNotBlank()) {
                append(" • ")
                append(speedText)
            }
        }
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.ifBlank { "Downloading track" })
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun postCompletionNotification(downloadId: String, title: String, success: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title.ifBlank { "Download" })
            .setContentText(
                if (success) {
                    val customLabel = PlatformStorage.getString(
                        com.echo.musicplayer.settings.EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL,
                        ""
                    )
                    if (customLabel.isNotBlank() && customLabel != "Default (MediaStore)") {
                        "Saved to $customLabel"
                    } else {
                        "Download saved offline"
                    }
                } else {
                    "Download failed"
                }
            )
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(completionNotificationId(downloadId), notif)
        }
    }

    private fun progressNotificationId(downloadId: String): Int =
        40_000 + (abs(downloadId.hashCode()) % 10_000)

    private fun completionNotificationId(downloadId: String): Int =
        50_000 + (abs(downloadId.hashCode()) % 10_000)

    private fun isAuthorizedHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}
