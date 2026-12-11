package com.drivevue.companion.auth

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

/**
 * Persists the ephemeral PKCE [GoogleAuthManager.PendingAuthRequest] across Custom Tabs redirects
 * in case Android recreates the companion Activity while the user signs in.
 */
interface PendingAuthStore {
    fun save(request: GoogleAuthManager.PendingAuthRequest)
    fun get(): GoogleAuthManager.PendingAuthRequest?
    fun clear()
}

class SharedPrefsPendingAuthStore(
    context: Context,
    prefsName: String = "drivevue_pending_oauth"
) : PendingAuthStore {

    private val gson = Gson()
    private val prefs: SharedPreferences =
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun save(request: GoogleAuthManager.PendingAuthRequest) {
        prefs.edit().putString(KEY_PENDING_AUTH, gson.toJson(request)).apply()
    }

    override fun get(): GoogleAuthManager.PendingAuthRequest? {
        val raw = prefs.getString(KEY_PENDING_AUTH, null) ?: return null
        return try {
            gson.fromJson(raw, GoogleAuthManager.PendingAuthRequest::class.java)
        } catch (_: Exception) {
            null
        }
    }

    override fun clear() {
        prefs.edit().remove(KEY_PENDING_AUTH).apply()
    }

    companion object {
        private const val KEY_PENDING_AUTH = "pending_oauth_request"
    }
}

class InMemoryPendingAuthStore : PendingAuthStore {
    private var current: GoogleAuthManager.PendingAuthRequest? = null

    override fun save(request: GoogleAuthManager.PendingAuthRequest) {
        current = request
    }

    override fun get(): GoogleAuthManager.PendingAuthRequest? = current

    override fun clear() {
        current = null
    }
}
