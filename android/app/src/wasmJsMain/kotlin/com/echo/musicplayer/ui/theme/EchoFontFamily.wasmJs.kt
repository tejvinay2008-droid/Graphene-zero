package com.echo.musicplayer.ui.theme

import androidx.compose.ui.text.font.FontFamily
import com.echo.musicplayer.font.WasmFontLoader

actual val EchoFontFamily: FontFamily
    get() = WasmFontLoader.appFontFamily

actual fun getFontFamilyFor(text: String): FontFamily = WasmFontLoader.getFontFamilyFor(text)
