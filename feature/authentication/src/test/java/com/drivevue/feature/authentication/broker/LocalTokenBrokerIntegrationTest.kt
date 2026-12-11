package com.drivevue.feature.authentication.broker

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.crypto.CryptoUtils
import com.drivevue.feature.authentication.pairing.PairingSession
import com.drivevue.feature.authentication.pairing.ReplayProtectionManager
import com.drivevue.feature.authentication.testutil.FakeSecureTokenStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class LocalTokenBrokerIntegrationTest {

    private lateinit var testScope: CoroutineScope
    private lateinit var fakeStorage: FakeSecureTokenStorage
    private lateinit var replayManager: ReplayProtectionManager
    private lateinit var brokerServer: LocalTokenBrokerServer
    private lateinit var pairingClient: CompanionPairingClient

    @Before
    fun setup() {
        testScope = CoroutineScope(Dispatchers.IO)
        fakeStorage = FakeSecureTokenStorage()
        replayManager = ReplayProtectionManager()
        brokerServer = LocalTokenBrokerServer(fakeStorage, replayManager)
        pairingClient = CompanionPairingClient()
    }

    @After
    fun tearDown() {
        brokerServer.stop()
        testScope.cancel()
    }

    @Test
    fun `test end-to-end local token broker pairing flow`() = runBlocking {
        val listeningDeferred = CompletableDeferred<PairingSession>()
        val successDeferred = CompletableDeferred<UserAccount>()

        val initialSession = PairingSession(
            sessionId = UUID.randomUUID().toString(),
            sessionKeyBase64 = CryptoUtils.generateRandomBase64Key(32),
            ipAddress = "127.0.0.1",
            port = 0, // dynamically assign open port
            pin = "782914",
            nonce = CryptoUtils.generateNonce(16)
        )

        brokerServer.start(
            session = initialSession,
            scope = testScope
        ) { event ->
            when (event) {
                is LocalTokenBrokerServer.BrokerEvent.Listening -> {
                    listeningDeferred.complete(event.session)
                }
                is LocalTokenBrokerServer.BrokerEvent.PairingSuccess -> {
                    successDeferred.complete(event.user)
                }
                else -> {}
            }
        }

        // Wait for broker to bind to local port
        val activeSession = withTimeout(5000) { listeningDeferred.await() }
        assertTrue("Port should be assigned", activeSession.port > 0)

        // Companion initiates transmission
        val sampleTokens = AuthTokenBundle(
            accessToken = "ya29.sample_google_drive_access_token_xyz",
            refreshToken = "1//sample_google_drive_refresh_token_abc",
            tokenType = "Bearer",
            expiresInSeconds = 3600L,
            scope = "https://www.googleapis.com/auth/drive.readonly"
        )
        val sampleUser = UserAccount(
            id = "google_user_999",
            email = "cinemafan@gmail.com",
            displayName = "Cinema Fan",
            photoUrl = "https://example.com/avatar.png"
        )

        val transmitResult = pairingClient.transmitTokens(
            session = activeSession,
            tokens = sampleTokens,
            user = sampleUser
        )
        if (transmitResult !is NetworkResult.Success) {
            println("TRANSMIT FAILED: $transmitResult")
        }
        assertTrue("Transmission must succeed: $transmitResult", transmitResult is NetworkResult.Success)

        // Verify broker received pairing event
        val receivedUser = withTimeout(5000) { successDeferred.await() }
        assertEquals(sampleUser.email, receivedUser.email)
        assertEquals(sampleUser.displayName, receivedUser.displayName)

        // Verify tokens stored into secure storage
        val storedTokens = fakeStorage.getTokens()
        assertNotNull(storedTokens)
        assertEquals(sampleTokens.accessToken, storedTokens?.accessToken)
        assertEquals(sampleTokens.refreshToken, storedTokens?.refreshToken)

        val storedUser = fakeStorage.getUser()
        assertNotNull(storedUser)
        assertEquals(sampleUser.id, storedUser?.id)
        assertEquals(sampleUser.email, storedUser?.email)
    }

    @Test
    fun `test replay attack with duplicate nonce is rejected`() = runBlocking {
        val listeningDeferred = CompletableDeferred<PairingSession>()
        val initialSession = PairingSession(
            sessionId = UUID.randomUUID().toString(),
            sessionKeyBase64 = CryptoUtils.generateRandomBase64Key(32),
            ipAddress = "127.0.0.1",
            port = 0,
            pin = "123456",
            nonce = CryptoUtils.generateNonce(16)
        )

        brokerServer.start(session = initialSession, scope = testScope) { event ->
            if (event is LocalTokenBrokerServer.BrokerEvent.Listening) {
                listeningDeferred.complete(event.session)
            }
        }

        val activeSession = withTimeout(5000) { listeningDeferred.await() }

        val sampleTokens = AuthTokenBundle("token_1", "refresh_1")
        val sampleUser = UserAccount("id_1", "user1@gmail.com")

        // First transmission succeeds
        val result1 = pairingClient.transmitTokens(activeSession, sampleTokens, sampleUser)
        assertTrue(result1 is NetworkResult.Success)

        // Immediate second transmission with same session and nonce must be rejected
        val result2 = pairingClient.transmitTokens(activeSession, sampleTokens, sampleUser)
        assertTrue("Replay attempt must fail", result2 !is NetworkResult.Success)
    }
}

