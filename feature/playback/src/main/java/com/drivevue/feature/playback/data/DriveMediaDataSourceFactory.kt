package com.drivevue.feature.playback.data

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveAuthInterceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Builds authenticated Media3 HTTP DataSources against Google Drive's `alt=media` endpoint.
 * OkHttpDataSource preserves HTTP `Range` request headers for byte-range seeking and resume.
 */
object DriveMediaDataSourceFactory {

    private const val DEFAULT_DRIVE_BASE_URL = "https://www.googleapis.com/drive/v3/"
    private const val DEFAULT_USER_AGENT = "DriveVue-AndroidTV/1.0"

    fun buildMediaUrl(
        fileId: String,
        baseUrl: String = DEFAULT_DRIVE_BASE_URL
    ): String {
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return "${normalizedBase}files/$fileId?alt=media&supportsAllDrives=true"
    }

    fun buildMediaUri(
        fileId: String,
        baseUrl: String = DEFAULT_DRIVE_BASE_URL
    ): Uri = Uri.parse(buildMediaUrl(fileId = fileId, baseUrl = baseUrl))

    fun createMediaOkHttpClient(
        tokenProvider: DriveAccessTokenProvider
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(DriveAuthInterceptor(tokenProvider))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    @OptIn(UnstableApi::class)
    fun createDataSourceFactory(
        okHttpClient: OkHttpClient,
        userAgent: String = DEFAULT_USER_AGENT
    ): DataSource.Factory {
        return OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(userAgent)
    }
}
