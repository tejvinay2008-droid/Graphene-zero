package com.echo.musicplayer.font

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.echo.musicplayer.ai.network.PlatformHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/**
 * High-performance multilingual font loader for ECHO WebAssembly.
 * Preloads and initializes Google Noto Sans font families covering:
 * - Latin / Cyrillic / Greek (NotoSans.ttf)
 * - Devanagari (Hindi, Marathi, Sanskrit, Nepali) (NotoSansDevanagari.ttf)
 * - Arabic / Urdu (NotoSansArabic.ttf)
 * - Tamil (NotoSansTamil.ttf)
 * - Telugu (NotoSansTelugu.ttf)
 * - Korean Hangul (NotoSansKR.ttf)
 * - Japanese / Chinese CJK (NotoSansJP.ttf, NotoSansSC.ttf)
 *
 * Implements intelligent Unicode script detection so every international song,
 * artist, album, and UI string renders clean glyphs with zero missing box artifacts.
 */
object WasmFontLoader {
    private var isLoaded = false

    var appFontFamily: FontFamily = FontFamily.SansSerif
        private set

    var latinFamily: FontFamily = FontFamily.SansSerif
        private set

    var devanagariFamily: FontFamily = FontFamily.SansSerif
        private set

    var arabicFamily: FontFamily = FontFamily.SansSerif
        private set

    var tamilFamily: FontFamily = FontFamily.SansSerif
        private set

    var teluguFamily: FontFamily = FontFamily.SansSerif
        private set

    var koreanFamily: FontFamily = FontFamily.SansSerif
        private set

    var cjkFamily: FontFamily = FontFamily.SansSerif
        private set

    private suspend fun fetchFont(filename: String): Font? {
        return try {
            val bytes = PlatformHttpClient.getBytes("fonts/$filename")
            if (bytes != null && bytes.isNotEmpty()) {
                Font(
                    identity = filename.substringBefore("."),
                    data = bytes,
                    weight = FontWeight.Normal
                )
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun loadAllFonts() {
        if (isLoaded) return
        withContext(Dispatchers.Default) {
            val latinDeferred = async { fetchFont("NotoSans.ttf") }
            val devaDeferred = async { fetchFont("NotoSansDevanagari.ttf") }
            val arabicDeferred = async { fetchFont("NotoSansArabic.ttf") }
            val tamilDeferred = async { fetchFont("NotoSansTamil.ttf") }
            val teluguDeferred = async { fetchFont("NotoSansTelugu.ttf") }
            val koreanDeferred = async { fetchFont("NotoSansKR.ttf") }
            val jpDeferred = async { fetchFont("NotoSansJP.ttf") }
            val scDeferred = async { fetchFont("NotoSansSC.ttf") }

            awaitAll(
                latinDeferred, devaDeferred, arabicDeferred, tamilDeferred,
                teluguDeferred, koreanDeferred, jpDeferred, scDeferred
            )

            latinDeferred.getCompleted()?.let {
                latinFamily = FontFamily(it)
                appFontFamily = latinFamily
            }
            devaDeferred.getCompleted()?.let {
                devanagariFamily = FontFamily(it)
            }
            arabicDeferred.getCompleted()?.let {
                arabicFamily = FontFamily(it)
            }
            tamilDeferred.getCompleted()?.let {
                tamilFamily = FontFamily(it)
            }
            teluguDeferred.getCompleted()?.let {
                teluguFamily = FontFamily(it)
            }
            koreanDeferred.getCompleted()?.let {
                koreanFamily = FontFamily(it)
            }
            jpDeferred.getCompleted()?.let {
                cjkFamily = FontFamily(it)
            }
        }
        isLoaded = true
    }

    /**
     * Resolves the appropriate Google Noto Sans font family for any text string.
     * Uses fast single-pass Unicode codepoint scanning.
     */
    fun getFontFamilyFor(text: String): FontFamily {
        if (text.isEmpty()) return appFontFamily

        for (i in 0 until text.length) {
            val code = text[i].code

            // Arabic / Urdu: 0x0600..0x06FF, 0x0750..0x077F, 0x08A0..0x08FF, 0xFB50..0xFDFF, 0xFE70..0xFEFF
            if ((code in 0x0600..0x06FF) || (code in 0x0750..0x077F) || (code in 0x08A0..0x08FF) ||
                (code in 0xFB50..0xFDFF) || (code in 0xFE70..0xFEFF)) {
                return if (arabicFamily != FontFamily.SansSerif) arabicFamily else appFontFamily
            }

            // Devanagari (Hindi, Marathi, Sanskrit, Nepali): 0x0900..0x097F, 0xA8E0..0xA8FF
            if ((code in 0x0900..0x097F) || (code in 0xA8E0..0xA8FF)) {
                return if (devanagariFamily != FontFamily.SansSerif) devanagariFamily else appFontFamily
            }

            // Tamil: 0x0B80..0x0BFF
            if (code in 0x0B80..0x0BFF) {
                return if (tamilFamily != FontFamily.SansSerif) tamilFamily else appFontFamily
            }

            // Telugu: 0x0C00..0x0C7F
            if (code in 0x0C00..0x0C7F) {
                return if (teluguFamily != FontFamily.SansSerif) teluguFamily else appFontFamily
            }

            // Korean Hangul: 0xAC00..0xD7AF, 0x1100..0x11FF, 0x3130..0x318F
            if ((code in 0xAC00..0xD7AF) || (code in 0x1100..0x11FF) || (code in 0x3130..0x318F)) {
                return if (koreanFamily != FontFamily.SansSerif) koreanFamily else appFontFamily
            }

            // Japanese (Hiragana, Katakana: 0x3040..0x30FF) and CJK Ideographs (0x4E00..0x9FFF, 0x3400..0x4DBF)
            if ((code in 0x3040..0x30FF) || (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF)) {
                return if (cjkFamily != FontFamily.SansSerif) cjkFamily else appFontFamily
            }
        }

        return if (latinFamily != FontFamily.SansSerif) latinFamily else appFontFamily
    }
}
