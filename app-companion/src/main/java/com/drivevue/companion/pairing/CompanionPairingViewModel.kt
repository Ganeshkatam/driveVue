package com.drivevue.companion.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.companion.auth.GoogleAuthManager
import com.drivevue.companion.auth.InMemoryPendingAuthStore
import com.drivevue.companion.auth.PendingAuthStore
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.CompanionPairingClient
import com.drivevue.feature.authentication.broker.TokenRevocationManager
import com.drivevue.feature.authentication.pairing.PairingSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CompanionState {
    data class NotAuthenticated(val error: String? = null) : CompanionState
    data class Authenticated(val user: UserAccount, val tokens: AuthTokenBundle) : CompanionState
    data class PairingInProgress(val statusMessage: String) : CompanionState
    data class PairingSuccess(val tvIp: String, val user: UserAccount) : CompanionState
    data class Error(val message: String) : CompanionState
}

class CompanionPairingViewModel(
    private val googleAuthManager: GoogleAuthManager,
    private val pairingClient: CompanionPairingClient,
    private val secureTokenStorage: SecureTokenStorage,
    private val pendingAuthStore: PendingAuthStore = InMemoryPendingAuthStore(),
    private val tokenRevocationManager: TokenRevocationManager = TokenRevocationManager(secureTokenStorage),
    private val defaultOAuthClientId: String = ""
) : ViewModel() {

    private val _state = MutableStateFlow<CompanionState>(CompanionState.NotAuthenticated())
    val state: StateFlow<CompanionState> = _state.asStateFlow()

    private var activeClientId: String = defaultOAuthClientId.trim()

    init {
        checkStoredAuth()
    }

    private fun checkStoredAuth() {
        viewModelScope.launch {
            val user = secureTokenStorage.getUser()
            val tokens = secureTokenStorage.getTokens()
            if (user == null || tokens == null) {
                _state.value = CompanionState.NotAuthenticated()
                return@launch
            }

            if (!tokens.isExpired()) {
                _state.value = CompanionState.Authenticated(user, tokens)
                return@launch
            }

            val refreshToken = tokens.refreshToken
            if (!refreshToken.isNullOrBlank() && activeClientId.isNotBlank()) {
                _state.value = CompanionState.PairingInProgress("Refreshing Google Drive session...")
                when (val refreshed = googleAuthManager.refreshAccessToken(activeClientId, refreshToken)) {
                    is NetworkResult.Success -> {
                        secureTokenStorage.saveTokens(refreshed.data, user)
                        _state.value = CompanionState.Authenticated(user, refreshed.data)
                    }
                    else -> {
                        _state.value = CompanionState.NotAuthenticated("Session expired. Please sign in with Google again.")
                    }
                }
            } else {
                _state.value = CompanionState.NotAuthenticated("Session expired. Please sign in with Google again.")
            }
        }
    }

    /**
     * Prepares a PKCE authorization request for Google OAuth 2.0.
     * Returns the [GoogleAuthManager.PendingAuthRequest] to launch in Chrome Custom Tabs,
     * or `null` if configuration is missing.
     */
    fun startGoogleOAuth(clientIdInput: String = activeClientId): GoogleAuthManager.PendingAuthRequest? {
        val cleanClientId = clientIdInput.trim()
        if (cleanClientId.isEmpty()) {
            _state.value = CompanionState.Error(
                "Google OAuth Client ID is required. Configure GOOGLE_OAUTH_CLIENT_ID in local.properties or enter an Android OAuth Client ID."
            )
            return null
        }

        activeClientId = cleanClientId
        val pending = googleAuthManager.createAuthorizationRequest(cleanClientId)
        pendingAuthStore.save(pending)
        _state.value = CompanionState.PairingInProgress("Waiting for Google sign-in confirmation...")
        return pending
    }

    /**
     * Completes the OAuth 2.0 redirect callback by verifying state, exchanging the authorization code
     * with PKCE, fetching the Google user profile, and saving encrypted credentials.
     */
    fun handleOAuthRedirect(callbackUriString: String) {
        val pending = pendingAuthStore.get()
        if (pending == null) {
            _state.value = CompanionState.Error("No active Google OAuth sign-in session found. Please retry.")
            return
        }
        pendingAuthStore.clear()

        viewModelScope.launch {
            _state.value = CompanionState.PairingInProgress("Completing Google Drive authorization...")
            when (val result = googleAuthManager.handleCallbackAndExchange(callbackUriString, pending)) {
                is NetworkResult.Success -> {
                    val (tokens, user) = result.data
                    secureTokenStorage.saveTokens(tokens, user)
                    _state.value = CompanionState.Authenticated(user, tokens)
                }
                is NetworkResult.Error -> {
                    _state.value = CompanionState.Error(result.message)
                }
                is NetworkResult.Failure -> {
                    _state.value = CompanionState.Error(result.throwable.message ?: "Google OAuth failed")
                }
            }
        }
    }

    fun onBrowserLaunchFailed(reason: String) {
        pendingAuthStore.clear()
        _state.value = CompanionState.Error(reason)
    }

    fun signOutAndRevoke() {
        viewModelScope.launch {
            pendingAuthStore.clear()
            tokenRevocationManager.disconnectAndRevoke()
            _state.value = CompanionState.NotAuthenticated()
        }
    }

    fun pairWithQrContent(qrUriString: String) {
        val session = PairingSession.fromUri(qrUriString)
        if (session == null) {
            _state.value = CompanionState.Error("Invalid QR code format. Please ensure you scan the DriveVue TV QR code.")
            return
        }

        pairWithSession(session)
    }

    fun pairWithManualInput(
        ipAddress: String,
        port: Int,
        pin: String,
        sessionKeyBase64: String,
        sessionId: String,
        nonce: String
    ) {
        val session = PairingSession(
            sessionId = sessionId,
            sessionKeyBase64 = sessionKeyBase64,
            ipAddress = ipAddress,
            port = port,
            pin = pin,
            nonce = nonce
        )
        pairWithSession(session)
    }

    private fun pairWithSession(session: PairingSession) {
        viewModelScope.launch {
            val currentState = _state.value
            val (user, rawTokens) = if (currentState is CompanionState.Authenticated) {
                Pair(currentState.user, currentState.tokens)
            } else {
                val storedUser = secureTokenStorage.getUser()
                val storedTokens = secureTokenStorage.getTokens()
                if (storedUser != null && storedTokens != null) {
                    Pair(storedUser, storedTokens)
                } else {
                    _state.value = CompanionState.Error("Please connect your Google Account first.")
                    return@launch
                }
            }

            // Ensure fresh access token before transmitting to TV
            var tokensToSend = rawTokens
            if (tokensToSend.isExpired()) {
                val refreshToken = tokensToSend.refreshToken
                if (!refreshToken.isNullOrBlank() && activeClientId.isNotBlank()) {
                    _state.value = CompanionState.PairingInProgress("Refreshing expired token before pairing...")
                    when (val refreshed = googleAuthManager.refreshAccessToken(activeClientId, refreshToken)) {
                        is NetworkResult.Success -> {
                            tokensToSend = refreshed.data
                            secureTokenStorage.saveTokens(tokensToSend, user)
                        }
                        else -> {
                            _state.value = CompanionState.Error("Google authorization expired. Please sign in again.")
                            return@launch
                        }
                    }
                } else {
                    _state.value = CompanionState.Error("Google authorization expired. Please sign in again.")
                    return@launch
                }
            }

            _state.value = CompanionState.PairingInProgress("Encrypting tokens and pairing with TV at ${session.ipAddress}:${session.port}...")

            val result = pairingClient.transmitTokens(
                session = session,
                tokens = tokensToSend,
                user = user
            )

            when (result) {
                is NetworkResult.Success -> {
                    _state.value = CompanionState.PairingSuccess(session.ipAddress, user)
                }
                is NetworkResult.Error -> {
                    _state.value = CompanionState.Error(result.message)
                }
                is NetworkResult.Failure -> {
                    _state.value = CompanionState.Error("Connection to TV failed: ${result.throwable.message}")
                }
            }
        }
    }

    fun resetState() {
        checkStoredAuth()
    }
}
