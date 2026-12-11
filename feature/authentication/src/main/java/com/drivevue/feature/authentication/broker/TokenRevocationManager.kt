package com.drivevue.feature.authentication.broker

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.security.storage.SecureTokenStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class TokenRevocationManager(
    private val secureTokenStorage: SecureTokenStorage,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    /**
     * Revokes the stored OAuth token with Google's OAuth2 revocation endpoint
     * and clears the local secure token store.
     */
    suspend fun disconnectAndRevoke(): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val tokens = secureTokenStorage.getTokens()
            val tokenToRevoke = tokens?.refreshToken ?: tokens?.accessToken

            if (tokenToRevoke != null) {
                val body = FormBody.Builder()
                    .add("token", tokenToRevoke)
                    .build()

                val request = Request.Builder()
                    .url(GOOGLE_REVOCATION_URL)
                    .post(body)
                    .build()

                try {
                    okHttpClient.newCall(request).execute().close()
                } catch (ignored: Exception) {
                    // Even if network fails, we proceed to wipe local keys to guarantee local logout
                }
            }

            // Wipe local credentials and keys
            secureTokenStorage.clearAll()
            NetworkResult.Success(Unit)
        } catch (e: Exception) {
            secureTokenStorage.clearAll()
            NetworkResult.Failure(e)
        }
    }

    companion object {
        private const val GOOGLE_REVOCATION_URL = "https://oauth2.googleapis.com/revoke"
    }
}

