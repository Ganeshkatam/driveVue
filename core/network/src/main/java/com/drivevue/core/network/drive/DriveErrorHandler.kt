package com.drivevue.core.network.drive

import com.google.gson.JsonParser
import com.drivevue.core.common.model.DriveError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

/**
 * Callback notified when Drive API detects expired or revoked authorization.
 */
interface DriveAuthStateListener {
    suspend fun onAuthorizationExpired()
    suspend fun onAuthorizationRevoked()

    object NoOp : DriveAuthStateListener {
        override suspend fun onAuthorizationExpired() = Unit
        override suspend fun onAuthorizationRevoked() = Unit
    }
}

/**
 * Exception wrapping a classified [DriveError] and optional HTTP status code.
 */
class DriveApiException(
    val error: DriveError,
    val httpStatusCode: Int? = null,
    cause: Throwable? = null
) : Exception(error.message, cause)

/**
 * Translates HTTP exceptions and I/O failures from Google Drive API v3 into typed [DriveError]s.
 */
class DriveErrorHandler(
    private val authStateListener: DriveAuthStateListener = DriveAuthStateListener.NoOp
) {

    fun classify(throwable: Throwable): DriveError {
        if (throwable is CancellationException) throw throwable
        if (throwable is DriveApiException) return throwable.error

        return when (throwable) {
            is HttpException -> classifyHttpException(throwable)
            is IOException -> {
                val msg = throwable.message.orEmpty()
                if (msg.contains("authorization unavailable", ignoreCase = true)) {
                    DriveError.Unauthorized(message = msg, isRevoked = false)
                } else {
                    DriveError.NetworkError(
                        message = msg.ifBlank { "Network error communicating with Google Drive" },
                        cause = throwable
                    )
                }
            }
            else -> DriveError.Unknown(
                message = throwable.message ?: "Unexpected Google Drive error",
                cause = throwable
            )
        }
    }

    suspend fun notifyIfUnauthorized(error: DriveError) {
        if (error is DriveError.Unauthorized) {
            if (error.isRevoked) {
                authStateListener.onAuthorizationRevoked()
            } else {
                authStateListener.onAuthorizationExpired()
            }
        }
    }

    suspend fun handleAndClassify(throwable: Throwable): DriveError {
        val classified = classify(throwable)
        notifyIfUnauthorized(classified)
        return classified
    }

    private fun classifyHttpException(exception: HttpException): DriveError {
        val code = exception.code()
        val response = exception.response()
        val rawBody = try {
            response?.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsed = parseGoogleErrorBody(rawBody)
        val reason = parsed.reason.orEmpty()
        val message = parsed.message?.takeIf { it.isNotBlank() } ?: exception.message()
        val retryAfterSeconds = response?.headers()?.get("Retry-After")?.toLongOrNull()

        return when (code) {
            401 -> {
                val isRevoked = reason.equals("invalid_grant", ignoreCase = true) ||
                    message.contains("revoked", ignoreCase = true) ||
                    message.contains("invalid_grant", ignoreCase = true)
                DriveError.Unauthorized(
                    message = message.ifBlank { "Google Drive access token expired or revoked" },
                    isRevoked = isRevoked
                )
            }
            403 -> classify403(reason, message, retryAfterSeconds)
            429 -> DriveError.RateLimited(
                message = message.ifBlank { "Google Drive API rate limit exceeded" },
                retryAfterSeconds = retryAfterSeconds
            )
            in 500..599 -> DriveError.ServerError(
                code = code,
                message = message.ifBlank { "Google Drive server error ($code)" }
            )
            else -> DriveError.Unknown(
                message = "HTTP $code: $message",
                cause = exception
            )
        }
    }

    private fun classify403(
        reason: String,
        message: String,
        retryAfterSeconds: Long?
    ): DriveError {
        val isTransientRateLimit = reason.equals("userRateLimitExceeded", ignoreCase = true) ||
            reason.equals("rateLimitExceeded", ignoreCase = true) ||
            reason.equals("sharingRateLimitExceeded", ignoreCase = true)
        if (isTransientRateLimit) {
            return DriveError.RateLimited(
                message = message.ifBlank { "Google Drive rate limit exceeded ($reason)" },
                retryAfterSeconds = retryAfterSeconds
            )
        }

        val isQuota = reason.contains("LimitExceeded", ignoreCase = true) ||
            reason.contains("quota", ignoreCase = true) ||
            message.contains("quota", ignoreCase = true)
        if (isQuota) {
            return DriveError.QuotaExceeded(
                message = message.ifBlank { "Google Drive API quota exceeded" },
                retryAfterSeconds = retryAfterSeconds
            )
        }

        return DriveError.Forbidden(
            message = message.ifBlank { "Access to Google Drive resource denied" },
            reason = reason.takeIf { it.isNotBlank() }
        )
    }

    private data class ParsedGoogleError(
        val message: String? = null,
        val reason: String? = null
    )

    private fun parseGoogleErrorBody(rawBody: String?): ParsedGoogleError {
        if (rawBody.isNullOrBlank()) return ParsedGoogleError()
        return try {
            val root = JsonParser.parseString(rawBody).asJsonObject
            val errorObj = root.getAsJsonObject("error") ?: return ParsedGoogleError()
            val message = errorObj.get("message")?.takeIf { !it.isJsonNull }?.asString
            val reason = errorObj.getAsJsonArray("errors")
                ?.firstOrNull()
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.get("reason")
                ?.takeIf { !it.isJsonNull }
                ?.asString
            ParsedGoogleError(message = message, reason = reason)
        } catch (_: Exception) {
            ParsedGoogleError()
        }
    }
}

/**
 * Bounded exponential backoff executor for retryable Google Drive API requests.
 */
class RetryPolicy(
    private val maxRetries: Int = 3,
    private val initialDelayMs: Long = 500L,
    private val maxDelayMs: Long = 8000L,
    private val multiplier: Double = 2.0,
    private val errorHandler: DriveErrorHandler = DriveErrorHandler(),
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {

    suspend fun <T> execute(block: suspend () -> T): T {
        var attempt = 0
        var currentDelayMs = initialDelayMs

        while (true) {
            try {
                return block()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable

                val driveError = errorHandler.classify(throwable)
                val httpCode = (throwable as? HttpException)?.code()

                if (!driveError.isRetryable || attempt >= maxRetries) {
                    errorHandler.notifyIfUnauthorized(driveError)
                    throw DriveApiException(
                        error = driveError,
                        httpStatusCode = httpCode,
                        cause = throwable
                    )
                }

                val retryAfterMs = when (driveError) {
                    is DriveError.RateLimited -> driveError.retryAfterSeconds?.times(1000L)
                    else -> null
                }
                val delayMs = (retryAfterMs ?: currentDelayMs).coerceAtMost(maxDelayMs)
                delayFn(delayMs)

                attempt++
                currentDelayMs = (currentDelayMs * multiplier).toLong().coerceAtMost(maxDelayMs)
            }
        }
    }
}
