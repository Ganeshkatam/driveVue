package com.drivevue.companion.auth

import com.google.gson.JsonParser
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.security.crypto.CryptoUtils
import com.drivevue.core.security.crypto.SafeBase64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Manages real Google OAuth 2.0 Authorization Code flow with PKCE (RFC 7636),
 * authorization code exchange, user profile lookup, and refresh token rotation.
 */
class GoogleAuthManager(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val authEndpoint: String = OAUTH_AUTH_URL,
    private val tokenEndpoint: String = OAUTH_TOKEN_URL,
    private val userInfoEndpoint: String = OAUTH_USERINFO_URL
) {

    data class PendingAuthRequest(
        val clientId: String,
        val redirectUri: String,
        val state: String,
        val codeVerifier: String,
        val codeChallenge: String,
        val authUriString: String,
        val createdAtEpochMs: Long = System.currentTimeMillis()
    ) {
        fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
            return nowEpochMs - createdAtEpochMs > AUTH_REQUEST_TTL_MS
        }
    }

    data class OAuthCallbackResult(
        val code: String?,
        val state: String?,
        val error: String?,
        val errorDescription: String?
    )

    /**
     * Generates a PKCE S256 verifier/challenge pair and full Google OAuth 2.0 authorization URI.
     */
    fun createAuthorizationRequest(
        clientId: String,
        redirectUri: String = defaultRedirectUri(clientId)
    ): PendingAuthRequest {
        val cleanClientId = clientId.trim()
        require(cleanClientId.isNotEmpty()) { "Google OAuth Client ID must not be blank" }

        val codeVerifier = generateCodeVerifier()
        val codeChallenge = computeS256Challenge(codeVerifier)
        val state = CryptoUtils.generateNonce(24)

        val queryParams = linkedMapOf(
            "client_id" to cleanClientId,
            "redirect_uri" to redirectUri,
            "response_type" to "code",
            "scope" to REQUESTED_SCOPES,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "access_type" to "offline",
            "prompt" to "consent"
        )

        val query = queryParams.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val authUriString = "$authEndpoint?$query"

        return PendingAuthRequest(
            clientId = cleanClientId,
            redirectUri = redirectUri,
            state = state,
            codeVerifier = codeVerifier,
            codeChallenge = codeChallenge,
            authUriString = authUriString
        )
    }

    /**
     * Parses the OAuth redirect callback URI into authorization code, state, or error fields.
     */
    fun parseCallbackUri(uriString: String): OAuthCallbackResult {
        val rawQuery = try {
            URI(uriString).rawQuery
        } catch (_: Exception) {
            null
        } ?: uriString.substringAfter('?', "").takeIf { it.isNotBlank() }

        val params = mutableMapOf<String, String>()
        if (!rawQuery.isNullOrBlank()) {
            for (pair in rawQuery.split("&")) {
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    params[key] = value
                }
            }
        }

        return OAuthCallbackResult(
            code = params["code"]?.takeIf { it.isNotBlank() },
            state = params["state"]?.takeIf { it.isNotBlank() },
            error = params["error"]?.takeIf { it.isNotBlank() },
            errorDescription = params["error_description"]?.takeIf { it.isNotBlank() }
        )
    }

    /**
     * Validates the OAuth callback URI against [pending], exchanges the authorization code
     * at Google's token endpoint using PKCE, and retrieves the signed-in user's profile.
     */
    suspend fun handleCallbackAndExchange(
        callbackUriString: String,
        pending: PendingAuthRequest
    ): NetworkResult<Pair<AuthTokenBundle, UserAccount>> = withContext(Dispatchers.IO) {
        try {
            if (pending.isExpired()) {
                return@withContext NetworkResult.Error(408, "OAuth sign-in session expired. Please try again.")
            }

            val callback = parseCallbackUri(callbackUriString)
            if (callback.error != null) {
                val detail = callback.errorDescription ?: callback.error
                return@withContext NetworkResult.Error(401, "Google sign-in cancelled or denied: $detail")
            }

            if (callback.state != pending.state) {
                return@withContext NetworkResult.Error(400, "OAuth state verification failed. Please retry sign-in.")
            }

            val authCode = callback.code
                ?: return@withContext NetworkResult.Error(400, "Authorization code missing from Google OAuth callback.")

            val tokenResult = exchangeCodeForTokens(
                clientId = pending.clientId,
                code = authCode,
                codeVerifier = pending.codeVerifier,
                redirectUri = pending.redirectUri
            )

            val tokens = when (tokenResult) {
                is NetworkResult.Success -> tokenResult.data
                is NetworkResult.Error -> return@withContext tokenResult
                is NetworkResult.Failure -> return@withContext tokenResult
            }

            val userResult = fetchUserInfo(tokens.accessToken)
            val user = when (userResult) {
                is NetworkResult.Success -> userResult.data
                is NetworkResult.Error -> return@withContext userResult
                is NetworkResult.Failure -> return@withContext userResult
            }

            NetworkResult.Success(Pair(tokens, user))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }

    suspend fun exchangeCodeForTokens(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): NetworkResult<AuthTokenBundle> = withContext(Dispatchers.IO) {
        try {
            val formBody = FormBody.Builder()
                .add("client_id", clientId)
                .add("code", code)
                .add("code_verifier", codeVerifier)
                .add("grant_type", "authorization_code")
                .add("redirect_uri", redirectUri)
                .build()

            val request = Request.Builder()
                .url(tokenEndpoint)
                .post(formBody)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext NetworkResult.Error(
                        response.code,
                        parseOAuthErrorMessage(body, "Token exchange failed (${response.code})")
                    )
                }

                val json = JsonParser.parseString(body).asJsonObject
                val accessToken = json.get("access_token")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext NetworkResult.Error(502, "OAuth response missing access_token")

                val refreshToken = json.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }
                val tokenType = json.get("token_type")?.takeIf { !it.isJsonNull }?.asString
                    ?: "Bearer"
                val expiresIn = json.get("expires_in")?.takeIf { !it.isJsonNull }?.asLong
                    ?: 3600L
                val scope = json.get("scope")?.takeIf { !it.isJsonNull }?.asString
                    ?: DRIVE_READONLY_SCOPE

                NetworkResult.Success(
                    AuthTokenBundle(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        tokenType = tokenType,
                        expiresInSeconds = expiresIn,
                        issuedAtEpochMs = System.currentTimeMillis(),
                        scope = scope
                    )
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }

    /**
     * Exchanges a stored refresh token for a fresh Google Drive access token.
     */
    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): NetworkResult<AuthTokenBundle> = withContext(Dispatchers.IO) {
        try {
            val formBody = FormBody.Builder()
                .add("client_id", clientId.trim())
                .add("refresh_token", refreshToken)
                .add("grant_type", "refresh_token")
                .build()

            val request = Request.Builder()
                .url(tokenEndpoint)
                .post(formBody)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext NetworkResult.Error(
                        response.code,
                        parseOAuthErrorMessage(body, "Token refresh failed (${response.code})")
                    )
                }

                val json = JsonParser.parseString(body).asJsonObject
                val accessToken = json.get("access_token")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext NetworkResult.Error(502, "Refresh response missing access_token")

                val rotatedRefresh = json.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() } ?: refreshToken
                val tokenType = json.get("token_type")?.takeIf { !it.isJsonNull }?.asString ?: "Bearer"
                val expiresIn = json.get("expires_in")?.takeIf { !it.isJsonNull }?.asLong ?: 3600L
                val scope = json.get("scope")?.takeIf { !it.isJsonNull }?.asString ?: DRIVE_READONLY_SCOPE

                NetworkResult.Success(
                    AuthTokenBundle(
                        accessToken = accessToken,
                        refreshToken = rotatedRefresh,
                        tokenType = tokenType,
                        expiresInSeconds = expiresIn,
                        issuedAtEpochMs = System.currentTimeMillis(),
                        scope = scope
                    )
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }

    /**
     * Retrieves authenticated user identity from Google's OpenID Connect UserInfo endpoint.
     */
    suspend fun fetchUserInfo(accessToken: String): NetworkResult<UserAccount> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(userInfoEndpoint)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext NetworkResult.Error(
                        response.code,
                        parseOAuthErrorMessage(body, "Failed to fetch Google profile (${response.code})")
                    )
                }

                val json = JsonParser.parseString(body).asJsonObject
                val sub = json.get("sub")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext NetworkResult.Error(502, "UserInfo response missing user id")
                val email = json.get("email")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext NetworkResult.Error(502, "UserInfo response missing email")
                val name = json.get("name")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val picture = json.get("picture")?.takeIf { !it.isJsonNull }?.asString
                    ?.takeIf { it.isNotBlank() }

                NetworkResult.Success(
                    UserAccount(
                        id = sub,
                        email = email,
                        displayName = name.ifBlank { email },
                        photoUrl = picture
                    )
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            NetworkResult.Failure(e)
        }
    }

    private fun generateCodeVerifier(): String {
        val randomBytes = CryptoUtils.generateRandomBytes(64)
        return SafeBase64.encode(randomBytes, urlSafe = true).trimEnd('=')
    }

    private fun computeS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return SafeBase64.encode(digest, urlSafe = true).trimEnd('=')
    }

    private fun parseOAuthErrorMessage(rawBody: String, fallback: String): String {
        if (rawBody.isBlank()) return fallback
        return try {
            val root = JsonParser.parseString(rawBody).asJsonObject
            val err = root.get("error")?.takeIf { !it.isJsonNull }?.asString
            val desc = root.get("error_description")?.takeIf { !it.isJsonNull }?.asString
            when {
                !desc.isNullOrBlank() && !err.isNullOrBlank() -> "$err: $desc"
                !desc.isNullOrBlank() -> desc
                !err.isNullOrBlank() -> err
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        const val DRIVE_READONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
        const val REQUESTED_SCOPES = "$DRIVE_READONLY_SCOPE openid email profile"
        const val OAUTH_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val OAUTH_USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
        const val AUTH_REQUEST_TTL_MS = 10 * 60 * 1000L

        fun defaultRedirectUri(clientId: String): String {
            val trimmed = clientId.trim()
            return if (trimmed.endsWith(".apps.googleusercontent.com")) {
                val prefix = trimmed.removeSuffix(".apps.googleusercontent.com")
                "com.googleusercontent.apps.$prefix:/oauth2redirect"
            } else {
                "com.drivevue.companion:/oauth2redirect"
            }
        }
    }
}
