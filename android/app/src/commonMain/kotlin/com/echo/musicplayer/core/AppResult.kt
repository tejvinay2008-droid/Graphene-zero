package com.echo.musicplayer.core

import kotlinx.coroutines.CancellationException

/**
 * Typed error model for independent network, API, and persistence operations.
 */
sealed class NetworkError(open val userMessage: String) {
    data object Offline : NetworkError("Device is offline. Connect to the internet and try again.")
    data object Timeout : NetworkError("Request timed out while contacting the service.")
    data class RateLimited(val retryAfterSeconds: Long? = null) : NetworkError(
        if (retryAfterSeconds != null) "Rate limited by service. Retry after ${retryAfterSeconds}s."
        else "Rate limited by service. Please wait briefly."
    )
    data class HttpError(val statusCode: Int, val rawMessage: String? = null) : NetworkError(
        rawMessage?.takeIf { it.isNotBlank() } ?: "Server returned HTTP $statusCode"
    )
    data class SerializationError(val detail: String? = null) : NetworkError(
        "Unexpected response format${detail?.let { ": $it" }.orEmpty()}"
    )
    data class NotConfigured(val featureName: String) : NetworkError(
        "$featureName endpoint is not configured."
    )
    data class Unknown(val causeMessage: String? = null) : NetworkError(
        causeMessage?.takeIf { it.isNotBlank() } ?: "Unexpected network or I/O error"
    )
}

/**
 * Standardized outcome wrapper shared across repositories and domain operations.
 */
sealed interface AppResult<out T> {
    data object Loading : AppResult<Nothing>
    data class Success<out T>(val data: T) : AppResult<T>
    data class Error(
        val error: NetworkError,
        val throwable: Throwable? = null
    ) : AppResult<Nothing>

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error

    fun getOrNull(): T? = (this as? Success)?.data
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Loading -> AppResult.Loading
    is AppResult.Success -> AppResult.Success(transform(data))
    is AppResult.Error -> this
}

inline fun <T, R> AppResult<T>.mapResult(transform: (T) -> R): AppResult<R> = map(transform)

inline fun <T> AppResult<T>.onSuccess(action: (T) -> Unit): AppResult<T> {
    if (this is AppResult.Success) action(data)
    return this
}

inline fun <T> AppResult<T>.onError(action: (AppResult.Error) -> Unit): AppResult<T> {
    if (this is AppResult.Error) action(this)
    return this
}

inline fun <T> runAppCatching(block: () -> T): AppResult<T> = try {
    AppResult.Success(block())
} catch (t: Throwable) {
    if (t is CancellationException) throw t
    AppResult.Error(NetworkError.Unknown(t.message), t)
}
