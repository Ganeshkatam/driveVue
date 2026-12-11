package com.drivevue.core.security.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Standard AES-256-GCM cipher utility for encrypting sensitive data in transit and at rest.
 * Uses 12-byte IV and 128-bit authentication tag.
 */
object AesGcmCipher {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val AES_KEY_ALGORITHM = "AES"

    private val secureRandom = SecureRandom()

    data class EncryptedData(
        val iv: ByteArray,
        val ciphertext: ByteArray
    ) {
        /**
         * Packs IV + Ciphertext into a single URL-safe Base64 string for transmission.
         */
        fun toCombinedBase64(): String {
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
            return SafeBase64.encode(combined, urlSafe = true)
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as EncryptedData
            if (!iv.contentEquals(other.iv)) return false
            return ciphertext.contentEquals(other.ciphertext)
        }

        override fun hashCode(): Int {
            var result = iv.contentHashCode()
            result = 31 * result + ciphertext.contentHashCode()
            return result
        }

        companion object {
            fun fromCombinedBase64(base64String: String): EncryptedData {
                val combined = SafeBase64.decode(base64String)
                require(combined.size > GCM_IV_LENGTH_BYTES) { "Invalid payload size: too short for IV" }
                val iv = ByteArray(GCM_IV_LENGTH_BYTES)
                val ciphertext = ByteArray(combined.size - GCM_IV_LENGTH_BYTES)
                System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH_BYTES)
                System.arraycopy(combined, GCM_IV_LENGTH_BYTES, ciphertext, 0, ciphertext.size)
                return EncryptedData(iv, ciphertext)
            }
        }
    }

    fun generateIv(): ByteArray {
        val iv = ByteArray(GCM_IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        return iv
    }

    fun encrypt(
        plaintext: ByteArray,
        secretKey: SecretKey,
        aad: ByteArray? = null,
        iv: ByteArray = generateIv()
    ): EncryptedData {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec)
        if (aad != null && aad.isNotEmpty()) {
            cipher.updateAAD(aad)
        }
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedData(iv = iv, ciphertext = ciphertext)
    }

    fun decrypt(
        encryptedData: EncryptedData,
        secretKey: SecretKey,
        aad: ByteArray? = null
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, encryptedData.iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        if (aad != null && aad.isNotEmpty()) {
            cipher.updateAAD(aad)
        }
        return cipher.doFinal(encryptedData.ciphertext)
    }

    fun encryptString(
        plainText: String,
        secretKey: SecretKey,
        aad: ByteArray? = null
    ): EncryptedData {
        return encrypt(plainText.toByteArray(Charsets.UTF_8), secretKey, aad)
    }

    fun decryptString(
        encryptedData: EncryptedData,
        secretKey: SecretKey,
        aad: ByteArray? = null
    ): String {
        val decryptedBytes = decrypt(encryptedData, secretKey, aad)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    fun createKeyFromBytes(rawKeyBytes: ByteArray): SecretKey {
        require(rawKeyBytes.size == 32) { "AES-256 key must be exactly 32 bytes (256 bits)" }
        return SecretKeySpec(rawKeyBytes, AES_KEY_ALGORITHM)
    }
}
