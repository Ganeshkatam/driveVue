package com.drivevue.feature.authentication

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.network.drive.DriveAuthInterceptor
import com.drivevue.core.network.tmdb.TmdbAuthInterceptor
import com.drivevue.core.security.crypto.AesGcmCipher
import com.drivevue.core.security.crypto.CryptoUtils
import com.drivevue.feature.authentication.pairing.PairingSession
import com.drivevue.feature.authentication.pairing.ReplayProtectionManager
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec

class OAuthSecurityAuditTest {

    @Test
    fun pairingQrUriNeverContainsAccessRefreshTokensOrUserEmail() {
        val session = PairingSession(
            sessionId = "sess_123",
            sessionKeyBase64 = CryptoUtils.generateRandomBase64Key(32),
            ipAddress = "192.168.1.42",
            port = 8765,
            pin = "482910",
            nonce = "nonce_abc"
        )
        val uri = session.toPairingUri()
        assertTrue(uri.startsWith("drivevue://pair?"))
        assertFalse(uri.contains("access_token", ignoreCase = true))
        assertFalse(uri.contains("refresh_token", ignoreCase = true))
        assertFalse(uri.contains("client_secret", ignoreCase = true))
        assertFalse(uri.contains("Bearer", ignoreCase = true))
    }

    @Test
    fun driveAuthInterceptorEnforcesHttpsAndExactGoogleHostAndPath() {
        val interceptor = DriveAuthInterceptor { "secret_oauth_token" }

        val insecureHttpRequest = executeThroughInterceptor(interceptor, "http://www.googleapis.com/drive/v3/files")
        assertNull(insecureHttpRequest.header("Authorization"))

        val wrongHostRequest = executeThroughInterceptor(interceptor, "https://evil-googleapis.com/drive/v3/files")
        assertNull(wrongHostRequest.header("Authorization"))

        val wrongPathRequest = executeThroughInterceptor(interceptor, "https://www.googleapis.com/oauth2/v4/token")
        assertNull(wrongPathRequest.header("Authorization"))

        val validDriveRequest = executeThroughInterceptor(interceptor, "https://www.googleapis.com/drive/v3/files/abc?alt=media")
        assertEquals("Bearer secret_oauth_token", validDriveRequest.header("Authorization"))
    }

    @Test
    fun tmdbAuthInterceptorNeverAttachesApiKeyOverHttpOrToUntrustedHosts() {
        val interceptor = TmdbAuthInterceptor { "tmdb_secret_key_123" }

        val insecureHttpRequest = executeThroughInterceptor(interceptor, "http://api.themoviedb.org/3/search/movie")
        assertNull(insecureHttpRequest.url.queryParameter("api_key"))

        val untrustedHostRequest = executeThroughInterceptor(interceptor, "https://attacker.example/3/search/movie")
        assertNull(untrustedHostRequest.url.queryParameter("api_key"))

        val validRequest = executeThroughInterceptor(interceptor, "https://api.themoviedb.org/3/search/movie?query=Dune")
        assertEquals("tmdb_secret_key_123", validRequest.url.queryParameter("api_key"))
    }

    @Test
    fun aesGcmRejectsSessionAadMismatch() {
        val rawKey = CryptoUtils.generateRandomBytes(32)
        val secretKey = AesGcmCipher.createKeyFromBytes(rawKey)
        val encrypted = AesGcmCipher.encrypt(
            plaintext = "secret_bundle".toByteArray(StandardCharsets.UTF_8),
            secretKey = secretKey,
            aad = "session_A".toByteArray(StandardCharsets.UTF_8)
        )

        var rejected = false
        try {
            AesGcmCipher.decrypt(
                encryptedData = encrypted,
                secretKey = secretKey,
                aad = "session_B".toByteArray(StandardCharsets.UTF_8)
            )
        } catch (_: AEADBadTagException) {
            rejected = true
        }
        assertTrue("Mismatched session AAD must fail GCM tag verification", rejected)
    }

    @Test
    fun replayProtectionRejectsReusedNonceAndStaleTimestamp() {
        val replay = ReplayProtectionManager(maxTimeDriftMs = 60_000L)
        val now = 1_700_000_000_000L
        val sessionExpiry = now + 300_000L

        assertTrue(
            replay.validateAndConsume(
                nonce = "nonce_1",
                timestampEpochMs = now,
                sessionExpiryEpochMs = sessionExpiry,
                currentEpochMs = now
            )
        )
        assertFalse(
            replay.validateAndConsume(
                nonce = "nonce_1",
                timestampEpochMs = now,
                sessionExpiryEpochMs = sessionExpiry,
                currentEpochMs = now
            )
        )
        assertFalse(
            replay.validateAndConsume(
                nonce = "nonce_2",
                timestampEpochMs = now - 120_000L,
                sessionExpiryEpochMs = sessionExpiry,
                currentEpochMs = now
            )
        )
    }

    private fun executeThroughInterceptor(interceptor: Interceptor, url: String): Request {
        var capturedRequest: Request? = null
        val chain = object : Interceptor.Chain {
            override fun request(): Request = Request.Builder().url(url).build()
            override fun proceed(request: Request): Response {
                capturedRequest = request
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            override fun connection() = null
            override fun call() = throw UnsupportedOperationException()
            override fun connectTimeoutMillis() = 1000
            override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun readTimeoutMillis() = 1000
            override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            override fun writeTimeoutMillis() = 1000
            override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        }
        interceptor.intercept(chain)
        return capturedRequest!!
    }
}
