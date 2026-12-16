package com.echo.musicplayer.downloads

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.echo.musicplayer.core.AndroidStoragePermissionCompat
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.GrapheneDatabase
import com.echo.musicplayer.data.local.entity.DownloadEntity
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import com.echo.musicplayer.domain.model.DownloadStorageMode
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.network.OkHttpClientFactory
import com.echo.musicplayer.platform.AppBranding
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.scanner.ScannerRegistry
import com.echo.musicplayer.ui.image.ArtworkCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

/**
 * WorkManager worker executing resumable HTTP downloads for authorized audio tracks,
 * real-time progress emission (0-100%), metadata + cover art tagging, atomic Scoped Storage
 * (Android 10-17 MediaStore IS_PENDING) / legacy (Android 8-9) storage writes,
 * Room history persistence, and automatic local library indexing.
 */
class TrackDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val KEY_TRACK_ID = "graphene_dl_track_id"
        const val KEY_PROGRESS_PERCENT = "graphene_dl_progress_percent"
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val BUFFER_SIZE = 16 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 200L
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID)?.trim().orEmpty()
        if (trackId.isEmpty()) return@withContext Result.failure()

        val db = GrapheneDatabase.getInstance(applicationContext)
        val downloadDao = db.downloadDao()
        val trackSourceDao = db.trackSourceDao()

        val entity = downloadDao.getById(trackId) ?: return@withContext Result.failure()
        if (entity.status == DownloadEntity.STATUS_CANCELLED) {
            deleteStagingFile(trackId)
            return@withContext Result.success()
        }
        if (entity.status == DownloadEntity.STATUS_PAUSED) {
            return@withContext Result.success()
        }
        if (!isAuthorizedHttpUrl(entity.sourceUrl)) {
            downloadDao.updateStatus(
                trackId = trackId,
                status = DownloadEntity.STATUS_FAILED,
                errorMessage = "Source is not an authorized direct audio URL",
                updatedAtMs = currentTimeMillis()
            )
            return@withContext Result.failure()
        }

        val stagingFile = stagingFileFor(trackId)
        val existingBytes = if (stagingFile.exists()) stagingFile.length().coerceAtLeast(0L) else 0L

        val client = OkHttpClientFactory.createDownloadClient(applicationContext)
        val requestBuilder = Request.Builder().url(entity.sourceUrl)
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code
                val isPartial = code == 206
                if (!response.isSuccessful && !isPartial) {
                    val isRetryable = code >= 500 || code == 429 || code == 408
                    if (isRetryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                        downloadDao.updateStatus(
                            trackId = trackId,
                            status = DownloadEntity.STATUS_QUEUED,
                            errorMessage = "HTTP $code — retrying",
                            updatedAtMs = currentTimeMillis()
                        )
                        return@withContext Result.retry()
                    }
                    downloadDao.updateStatus(
                        trackId = trackId,
                        status = DownloadEntity.STATUS_FAILED,
                        errorMessage = "HTTP $code",
                        updatedAtMs = currentTimeMillis()
                    )
                    return@withContext Result.failure()
                }

                val acceptRanges = response.header("Accept-Ranges")
                    ?.equals("bytes", ignoreCase = true) == true || isPartial
                val body = response.body ?: run {
                    downloadDao.updateStatus(
                        trackId = trackId,
                        status = DownloadEntity.STATUS_FAILED,
                        errorMessage = "Empty response body",
                        updatedAtMs = currentTimeMillis()
                    )
                    return@withContext Result.failure()
                }

                // If server ignored Range and returned 200 OK, overwrite staging file cleanly from offset 0.
                val resumeOffset = if (isPartial) existingBytes else 0L
                val remainingLength = body.contentLength()
                val totalLength = if (remainingLength > 0L) resumeOffset + remainingLength else -1L

                var downloaded = resumeOffset
                var lastEmitAt = 0L

                FileOutputStream(stagingFile, isPartial).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            coroutineContext.ensureActive()
                            if (isStopped) {
                                out.flush()
                                val latest = downloadDao.getById(trackId)
                                if (latest?.status == DownloadEntity.STATUS_CANCELLED) {
                                    deleteStagingFile(trackId)
                                } else {
                                    val pct = if (totalLength > 0L) {
                                        (downloaded.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                    downloadDao.updateProgress(
                                        trackId = trackId,
                                        status = DownloadEntity.STATUS_PAUSED,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalLength,
                                        progress = pct,
                                        supportsRange = acceptRanges,
                                        updatedAtMs = currentTimeMillis()
                                    )
                                }
                                return@withContext Result.success()
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read

                            val now = currentTimeMillis()
                            if (now - lastEmitAt >= PROGRESS_EMIT_INTERVAL_MS) {
                                lastEmitAt = now
                                val pct = if (totalLength > 0L) {
                                    (downloaded.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                val pctInt = (pct * 100f).toInt().coerceIn(0, 100)
                                downloadDao.updateProgress(
                                    trackId = trackId,
                                    status = DownloadEntity.STATUS_DOWNLOADING,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalLength,
                                    progress = pct,
                                    supportsRange = acceptRanges,
                                    updatedAtMs = now
                                )
                                setProgress(workDataOf(KEY_PROGRESS_PERCENT to pctInt))
                            }
                        }
                        out.flush()
                    }
                }

                // Fetch and persist verified cover artwork locally if available
                val cachedCoverPath = fetchAndCacheCover(client, entity)

                // Commit finished file into Scoped Storage / MediaStore or private storage and tag metadata
                val committed = commitAndTagAudioFile(entity, stagingFile)
                    ?: run {
                        downloadDao.updateStatus(
                            trackId = trackId,
                            status = DownloadEntity.STATUS_FAILED,
                            errorMessage = "Unable to store downloaded audio file",
                            updatedAtMs = currentTimeMillis()
                        )
                        return@withContext Result.failure()
                    }

                val now = currentTimeMillis()
                downloadDao.markCompleted(
                    trackId = trackId,
                    status = DownloadEntity.STATUS_COMPLETED,
                    localPath = committed.localPath,
                    contentUri = committed.contentUri,
                    metadataTagged = committed.metadataTagged,
                    updatedAtMs = now
                )

                trackSourceDao.upsert(
                    TrackSourceEntity(
                        trackId = entity.trackId,
                        title = entity.title,
                        artist = entity.artist,
                        album = entity.album,
                        durationMs = entity.durationMs,
                        releaseYear = entity.releaseYear,
                        genre = entity.genre,
                        artworkUrl = cachedCoverPath ?: entity.artworkUrl,
                        localPath = committed.localPath,
                        contentUri = committed.contentUri,
                        streamUrl = entity.sourceUrl,
                        mimeType = entity.mimeType,
                        playbackSource = PlaybackSource.DOWNLOADED.name,
                        legacyTrackId = entity.trackId,
                        updatedAtMs = now
                    )
                )

                // Register with ECHO MusicRepository + trigger non-destructive library scan
                val indexedTrack = Track(
                    id = entity.trackId,
                    title = entity.title,
                    artist = entity.artist.ifBlank { "Unknown Artist" },
                    album = entity.album.ifBlank { AppBranding.downloadAlbumName },
                    durationSeconds = (entity.durationMs / 1000L).toInt().coerceAtLeast(1),
                    audioFormat = entity.mimeType.substringAfter('/').uppercase(),
                    filePath = committed.localPath,
                    artworkType = "downloaded",
                    contentUri = committed.contentUri,
                    year = entity.releaseYear,
                    mimeType = entity.mimeType,
                    artworkUri = cachedCoverPath ?: entity.artworkUrl,
                    genre = entity.genre
                )
                runCatching {
                    MusicRepository.instance.registerSavedTrack(indexedTrack)
                }

                setProgress(workDataOf(KEY_PROGRESS_PERCENT to 100))
                Result.success()
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            val latest = downloadDao.getById(trackId)
            if (latest?.status == DownloadEntity.STATUS_CANCELLED) {
                deleteStagingFile(trackId)
            }
            throw c
        } catch (t: Throwable) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                downloadDao.updateStatus(
                    trackId = trackId,
                    status = DownloadEntity.STATUS_QUEUED,
                    errorMessage = t.message ?: "Network error — retrying",
                    updatedAtMs = currentTimeMillis()
                )
                Result.retry()
            } else {
                downloadDao.updateStatus(
                    trackId = trackId,
                    status = DownloadEntity.STATUS_FAILED,
                    errorMessage = t.message ?: "Download failed",
                    updatedAtMs = currentTimeMillis()
                )
                Result.failure()
            }
        }
    }

    private data class CommittedFileResult(
        val localPath: String,
        val contentUri: String,
        val metadataTagged: Boolean
    )

    private fun isAuthorizedHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun stagingFileFor(trackId: String): File {
        val safeId = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "track" }
        return File(AndroidStoragePermissionCompat.resolveDownloadStagingDir(applicationContext), "$safeId.part")
    }

    private fun deleteStagingFile(trackId: String) {
        runCatching {
            val f = stagingFileFor(trackId)
            if (f.exists()) f.delete()
        }
    }

    private fun fetchAndCacheCover(
        client: okhttp3.OkHttpClient,
        entity: DownloadEntity
    ): String? {
        val existing = PlatformStorage.getCachedSongCoverPath(entity.trackId, "")
        if (!existing.isNullOrBlank()) return existing
        val url = entity.artworkUrl.trim()
        if (!isAuthorizedHttpUrl(url)) return null

        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (!ArtworkCache.isValidImageBytes(bytes)) return@use null
                PlatformStorage.saveSongCoverFile(
                    trackId = entity.trackId,
                    bytes = bytes,
                    isMonogramFallback = false
                )
            }
        }.getOrNull()
    }

    private suspend fun commitAndTagAudioFile(
        entity: DownloadEntity,
        stagingFile: File
    ): CommittedFileResult? {
        if (!stagingFile.exists() || stagingFile.length() <= 0L) return null

        val safeName = AndroidStoragePermissionCompat.sanitizeFilenameComponent(
            entity.destinationFileName.substringBeforeLast('.'),
            entity.trackId
        )
        val ext = entity.destinationFileName.substringAfterLast('.', "m4a")
            .lowercase()
            .ifBlank { "m4a" }

        // 1) Keep atomic file copy inside context.filesDir/saved_songs/ so playback & recovery never break
        val privateDir = AndroidStoragePermissionCompat.resolvePrivateCompletedAudioDir(applicationContext)
        val privateTarget = File(privateDir, "$safeName.$ext")
        if (!stagingFile.renameTo(privateTarget)) {
            stagingFile.copyTo(privateTarget, overwrite = true)
            stagingFile.delete()
        }

        var finalPath = privateTarget.absolutePath
        var finalUri = privateTarget.toURI().toString()
        var tagged = false

        val publishPublic = runCatching {
            DownloadStorageMode.valueOf(entity.storageMode) != DownloadStorageMode.APP_PRIVATE_ONLY
        }.getOrDefault(true)

        if (!publishPublic) {
            return CommittedFileResult(finalPath, finalUri, metadataTagged = false)
        }

        // 2) Publish + tag audio metadata cleanly across Android 8-17
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, "$safeName.$ext")
                    put(MediaStore.Audio.Media.TITLE, entity.title.ifBlank { safeName })
                    put(MediaStore.Audio.Media.ARTIST, entity.artist.ifBlank { "Unknown Artist" })
                    put(MediaStore.Audio.Media.ALBUM, entity.album.ifBlank { AppBranding.downloadAlbumName })
                    put(MediaStore.Audio.Media.MIME_TYPE, entity.mimeType)
                    if (entity.durationMs > 0L) {
                        put(MediaStore.Audio.Media.DURATION, entity.durationMs)
                    }
                    if (entity.releaseYear > 0) {
                        put(MediaStore.Audio.Media.YEAR, entity.releaseYear)
                    }
                    put(MediaStore.Audio.Media.RELATIVE_PATH, AndroidStoragePermissionCompat.scopedRelativeMusicPath())
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val inserted = applicationContext.contentResolver.insert(collection, values)
                if (inserted != null) {
                    applicationContext.contentResolver.openOutputStream(inserted)?.use { out ->
                        privateTarget.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    }
                    val finishValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    applicationContext.contentResolver.update(inserted, finishValues, null, null)
                    finalUri = inserted.toString()
                    tagged = true
                }
            }
        } else if (AndroidStoragePermissionCompat.hasDownloadWriteAccess(applicationContext)) {
            runCatching {
                val publicDir = AndroidStoragePermissionCompat.resolveLegacyPublicMusicDir()
                if (!publicDir.exists()) publicDir.mkdirs()
                val publicTarget = File(publicDir, "$safeName.$ext")
                privateTarget.copyTo(publicTarget, overwrite = true)
                finalPath = publicTarget.absolutePath
                finalUri = Uri.fromFile(publicTarget).toString()
                withTimeoutOrNull(3_000L) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        MediaScannerConnection.scanFile(
                            applicationContext,
                            arrayOf(publicTarget.absolutePath),
                            arrayOf(entity.mimeType)
                        ) { _, scannedUri ->
                            if (scannedUri != null) {
                                finalUri = scannedUri.toString()
                            }
                            tagged = true
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                }
            }
        }

        return CommittedFileResult(finalPath, finalUri, tagged)
    }
}
