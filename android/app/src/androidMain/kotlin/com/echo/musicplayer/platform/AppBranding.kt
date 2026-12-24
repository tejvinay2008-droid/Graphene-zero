package com.echo.musicplayer.platform

import com.echo.musicplayer.BuildConfig

actual object AppBranding {
    actual val isZeroEdition: Boolean =
        BuildConfig.FLAVOR == "zero" || BuildConfig.APPLICATION_ID.endsWith(".zero")

    actual val appName: String = if (isZeroEdition) "Graphene-0" else "Graphene Music"

    actual val appNameUpper: String = if (isZeroEdition) "GRAPHENE-0" else "GRAPHENE MUSIC"

    actual val userAgentName: String = if (isZeroEdition) "GrapheneZero" else "GrapheneMusic"

    actual val downloadFolderName: String = if (isZeroEdition) "Graphene Zero" else "ECHO"

    actual val downloadAlbumName: String =
        if (isZeroEdition) "Graphene-0 Downloads" else "Graphene Music Downloads"

    actual val notificationChannelId: String = "${BuildConfig.APPLICATION_ID}.playback"

    actual val mediaSessionId: String = "${BuildConfig.APPLICATION_ID}.session"
}
