package com.drivevue.feature.library.data.auth

import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveAuthStateListener
import com.drivevue.core.security.storage.SecureTokenStorage
import kotlinx.coroutines.runBlocking

/**
 * Bridges Phase 1 [SecureTokenStorage] with Phase 2 [DriveAccessTokenProvider]
 * and ensures expired or revoked credentials are invalidated cleanly.
 */
class SecureDriveAuthBridge(
    private val secureTokenStorage: SecureTokenStorage,
    private val onReauthRequired: () -> Unit = {}
) : DriveAccessTokenProvider, DriveAuthStateListener {

    override fun getAccessToken(): String? {
        val tokens = runBlocking { secureTokenStorage.getTokens() } ?: return null
        if (tokens.isExpired()) {
            return null
        }
        return tokens.accessToken.takeIf { it.isNotBlank() }
    }

    override suspend fun onAuthorizationExpired() {
        secureTokenStorage.clearAll()
        onReauthRequired()
    }

    override suspend fun onAuthorizationRevoked() {
        secureTokenStorage.clearAll()
        onReauthRequired()
    }
}
