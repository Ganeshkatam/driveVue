package com.drivevue.core.network.drive

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

object DriveNetworkModule {

    private const val DRIVE_API_BASE_URL = "https://www.googleapis.com/drive/v3/"

    fun provideGson(): Gson =
        GsonBuilder().create()

    fun provideDriveOkHttpClient(
        tokenProvider: DriveAccessTokenProvider
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(
                DriveAuthInterceptor(tokenProvider)
            )
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

    fun provideDriveRetrofit(
        client: OkHttpClient,
        gson: Gson = provideGson(),
        baseUrl: String = DRIVE_API_BASE_URL
    ): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(
                GsonConverterFactory.create(gson)
            )
            .build()

    fun provideDriveApi(
        retrofit: Retrofit
    ): DriveApiService =
        retrofit.create(DriveApiService::class.java)

    /**
     * Direct factory to create DriveApiService with a given token provider.
     */
    fun createDriveApiService(
        tokenProvider: DriveAccessTokenProvider,
        baseUrl: String = DRIVE_API_BASE_URL
    ): DriveApiService {
        val client = provideDriveOkHttpClient(tokenProvider)
        val retrofit = provideDriveRetrofit(client = client, baseUrl = baseUrl)
        return provideDriveApi(retrofit)
    }
}
