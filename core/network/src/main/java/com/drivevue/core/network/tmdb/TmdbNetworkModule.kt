package com.drivevue.core.network.tmdb

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object TmdbNetworkModule {

    private const val TMDB_API_BASE_URL = "https://api.themoviedb.org/3/"

    fun provideGson(): Gson = GsonBuilder().create()

    fun provideTmdbOkHttpClient(
        keyProvider: TmdbApiKeyProvider
    ): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(TmdbAuthInterceptor(keyProvider))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

    fun provideTmdbRetrofit(
        client: OkHttpClient,
        gson: Gson = provideGson(),
        baseUrl: String = TMDB_API_BASE_URL
    ): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    fun provideTmdbApi(retrofit: Retrofit): TmdbApiService =
        retrofit.create(TmdbApiService::class.java)

    fun createTmdbApiService(
        keyProvider: TmdbApiKeyProvider,
        baseUrl: String = TMDB_API_BASE_URL
    ): TmdbApiService {
        val client = provideTmdbOkHttpClient(keyProvider)
        val retrofit = provideTmdbRetrofit(client = client, baseUrl = baseUrl)
        return provideTmdbApi(retrofit)
    }
}

object TmdbImageUrls {
    private const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p/"

    const val POSTER_SIZE_W342 = "w342"
    const val POSTER_SIZE_W500 = "w500"
    const val BACKDROP_SIZE_W780 = "w780"
    const val BACKDROP_SIZE_W1280 = "w1280"

    fun posterUrl(posterPath: String?, size: String = POSTER_SIZE_W500): String? {
        val clean = posterPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalizedPath = if (clean.startsWith("/")) clean else "/$clean"
        return "$IMAGE_BASE_URL$size$normalizedPath"
    }

    fun backdropUrl(backdropPath: String?, size: String = BACKDROP_SIZE_W1280): String? {
        val clean = backdropPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalizedPath = if (clean.startsWith("/")) clean else "/$clean"
        return "$IMAGE_BASE_URL$size$normalizedPath"
    }
}
