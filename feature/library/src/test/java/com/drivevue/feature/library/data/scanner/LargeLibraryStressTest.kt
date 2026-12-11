package com.drivevue.feature.library.data.scanner

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveApiService
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.feature.library.data.mapper.DriveFileMapper
import com.drivevue.feature.library.data.repository.DriveRepositoryImpl
import com.drivevue.feature.library.testutil.FakeDriveFileDao
import com.google.gson.GsonBuilder
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class LargeLibraryStressTest {

    private lateinit var server: MockWebServer
    private lateinit var apiService: DriveApiService
    private lateinit var fakeDao: FakeDriveFileDao

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        apiService = Retrofit.Builder()
            .baseUrl(server.url("/drive/v3/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()
            .create(DriveApiService::class.java)
        fakeDao = FakeDriveFileDao()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun paginatesAndDeduplicates2500VideoLibraryAcrossMultiplePages() = runBlocking {
        // Page 1: items 1..1000
        enqueueFilePage(startIndex = 1, endIndex = 1000, nextPageToken = "page_2")
        // Page 2: items 996..2000 (5 duplicates intentionally overlapping Page 1)
        enqueueFilePage(startIndex = 996, endIndex = 2000, nextPageToken = "page_3")
        // Page 3: items 2001..2500
        enqueueFilePage(startIndex = 2001, endIndex = 2500, nextPageToken = null)

        val errorHandler = DriveErrorHandler()
        val scanner = DriveScanner(
            driveApiService = apiService,
            tokenProvider = DriveAccessTokenProvider { "valid_token" },
            errorHandler = errorHandler,
            retryPolicy = RetryPolicy(maxRetries = 1, initialDelayMs = 1L, maxDelayMs = 5L, errorHandler = errorHandler, delayFn = {}),
            mapper = DriveFileMapper()
        )
        val repo = DriveRepositoryImpl(scanner, fakeDao)

        val result = repo.syncLibrary()
        assertTrue(result is NetworkResult.Success)
        val videos = (result as NetworkResult.Success).data
        assertEquals(2500, videos.size)
        assertEquals(2500, fakeDao.count())
        assertEquals(3, server.requestCount)
    }

    private fun enqueueFilePage(startIndex: Int, endIndex: Int, nextPageToken: String?) {
        val itemsJson = buildString {
            append('[')
            for (i in startIndex..endIndex) {
                if (i > startIndex) append(',')
                append(
                    """{"id":"file_$i","name":"Movie.$i.2020.1080p.mkv","mimeType":"video/x-matroska","size":"${1_000_000L + i}"}"""
                )
            }
            append(']')
        }
        val tokenJson = if (nextPageToken != null) "\"nextPageToken\":\"$nextPageToken\"," else ""
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{$tokenJson"incompleteSearch":false,"files":$itemsJson}""")
        )
    }
}
