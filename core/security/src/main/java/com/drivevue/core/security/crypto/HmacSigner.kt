package com.drivevue.core.security.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object HmacSigner {
    private const val HMAC_ALGORITHM = "HmacSHA256"

    fun sign(data: ByteArray, secretKeyBytes: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        val keySpec = SecretKeySpec(secretKeyBytes, HMAC_ALGORITHM)
        mac.init(keySpec)
        return mac.doFinal(data)
    }

    fun signToBase64(data: ByteArray, secretKeyBytes: ByteArray): String {
        val signature = sign(data, secretKeyBytes)
        return SafeBase64.encode(signature, urlSafe = true)
    }

    fun verify(data: ByteArray, expectedSignature: ByteArray, secretKeyBytes: ByteArray): Boolean {
        val actualSignature = sign(data, secretKeyBytes)
        return MessageDigest.isEqual(actualSignature, expectedSignature)
    }

    fun verifyBase64(data: ByteArray, base64Signature: String, secretKeyBytes: ByteArray): Boolean {
        return try {
            val expected = SafeBase64.decode(base64Signature)
            verify(data, expected, secretKeyBytes)
        } catch (e: Exception) {
            false
        }
    }
}

object CryptoUtils {
    private val secureRandom = SecureRandom()
    private const val ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val PIN_CHARS = "0123456789"

    fun generateRandomBytes(length: Int = 32): ByteArray {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    fun generateRandomBase64Key(length: Int = 32): String {
        val bytes = generateRandomBytes(length)
        return SafeBase64.encode(bytes, urlSafe = true)
    }

    fun generateNonce(length: Int = 16): String {
        val sb = StringBuilder(length)
        for (i in 0 until length) {
            sb.append(ALPHANUMERIC[secureRandom.nextInt(ALPHANUMERIC.length)])
        }
        return sb.toString()
    }

    fun generatePairingPin(length: Int = 6): String {
        val sb = StringBuilder(length)
        for (i in 0 until length) {
            sb.append(PIN_CHARS[secureRandom.nextInt(PIN_CHARS.length)])
        }
        return sb.toString()
    }
}
