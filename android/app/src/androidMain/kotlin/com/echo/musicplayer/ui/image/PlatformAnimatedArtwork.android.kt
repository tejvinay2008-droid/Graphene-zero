package com.echo.musicplayer.ui.image

import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.echo.musicplayer.R
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.platform.PlatformStorage
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private sealed interface DecodedGifCover {
    val intrinsicWidth: Int
    val intrinsicHeight: Int

    class DrawableCover(
        val drawable: AnimatedImageDrawable,
        override val intrinsicWidth: Int,
        override val intrinsicHeight: Int
    ) : DecodedGifCover

    @Suppress("DEPRECATION")
    class MovieCover(
        val movie: Movie,
        override val intrinsicWidth: Int,
        override val intrinsicHeight: Int
    ) : DecodedGifCover
}

private fun isGifMagicBytes(bytes: ByteArray): Boolean =
    bytes.size >= 6 &&
        bytes[0] == 'G'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte()

private fun resolveDirectFile(artworkKey: String): File? {
    val trimmed = artworkKey.trim()
    return when {
        trimmed.startsWith("file://") -> File(Uri.parse(trimmed).path ?: trimmed.removePrefix("file://"))
        trimmed.startsWith("/") && !trimmed.startsWith("/artwork/") -> File(trimmed)
        else -> null
    }?.takeIf { it.exists() && it.isFile && it.length() > 0L }
}

@Composable
actual fun AnimatedGifArtwork(
    artworkKey: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)?
): Boolean {
    val cleanKey = artworkKey.trim()
    if (cleanKey.isEmpty()) return false

    val appContext = LocalContext.current.applicationContext
    val decodedCover by produceState<DecodedGifCover?>(initialValue = null, key1 = cleanKey) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bundledDrawableRes = when (cleanKey) {
                    PREVIEW_URI_SPATIAL_AUDIO_GIF -> R.drawable.spatial_audio_preview
                    PREVIEW_URI_LOSSLESS_AUDIO_GIF -> R.drawable.lossless_audio_preview
                    else -> null
                }
                if (bundledDrawableRes != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(appContext.resources, bundledDrawableRes)
                    val drawable = ImageDecoder.decodeDrawable(source)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        val w = drawable.intrinsicWidth.coerceAtLeast(1)
                        val h = drawable.intrinsicHeight.coerceAtLeast(1)
                        return@runCatching DecodedGifCover.DrawableCover(drawable, w, h)
                    }
                }

                val localFile = resolveDirectFile(cleanKey)
                val bytes = when {
                    bundledDrawableRes != null ->
                        appContext.resources.openRawResource(bundledDrawableRes).use { it.readBytes() }
                    else -> PlatformStorage.getBytes(cleanKey)
                        ?: localFile?.readBytes()
                        ?: when {
                            cleanKey.startsWith("content://") || cleanKey.startsWith("android.resource://") ->
                                appContext.contentResolver.openInputStream(Uri.parse(cleanKey))?.use { it.readBytes() }
                            cleanKey.startsWith("http://") || cleanKey.startsWith("https://") ->
                                if (isGifArtworkKey(cleanKey)) PlatformHttpClient.getBytes(cleanKey) else null
                            else -> null
                        }
                } ?: return@runCatching null

                if (!isGifMagicBytes(bytes)) return@runCatching null

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = if (localFile != null) {
                        ImageDecoder.createSource(localFile)
                    } else {
                        ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                    }
                    val drawable = ImageDecoder.decodeDrawable(source)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        val w = drawable.intrinsicWidth.coerceAtLeast(1)
                        val h = drawable.intrinsicHeight.coerceAtLeast(1)
                        DecodedGifCover.DrawableCover(drawable, w, h)
                    } else {
                        null
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
                    if (movie != null && movie.width() > 0 && movie.height() > 0) {
                        DecodedGifCover.MovieCover(movie, movie.width(), movie.height())
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }

    val cover = decodedCover ?: return false

    LaunchedEffect(cover) {
        if (cover.intrinsicWidth > 0 && cover.intrinsicHeight > 0) {
            onIntrinsicRatioResolved?.invoke(cover.intrinsicWidth.toFloat() / cover.intrinsicHeight.toFloat())
        }
    }

    val semanticModifier = if (!contentDescription.isNullOrBlank()) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    when (cover) {
        is DecodedGifCover.DrawableCover -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                var frameTick by remember(cover) { mutableLongStateOf(0L) }
                DisposableEffect(cover) {
                    val mainHandler = Handler(Looper.getMainLooper())
                    val callback = object : Drawable.Callback {
                        override fun invalidateDrawable(who: Drawable) {
                            frameTick += 1L
                        }

                        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                            mainHandler.postAtTime(what, who, `when`)
                        }

                        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                            mainHandler.removeCallbacks(what, who)
                        }
                    }
                    cover.drawable.callback = callback
                    cover.drawable.start()
                    onDispose {
                        runCatching { cover.drawable.stop() }
                        mainHandler.removeCallbacksAndMessages(cover.drawable)
                        cover.drawable.callback = null
                    }
                }

                Canvas(modifier = semanticModifier) {
                    // Observe frameTick inside DrawScope to redraw on each GIF frame without recomposing.
                    if (frameTick < 0L || size.width <= 0f || size.height <= 0f) return@Canvas
                    val dw = cover.intrinsicWidth.toFloat().coerceAtLeast(1f)
                    val dh = cover.intrinsicHeight.toFloat().coerceAtLeast(1f)
                    val scale = when (contentScale) {
                        ContentScale.Fit, ContentScale.Inside -> minOf(size.width / dw, size.height / dh)
                        else -> maxOf(size.width / dw, size.height / dh)
                    }
                    val drawnW = (dw * scale).roundToInt().coerceAtLeast(1)
                    val drawnH = (dh * scale).roundToInt().coerceAtLeast(1)
                    val offset = alignment.align(
                        size = IntSize(drawnW, drawnH),
                        space = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        layoutDirection = layoutDirection
                    )
                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas
                        nativeCanvas.save()
                        nativeCanvas.clipRect(0f, 0f, size.width, size.height)
                        cover.drawable.setBounds(offset.x, offset.y, offset.x + drawnW, offset.y + drawnH)
                        cover.drawable.draw(nativeCanvas)
                        nativeCanvas.restore()
                    }
                }
            }
        }

        is DecodedGifCover.MovieCover -> {
            var movieTimeMs by remember(cover) { mutableIntStateOf(0) }
            LaunchedEffect(cover) {
                @Suppress("DEPRECATION")
                val duration = cover.movie.duration().coerceAtLeast(1000)
                val startNanos = System.nanoTime()
                while (isActive) {
                    withFrameNanos { nowNanos ->
                        movieTimeMs = (((nowNanos - startNanos) / 1_000_000L) % duration).toInt()
                    }
                }
            }

            Canvas(modifier = semanticModifier) {
                if (size.width <= 0f || size.height <= 0f) return@Canvas
                val dw = cover.intrinsicWidth.toFloat().coerceAtLeast(1f)
                val dh = cover.intrinsicHeight.toFloat().coerceAtLeast(1f)
                val scale = when (contentScale) {
                    ContentScale.Fit, ContentScale.Inside -> minOf(size.width / dw, size.height / dh)
                    else -> maxOf(size.width / dw, size.height / dh)
                }
                val drawnW = (dw * scale).roundToInt().coerceAtLeast(1)
                val drawnH = (dh * scale).roundToInt().coerceAtLeast(1)
                val offset = alignment.align(
                    size = IntSize(drawnW, drawnH),
                    space = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    layoutDirection = layoutDirection
                )
                drawIntoCanvas { canvas ->
                    val nativeCanvas = canvas.nativeCanvas
                    nativeCanvas.save()
                    nativeCanvas.clipRect(0f, 0f, size.width, size.height)
                    nativeCanvas.translate(offset.x.toFloat(), offset.y.toFloat())
                    nativeCanvas.scale(scale, scale)
                    @Suppress("DEPRECATION")
                    cover.movie.setTime(movieTimeMs)
                    @Suppress("DEPRECATION")
                    cover.movie.draw(nativeCanvas, 0f, 0f)
                    nativeCanvas.restore()
                }
            }
        }
    }

    return true
}

@Composable
actual fun PlatformBundledImageAsset(
    assetUri: String,
    contentDescription: String?,
    contentScale: ContentScale,
    alignment: Alignment,
    modifier: Modifier,
    onIntrinsicRatioResolved: ((Float) -> Unit)?
): Boolean {
    return false
}
