package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object PlatformYouTubeAccountSession {
    private val _accountState = MutableStateFlow(YouTubeAccountState())
    actual val accountState: StateFlow<YouTubeAccountState> = _accountState.asStateFlow()

    actual fun signOut() {
        _accountState.value = YouTubeAccountState()
    }
}

@Composable
actual fun PlatformYouTubeLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (YouTubeAccountState) -> Unit
) {
    onDismiss()
}
