package com.drivevue.core.common.model

/**
 * Typed domain errors produced during Google Drive API operations.
 */
sealed interface DriveError {
    val message: String
    val isRetryable: Boolean

    /** HTTP 401 or missing/invalid/revoked OAuth token. Triggers reauthorization. */
    data class Unauthorized(
        override val message: String = "Google Drive authorization expired or unavailable",
        val isRevoked: Boolean = false
    ) : DriveError {
        override val isRetryable: Boolean = false
    }

    /** HTTP 403 permission/access denied (non-rate-limit). */
    data class Forbidden(
        override val message: String = "Access to Google Drive resource denied",
        val reason: String? = null
    ) : DriveError {
        override val isRetryable: Boolean = false
    }

    /** HTTP 403 quota exhausted (e.g. dailyLimitExceeded / non-transient quota). */
    data class QuotaExceeded(
        override val message: String = "Google Drive API quota exceeded",
        val retryAfterSeconds: Long? = null
    ) : DriveError {
        override val isRetryable: Boolean = false
    }

    /** HTTP 429 or 403 transient rate limit exceeded (userRateLimitExceeded / rateLimitExceeded). */
    data class RateLimited(
        override val message: String = "Google Drive API rate limit exceeded",
        val retryAfterSeconds: Long? = null
    ) : DriveError {
        override val isRetryable: Boolean = true
    }

    /** HTTP 5xx transient server failure. */
    data class ServerError(
        val code: Int,
        override val message: String = "Google Drive server error ($code)"
    ) : DriveError {
        override val isRetryable: Boolean = true
    }

    /** Network timeout, DNS failure, or connection interruption. */
    data class NetworkError(
        override val message: String = "Network error communicating with Google Drive",
        val cause: Throwable? = null
    ) : DriveError {
        override val isRetryable: Boolean = true
    }

    /** Drive API returned incompleteSearch=true even after scoped fallback. */
    data class IncompleteSearch(
        override val message: String = "Google Drive returned incomplete search results"
    ) : DriveError {
        override val isRetryable: Boolean = false
    }

    /** Unexpected non-retryable failure. */
    data class Unknown(
        override val message: String = "Unexpected error during Google Drive operation",
        val cause: Throwable? = null
    ) : DriveError {
        override val isRetryable: Boolean = false
    }
}
