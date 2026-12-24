package com.echo.musicplayer

import androidx.compose.ui.window.ComposeUIViewController
import com.echo.musicplayer.di.IosGrapheneContainer
import com.echo.musicplayer.ui.theme.EchoTheme
import platform.UIKit.UIViewController

/**
 * Swift entry point hosting Compose Multiplatform [EchoApp] inside a [UIViewController].
 */
fun MainViewController(): UIViewController {
    IosGrapheneContainer.init()
    return ComposeUIViewController {
        EchoTheme {
            EchoApp()
        }
    }
}
