package com.drivevue.companion.auth

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages Google OAuth authorization and token exchange for Google Drive readonly scope.
 */
class GoogleAuthManager {

    companion object {
        const val DRIVE_READONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
        const val OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token"
    }

    /**
     * Builds authorization request parameter bundle for Google OAuth.
     */
    fun createAuthRequest(clientId: String): Map<String, String> {
        return mapOf(
            "client_id" to clientId,
            "response_type" to "code",
            "scope" to DRIVE_READONLY_SCOPE,
            "access_type" to "offline", // Required to receive refresh_token
            "prompt" to "consent"
        )
    }

    /**
     * Simulates or processes an OAuth token result from authorization code.
     */
    suspend fun completeAuth(
        accessToken: String,
        refreshToken: String?,
        userEmail: String,
        displayName: String,
        userId: String
    ): NetworkResult<Pair<AuthTokenBundle, UserAccount>> = withContext(Dispatchers.IO) {
        try {
            val tokens = AuthTokenBundle(
                accessToken = accessToken,
                refreshToken = refreshToken,
                tokenType = "Bearer",
                expiresInSeconds = 3600L,
                issuedAtEpochMs = System.currentTimeMillis(),
                scope = DRIVE_READONLY_SCOPE
            )
            val user = UserAccount(
                id = userId,
                email = userEmail,
                displayName = displayName,
                photoUrl = null
            )
            NetworkResult.Success(Pair(tokens, user))
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }
}

