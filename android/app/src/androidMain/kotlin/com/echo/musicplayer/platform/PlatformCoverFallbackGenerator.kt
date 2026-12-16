package com.echo.musicplayer.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import kotlin.math.abs

actual object PlatformCoverFallbackGenerator {

    private val PALETTE_DARK_PLUM = Color.parseColor("#2D2328")
    private val PALETTE_CHARCOAL = Color.parseColor("#4C4B4D")
    private val PALETTE_TAUPE = Color.parseColor("#ADA5A9")

    /**
     * Renders a crisp 512x512 deterministic monogram PNG using ECHO's #2D2328 / #4C4B4D / #ADA5A9 palette.
     */
    actual fun generateMonogramCoverBytes(trackId: String, title: String, artist: String): ByteArray? {
        return try {
            val size = 512
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val seed = abs((trackId + "|" + title + "|" + artist).hashCode())
            val startColor = if (seed % 2 == 0) PALETTE_CHARCOAL else PALETTE_DARK_PLUM
            val endColor = if (seed % 2 == 0) PALETTE_DARK_PLUM else Color.parseColor("#231B1F")

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    startColor, endColor,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

            // Subtle diagonal geometric band from ECHO palette
            val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PALETTE_TAUPE
                alpha = 20 + (seed % 14)
            }
            val radius = (size * 0.42f)
            val cx = if (seed % 3 == 0) size * 0.25f else size * 0.78f
            val cy = if ((seed / 3) % 2 == 0) size * 0.22f else size * 0.76f
            canvas.drawCircle(cx, cy, radius, bandPaint)

            // Framed inner border
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = PALETTE_TAUPE
                alpha = 72
            }
            canvas.drawRoundRect(RectF(24f, 24f, size - 24f, size - 24f), 32f, 32f, framePaint)

            // Extract deterministic initials from title (fallback to artist or track symbol)
            val initials = extractMonogramInitials(title, artist)

            // Centered monogram initials
            val initialsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PALETTE_TAUPE
                alpha = 240
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textSize = if (initials.length <= 2) 172f else 136f
            }
            val fm = initialsPaint.fontMetrics
            val textY = (size * 0.48f) - ((fm.ascent + fm.descent) / 2f)
            canvas.drawText(initials, size / 2f, textY, initialsPaint)

            // Subtle title caption along bottom
            val cleanTitle = title.trim().ifBlank { "Untitled Track" }
                .let { if (it.length > 26) it.take(24).trimEnd() + "..." else it }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PALETTE_TAUPE
                alpha = 210
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textSize = 26f
            }
            canvas.drawText(cleanTitle, size / 2f, size * 0.80f, titlePaint)

            val cleanArtist = artist.trim()
                .takeIf {
                    it.isNotBlank() &&
                        !it.equals("<unknown>", ignoreCase = true) &&
                        !it.equals("Unknown Artist", ignoreCase = true)
                }
                ?.let { if (it.length > 28) it.take(26).trimEnd() + "..." else it }
            if (!cleanArtist.isNullOrBlank()) {
                val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = PALETTE_TAUPE
                    alpha = 148
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    textSize = 20f
                }
                canvas.drawText(cleanArtist, size / 2f, size * 0.87f, artistPaint)
            }

            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractMonogramInitials(title: String, artist: String): String {
        val cleaned = title
            .replace(Regex("""^[^a-zA-Z0-9]+"""), "")
            .trim()
        val words = cleaned.split(Regex("""[\s_\-]+"""))
            .mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() }
        return when {
            words.size >= 2 -> "${words[0]}${words[1]}"
            words.size == 1 -> {
                val letters = cleaned.filter { it.isLetterOrDigit() }.uppercase()
                if (letters.length >= 2) letters.take(2) else words[0].toString()
            }
            else -> {
                val aChar = artist.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
                aChar?.toString() ?: "EC"
            }
        }
    }
}
