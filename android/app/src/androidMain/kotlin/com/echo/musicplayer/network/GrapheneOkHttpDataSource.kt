package com.echo.musicplayer.network

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import kotlin.math.min

/**
 * Original Media3 [HttpDataSource.Factory] backed by Graphene Zero's shared HTTP/2 + pooled
 * [OkHttpClient], enabling TLS session and TCP connection reuse across stream lookups and media playback.
 */
@OptIn(UnstableApi::class)
class GrapheneOkHttpDataSourceFactory(
    private val client: OkHttpClient
) : HttpDataSource.Factory {

    private val defaultRequestProperties = HttpDataSource.RequestProperties()
    private var userAgent: String = NetworkConfig.USER_AGENT
    private var allowCrossProtocolRedirects: Boolean = true

    fun setUserAgent(userAgent: String?): GrapheneOkHttpDataSourceFactory {
        if (!userAgent.isNullOrBlank()) {
            this.userAgent = userAgent
        }
        return this
    }

    fun setAllowCrossProtocolRedirects(allow: Boolean): GrapheneOkHttpDataSourceFactory {
        this.allowCrossProtocolRedirects = allow
        return this
    }

    override fun setDefaultRequestProperties(
        defaultRequestProperties: Map<String, String>
    ): HttpDataSource.Factory {
        this.defaultRequestProperties.clearAndSet(defaultRequestProperties)
        return this
    }

    override fun createDataSource(): HttpDataSource {
        return GrapheneOkHttpDataSource(
            client = client,
            userAgent = userAgent,
            defaultRequestProperties = defaultRequestProperties
        )
    }
}

@OptIn(UnstableApi::class)
class GrapheneOkHttpDataSource(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val defaultRequestProperties: HttpDataSource.RequestProperties
) : BaseDataSource(/* isNetwork = */ true), HttpDataSource {

    private val requestProperties = HttpDataSource.RequestProperties()
    private var dataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead: Long = C.LENGTH_UNSET.toLong()
    private var bytesRead: Long = 0L

    override fun setRequestProperty(name: String, value: String) {
        requestProperties.set(name, value)
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }

    override fun getResponseCode(): Int =
        response?.takeIf { it.code > 0 }?.code ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.let { Uri.parse(it) } ?: dataSpec?.uri

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = 0L
        transferInitializing(dataSpec)

        val request = buildOkHttpRequest(dataSpec)
        val activeResponse: Response = try {
            client.newCall(request).execute()
        } catch (ioe: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                ioe,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        response = activeResponse
        val body = activeResponse.body
        if (!activeResponse.isSuccessful || body == null) {
            val headers = activeResponse.headers.toMultimap()
            val errorBody = runCatching { body?.bytes() }.getOrNull() ?: ByteArray(0)
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                activeResponse.code,
                activeResponse.message,
                null,
                headers,
                dataSpec,
                errorBody
            )
        }

        responseByteStream = body.byteStream()
        val contentLength = body.contentLength()
        val length = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength >= 0L -> contentLength
            else -> C.LENGTH_UNSET.toLong()
        }
        bytesToRead = length
        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        val readAmount = if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
            min(length.toLong(), remaining).toInt()
        } else {
            length
        }

        val count = try {
            stream.read(buffer, offset, readAmount)
        } catch (ioe: IOException) {
            val spec = dataSpec
            if (spec != null) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    ioe,
                    spec,
                    HttpDataSource.HttpDataSourceException.TYPE_READ
                )
            }
            throw HttpDataSource.HttpDataSourceException(
                ioe,
                dataSpec ?: DataSpec(Uri.EMPTY),
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }

        if (count == -1) {
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += count
        bytesTransferred(count)
        return count
    }

    override fun close() {
        try {
            closeConnectionQuietly()
        } finally {
            dataSpec = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    private fun buildOkHttpRequest(dataSpec: DataSpec): Request {
        val targetUrl = dataSpec.uri.toString()
        val targetHost = dataSpec.uri.host?.lowercase().orEmpty()
        val isYouTubeMediaHost = targetHost.endsWith("googlevideo.com") ||
            targetHost.endsWith("youtube.com") ||
            targetHost.endsWith("youtu.be")

        val builder = Request.Builder()
            .url(targetUrl)

        val headers = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
        headers.putAll(defaultRequestProperties.snapshot)
        headers.putAll(requestProperties.snapshot)
        headers.putAll(dataSpec.httpRequestHeaders)

        var hasUserAgent = false
        var hasAccept = false
        for ((key, value) in headers) {
            if ((key.equals("Origin", ignoreCase = true) || key.equals("Referer", ignoreCase = true)) &&
                targetHost.isNotEmpty() &&
                !isYouTubeMediaHost
            ) {
                continue
            }
            if (key.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            } else if (key.equals("Accept", ignoreCase = true)) {
                hasAccept = true
            }
            if (!key.equals("Range", ignoreCase = true)) {
                builder.header(key, value)
            }
        }
        if (!hasUserAgent && userAgent.isNotBlank()) {
            builder.header("User-Agent", userAgent)
        }
        if (!hasAccept) {
            builder.header("Accept", "*/*")
        }

        if (dataSpec.position > 0L || dataSpec.length != C.LENGTH_UNSET.toLong()) {
            val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                val end = dataSpec.position + dataSpec.length - 1L
                "bytes=${dataSpec.position}-$end"
            } else {
                "bytes=${dataSpec.position}-"
            }
            builder.header("Range", rangeHeader)
        } else {
            headers["Range"]?.let { builder.header("Range", it) }
        }

        val method = when (dataSpec.httpMethod) {
            DataSpec.HTTP_METHOD_POST -> "POST"
            DataSpec.HTTP_METHOD_HEAD -> "HEAD"
            else -> "GET"
        }
        val body = dataSpec.httpBody?.toRequestBody(null)
        builder.method(method, body)
        return builder.build()
    }

    private fun closeConnectionQuietly() {
        runCatching { responseByteStream?.close() }
        responseByteStream = null
        runCatching { response?.close() }
        response = null
    }
}
