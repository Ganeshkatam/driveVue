package com.drivevue.core.security.storage

import android.content.Context
import android.content.SharedPreferences
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.crypto.AesGcmCipher
import com.drivevue.core.security.keystore.KeystoreManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

interface SecureTokenStorage {
    suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount)
    suspend fun getTokens(): AuthTokenBundle?
    suspend fun getUser(): UserAccount?
    suspend fun clearAll()
    fun hasValidTokens(): Boolean
}

class EncryptedTokenStorage(
    private val context: Context,
    private val keystoreManager: KeystoreManager,
    private val prefsName: String = "drivevue_secure_prefs"
) : SecureTokenStorage {

    private val mutex = Mutex()
    private val sharedPreferences: SharedPreferences by lazy {
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }

    @Volatile
    private var cachedTokens: AuthTokenBundle? = null
    @Volatile
    private var cachedUser: UserAccount? = null

    override suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount) {
        mutex.withLock {
            val masterKey = keystoreManager.getOrCreateMasterKey()

            val tokenJson = JSONObject().apply {
                put("accessToken", tokens.accessToken)
                put("refreshToken", tokens.refreshToken ?: "")
                put("tokenType", tokens.tokenType)
                put("expiresInSeconds", tokens.expiresInSeconds)
                put("issuedAtEpochMs", tokens.issuedAtEpochMs)
                put("scope", tokens.scope)
            }.toString()

            val userJson = JSONObject().apply {
                put("id", user.id)
                put("email", user.email)
                put("displayName", user.displayName)
                put("photoUrl", user.photoUrl ?: "")
            }.toString()

            val encryptedTokens = AesGcmCipher.encryptString(tokenJson, masterKey).toCombinedBase64()
            val encryptedUser = AesGcmCipher.encryptString(userJson, masterKey).toCombinedBase64()

            sharedPreferences.edit()
                .putString(KEY_ENCRYPTED_TOKENS, encryptedTokens)
                .putString(KEY_ENCRYPTED_USER, encryptedUser)
                .putLong(KEY_SAVED_AT, System.currentTimeMillis())
                .apply()

            cachedTokens = tokens
            cachedUser = user
        }
    }

    override suspend fun getTokens(): AuthTokenBundle? {
        mutex.withLock {
            cachedTokens?.let { return it }

            val encrypted = sharedPreferences.getString(KEY_ENCRYPTED_TOKENS, null) ?: return null
            return try {
                val masterKey = keystoreManager.getOrCreateMasterKey()
                val payload = AesGcmCipher.EncryptedData.fromCombinedBase64(encrypted)
                val decryptedJson = AesGcmCipher.decryptString(payload, masterKey)
                val json = JSONObject(decryptedJson)
                val bundle = AuthTokenBundle(
                    accessToken = json.getString("accessToken"),
                    refreshToken = json.optString("refreshToken").takeIf { it.isNotBlank() },
                    tokenType = json.optString("tokenType", "Bearer"),
                    expiresInSeconds = json.optLong("expiresInSeconds", 3600L),
                    issuedAtEpochMs = json.optLong("issuedAtEpochMs", System.currentTimeMillis()),
                    scope = json.optString("scope", "https://www.googleapis.com/auth/drive.readonly")
                )
                cachedTokens = bundle
                bundle
            } catch (e: Exception) {
                null
            }
        }
    }

    override suspend fun getUser(): UserAccount? {
        mutex.withLock {
            cachedUser?.let { return it }

            val encrypted = sharedPreferences.getString(KEY_ENCRYPTED_USER, null) ?: return null
            return try {
                val masterKey = keystoreManager.getOrCreateMasterKey()
                val payload = AesGcmCipher.EncryptedData.fromCombinedBase64(encrypted)
                val decryptedJson = AesGcmCipher.decryptString(payload, masterKey)
                val json = JSONObject(decryptedJson)
                val user = UserAccount(
                    id = json.getString("id"),
                    email = json.getString("email"),
                    displayName = json.optString("displayName", ""),
                    photoUrl = json.optString("photoUrl").takeIf { it.isNotBlank() }
                )
                cachedUser = user
                user
            } catch (e: Exception) {
                null
            }
        }
    }

    override suspend fun clearAll() {
        mutex.withLock {
            sharedPreferences.edit().clear().apply()
            cachedTokens = null
            cachedUser = null
            keystoreManager.deleteKey()
        }
    }

    override fun hasValidTokens(): Boolean {
        val encrypted = sharedPreferences.getString(KEY_ENCRYPTED_TOKENS, null)
        return !encrypted.isNullOrBlank()
    }

    companion object {
        private const val KEY_ENCRYPTED_TOKENS = "enc_tokens"
        private const val KEY_ENCRYPTED_USER = "enc_user"
        private const val KEY_SAVED_AT = "saved_at"
    }
}

