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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class IncrementalSyncTest {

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

    private fun createRepo(): DriveRepositoryImpl {
        val errorHandler = DriveErrorHandler()
        val retryPolicy = RetryPolicy(maxRetries = 1, initialDelayMs = 1L, maxDelayMs = 5L, errorHandler = errorHandler, delayFn = {})
        val scanner = DriveScanner(
            driveApiService = apiService,
            tokenProvider = DriveAccessTokenProvider { "valid_token" },
            errorHandler = errorHandler,
            retryPolicy = retryPolicy,
            mapper = DriveFileMapper()
        )
        return DriveRepositoryImpl(scanner, fakeDao)
    }

    @Test
    fun firstIncrementalSyncBootstrapsFullScanAndStoresStartPageTokenThenAppliesDelta() = runBlocking {
        // Call 1: no changesPageToken yet -> startPageToken + files.list
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"startPageToken":"cp_100"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "files": [
                    {"id":"f1","name":"Dune.2021.mkv","mimeType":"video/x-matroska","size":"2000"},
                    {"id":"f2","name":"OldMovie.mp4","mimeType":"video/mp4","size":"1000"}
                  ],
                  "incompleteSearch": false
                }
                """.trimIndent()
            )
        )

        val repo = createRepo()
        val initial = repo.syncIncremental()
        assertTrue(initial is NetworkResult.Success)
        val initialSummary = (initial as NetworkResult.Success).data
        assertTrue(initialSummary.usedFullScanFallback)
        assertEquals(2, initialSummary.totalLibraryCount)
        assertEquals("cp_100", fakeDao.getSyncState()?.changesPageToken)

        // Call 2: incremental delta across 2 pages (adds f3, trashes f2, ignores document.pdf)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "nextPageToken": "cp_next",
                  "changes": [
                    {"fileId":"f3","removed":false,"file":{"id":"f3","name":"Arrival.2016.mp4","mimeType":"video/mp4","size":"3000","trashed":false}},
                    {"fileId":"doc1","removed":false,"file":{"id":"doc1","name":"notes.pdf","mimeType":"application/pdf","size":"100","trashed":false}}
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "newStartPageToken": "cp_200",
                  "changes": [
                    {"fileId":"f2","removed":true,"file":null}
                  ]
                }
                """.trimIndent()
            )
        )

        val deltaResult = repo.syncIncremental()
        assertTrue(deltaResult is NetworkResult.Success)
        val delta = (deltaResult as NetworkResult.Success).data
        assertFalse(delta.usedFullScanFallback)
        assertEquals(1, delta.addedOrUpdatedCount)
        assertEquals(2, delta.removedCount) // f2 removed + non-video doc1 mapped to removed
        assertEquals(2, delta.totalLibraryCount)
        assertNotNull(fakeDao.getById("f1"))
        assertNull(fakeDao.getById("f2"))
        assertNotNull(fakeDao.getById("f3"))
        assertEquals("cp_200", fakeDao.getSyncState()?.changesPageToken)
    }

    @Test
    fun failedDeltaSyncPreservesCachedLibraryAndPageToken() = runBlocking {
        // Seed initial state cleanly
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"startPageToken":"cp_100"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"f1","name":"Dune.2021.mkv","mimeType":"video/x-matroska","size":"2000"}]}"""
            )
        )
        val repo = createRepo()
        assertTrue(repo.syncIncremental() is NetworkResult.Success)

        // Incremental fetch fails with HTTP 500
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(500))

        val failedDelta = repo.syncIncremental()
        assertTrue(failedDelta is NetworkResult.Error)
        assertEquals(1, fakeDao.count())
        assertEquals("cp_100", fakeDao.getSyncState()?.changesPageToken)
    }
}
