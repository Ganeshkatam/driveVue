package com.drivevue.feature.authentication.broker

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.feature.authentication.testutil.FakeSecureTokenStorage
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TokenRevocationManagerTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var fakeStorage: FakeSecureTokenStorage
    private lateinit var revocationManager: TokenRevocationManager

    @Before
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        fakeStorage = FakeSecureTokenStorage()
        revocationManager = TokenRevocationManager(
            secureTokenStorage = fakeStorage,
            okHttpClient = OkHttpClient()
        )
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `test disconnectAndRevoke clears stored tokens and user`() = runBlocking {
        fakeStorage.saveTokens(
            tokens = AuthTokenBundle(accessToken = "access_token_123", refreshToken = "refresh_token_456"),
            user = UserAccount(id = "user_1", email = "test@example.com")
        )

        assertTrue(fakeStorage.hasValidTokens())

        val result = revocationManager.disconnectAndRevoke()
        assertTrue(result is NetworkResult.Success)

        assertNull(fakeStorage.getTokens())
        assertNull(fakeStorage.getUser())
        assertFalse(fakeStorage.hasValidTokens())
    }
}

