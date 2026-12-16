package com.echo.musicplayer.music.providers

import com.echo.musicplayer.music.domain.ProviderSource
import kotlin.concurrent.Volatile

/**
 * Registry aggregating pluggable [MusicProvider] adapters so additional authorized
 * catalogs can be registered without modifying Search or UI consumers.
 */
class MusicProviderRegistry(
    initialProviders: List<MusicProvider> = emptyList()
) {
    @Volatile
    private var providers: Map<ProviderSource, MusicProvider> =
        initialProviders.associateBy { it.source }

    fun register(provider: MusicProvider) {
        providers = providers + (provider.source to provider)
    }

    fun allProviders(): List<MusicProvider> = providers.values.toList()

    fun activeConfiguredProviders(): List<MusicProvider> =
        providers.values.filter { it.isConfigured }

    fun unconfiguredNotices(): List<String> =
        providers.values.mapNotNull { provider ->
            if (!provider.isConfigured) provider.configurationNotice else null
        }

    fun getProvider(source: ProviderSource): MusicProvider? = providers[source]
}
