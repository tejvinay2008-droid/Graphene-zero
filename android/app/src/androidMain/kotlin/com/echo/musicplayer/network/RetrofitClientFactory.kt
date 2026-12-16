package com.echo.musicplayer.network

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.providers.archive.InternetArchiveApi
import com.echo.musicplayer.music.providers.archive.InternetArchiveProvider
import com.echo.musicplayer.music.providers.audius.AudiusApi
import com.echo.musicplayer.music.providers.audius.AudiusProvider
import com.echo.musicplayer.music.providers.jamendo.JamendoApi
import com.echo.musicplayer.music.providers.jamendo.JamendoProvider
import com.echo.musicplayer.network.api.AuthorizedAudioCatalogApi
import com.echo.musicplayer.network.api.CoverArtArchiveApi
import com.echo.musicplayer.network.api.ItunesSearchApi
import com.echo.musicplayer.network.api.LrclibApi
import com.echo.musicplayer.network.api.MusicBrainzApi
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class RetrofitClientFactory(
    private val metadataOkHttpClient: OkHttpClient
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private fun buildRetrofit(baseUrl: String): Retrofit {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(metadataOkHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
    }

    fun createMusicBrainzApi(): MusicBrainzApi =
        buildRetrofit(NetworkConfig.MUSICBRAINZ_BASE_URL).create(MusicBrainzApi::class.java)

    fun createCoverArtArchiveApi(): CoverArtArchiveApi =
        buildRetrofit(NetworkConfig.COVER_ART_ARCHIVE_BASE_URL).create(CoverArtArchiveApi::class.java)

    fun createItunesSearchApi(): ItunesSearchApi =
        buildRetrofit(NetworkConfig.ITUNES_SEARCH_BASE_URL).create(ItunesSearchApi::class.java)

    fun createLrclibApi(): LrclibApi =
        buildRetrofit(NetworkConfig.LRCLIB_BASE_URL).create(LrclibApi::class.java)

    fun createAuthorizedCatalogApi(baseUrl: String = NetworkConfig.ITUNES_SEARCH_BASE_URL): AuthorizedAudioCatalogApi =
        buildRetrofit(baseUrl).create(AuthorizedAudioCatalogApi::class.java)

    fun createJamendoApi(): JamendoApi =
        buildRetrofit(JamendoProvider.BASE_URL).create(JamendoApi::class.java)

    fun createAudiusApi(): AudiusApi =
        buildRetrofit(AudiusProvider.BASE_URL).create(AudiusApi::class.java)

    fun createInternetArchiveApi(): InternetArchiveApi =
        buildRetrofit(InternetArchiveProvider.BASE_URL).create(InternetArchiveApi::class.java)
}

suspend inline fun <T> executeSafeApiCall(crossinline call: suspend () -> T): AppResult<T> {
    return try {
        AppResult.Success(call())
    } catch (c: CancellationException) {
        throw c
    } catch (_: OfflineIOException) {
        AppResult.Error(NetworkError.Offline)
    } catch (_: UnknownHostException) {
        AppResult.Error(NetworkError.Offline)
    } catch (t: SocketTimeoutException) {
        AppResult.Error(NetworkError.Timeout, t)
    } catch (h: HttpException) {
        val code = h.code()
        if (code == 429 || code == 503) {
            val retryAfter = h.response()?.headers()?.get("Retry-After")?.toLongOrNull()
            AppResult.Error(NetworkError.RateLimited(retryAfter), h)
        } else {
            AppResult.Error(NetworkError.HttpError(code, h.message()), h)
        }
    } catch (s: SerializationException) {
        AppResult.Error(NetworkError.SerializationError(s.message), s)
    } catch (t: Throwable) {
        AppResult.Error(NetworkError.Unknown(t.message), t)
    }
}
