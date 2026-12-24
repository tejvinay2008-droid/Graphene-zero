package com.echo.musicplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Universal fallback font family for ECHO across platforms.
 * Android: Native system font fallback covering all international scripts.
 * WasmJs: Compose Multiplatform Noto Sans font collection covering Japanese,
 * Hindi, Tamil, Telugu, Arabic, Chinese, Russian, Korean, and Latin scripts.
 */
expect val EchoFontFamily: FontFamily

/**
 * Resolves the appropriate script-specific Google Noto Sans font family
 * for any given text (Devanagari, Tamil, Telugu, Arabic, Korean, CJK, Latin).
 */
expect fun getFontFamilyFor(text: String): FontFamily

/**
 * Consistent ECHO Typography System matching Figma reference:
 * - Header title: Heavy/Black uppercase sans-serif (26sp, letter-spacing 1sp)
 * - Featured song title: Stacked ultra-bold/black sans-serif (30sp, line-height 32sp)
 * - Song titles: Bold sans-serif (15.5sp)
 * - Artist names: SemiBold/Medium sans-serif (13sp)
 * - Section headings: ExtraBold/Black uppercase sans-serif (17sp, letter-spacing 0.8sp)
 * - Duration & secondary text: Bold/Medium sans-serif (11.5sp)
 */
object EchoTypography {
    val headerTitle = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 1.sp,
        color = EchoTextPrimary
    )

    val featuredSongTitle = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp,
        color = EchoTextPrimary
    )

    val songTitle = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp,
        color = EchoTextPrimary
    )

    val artistName = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        color = EchoTextSecondary
    )

    val sectionHeading = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.8.sp,
        color = EchoTextPrimary
    )

    val durationText = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        color = EchoTextPrimary
    )

    val explicitBadgeText = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
        lineHeight = 10.sp,
        letterSpacing = 0.sp,
        color = EchoTextPrimary
    )

    val equalizerLabel = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 8.5.sp,
        lineHeight = 10.sp,
        letterSpacing = 0.2.sp,
        color = EchoTextPrimary
    )
}

val Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleMedium = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = EchoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)
