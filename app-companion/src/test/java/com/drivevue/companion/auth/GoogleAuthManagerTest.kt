package com.drivevue.companion.auth

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.security.crypto.SafeBase64
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder
import java.security.MessageDigest

class GoogleAuthManagerTest {

    private lateinit var server: MockWebServer
    private lateinit var authManager: GoogleAuthManager

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        authManager = GoogleAuthManager(
            okHttpClient = OkHttpClient(),
            authEndpoint = GoogleAuthManager.OAUTH_AUTH_URL,
            tokenEndpoint = server.url("/token").toString(),
            userInfoEndpoint = server.url("/userinfo").toString()
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `createAuthorizationRequest generates valid PKCE S256 challenge and Google OAuth URL`() {
        val clientId = "123456789-abcdef.apps.googleusercontent.com"
        val pending = authManager.createAuthorizationRequest(clientId)

        assertEquals(clientId, pending.clientId)
        assertEquals("com.googleusercontent.apps.123456789-abcdef:/oauth2redirect", pending.redirectUri)
        assertTrue(pending.codeVerifier.length in 43..128)
        assertFalse(pending.codeVerifier.contains("="))
        assertFalse(pending.codeChallenge.contains("="))

        // Verify S256 challenge matches SHA-256(codeVerifier)
        val expectedDigest = MessageDigest.getInstance("SHA-256")
            .digest(pending.codeVerifier.toByteArray(Charsets.US_ASCII))
        val expectedChallenge = SafeBase64.encode(expectedDigest, urlSafe = true).trimEnd('=')
        assertEquals(expectedChallenge, pending.codeChallenge)

        assertTrue(pending.authUriString.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"))
        assertTrue(pending.authUriString.contains("response_type=code"))
        assertTrue(pending.authUriString.contains("code_challenge_method=S256"))
        assertTrue(pending.authUriString.contains("access_type=offline"))
        assertTrue(pending.authUriString.contains("prompt=consent"))
        assertTrue(pending.authUriString.contains("drive.readonly"))
    }

    @Test
    fun `handleCallbackAndExchange exchanges auth code with PKCE and fetches userinfo`() = runBlocking {
        val clientId = "123456-test.apps.googleusercontent.com"
        val pending = authManager.createAuthorizationRequest(clientId)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "access_token": "ya29.real_access_token",
                  "refresh_token": "1//real_refresh_token",
                  "token_type": "Bearer",
                  "expires_in": 3599,
                  "scope": "https://www.googleapis.com/auth/drive.readonly openid email profile"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "sub": "google_uid_42",
                  "email": "ganesh@example.com",
                  "name": "Ganesh Katam",
                  "picture": "https://lh3.googleusercontent.com/avatar"
                }
                """.trimIndent()
            )
        )

        val callbackUri = "${pending.redirectUri}?code=4/0AeanTestCode&state=${pending.state}"
        val result = authManager.handleCallbackAndExchange(callbackUri, pending)

        assertTrue("Expected success but got $result", result is NetworkResult.Success)
        val (tokens, user) = (result as NetworkResult.Success).data

        assertEquals("ya29.real_access_token", tokens.accessToken)
        assertEquals("1//real_refresh_token", tokens.refreshToken)
        assertEquals(3599L, tokens.expiresInSeconds)
        assertEquals("google_uid_42", user.id)
        assertEquals("ganesh@example.com", user.email)
        assertEquals("Ganesh Katam", user.displayName)
        assertEquals("https://lh3.googleusercontent.com/avatar", user.photoUrl)

        val tokenReq = server.takeRequest()
        assertEquals("/token", tokenReq.path)
        val tokenBody = URLDecoder.decode(tokenReq.body.readUtf8(), "UTF-8")
        assertTrue(tokenBody.contains("grant_type=authorization_code"))
        assertTrue(tokenBody.contains("code=4/0AeanTestCode"))
        assertTrue(tokenBody.contains("code_verifier=${pending.codeVerifier}"))
        assertTrue(tokenBody.contains("client_id=$clientId"))

        val userInfoReq = server.takeRequest()
        assertEquals("/userinfo", userInfoReq.path)
        assertEquals("Bearer ya29.real_access_token", userInfoReq.getHeader("Authorization"))
    }

    @Test
    fun `state mismatch in callback is rejected without calling token endpoint`() = runBlocking {
        val pending = authManager.createAuthorizationRequest("123-abc.apps.googleusercontent.com")
        val tamperedCallback = "${pending.redirectUri}?code=4/0Test&state=wrong_state"

        val result = authManager.handleCallbackAndExchange(tamperedCallback, pending)

        assertTrue(result is NetworkResult.Error)
        assertEquals(400, (result as NetworkResult.Error).code)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `access_denied callback error is surfaced cleanly without calling token endpoint`() = runBlocking {
        val pending = authManager.createAuthorizationRequest("123-abc.apps.googleusercontent.com")
        val deniedCallback = "${pending.redirectUri}?error=access_denied&state=${pending.state}"

        val result = authManager.handleCallbackAndExchange(deniedCallback, pending)

        assertTrue(result is NetworkResult.Error)
        val error = result as NetworkResult.Error
        assertEquals(401, error.code)
        assertTrue(error.message.contains("access_denied"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `token endpoint 400 invalid_grant returns parsed error message`() = runBlocking {
        val pending = authManager.createAuthorizationRequest("123-abc.apps.googleusercontent.com")
        server.enqueue(
            MockResponse().setResponseCode(400).setBody(
                """{"error":"invalid_grant","error_description":"Code was already redeemed."}"""
            )
        )

        val callbackUri = "${pending.redirectUri}?code=used_code&state=${pending.state}"
        val result = authManager.handleCallbackAndExchange(callbackUri, pending)

        assertTrue(result is NetworkResult.Error)
        val err = result as NetworkResult.Error
        assertEquals(400, err.code)
        assertTrue(err.message.contains("invalid_grant"))
        assertTrue(err.message.contains("Code was already redeemed"))
    }

    @Test
    fun `refreshAccessToken preserves existing refresh token when omitted by Google`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "access_token": "ya29.refreshed_token",
                  "token_type": "Bearer",
                  "expires_in": 3600
                }
                """.trimIndent()
            )
        )

        val result = authManager.refreshAccessToken(
            clientId = "123-abc.apps.googleusercontent.com",
            refreshToken = "1//original_refresh_token"
        )

        assertTrue(result is NetworkResult.Success)
        val refreshed = (result as NetworkResult.Success).data
        assertEquals("ya29.refreshed_token", refreshed.accessToken)
        assertEquals("1//original_refresh_token", refreshed.refreshToken)
        assertNotNull(refreshed.issuedAtEpochMs)
    }
}
