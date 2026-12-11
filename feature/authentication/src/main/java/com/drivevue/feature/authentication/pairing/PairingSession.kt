package com.drivevue.feature.authentication.pairing

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Ephemeral pairing session established by the TV.
 */
data class PairingSession(
    val sessionId: String,
    val sessionKeyBase64: String,
    val ipAddress: String,
    val port: Int,
    val pin: String,
    val nonce: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val expiresAtEpochMs: Long = System.currentTimeMillis() + DEFAULT_TTL_MS
) {
    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return nowEpochMs > expiresAtEpochMs
    }

    /**
     * Serializes this pairing session into a QR code URI:
     * drivevue://pair?sid=...&key=...&ip=...&port=...&pin=...&nonce=...&exp=...
     */
    fun toPairingUri(): String {
        val encodedKey = URLEncoder.encode(sessionKeyBase64, "UTF-8")
        return "drivevue://pair?sid=$sessionId&key=$encodedKey&ip=$ipAddress&port=$port&pin=$pin&nonce=$nonce&exp=$expiresAtEpochMs"
    }

    companion object {
        const val DEFAULT_TTL_MS = 5 * 60 * 1000L // 5 minutes

        /**
         * Parses a drivevue://pair URI into a PairingSession object.
         */
        fun fromUri(uriString: String): PairingSession? {
            return try {
                val uri = URI(uriString)
                if (uri.scheme != "drivevue" || uri.host != "pair") return null

                val queryParams = mutableMapOf<String, String>()
                val query = uri.rawQuery ?: return null
                for (pair in query.split("&")) {
                    val idx = pair.indexOf("=")
                    if (idx > 0) {
                        val key = pair.substring(0, idx)
                        val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        queryParams[key] = value
                    }
                }

                PairingSession(
                    sessionId = queryParams["sid"] ?: return null,
                    sessionKeyBase64 = queryParams["key"] ?: return null,
                    ipAddress = queryParams["ip"] ?: return null,
                    port = queryParams["port"]?.toIntOrNull() ?: return null,
                    pin = queryParams["pin"] ?: return null,
                    nonce = queryParams["nonce"] ?: return null,
                    expiresAtEpochMs = queryParams["exp"]?.toLongOrNull() ?: return null
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

