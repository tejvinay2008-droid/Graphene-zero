package com.echo.musicplayer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.echo.musicplayer.R
import com.echo.musicplayer.platform.AppBranding

@Composable
actual fun GrapheneAppIcon(modifier: Modifier) {
    Image(
        painter = painterResource(id = R.drawable.graphene_app_icon),
        contentDescription = AppBranding.appName,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}
