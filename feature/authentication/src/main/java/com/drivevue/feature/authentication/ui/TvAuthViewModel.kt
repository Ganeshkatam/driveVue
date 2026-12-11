package com.drivevue.feature.authentication.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.network.util.NetworkUtils
import com.drivevue.core.security.crypto.CryptoUtils
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.broker.LocalTokenBrokerServer
import com.drivevue.feature.authentication.broker.TokenRevocationManager
import com.drivevue.feature.authentication.pairing.PairingSession
import com.drivevue.feature.authentication.qr.QrCodeGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface TvAuthState {
    object Initial : TvAuthState
    data class PairingReady(
        val session: PairingSession,
        val qrBitmap: Bitmap,
        val pin: String,
        val ipAddress: String,
        val port: Int
    ) : TvAuthState
    data class PairingSuccess(val user: UserAccount) : TvAuthState
    data class Authenticated(val user: UserAccount) : TvAuthState
    data class Error(val message: String) : TvAuthState
}

class TvAuthViewModel(
    private val secureTokenStorage: SecureTokenStorage,
    private val tokenBrokerServer: LocalTokenBrokerServer,
    private val tokenRevocationManager: TokenRevocationManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<TvAuthState>(TvAuthState.Initial)
    val uiState: StateFlow<TvAuthState> = _uiState.asStateFlow()

    init {
        checkExistingAuth()
    }

    fun checkExistingAuth() {
        viewModelScope.launch {
            val user = secureTokenStorage.getUser()
            val tokens = secureTokenStorage.getTokens()
            if (user != null && tokens != null && !tokens.isExpired()) {
                _uiState.value = TvAuthState.Authenticated(user)
            } else {
                startPairingSession()
            }
        }
    }

    fun startPairingSession() {
        viewModelScope.launch {
            tokenBrokerServer.stop()

            val sessionId = UUID.randomUUID().toString()
            val sessionKeyBase64 = CryptoUtils.generateRandomBase64Key(32)
            val nonce = CryptoUtils.generateNonce(16)
            val pin = CryptoUtils.generatePairingPin(6)
            val localIp = NetworkUtils.getLocalIpAddress()

            val initialSession = PairingSession(
                sessionId = sessionId,
                sessionKeyBase64 = sessionKeyBase64,
                ipAddress = localIp,
                port = 0, // dynamic port
                pin = pin,
                nonce = nonce
            )

            tokenBrokerServer.start(
                session = initialSession,
                scope = viewModelScope
            ) { event ->
                when (event) {
                    is LocalTokenBrokerServer.BrokerEvent.Listening -> {
                        val sessionWithPort = event.session
                        val qrUri = sessionWithPort.toPairingUri()
                        val bitmap = QrCodeGenerator.generateQrBitmap(
                            content = qrUri,
                            widthPx = 512,
                            heightPx = 512
                        )
                        _uiState.value = TvAuthState.PairingReady(
                            session = sessionWithPort,
                            qrBitmap = bitmap,
                            pin = pin,
                            ipAddress = localIp,
                            port = event.port
                        )
                    }
                    is LocalTokenBrokerServer.BrokerEvent.PairingSuccess -> {
                        _uiState.value = TvAuthState.PairingSuccess(event.user)
                    }
                    is LocalTokenBrokerServer.BrokerEvent.Error -> {
                        _uiState.value = TvAuthState.Error(event.message)
                    }
                    is LocalTokenBrokerServer.BrokerEvent.Stopped -> {
                        // Handled when broker finishes
                    }
                }
            }
        }
    }

    fun refreshCode() {
        startPairingSession()
    }

    fun disconnect() {
        viewModelScope.launch {
            tokenBrokerServer.stop()
            tokenRevocationManager.disconnectAndRevoke()
            startPairingSession()
        }
    }

    override fun onCleared() {
        super.onCleared()
        tokenBrokerServer.stop()
    }
}

