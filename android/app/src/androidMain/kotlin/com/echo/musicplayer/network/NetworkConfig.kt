package com.echo.musicplayer.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Network configuration and custom User-Agent policy for independent catalog,
 * metadata, artwork, lyrics, and configurable authorized audio endpoints.
 */
object NetworkConfig {
    const val USER_AGENT = "GrapheneZero/1.0 (https://github.com/tejvinay2008-droid)"

    const val MUSICBRAINZ_BASE_URL = "https://musicbrainz.org/"
    const val COVER_ART_ARCHIVE_BASE_URL = "https://coverartarchive.org/"
    const val ITUNES_SEARCH_BASE_URL = "https://itunes.apple.com/"
    const val LRCLIB_BASE_URL = "https://lrclib.net/"
    const val STREAM_RESOLVER_BASE_URL = ""
    const val UPDATE_MANIFEST_URL = ""

    const val CONNECT_TIMEOUT_SECONDS = 8L
    const val READ_TIMEOUT_SECONDS = 12L
    const val WRITE_TIMEOUT_SECONDS = 12L
    const val DOWNLOAD_READ_TIMEOUT_SECONDS = 60L
}

/**
 * Configuration holder for optional authorized audio catalog/streaming endpoints
 * (e.g., licensed independent audio APIs or self-hosted Navidrome/Subsonic/custom catalog JSON endpoints).
 */
data class AuthorizedStreamEndpointConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val authHeaderName: String = "Authorization",
    val isEnabled: Boolean = false
) {
    val isConfigured: Boolean
        get() = isEnabled && baseUrl.isNotBlank() &&
            (baseUrl.startsWith("https://") || baseUrl.startsWith("http://"))
}

class AuthorizedEndpointRegistry {
    private val _config = MutableStateFlow(AuthorizedStreamEndpointConfig())
    val config: StateFlow<AuthorizedStreamEndpointConfig> = _config.asStateFlow()

    fun configure(newConfig: AuthorizedStreamEndpointConfig) {
        _config.value = newConfig
    }

    fun current(): AuthorizedStreamEndpointConfig = _config.value
}
