package com.drivevue.core.network.drive

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

fun interface DriveAccessTokenProvider {
    fun getAccessToken(): String?
}

class DriveAuthInterceptor(
    private val tokenProvider: DriveAccessTokenProvider
) : Interceptor {

    override fun intercept(
        chain: Interceptor.Chain
    ): Response {

        val request = chain.request()
        val url = request.url

        if (
            !url.isHttps ||
            url.host != "www.googleapis.com" ||
            !url.encodedPath.startsWith("/drive/v3/")
        ) {
            return chain.proceed(request)
        }

        val token = tokenProvider.getAccessToken()
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException(
                "Google Drive authorization unavailable"
            )

        val authenticatedRequest = request.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()

        return chain.proceed(authenticatedRequest)
    }
}
