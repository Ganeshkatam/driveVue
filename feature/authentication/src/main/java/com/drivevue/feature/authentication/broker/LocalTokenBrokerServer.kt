package com.drivevue.feature.authentication.broker

import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.crypto.AesGcmCipher
import com.drivevue.core.security.crypto.HmacSigner
import com.drivevue.core.security.crypto.SafeBase64
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.authentication.pairing.PairingSession
import com.drivevue.feature.authentication.pairing.ReplayProtectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

class LocalTokenBrokerServer(
    private val secureTokenStorage: SecureTokenStorage,
    private val replayProtectionManager: ReplayProtectionManager = ReplayProtectionManager()
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val isRunning = AtomicBoolean(false)

    sealed interface BrokerEvent {
        data class Listening(val port: Int, val session: PairingSession) : BrokerEvent
        data class PairingSuccess(val user: UserAccount) : BrokerEvent
        data class Error(val message: String) : BrokerEvent
        object Stopped : BrokerEvent
    }

    fun start(
        session: PairingSession,
        scope: CoroutineScope,
        onEvent: (BrokerEvent) -> Unit
    ): Int {
        stop()

        val socket = ServerSocket(session.port)
        serverSocket = socket
        val actualPort = socket.localPort
        isRunning.set(true)

        val updatedSession = if (session.port == 0) {
            session.copy(port = actualPort)
        } else {
            session
        }

        onEvent(BrokerEvent.Listening(actualPort, updatedSession))

        serverJob = scope.launch(Dispatchers.IO) {
            try {
                while (isActive && isRunning.get()) {
                    val clientSocket = try {
                        socket.accept()
                    } catch (e: Exception) {
                        break
                    }
                    launch {
                        handleClient(clientSocket, updatedSession, onEvent)
                    }
                }
            } catch (e: Exception) {
                if (isRunning.get()) {
                    onEvent(BrokerEvent.Error("Server loop error: ${e.message}"))
                }
            } finally {
                stop()
                onEvent(BrokerEvent.Stopped)
            }
        }

        return actualPort
    }

    private suspend fun handleClient(
        client: Socket,
        session: PairingSession,
        onEvent: (BrokerEvent) -> Unit
    ) = withContext(Dispatchers.IO) {
        client.use { socket ->
            socket.soTimeout = 10000 // 10 second socket read timeout
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val output = socket.getOutputStream()

            val requestLine = reader.readLine() ?: return@withContext
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendResponse(output, 400, "Bad Request", """{"error": "Invalid HTTP request"}""")
                return@withContext
            }

            val method = parts[0]
            val path = parts[1]

            // Read headers
            var contentLength = 0
            var line: String? = reader.readLine()
            while (!line.isNullOrBlank()) {
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substring(15).trim().toIntOrNull() ?: 0
                }
                line = reader.readLine()
            }

            if (method == "GET" && path == "/api/status") {
                val statusJson = JSONObject().apply {
                    put("status", "waiting")
                    put("sessionId", session.sessionId)
                    put("isExpired", session.isExpired())
                }.toString()
                sendResponse(output, 200, "OK", statusJson)
                return@withContext
            }

            if (method == "POST" && path == "/api/pair") {
                val bodyChars = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val read = reader.read(bodyChars, readTotal, contentLength - readTotal)
                    if (read == -1) break
                    readTotal += read
                }
                val body = String(bodyChars, 0, readTotal)

                processPairingPayload(body, session, output, onEvent)
                return@withContext
            }

            sendResponse(output, 404, "Not Found", """{"error": "Route not found"}""")
        }
    }

    private suspend fun processPairingPayload(
        body: String,
        session: PairingSession,
        output: OutputStream,
        onEvent: (BrokerEvent) -> Unit
    ) {
        try {
            val json = JSONObject(body)
            val reqSessionId = json.getString("sessionId")
            val reqNonce = json.getString("nonce")
            val reqTimestamp = json.getLong("timestamp")
            val encryptedPayloadBase64 = json.getString("encryptedPayload")
            val hmacSignature = json.getString("hmac")

            // 1. Validate Session ID
            if (reqSessionId != session.sessionId) {
                sendResponse(output, 401, "Unauthorized", """{"error": "Session mismatch"}""")
                return
            }

            // 2. Validate Replay and Timestamp
            val isValidNonce = replayProtectionManager.validateAndConsume(
                nonce = reqNonce,
                timestampEpochMs = reqTimestamp,
                sessionExpiryEpochMs = session.expiresAtEpochMs
            )
            if (!isValidNonce) {
                sendResponse(output, 403, "Forbidden", """{"error": "Replay detected or session expired"}""")
                return
            }

            // 3. Verify HMAC signature over (encryptedPayload + reqNonce + reqTimestamp)
            val sessionKeyBytes = SafeBase64.decode(session.sessionKeyBase64)
            val signedData = (encryptedPayloadBase64 + reqNonce + reqTimestamp).toByteArray(Charsets.UTF_8)
            val hmacValid = HmacSigner.verifyBase64(signedData, hmacSignature, sessionKeyBytes)
            if (!hmacValid) {
                sendResponse(output, 401, "Unauthorized", """{"error": "Invalid HMAC signature"}""")
                return
            }

            // 4. Decrypt Payload
            val secretKey = AesGcmCipher.createKeyFromBytes(sessionKeyBytes)
            val encryptedData = AesGcmCipher.EncryptedData.fromCombinedBase64(encryptedPayloadBase64)
            val decryptedJsonString = AesGcmCipher.decryptString(
                encryptedData = encryptedData,
                secretKey = secretKey,
                aad = session.sessionId.toByteArray(Charsets.UTF_8)
            )

            // 5. Parse token and user data
            val payloadJson = JSONObject(decryptedJsonString)
            val tokens = AuthTokenBundle(
                accessToken = payloadJson.getString("accessToken"),
                refreshToken = payloadJson.optString("refreshToken").takeIf { it.isNotBlank() },
                tokenType = payloadJson.optString("tokenType", "Bearer"),
                expiresInSeconds = payloadJson.optLong("expiresInSeconds", 3600L),
                issuedAtEpochMs = payloadJson.optLong("issuedAtEpochMs", System.currentTimeMillis()),
                scope = payloadJson.optString("scope", "https://www.googleapis.com/auth/drive.readonly")
            )

            val userObj = payloadJson.getJSONObject("user")
            val user = UserAccount(
                id = userObj.getString("id"),
                email = userObj.getString("email"),
                displayName = userObj.optString("displayName", ""),
                photoUrl = userObj.optString("photoUrl").takeIf { it.isNotBlank() }
            )

            // 6. Save encrypted tokens securely in Keystore storage
            secureTokenStorage.saveTokens(tokens, user)

            // 7. Acknowledge success
            val responseJson = JSONObject().apply {
                put("status", "ok")
                put("message", "Paired successfully")
                put("userEmail", user.email)
            }.toString()
            sendResponse(output, 200, "OK", responseJson)

            // 8. Notify UI
            onEvent(BrokerEvent.PairingSuccess(user))
        } catch (e: Exception) {
            sendResponse(output, 500, "Internal Server Error", """{"error": "${e.message}"}""")
        }
    }

    private fun sendResponse(output: OutputStream, statusCode: Int, statusText: String, body: String) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $statusCode $statusText\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    fun stop() {
        isRunning.set(false)
        try {
            serverSocket?.close()
        } catch (ignored: Exception) {}
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }
}

