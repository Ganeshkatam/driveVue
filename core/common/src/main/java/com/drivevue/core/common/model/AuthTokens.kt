package com.drivevue.core.common.model

/**
 * Encapsulates OAuth authentication tokens and lifecycle metadata.
 */
data class AuthTokenBundle(
    val accessToken: String,
    val refreshToken: String?,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long = 3600L,
    val issuedAtEpochMs: Long = System.currentTimeMillis(),
    val scope: String = "https://www.googleapis.com/auth/drive.readonly"
) {
    /**
     * Checks if access token is expired or close to expiring within [bufferSeconds].
     */
    fun isExpired(bufferSeconds: Long = 60L): Boolean {
        val expiryMs = issuedAtEpochMs + (expiresInSeconds * 1000L)
        val nowWithBuffer = System.currentTimeMillis() + (bufferSeconds * 1000L)
        return nowWithBuffer >= expiryMs
    }

    /**
     * Formats authorization header value.
     */
    fun toAuthorizationHeader(): String = "$tokenType $accessToken"
}

/**
 * Basic profile info of the authenticated Google user.
 */
data class UserAccount(
    val id: String,
    val email: String,
    val displayName: String = "",
    val photoUrl: String? = null
)

