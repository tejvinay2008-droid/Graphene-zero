package com.echo.musicplayer.platform

/**
 * Edition-aware app branding and isolated identifiers so Graphene Music and Graphene Zero
 * can coexist side-by-side without package, MediaSession, notification, or folder collisions.
 */
expect object AppBranding {
    val isZeroEdition: Boolean
    val appName: String
    val appNameUpper: String
    val userAgentName: String
    val downloadFolderName: String
    val downloadAlbumName: String
    val notificationChannelId: String
    val mediaSessionId: String
}
