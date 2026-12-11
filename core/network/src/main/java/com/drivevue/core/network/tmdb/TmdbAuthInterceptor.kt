package com.drivevue.core.network.tmdb

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

fun interface TmdbApiKeyProvider {
    /**
     * Returns either a TMDB v4 Bearer Read Access Token or a v3 API key.
     */
    fun getApiToken(): String?
}

/**
 * Injects TMDB authentication strictly on requests targeting `api.themoviedb.org/3/`.
 * Supports both TMDB v4 Bearer Read Access Tokens and v3 `api_key` query keys.
 */
class TmdbAuthInterceptor(
    private val keyProvider: TmdbApiKeyProvider
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url

        if (!url.isHttps || url.host != TMDB_HOST || !url.encodedPath.startsWith(TMDB_PATH_PREFIX)) {
            return chain.proceed(request)
        }

        val credential = keyProvider.getApiToken()?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IOException("TMDB API credentials unavailable")

        val authenticatedRequest = if (isBearerReadToken(credential)) {
            request.newBuilder()
                .header("Authorization", "Bearer $credential")
                .header("Accept", "application/json")
                .build()
        } else {
            val newUrl = url.newBuilder()
                .addQueryParameter("api_key", credential)
                .build()
            request.newBuilder()
                .url(newUrl)
                .header("Accept", "application/json")
                .build()
        }

        return chain.proceed(authenticatedRequest)
    }

    private fun isBearerReadToken(credential: String): Boolean {
        return credential.contains('.') || credential.length > 40
    }

    companion object {
        private const val TMDB_HOST = "api.themoviedb.org"
        private const val TMDB_PATH_PREFIX = "/3/"
    }
}
