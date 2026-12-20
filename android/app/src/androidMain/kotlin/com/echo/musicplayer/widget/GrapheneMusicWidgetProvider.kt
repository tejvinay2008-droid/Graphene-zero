package com.echo.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.LruCache
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.ContextCompat
import com.echo.musicplayer.MainActivity
import com.echo.musicplayer.R
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneContainer
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.playback.GraphenePlaybackService
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.image.ArtworkCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

open class BaseGrapheneWidgetProvider(
    private val defaultCompact: Boolean
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        GrapheneWidgetManager.updateSpecificWidgets(context.applicationContext, appWidgetIds, defaultCompact)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val minW = newOptions.getInt(
            AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
            if (defaultCompact) 180 else 250
        )
        val useCompact = minW < 225
        GrapheneWidgetManager.updateSpecificWidgets(context.applicationContext, intArrayOf(appWidgetId), useCompact)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appContext = context.applicationContext
        when (intent.action) {
            GrapheneWidgetManager.ACTION_PLAY_PAUSE -> {
                GrapheneWidgetManager.handlePlayPauseAction(appContext)
            }
            GrapheneWidgetManager.ACTION_TOGGLE_FAVORITE -> {
                GrapheneWidgetManager.handleToggleFavoriteAction(appContext)
            }
        }
    }
}

class GrapheneWidget3x2Provider : BaseGrapheneWidgetProvider(defaultCompact = true)

class GrapheneWidget4x2Provider : BaseGrapheneWidgetProvider(defaultCompact = false)

object GrapheneWidgetManager {

    const val ACTION_PLAY_PAUSE = "com.echo.musicplayer.widget.ACTION_PLAY_PAUSE"
    const val ACTION_TOGGLE_FAVORITE = "com.echo.musicplayer.widget.ACTION_TOGGLE_FAVORITE"
    const val EXTRA_OPEN_NOW_PLAYING = "com.echo.musicplayer.EXTRA_OPEN_NOW_PLAYING"

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observerStarted = AtomicBoolean(false)
    private val roundedArtworkCache = LruCache<String, Bitmap>(6)
    private val inFlightArtworkKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var lastFullSignature: String = ""

    @Volatile
    private var lastUpdateMs: Long = 0L

    private data class WidgetStateSnapshot(
        val trackId: String,
        val title: String,
        val artist: String,
        val isExplicit: Boolean,
        val artworkUri: String,
        val isFavorite: Boolean,
        val isPlaying: Boolean,
        val positionMs: Long,
        val durationMs: Long
    )

    fun startObserving(context: Context) {
        if (!observerStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        widgetScope.launch {
            val playbackMgr = EchoPlaybackManager.instance
            val repo = MusicRepository.instance
            combine(
                playbackMgr.currentTrack,
                playbackMgr.isPlaying,
                repo.favoriteIds,
                playbackMgr.isDismissed
            ) { track, playing, favIds, dismissed ->
                val activeId = track?.id.orEmpty()
                "$activeId|$playing|$dismissed|${favIds.contains(activeId)}|${track?.title.orEmpty()}|${track?.artworkUri.orEmpty()}"
            }.collect {
                scheduleUpdate(appContext, forceFull = true)
            }
        }
    }

    fun handlePlayPauseAction(context: Context) {
        val appContext = context.applicationContext
        val serviceActivePlaying = GraphenePlaybackService.activeExoPlayer.value?.isPlaying == true
        if (serviceActivePlaying) {
            GraphenePlaybackService.togglePlayPauseFromWidget()
            scheduleUpdate(appContext, forceFull = true)
            return
        }
        val activeTrack = EchoPlaybackManager.instance.currentTrack.value
        val hasTrack = activeTrack != null && activeTrack.id != "none"
        if (hasTrack) {
            val startedFgs = runCatching {
                val fgsIntent = Intent(appContext, GraphenePlaybackService::class.java).apply {
                    action = GraphenePlaybackService.ACTION_WIDGET_PLAY_PAUSE
                }
                ContextCompat.startForegroundService(appContext, fgsIntent)
                true
            }.getOrDefault(false)
            if (!startedFgs && !GraphenePlaybackService.togglePlayPauseFromWidget()) {
                GrapheneServices.playbackController?.togglePlayPause()
                    ?: openNowPlayingActivity(appContext)
            }
        } else {
            openNowPlayingActivity(appContext)
            return
        }
        scheduleUpdate(appContext, forceFull = true)
    }

    fun trimMemory(evictAll: Boolean) {
        if (evictAll) {
            roundedArtworkCache.evictAll()
        } else {
            roundedArtworkCache.trimToSize(2)
        }
    }

    fun handleToggleFavoriteAction(context: Context) {
        val appContext = context.applicationContext
        val repo = MusicRepository.instance
        val activeTrack = EchoPlaybackManager.instance.currentTrack.value
        if (activeTrack != null && activeTrack.id.isNotBlank() && activeTrack.id != "none") {
            repo.toggleFavorite(activeTrack.id, activeTrack)
            scheduleUpdate(appContext, forceFull = true)
        } else {
            openNowPlayingActivity(appContext)
        }
    }

    fun scheduleUpdate(context: Context, forceFull: Boolean = false) {
        val appContext = context.applicationContext
        val now = SystemClock.elapsedRealtime()
        val snap = captureSnapshot()
        val fullSig = "${snap.trackId}|${snap.title}|${snap.artist}|${snap.isExplicit}|${snap.artworkUri}|${snap.isFavorite}|${snap.isPlaying}|${snap.durationMs}"
        val metadataChanged = forceFull || fullSig != lastFullSignature
        if (!metadataChanged && now - lastUpdateMs < 900L) {
            return
        }
        lastUpdateMs = now
        if (metadataChanged) {
            lastFullSignature = fullSig
        }

        widgetScope.launch {
            runCatching {
                val manager = AppWidgetManager.getInstance(appContext)
                val ids3x2 = manager.getAppWidgetIds(
                    ComponentName(appContext, GrapheneWidget3x2Provider::class.java)
                )
                val ids4x2 = manager.getAppWidgetIds(
                    ComponentName(appContext, GrapheneWidget4x2Provider::class.java)
                )
                if (ids3x2.isEmpty() && ids4x2.isEmpty()) return@runCatching

                val cachedArt = if (snap.artworkUri.isNotBlank()) {
                    roundedArtworkCache.get(snap.artworkUri)
                } else {
                    null
                }
                if (cachedArt == null && snap.artworkUri.isNotBlank() && inFlightArtworkKeys.add(snap.artworkUri)) {
                    launch {
                        try {
                            val decoded = decodeRoundedWidgetArtwork(appContext, snap.artworkUri, snap.trackId)
                            if (decoded != null) {
                                roundedArtworkCache.put(snap.artworkUri, decoded)
                                scheduleUpdate(appContext, forceFull = true)
                            }
                        } finally {
                            inFlightArtworkKeys.remove(snap.artworkUri)
                        }
                    }
                }

                if (metadataChanged || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    pushFullUpdate(appContext, manager, ids3x2, defaultCompact = true, snap = snap, artwork = cachedArt)
                    pushFullUpdate(appContext, manager, ids4x2, defaultCompact = false, snap = snap, artwork = cachedArt)
                } else {
                    pushProgressOnlyUpdate(appContext, manager, ids3x2, defaultCompact = true, snap = snap)
                    pushProgressOnlyUpdate(appContext, manager, ids4x2, defaultCompact = false, snap = snap)
                }
            }
        }
    }

    fun updateSpecificWidgets(
        context: Context,
        appWidgetIds: IntArray,
        defaultCompact: Boolean
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val snap = captureSnapshot()
        widgetScope.launch {
            runCatching {
                val manager = AppWidgetManager.getInstance(appContext)
                val cachedArt = if (snap.artworkUri.isNotBlank()) {
                    roundedArtworkCache.get(snap.artworkUri) ?: decodeRoundedWidgetArtwork(
                        appContext,
                        snap.artworkUri,
                        snap.trackId
                    )?.also { roundedArtworkCache.put(snap.artworkUri, it) }
                } else {
                    null
                }
                pushFullUpdate(appContext, manager, appWidgetIds, defaultCompact, snap, cachedArt)
            }
        }
    }

    private fun pushFullUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        defaultCompact: Boolean,
        snap: WidgetStateSnapshot,
        artwork: Bitmap?
    ) {
        if (appWidgetIds.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val compactViews = buildSingleRemoteViews(context, isCompact = true, snap = snap, artwork = artwork)
            val fullViews = buildSingleRemoteViews(context, isCompact = false, snap = snap, artwork = artwork)
            val responsiveViews = RemoteViews(
                mapOf(
                    SizeF(170f, 100f) to compactViews,
                    SizeF(240f, 100f) to fullViews
                )
            )
            manager.updateAppWidget(appWidgetIds, responsiveViews)
        } else {
            for (id in appWidgetIds) {
                val opts = manager.getAppWidgetOptions(id)
                val minW = opts.getInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                    if (defaultCompact) 180 else 250
                )
                val isCompact = minW < 225
                val views = buildSingleRemoteViews(context, isCompact = isCompact, snap = snap, artwork = artwork)
                manager.updateAppWidget(id, views)
            }
        }
    }

    private fun pushProgressOnlyUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        defaultCompact: Boolean,
        snap: WidgetStateSnapshot
    ) {
        if (appWidgetIds.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val effectiveDurMs = snap.durationMs.coerceAtLeast(1L)
        val elapsedStr = formatDurationMs(snap.positionMs)
        val totalStr = formatDurationMs(snap.durationMs)
        val progress = ((snap.positionMs.toFloat() / effectiveDurMs.toFloat()) * 1000f)
            .toInt()
            .coerceIn(0, 1000)

        fun createPartial(layoutRes: Int): RemoteViews = RemoteViews(context.packageName, layoutRes).apply {
            setTextViewText(R.id.widget_time_elapsed, elapsedStr)
            setTextViewText(R.id.widget_time_total, totalStr)
            setProgressBar(R.id.widget_progress_bar, 1000, progress, false)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val responsivePartial = RemoteViews(
                mapOf(
                    SizeF(170f, 100f) to createPartial(R.layout.widget_graphene_3x2),
                    SizeF(240f, 100f) to createPartial(R.layout.widget_graphene_4x2)
                )
            )
            for (id in appWidgetIds) {
                manager.partiallyUpdateAppWidget(id, responsivePartial)
            }
        } else {
            val layoutRes = if (defaultCompact) R.layout.widget_graphene_3x2 else R.layout.widget_graphene_4x2
            manager.partiallyUpdateAppWidget(appWidgetIds, createPartial(layoutRes))
        }
    }

    private fun buildSingleRemoteViews(
        context: Context,
        isCompact: Boolean,
        snap: WidgetStateSnapshot,
        artwork: Bitmap?
    ): RemoteViews {
        val layoutRes = if (isCompact) R.layout.widget_graphene_3x2 else R.layout.widget_graphene_4x2
        val views = RemoteViews(context.packageName, layoutRes)

        views.setTextViewText(R.id.widget_title, snap.title)
        views.setTextViewText(R.id.widget_artist, snap.artist)
        views.setViewVisibility(
            R.id.widget_explicit_badge,
            if (snap.isExplicit) View.VISIBLE else View.GONE
        )

        views.setImageViewResource(
            R.id.widget_btn_favorite,
            if (snap.isFavorite) R.drawable.ic_widget_star_filled else R.drawable.ic_widget_star_outline
        )
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (snap.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

        if (artwork != null) {
            views.setImageViewBitmap(R.id.widget_artwork, artwork)
        } else {
            views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_widget_music_note)
        }

        val effectiveDurMs = snap.durationMs.coerceAtLeast(1L)
        val progress = if (snap.trackId == "none") {
            0
        } else {
            ((snap.positionMs.toFloat() / effectiveDurMs.toFloat()) * 1000f)
                .toInt()
                .coerceIn(0, 1000)
        }
        views.setTextViewText(R.id.widget_time_elapsed, formatDurationMs(snap.positionMs))
        views.setTextViewText(R.id.widget_time_total, formatDurationMs(snap.durationMs))
        views.setProgressBar(R.id.widget_progress_bar, 1000, progress, false)

        val openPlayerPendingIntent = buildOpenPlayerPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_root, openPlayerPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_artwork, openPlayerPendingIntent)

        val favIntent = Intent(context, GrapheneWidget4x2Provider::class.java).apply {
            action = ACTION_TOGGLE_FAVORITE
        }
        views.setOnClickPendingIntent(
            R.id.widget_btn_favorite,
            PendingIntent.getBroadcast(
                context,
                101,
                favIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )

        val playIntent = Intent(context, GrapheneWidget4x2Provider::class.java).apply {
            action = ACTION_PLAY_PAUSE
        }
        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            PendingIntent.getBroadcast(
                context,
                102,
                playIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        return views
    }

    private fun buildOpenPlayerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        return PendingIntent.getActivity(
            context,
            100,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun openNowPlayingActivity(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun captureSnapshot(): WidgetStateSnapshot {
        val mgr = EchoPlaybackManager.instance
        val repo = MusicRepository.instance
        val telemetry = GraphenePlaybackService.liveTelemetry.value
        val activeTrack: Track? = mgr.currentTrack.value
        val isDismissed = mgr.isDismissed.value

        if (activeTrack == null || activeTrack.id == "none" || isDismissed) {
            return WidgetStateSnapshot(
                trackId = "none",
                title = "Graphene Zero",
                artist = "Tap to play music",
                isExplicit = false,
                artworkUri = "",
                isFavorite = false,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L
            )
        }

        val durMs = mgr.durationMs.value.takeIf { it > 0L }
            ?: telemetry.durationMs.takeIf { it > 0L }
            ?: (activeTrack.durationSeconds * 1000L).coerceAtLeast(0L)
        val posMs = mgr.currentPositionMs.value.takeIf { it > 0L } ?: telemetry.positionMs
        val isFav = repo.isFavorite(activeTrack) || activeTrack.isFavorite

        return WidgetStateSnapshot(
            trackId = activeTrack.id,
            title = activeTrack.title.ifBlank { "Graphene Zero" },
            artist = activeTrack.artist.ifBlank { "Unknown Artist" },
            isExplicit = activeTrack.isExplicit,
            artworkUri = activeTrack.artworkUri,
            isFavorite = isFav,
            isPlaying = mgr.isPlaying.value,
            positionMs = posMs.coerceAtLeast(0L),
            durationMs = durMs.coerceAtLeast(0L)
        )
    }

    private fun decodeRoundedWidgetArtwork(
        context: Context,
        artworkUri: String,
        trackId: String
    ): Bitmap? {
        val raw = loadRawBitmap(context, artworkUri, trackId) ?: return null
        val targetSizePx = (context.resources.displayMetrics.density * 102f)
            .toInt()
            .coerceIn(140, 240)
        val cornerRadiusPx = context.resources.displayMetrics.density * 14f
        return createRoundedSquareBitmap(raw, targetSizePx, cornerRadiusPx)
    }

    private fun loadRawBitmap(context: Context, artworkUri: String, trackId: String): Bitmap? {
        ArtworkCache.getBitmap(artworkUri)?.let { cached ->
            val bmp = cached.asAndroidBitmap()
            if (!bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
                    bmp.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    bmp
                }
            }
        }
        PlatformStorage.getCachedSongCoverPath(trackId, artworkUri)?.let { cachedPath ->
            val file = File(cachedPath)
            if (file.exists()) {
                decodeSampledFromFile(file)?.let { return it }
            }
        }
        if (artworkUri.startsWith("/")) {
            val file = File(artworkUri)
            if (file.exists()) {
                decodeSampledFromFile(file)?.let { return it }
            }
        }
        if (artworkUri.startsWith("file://")) {
            val path = Uri.parse(artworkUri).path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists()) {
                    decodeSampledFromFile(file)?.let { return it }
                }
            }
        }
        if (artworkUri.startsWith("content://")) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                    return decodeSampledFromBytes(stream.readBytes())
                }
            }
        }
        if (artworkUri.startsWith("http://") || artworkUri.startsWith("https://")) {
            runCatching {
                val req = Request.Builder().url(artworkUri).build()
                GrapheneContainer.streamingOkHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            return decodeSampledFromBytes(bytes)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun decodeSampledFromFile(file: File): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        opts.inSampleSize = computeSampleSize(opts.outWidth, opts.outHeight, 256)
        opts.inJustDecodeBounds = false
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()

    private fun decodeSampledFromBytes(bytes: ByteArray): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        opts.inSampleSize = computeSampleSize(opts.outWidth, opts.outHeight, 256)
        opts.inJustDecodeBounds = false
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()

    private fun computeSampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target && height / (sample * 2) >= target) {
            sample *= 2
        }
        return sample
    }

    private fun createRoundedSquareBitmap(source: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = maxOf(sizePx.toFloat() / source.width.coerceAtLeast(1), sizePx.toFloat() / source.height.coerceAtLeast(1))
        val dx = (sizePx - source.width * scale) * 0.5f
        val dy = (sizePx - source.height * scale) * 0.5f

        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        shader.setLocalMatrix(matrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
            isFilterBitmap = true
        }
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), radiusPx, radiusPx, Path.Direction.CW)
        }
        canvas.drawPath(path, paint)
        return out
    }

    private fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val mins = (totalSeconds % 3600L) / 60L
        val secs = totalSeconds % 60L
        return if (hours > 0L) {
            "$hours:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        } else {
            "$mins:${secs.toString().padStart(2, '0')}"
        }
    }
}
