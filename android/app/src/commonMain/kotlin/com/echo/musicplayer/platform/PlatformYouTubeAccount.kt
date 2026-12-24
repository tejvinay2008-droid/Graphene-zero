package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

data class YouTubeAccountState(
    val isSignedIn: Boolean = false,
    val accountLabel: String = "",
    val accountSubtitle: String = "",
    val updatedAtMs: Long = 0L
)

/**
 * Multiplatform handle for optional YouTube Music session authentication.
 * On Android, session cookies remain inside Chromium WebView's app-private cookie store
 * and never enter SharedPreferences backups or logs.
 */
expect object PlatformYouTubeAccountSession {
    val accountState: StateFlow<YouTubeAccountState>
    fun signOut()
}

@Composable
expect fun PlatformYouTubeLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (YouTubeAccountState) -> Unit
)
