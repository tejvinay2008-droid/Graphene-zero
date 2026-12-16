package com.echo.musicplayer.ui.image

import androidx.compose.ui.graphics.ImageBitmap
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.createThreadSafeMap
import com.echo.musicplayer.platform.echoIoDispatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Multi-tier RAM LRU + SHA-256 disk cover cache with synchronous multi-key lookup,
 * in-flight request deduplication, and downsampled decode for zero-blank instant UI rendering.
 */
object ArtworkCache {
    const val DEFAULT_THUMBNAIL_SIZE_PX = 192
    const val HERO_ARTWORK_SIZE_PX = 640

    private val aliasToCanonicalKey = createThreadSafeMap<String, String>()
    private val inFlightMutex = Mutex()
    private val inFlightLoads = createThreadSafeMap<String, Deferred<ImageBitmap?>>()
    private val ioSemaphore = Semaphore(6)
    private val cacheScope = CoroutineScope(SupervisorJob() + echoIoDispatcher)

    private val _cacheGeneration = MutableStateFlow(0L)
    val cacheGeneration: StateFlow<Long> = _cacheGeneration.asStateFlow()

    private fun sizeBucket(targetSizePx: Int): Int =
        if (targetSizePx <= 256) DEFAULT_THUMBNAIL_SIZE_PX else HERO_ARTWORK_SIZE_PX

    private fun sizedKey(canonicalKey: String, bucketPx: Int): String =
        "$canonicalKey#s$bucketPx"

    private fun lookupMemoryByCanonical(canonicalKey: String, preferredBucket: Int): ImageBitmap? {
        if (canonicalKey.isBlank()) return null
        val otherBucket = if (preferredBucket == DEFAULT_THUMBNAIL_SIZE_PX) HERO_ARTWORK_SIZE_PX else DEFAULT_THUMBNAIL_SIZE_PX
        return PlatformArtworkCache.getMemoryBitmap(sizedKey(canonicalKey, preferredBucket))
            ?: PlatformArtworkCache.getMemoryBitmap(sizedKey(canonicalKey, HERO_ARTWORK_SIZE_PX))
            ?: PlatformArtworkCache.getMemoryBitmap(sizedKey(canonicalKey, otherBucket))
    }

    /**
     * Synchronous RAM lookup matching normalized cover URL, trackId, albumId, or YouTube videoId
     * so switching tracks or resolution variants hits RAM immediately on Frame-1.
     */
    fun getImmediate(
        uriOrKey: String,
        trackId: String = "",
        albumId: Long = 0L,
        artistName: String = "",
        targetSizePx: Int = HERO_ARTWORK_SIZE_PX
    ): ImageBitmap? {
        val bucket = sizeBucket(targetSizePx)
        val cleanUri = uriOrKey.trim()
        if (cleanUri.isNotEmpty()) {
            val canonical = normalizeKey(cleanUri)
            lookupMemoryByCanonical(canonical, bucket)?.let { return it }
            extractYouTubeThumbnailVideoId(cleanUri)?.let { vid ->
                aliasToCanonicalKey["ytvid:$vid"]?.let { mapped ->
                    lookupMemoryByCanonical(mapped, bucket)?.let { return it }
                }
            }
        }
        val cleanTrackId = trackId.trim()
        if (cleanTrackId.isNotEmpty() && cleanTrackId != "none") {
            aliasToCanonicalKey["track:$cleanTrackId"]?.let { mapped ->
                lookupMemoryByCanonical(mapped, bucket)?.let { return it }
            }
        }
        if (albumId > 0L) {
            aliasToCanonicalKey["album:$albumId"]?.let { mapped ->
                lookupMemoryByCanonical(mapped, bucket)?.let { return it }
            }
        }
        val cleanArtist = artistName.trim().lowercase()
        if (cleanArtist.isNotEmpty()) {
            aliasToCanonicalKey["artist:$cleanArtist"]?.let { mapped ->
                lookupMemoryByCanonical(mapped, bucket)?.let { return it }
            }
        }
        return null
    }

    fun getBitmap(uriOrKey: String): ImageBitmap? =
        getImmediate(uriOrKey = uriOrKey, targetSizePx = HERO_ARTWORK_SIZE_PX)

    fun putBitmap(
        uriOrKey: String,
        bitmap: ImageBitmap,
        trackId: String = "",
        albumId: Long = 0L,
        artistName: String = ""
    ) {
        if (uriOrKey.isEmpty()) return
        val canonical = normalizeKey(uriOrKey)
        val bucket = if (maxOf(bitmap.width, bitmap.height) <= 256) DEFAULT_THUMBNAIL_SIZE_PX else HERO_ARTWORK_SIZE_PX
        PlatformArtworkCache.putMemoryBitmap(sizedKey(canonical, bucket), bitmap)
        registerAliases(uriOrKey, canonical, trackId, albumId, artistName)
        _cacheGeneration.value += 1L
    }

    private fun registerAliases(
        rawUri: String,
        canonicalKey: String,
        trackId: String = "",
        albumId: Long = 0L,
        artistName: String = ""
    ) {
        extractYouTubeThumbnailVideoId(rawUri)?.let { vid ->
            aliasToCanonicalKey["ytvid:$vid"] = canonicalKey
        }
        val cleanTrackId = trackId.trim()
        if (cleanTrackId.isNotEmpty() && cleanTrackId != "none") {
            aliasToCanonicalKey["track:$cleanTrackId"] = canonicalKey
        }
        if (albumId > 0L) {
            aliasToCanonicalKey["album:$albumId"] = canonicalKey
        }
        val cleanArtist = artistName.trim().lowercase()
        if (cleanArtist.isNotEmpty()) {
            aliasToCanonicalKey["artist:$cleanArtist"] = canonicalKey
        }
    }

    suspend fun loadArtwork(
        uri: String,
        forceReload: Boolean = false,
        trackId: String = "",
        albumId: Long = 0L,
        artistName: String = "",
        targetSizePx: Int = HERO_ARTWORK_SIZE_PX
    ): ImageBitmap? {
        val cleanUri = uri.trim()
        if (cleanUri.isEmpty()) return null
        val canonical = normalizeKey(cleanUri)
        val bucket = sizeBucket(targetSizePx)
        val requestKey = sizedKey(canonical, bucket)

        if (!forceReload) {
            lookupMemoryByCanonical(canonical, bucket)?.let { hit ->
                registerAliases(cleanUri, canonical, trackId, albumId, artistName)
                return hit
            }
        } else {
            PlatformArtworkCache.removeMemoryBitmap(sizedKey(canonical, DEFAULT_THUMBNAIL_SIZE_PX))
            PlatformArtworkCache.removeMemoryBitmap(sizedKey(canonical, HERO_ARTWORK_SIZE_PX))
        }

        val deferred = inFlightMutex.withLock {
            if (!forceReload) {
                inFlightLoads[requestKey]?.let { existing ->
                    if (!existing.isCancelled) {
                        return@withLock existing
                    }
                }
            }
            val newDeferred = cacheScope.async {
                ioSemaphore.withPermit {
                    loadAndDecodeOffMain(
                        rawUri = cleanUri,
                        canonicalKey = canonical,
                        bucketPx = bucket,
                        forceReload = forceReload,
                        trackId = trackId,
                        albumId = albumId,
                        artistName = artistName
                    )
                }
            }
            inFlightLoads[requestKey] = newDeferred
            newDeferred.invokeOnCompletion {
                cacheScope.launch {
                    inFlightMutex.withLock {
                        if (inFlightLoads[requestKey] === newDeferred) {
                            inFlightLoads.remove(requestKey)
                        }
                    }
                }
            }
            newDeferred
        }

        return runCatching { deferred.await() }.getOrNull()
    }

    private suspend fun loadAndDecodeOffMain(
        rawUri: String,
        canonicalKey: String,
        bucketPx: Int,
        forceReload: Boolean,
        trackId: String,
        albumId: Long,
        artistName: String
    ): ImageBitmap? = withContext(echoIoDispatcher) {
        if (isVideoCoverPath(rawUri)) {
            val posterBytes = PlatformStorage.extractVideoCoverPosterBytes(rawUri)
            if (posterBytes != null) {
                val posterBitmap = ArtworkImageDecoder.decode(posterBytes, bucketPx)
                if (posterBitmap != null) {
                    PlatformArtworkCache.putMemoryBitmap(sizedKey(canonicalKey, bucketPx), posterBitmap)
                    registerAliases(rawUri, canonicalKey, trackId, albumId, artistName)
                    return@withContext posterBitmap
                }
            }
            return@withContext null
        }

        val diskCacheKey = extractYouTubeThumbnailVideoId(rawUri)?.let { "yt_thumb_$it" } ?: canonicalKey

        // 1. Check SHA-256 disk cover cache (<5ms cold start / offline hit)
        if (!forceReload) {
            val diskBytes = PlatformArtworkCache.readDiskCacheBytes(diskCacheKey)
            if (diskBytes != null && isValidImageBytes(diskBytes)) {
                val bitmap = ArtworkImageDecoder.decode(diskBytes, bucketPx)
                if (bitmap != null) {
                    PlatformArtworkCache.putMemoryBitmap(sizedKey(canonicalKey, bucketPx), bitmap)
                    registerAliases(rawUri, canonicalKey, trackId, albumId, artistName)
                    return@withContext bitmap
                }
            }
        }

        // 2. Check custom/saved covers in PlatformStorage
        val customBytes = PlatformStorage.getBytes(rawUri)
            ?: PlatformStorage.getBytes(canonicalKey)
            ?: (if (rawUri.startsWith("artwork/")) PlatformStorage.getBytes(rawUri.removePrefix("artwork/")) else null)
            ?: (if (canonicalKey.startsWith("artwork/")) PlatformStorage.getBytes(canonicalKey.removePrefix("artwork/")) else null)

        if (customBytes != null && isValidImageBytes(customBytes)) {
            val bitmap = ArtworkImageDecoder.decode(customBytes, bucketPx)
            if (bitmap != null) {
                PlatformArtworkCache.putMemoryBitmap(sizedKey(canonicalKey, bucketPx), bitmap)
                registerAliases(rawUri, canonicalKey, trackId, albumId, artistName)
                return@withContext bitmap
            }
        }

        // 3. Network / ContentResolver / File fetch, persist to disk cache, and decode downsampled
        try {
            val resolvedUrl = when {
                rawUri.startsWith("http://") || rawUri.startsWith("https://") -> rawUri
                rawUri.startsWith("content://") || rawUri.startsWith("file://") -> rawUri
                rawUri.startsWith("/") && !rawUri.startsWith("/artwork/") -> rawUri
                rawUri.startsWith("/artwork/") -> "http://127.0.0.1:8085$rawUri"
                rawUri.startsWith("artwork/") -> "http://127.0.0.1:8085/$rawUri"
                else -> "http://127.0.0.1:8085/artwork/$rawUri"
            }

            val bytes = PlatformHttpClient.getBytes(resolvedUrl)
            if (bytes != null && isValidImageBytes(bytes)) {
                if (rawUri.startsWith("http://") || rawUri.startsWith("https://")) {
                    PlatformArtworkCache.writeDiskCacheBytes(diskCacheKey, bytes)
                }
                val bitmap = ArtworkImageDecoder.decode(bytes, bucketPx)
                if (bitmap != null) {
                    PlatformArtworkCache.putMemoryBitmap(sizedKey(canonicalKey, bucketPx), bitmap)
                    registerAliases(rawUri, canonicalKey, trackId, albumId, artistName)
                    return@withContext bitmap
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Proactively prefetches track covers in background without blocking callers or duplicating work.
     */
    fun prefetch(
        tracks: List<Track>,
        targetSizePx: Int = DEFAULT_THUMBNAIL_SIZE_PX,
        maxItems: Int = 24
    ): Job {
        val candidates = tracks.asSequence()
            .filter { it.artworkUri.isNotBlank() && !isVideoCoverPath(it.artworkUri) }
            .distinctBy { normalizeKey(it.artworkUri) }
            .take(maxItems.coerceAtLeast(1))
            .filter {
                getImmediate(
                    uriOrKey = it.artworkUri,
                    trackId = it.id,
                    albumId = it.albumId,
                    targetSizePx = targetSizePx
                ) == null
            }
            .toList()
        if (candidates.isEmpty()) return CompletableDeferred(Unit)
        return cacheScope.launch {
            coroutineScope {
                candidates.map { track ->
                    async {
                        runCatching {
                            loadArtwork(
                                uri = track.artworkUri,
                                trackId = track.id,
                                albumId = track.albumId,
                                targetSizePx = targetSizePx
                            )
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun prefetchUris(
        uris: List<String>,
        targetSizePx: Int = DEFAULT_THUMBNAIL_SIZE_PX,
        maxItems: Int = 24
    ): Job {
        val candidates = uris.asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !isVideoCoverPath(it) }
            .distinctBy { normalizeKey(it) }
            .take(maxItems.coerceAtLeast(1))
            .filter { getImmediate(it, targetSizePx = targetSizePx) == null }
            .toList()
        if (candidates.isEmpty()) return CompletableDeferred(Unit)
        return cacheScope.launch {
            preloadBatch(candidates, maxConcurrent = 6, targetSizePx = targetSizePx)
        }
    }

    /**
     * Pre-warms a batch of cover URIs/paths on [echoIoDispatcher] using bounded concurrency
     * so startup preloading fills memory without saturating I/O or thread pools.
     */
    suspend fun preloadBatch(
        uris: List<String>,
        maxConcurrent: Int = 6,
        targetSizePx: Int = HERO_ARTWORK_SIZE_PX
    ) = withContext(echoIoDispatcher) {
        val unique = uris.asSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && getImmediate(it, targetSizePx = targetSizePx) == null }
            .distinct()
            .toList()
        if (unique.isEmpty()) return@withContext
        val semaphore = Semaphore(maxConcurrent.coerceIn(1, 8))
        coroutineScope {
            unique.map { uri ->
                async {
                    semaphore.withPermit {
                        runCatching { loadArtwork(uri = uri, targetSizePx = targetSizePx) }
                    }
                }
            }.awaitAll()
        }
    }

    fun invalidate(uriOrKey: String) {
        if (uriOrKey.isNotEmpty()) {
            val canonical = normalizeKey(uriOrKey)
            PlatformArtworkCache.removeMemoryBitmap(sizedKey(canonical, DEFAULT_THUMBNAIL_SIZE_PX))
            PlatformArtworkCache.removeMemoryBitmap(sizedKey(canonical, HERO_ARTWORK_SIZE_PX))
            PlatformArtworkCache.removeMemoryBitmap(uriOrKey.trim())
            _cacheGeneration.value += 1L
        }
    }

    fun clearAll() {
        PlatformArtworkCache.clearMemoryCache()
        PlatformArtworkCache.clearDiskCache()
        aliasToCanonicalKey.clear()
        _cacheGeneration.value += 1L
    }

    fun extractYouTubeThumbnailVideoId(uri: String): String? {
        val lower = uri.trim().lowercase()
        val marker = "/vi/"
        val idx = lower.indexOf(marker)
        if (idx < 0) return null
        if (!lower.contains("ytimg.com") && !lower.contains("img.youtube.com")) return null
        val after = uri.trim().substring(idx + marker.length)
        val vid = after.substringBefore('/').substringBefore('?').trim()
        return vid.takeIf { it.length in 8..16 }
    }

    fun normalizeKey(key: String): String {
        val trimmed = key.trim().lowercase().replace("\\", "/")
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("content://") || trimmed.startsWith("file://") || trimmed.startsWith("/")) {
            return trimmed.substringBefore("?").substringBefore("#")
        }
        val clean = trimmed.removePrefix("/").removePrefix("artwork/").substringBefore("?").substringBefore("#")
        return "artwork/$clean"
    }

    fun isValidImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 64) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF

        // JPEG: 0xFF, 0xD8
        if (b0 == 0xFF && b1 == 0xD8) return true
        // PNG: 0x89, 0x50, 0x4E, 0x47
        if (bytes.size >= 4 && b0 == 0x89 && b1 == 0x50 &&
            (bytes[2].toInt() and 0xFF) == 0x4E && (bytes[3].toInt() and 0xFF) == 0x47) return true
        // WebP / RIFF
        if (bytes.size >= 4 && b0 == 'R'.code && b1 == 'I'.code &&
            (bytes[2].toInt() and 0xFF) == 'F'.code && (bytes[3].toInt() and 0xFF) == 'F'.code) return true
        // GIF
        if (bytes.size >= 3 && b0 == 'G'.code && b1 == 'I'.code && (bytes[2].toInt() and 0xFF) == 'F'.code) return true

        return true
    }
}

