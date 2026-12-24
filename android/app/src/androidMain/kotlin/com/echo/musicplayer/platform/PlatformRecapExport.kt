package com.echo.musicplayer.platform

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

actual object PlatformRecapExport {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun resolveContext(): Context? = appContext

    actual suspend fun savePosterToGallery(payload: RecapPosterPayload): Boolean = withContext(Dispatchers.IO) {
        val ctx = resolveContext() ?: return@withContext false
        val bmp = runCatching { renderPosterBitmap(payload) }.getOrNull() ?: return@withContext false
        try {
            val fileName = "graphene_wrapped_${payload.year}_${System.currentTimeMillis()}.png"
            val resolver = ctx.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Graphene Zero")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                val wrote = runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
                    } ?: false
                }.getOrDefault(false)
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, finalizeValues, null, null)
                if (!wrote) {
                    runCatching { resolver.delete(uri, null, null) }
                }
                wrote
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Graphene Zero"
                )
                picturesDir.mkdirs()
                val outFile = File(picturesDir, fileName)
                FileOutputStream(outFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
                }
                @Suppress("DEPRECATION")
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.DATA, outFile.absolutePath)
                }
                runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }
                true
            }
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    actual suspend fun sharePoster(payload: RecapPosterPayload): Boolean = withContext(Dispatchers.IO) {
        val ctx = resolveContext() ?: return@withContext false
        val bmp = runCatching { renderPosterBitmap(payload) }.getOrNull() ?: return@withContext false
        try {
            val shareDir = File(ctx.cacheDir, "recap_share").apply { mkdirs() }
            val outFile = File(shareDir, "graphene_wrapped_${payload.year}.png")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", outFile)
            val summaryCaption = buildString {
                append("My ${payload.year} Graphene Zero Wrapped: ")
                append("${payload.totalMinutes} min • ${payload.artistCount} artists")
                payload.topTrackTitles.firstOrNull()?.let { append(" • Top track: $it") }
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, summaryCaption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Wrapped Recap").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    actual suspend fun shareSummaryText(text: String): Boolean = withContext(Dispatchers.Main.immediate) {
        val ctx = resolveContext() ?: return@withContext false
        return@withContext runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Recap").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun renderPosterBitmap(payload: RecapPosterPayload): Bitmap {
        val width = 1080
        val height = 1560
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bgPaint.shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(
                Color.parseColor("#131620"),
                Color.parseColor("#191D29"),
                Color.parseColor("#101218")
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Background blurred artwork collage tiles
        val localPaths = payload.collageArtPaths.filter {
            val f = File(it)
            it.startsWith("/") && f.exists() && f.isFile
        }.take(9)
        if (localPaths.isNotEmpty()) {
            val cols = 3
            val rows = 3
            val tileW = width / cols
            val tileH = height / rows
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 52
            }
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val path = localPaths[(r * cols + c) % localPaths.size]
                    val tileBmp = decodeSampledBitmap(path, 360) ?: continue
                    val dst = Rect(c * tileW, r * tileH, (c + 1) * tileW, (r + 1) * tileH)
                    canvas.drawBitmap(tileBmp, null, dst, tilePaint)
                    if (!tileBmp.isRecycled) tileBmp.recycle()
                }
            }
            val scrimPaint = Paint().apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    0f,
                    height.toFloat(),
                    intArrayOf(
                        Color.argb(185, 16, 18, 26),
                        Color.argb(215, 14, 16, 23),
                        Color.argb(242, 12, 14, 20)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }

        // Card container rim
        val cardRect = RectF(52f, 68f, width - 52f, height - 68f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(168, 22, 24, 34)
        }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, 44f, 44f, cardFill)
        canvas.drawRoundRect(cardRect, 44f, 44f, cardBorder)

        val padX = 96f
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B4B8CC")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 112f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8E96B8")
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9BA3BA")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val statValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("MY YEAR IN MUSIC", padX, 165f, mutedPaint)
        canvas.drawText(payload.year.toString(), padX, 290f, titlePaint)

        // Two-column TOP TRACKS & TOP ARTISTS
        val colRightX = 568f
        var curY = 385f
        canvas.drawText("TOP TRACKS", padX, curY, sectionPaint)
        canvas.drawText("TOP ARTISTS", colRightX, curY, sectionPaint)
        curY += 54f

        val rowStep = 64f
        for (i in 0 until 5) {
            val rankText = "${i + 1}"
            val trackText = ellipsize(payload.topTrackTitles.getOrNull(i) ?: "—", 20)
            val artistText = ellipsize(payload.topArtistNames.getOrNull(i) ?: "—", 18)

            canvas.drawText(rankText, padX, curY, rankPaint)
            canvas.drawText(trackText, padX + 38f, curY, itemPaint)

            canvas.drawText(rankText, colRightX, curY, rankPaint)
            canvas.drawText(artistText, colRightX + 38f, curY, itemPaint)
            curY += rowStep
        }

        // Key metrics row: MINUTES / ARTISTS / DAYS
        curY = 820f
        val statCols = listOf(
            Triple(payload.totalMinutes.toString(), "MINUTES", padX),
            Triple(payload.artistCount.toString(), "ARTISTS", 435f),
            Triple(payload.activeDays.toString(), "DAYS", 755f)
        )
        statCols.forEach { (valStr, lblStr, x) ->
            canvas.drawText(valStr, x, curY, statValPaint)
            canvas.drawText(lblStr, x, curY + 42f, sectionPaint)
        }

        // TOP ALBUM
        curY = 1020f
        canvas.drawText("TOP ALBUM", padX, curY, sectionPaint)
        val albumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            ellipsize(payload.topAlbumTitle.ifBlank { "Single Favorites" }, 34),
            padX,
            curY + 56f,
            albumPaint
        )

        // Bottom divider + archetype & brand footer
        val linePaint = Paint().apply {
            color = Color.argb(55, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawLine(padX, 1340f, width - padX, 1340f, linePaint)

        canvas.drawText(payload.archetypeTitle.uppercase(), padX, 1410f, mutedPaint)
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(payload.brandName, width - padX, 1410f, brandPaint)

        return bmp
    }

    private fun ellipsize(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1).trimEnd() + "…"

    private fun decodeSampledBitmap(path: String, reqSize: Int): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > reqSize * 2) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(path, decodeOpts)
    }.getOrNull()
}
