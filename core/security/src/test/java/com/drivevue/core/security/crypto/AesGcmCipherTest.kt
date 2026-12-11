package com.drivevue.core.security.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class AesGcmCipherTest {

    @Test
    fun `test encrypt and decrypt roundtrip matches original text`() {
        val rawKey = CryptoUtils.generateRandomBytes(32)
        val secretKey = AesGcmCipher.createKeyFromBytes(rawKey)

        val plaintext = "DriveVue-Super-Secret-Token-12345"
        val encrypted = AesGcmCipher.encryptString(plaintext, secretKey)

        val decrypted = AesGcmCipher.decryptString(encrypted, secretKey)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun `test combined base64 packing and unpacking works`() {
        val rawKey = CryptoUtils.generateRandomBytes(32)
        val secretKey = AesGcmCipher.createKeyFromBytes(rawKey)

        val plaintext = "OAuth-Refresh-Token-ABCXYZ"
        val encrypted = AesGcmCipher.encryptString(plaintext, secretKey)
        val base64Payload = encrypted.toCombinedBase64()

        val parsedPayload = AesGcmCipher.EncryptedData.fromCombinedBase64(base64Payload)
        assertEquals(encrypted, parsedPayload)

        val decrypted = AesGcmCipher.decryptString(parsedPayload, secretKey)
        assertEquals(plaintext, decrypted)
    }

    @Test(expected = AEADBadTagException::class)
    fun `test tampering with ciphertext throws authentication error`() {
        val rawKey = CryptoUtils.generateRandomBytes(32)
        val secretKey = AesGcmCipher.createKeyFromBytes(rawKey)

        val plaintext = "Sensitive Data"
        val encrypted = AesGcmCipher.encryptString(plaintext, secretKey)

        // Tamper with the last byte of ciphertext (which affects the authentication tag)
        val tamperedCiphertext = encrypted.ciphertext.copyOf()
        tamperedCiphertext[tamperedCiphertext.size - 1] = (tamperedCiphertext[tamperedCiphertext.size - 1] + 1).toByte()

        val tamperedData = AesGcmCipher.EncryptedData(encrypted.iv, tamperedCiphertext)
        AesGcmCipher.decryptString(tamperedData, secretKey)
    }

    @Test
    fun `test AAD binding ensures ciphertext cannot be decrypted with mismatched AAD`() {
        val rawKey = CryptoUtils.generateRandomBytes(32)
        val secretKey = AesGcmCipher.createKeyFromBytes(rawKey)

        val plaintext = "Sensitive with AAD"
        val correctAad = "session-1234".toByteArray()
        val wrongAad = "session-5678".toByteArray()

        val encrypted = AesGcmCipher.encryptString(plaintext, secretKey, aad = correctAad)

        // Correct AAD succeeds
        val decrypted = AesGcmCipher.decryptString(encrypted, secretKey, aad = correctAad)
        assertEquals(plaintext, decrypted)

        // Wrong AAD fails with bad tag exception
        var threw = false
        try {
            AesGcmCipher.decryptString(encrypted, secretKey, aad = wrongAad)
        } catch (e: Exception) {
            threw = true
        }
        assertTrue("Decryption with wrong AAD must fail", threw)
    }

    @Test
    fun `test hmac signing and verification`() {
        val key = CryptoUtils.generateRandomBytes(32)
        val message = "Hello DriveVue Pairing".toByteArray()

        val signature = HmacSigner.signToBase64(message, key)
        assertTrue(HmacSigner.verifyBase64(message, signature, key))

        val tamperedMessage = "Hello DriveVue Pairing!".toByteArray()
        assertFalse(HmacSigner.verifyBase64(tamperedMessage, signature, key))
    }

    @Test
    fun `test safe base64 encoding and decoding`() {
        val sample = "Testing Base64 encoding with symbols !@#$%^&*()_+{}[]|:<>?"
        val encoded = SafeBase64.encode(sample.toByteArray(), urlSafe = true)
        val decoded = String(SafeBase64.decode(encoded))
        assertEquals(sample, decoded)
    }
}

