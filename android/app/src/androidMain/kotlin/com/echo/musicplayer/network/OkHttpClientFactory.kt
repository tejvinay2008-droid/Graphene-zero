package com.echo.musicplayer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class OfflineIOException : IOException("No active internet connection")

/**
 * Attaches the compliant GrapheneZero/1.0 User-Agent header to all outbound requests.
 */
class UserAgentInterceptor(
    private val userAgent: String = NetworkConfig.USER_AGENT,
    private val defaultAccept: String? = "application/json"
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val requestBuilder = original.newBuilder()
        if (original.header("User-Agent") == null) {
            requestBuilder.header("User-Agent", userAgent)
        }
        if (defaultAccept != null && original.header("Accept") == null) {
            requestBuilder.header("Accept", defaultAccept)
        }
        return chain.proceed(requestBuilder.build())
    }
}

/**
 * Fast-fails HTTP calls when the device reports no active internet capability.
 */
class ConnectivityCheckInterceptor(
    private val context: Context
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (!hasInternetCapability(context)) {
            throw OfflineIOException()
        }
        return chain.proceed(chain.request())
    }

    companion object {
        fun hasInternetCapability(context: Context): Boolean = try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }
}

object OkHttpClientFactory {

    val sharedConnectionPool: ConnectionPool by lazy {
        ConnectionPool(8, 5, TimeUnit.MINUTES)
    }

    private val sharedProtocols = listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)

    fun createMetadataClient(context: Context): OkHttpClient = OkHttpClient.Builder()
        .protocols(sharedProtocols)
        .connectionPool(sharedConnectionPool)
        .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(ConnectivityCheckInterceptor(context.applicationContext))
        .addInterceptor(UserAgentInterceptor())
        .build()

    fun createStreamingClient(context: Context, baseClient: OkHttpClient? = null): OkHttpClient =
        (baseClient?.newBuilder() ?: OkHttpClient.Builder()
            .protocols(sharedProtocols)
            .connectionPool(sharedConnectionPool)
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(ConnectivityCheckInterceptor(context.applicationContext)))
            .apply {
                interceptors().removeAll { it is UserAgentInterceptor }
            }
            .build()

    fun createDownloadClient(context: Context): OkHttpClient = OkHttpClient.Builder()
        .protocols(sharedProtocols)
        .connectionPool(sharedConnectionPool)
        .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(NetworkConfig.DOWNLOAD_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(ConnectivityCheckInterceptor(context.applicationContext))
        .addInterceptor(UserAgentInterceptor(defaultAccept = null))
        .build()
}
