package com.echo.musicplayer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
actual fun PlatformLoadingVideoAnimation(
    tintFallback: Color,
    modifier: Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = tintFallback,
            strokeWidth = 2.4.dp,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
actual fun GrapheneIntroVideoOverlay(
    isAppInitialized: Boolean,
    modifier: Modifier,
    onStartExit: () -> Unit,
    onFinished: () -> Unit
) {
    LaunchedEffect(isAppInitialized) {
        if (isAppInitialized) {
            onStartExit()
            onFinished()
        }
    }
}
