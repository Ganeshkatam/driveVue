package com.drivevue.companion.pairing

import com.drivevue.companion.auth.GoogleAuthManager
import com.drivevue.companion.auth.InMemoryPendingAuthStore
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.CompanionPairingClient
import com.drivevue.feature.authentication.broker.TokenRevocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CompanionPairingViewModelTest {

    private class InMemoryTokenStorage(
        var tokens: AuthTokenBundle? = null,
        var user: UserAccount? = null
    ) : SecureTokenStorage {
        override suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount) {
            this.tokens = tokens
            this.user = user
        }

        override suspend fun getTokens(): AuthTokenBundle? = tokens
        override suspend fun getUser(): UserAccount? = user
        override suspend fun clearAll() {
            tokens = null
            user = null
        }

        override fun hasValidTokens(): Boolean = tokens != null
    }

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var server: MockWebServer
    private lateinit var authManager: GoogleAuthManager
    private lateinit var pendingStore: InMemoryPendingAuthStore
    private lateinit var tokenStorage: InMemoryTokenStorage

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        server = MockWebServer()
        server.start()

        authManager = GoogleAuthManager(
            okHttpClient = OkHttpClient(),
            tokenEndpoint = server.url("/token").toString(),
            userInfoEndpoint = server.url("/userinfo").toString()
        )
        pendingStore = InMemoryPendingAuthStore()
        tokenStorage = InMemoryTokenStorage()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun `startGoogleOAuth with blank clientId returns null and sets Error state`() {
        val vm = CompanionPairingViewModel(
            googleAuthManager = authManager,
            pairingClient = CompanionPairingClient(),
            secureTokenStorage = tokenStorage,
            pendingAuthStore = pendingStore,
            tokenRevocationManager = TokenRevocationManager(tokenStorage, OkHttpClient()),
            defaultOAuthClientId = ""
        )

        val pending = vm.startGoogleOAuth("")
        assertNull(pending)
        assertTrue(vm.state.value is CompanionState.Error)
    }

    @Test
    fun `startGoogleOAuth and handleOAuthRedirect completes real code exchange and stores tokens`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"ya29.new","refresh_token":"1//new_ref","expires_in":3600,"token_type":"Bearer"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"sub":"uid_1","email":"user@drivevue.app","name":"DriveVue Tester"}"""
            )
        )

        val vm = CompanionPairingViewModel(
            googleAuthManager = authManager,
            pairingClient = CompanionPairingClient(),
            secureTokenStorage = tokenStorage,
            pendingAuthStore = pendingStore,
            tokenRevocationManager = TokenRevocationManager(tokenStorage, OkHttpClient()),
            defaultOAuthClientId = "999-test.apps.googleusercontent.com"
        )

        val pending = vm.startGoogleOAuth()
        assertNotNull(pending)
        assertNotNull(pendingStore.get())

        val callbackUri = "${pending!!.redirectUri}?code=auth_code_123&state=${pending.state}"
        vm.handleOAuthRedirect(callbackUri)

        val authState = withTimeout(5000) {
            vm.state.first { it is CompanionState.Authenticated }
        } as CompanionState.Authenticated

        assertEquals("user@drivevue.app", authState.user.email)
        assertEquals("ya29.new", authState.tokens.accessToken)
        assertEquals("1//new_ref", tokenStorage.getTokens()?.refreshToken)
        assertNull("Pending request must be cleared after one-time use", pendingStore.get())
    }

    @Test
    fun `expired stored token refreshes automatically on initialization`() = runBlocking {
        tokenStorage.tokens = AuthTokenBundle(
            accessToken = "ya29.expired",
            refreshToken = "1//valid_refresh",
            expiresInSeconds = 1L,
            issuedAtEpochMs = System.currentTimeMillis() - 120_000L
        )
        tokenStorage.user = UserAccount(id = "uid_1", email = "user@drivevue.app", displayName = "Tester")

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"access_token":"ya29.auto_refreshed","expires_in":3600,"token_type":"Bearer"}"""
            )
        )

        val vm = CompanionPairingViewModel(
            googleAuthManager = authManager,
            pairingClient = CompanionPairingClient(),
            secureTokenStorage = tokenStorage,
            pendingAuthStore = pendingStore,
            tokenRevocationManager = TokenRevocationManager(tokenStorage, OkHttpClient()),
            defaultOAuthClientId = "999-test.apps.googleusercontent.com"
        )

        val authState = withTimeout(5000) {
            vm.state.first { it is CompanionState.Authenticated }
        } as CompanionState.Authenticated

        assertEquals("ya29.auto_refreshed", authState.tokens.accessToken)
        assertEquals("1//valid_refresh", authState.tokens.refreshToken)
    }

    @Test
    fun `signOutAndRevoke clears tokens and transitions to NotAuthenticated`() = runBlocking {
        tokenStorage.tokens = AuthTokenBundle("ya29.active", "1//ref")
        tokenStorage.user = UserAccount("u1", "user@drivevue.app")

        val vm = CompanionPairingViewModel(
            googleAuthManager = authManager,
            pairingClient = CompanionPairingClient(),
            secureTokenStorage = tokenStorage,
            pendingAuthStore = pendingStore,
            tokenRevocationManager = TokenRevocationManager(tokenStorage, OkHttpClient()),
            defaultOAuthClientId = "999-test.apps.googleusercontent.com"
        )

        vm.signOutAndRevoke()
        val state = withTimeout(5000) {
            vm.state.first { it is CompanionState.NotAuthenticated }
        }

        assertTrue(state is CompanionState.NotAuthenticated)
        assertFalse(tokenStorage.hasValidTokens())
        assertNull(tokenStorage.getUser())
    }
}
