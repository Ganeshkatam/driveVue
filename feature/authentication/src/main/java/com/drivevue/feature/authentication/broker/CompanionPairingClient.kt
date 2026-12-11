package com.drivevue.feature.authentication.broker

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.crypto.AesGcmCipher
import com.drivevue.core.security.crypto.HmacSigner
import com.drivevue.core.security.crypto.SafeBase64
import com.drivevue.feature.authentication.pairing.PairingSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class CompanionPairingClient(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    /**
     * Encrypts and transmits the user's OAuth tokens to the TV's local token broker.
     */
    suspend fun transmitTokens(
        session: PairingSession,
        tokens: AuthTokenBundle,
        user: UserAccount
    ): NetworkResult<Unit> = withContext(Dispatchers.IO) {
        try {
            if (session.isExpired()) {
                return@withContext NetworkResult.Error(400, "Pairing session expired on TV. Please refresh QR code.")
            }

            // 1. Build plaintext payload JSON
            val payloadJson = JSONObject().apply {
                put("accessToken", tokens.accessToken)
                put("refreshToken", tokens.refreshToken ?: "")
                put("tokenType", tokens.tokenType)
                put("expiresInSeconds", tokens.expiresInSeconds)
                put("issuedAtEpochMs", tokens.issuedAtEpochMs)
                put("scope", tokens.scope)
                put("user", JSONObject().apply {
                    put("id", user.id)
                    put("email", user.email)
                    put("displayName", user.displayName)
                    put("photoUrl", user.photoUrl ?: "")
                })
            }.toString()

            // 2. Encrypt payload with session key and sessionId as AAD
            val sessionKeyBytes = SafeBase64.decode(session.sessionKeyBase64)
            val secretKey = AesGcmCipher.createKeyFromBytes(sessionKeyBytes)
            val encryptedData = AesGcmCipher.encryptString(
                plainText = payloadJson,
                secretKey = secretKey,
                aad = session.sessionId.toByteArray(Charsets.UTF_8)
            )
            val encryptedBase64 = encryptedData.toCombinedBase64()

            // 3. Compute HMAC signature over (encryptedPayload + nonce + timestamp)
            val timestamp = System.currentTimeMillis()
            val signedData = (encryptedBase64 + session.nonce + timestamp).toByteArray(Charsets.UTF_8)
            val hmac = HmacSigner.signToBase64(signedData, sessionKeyBytes)

            // 4. Construct wire request
            val requestBodyJson = JSONObject().apply {
                put("sessionId", session.sessionId)
                put("nonce", session.nonce)
                put("timestamp", timestamp)
                put("encryptedPayload", encryptedBase64)
                put("hmac", hmac)
            }.toString()

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val url = "http://${session.ipAddress}:${session.port}/api/pair"
            val request = Request.Builder()
                .url(url)
                .post(requestBodyJson.toRequestBody(mediaType))
                .build()

            val response = okHttpClient.newCall(request).execute()
            if (response.isSuccessful) {
                NetworkResult.Success(Unit)
            } else {
                val errorBody = response.body?.string() ?: response.message
                NetworkResult.Error(response.code, "Failed to pair with TV ($errorBody)")
            }
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }
}

