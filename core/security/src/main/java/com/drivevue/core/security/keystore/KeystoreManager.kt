package com.drivevue.core.security.keystore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

interface KeystoreManager {
    fun getOrCreateMasterKey(alias: String = DEFAULT_KEY_ALIAS): SecretKey
    fun deleteKey(alias: String = DEFAULT_KEY_ALIAS)

    companion object {
        const val DEFAULT_KEY_ALIAS = "drivevue_master_key"
    }
}

/**
 * Production Android Keystore manager for hardware-backed or TEE master key generation.
 */
class AndroidKeystoreManager : KeystoreManager {
    private val keyStore: KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
        load(null)
    }

    override fun getOrCreateMasterKey(alias: String): SecretKey {
        if (keyStore.containsAlias(alias)) {
            val entry = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
            if (entry != null) {
                return entry.secretKey
            }
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )

        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun deleteKey(alias: String) {
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    }
}

/**
 * Memory-backed Keystore for JVM unit tests where AndroidKeyStore provider is not available.
 */
class InMemoryKeystoreManager : KeystoreManager {
    private val keys = mutableMapOf<String, SecretKey>()

    override fun getOrCreateMasterKey(alias: String): SecretKey {
        return keys.getOrPut(alias) {
            val keyGen = KeyGenerator.getInstance("AES")
            keyGen.init(256)
            keyGen.generateKey()
        }
    }

    override fun deleteKey(alias: String) {
        keys.remove(alias)
    }
}

