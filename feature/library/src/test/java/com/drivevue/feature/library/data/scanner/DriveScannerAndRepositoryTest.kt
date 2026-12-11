package com.drivevue.feature.library.data.scanner

import com.google.gson.GsonBuilder
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.drive.DriveApiService
import com.drivevue.core.network.drive.DriveAuthStateListener
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.feature.library.data.auth.SecureDriveAuthBridge
import com.drivevue.feature.library.data.mapper.DriveFileMapper
import com.drivevue.feature.library.data.repository.DriveRepositoryImpl
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.testutil.FakeDriveFileDao
import com.drivevue.feature.library.testutil.FakeSecureTokenStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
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

class DriveScannerAndRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var apiService: DriveApiService
    private lateinit var fakeDao: FakeDriveFileDao

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/drive/v3/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        apiService = retrofit.create(DriveApiService::class.java)
        fakeDao = FakeDriveFileDao()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun createRepository(
        tokenProvider: DriveAccessTokenProvider = DriveAccessTokenProvider { "valid_token_123" },
        authStateListener: DriveAuthStateListener = DriveAuthStateListener.NoOp,
        maxRetries: Int = 2
    ): DriveRepositoryImpl {
        val errorHandler = DriveErrorHandler(authStateListener)
        val retryPolicy = RetryPolicy(
            maxRetries = maxRetries,
            initialDelayMs = 1L,
            maxDelayMs = 10L,
            errorHandler = errorHandler,
            delayFn = {}
        )
        val scanner = DriveScanner(
            driveApiService = apiService,
            tokenProvider = tokenProvider,
            errorHandler = errorHandler,
            retryPolicy = retryPolicy,
            mapper = DriveFileMapper()
        )
        return DriveRepositoryImpl(scanner, fakeDao)
    }

    @Test
    fun `01 empty library returns success and marks sync completed`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[],"incompleteSearch":false}"""))

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        assertTrue(result.getOrNull()!!.isEmpty())
        assertEquals(0, fakeDao.count())
        assertEquals(SyncStateEntity.STATUS_COMPLETED, fakeDao.getSyncState()?.status)
        assertEquals(0, fakeDao.getSyncState()?.syncedFileCount)
    }

    @Test
    fun `02 single page library maps and persists all videos`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "files": [
                    {"id":"v1","name":"Dune.2021.mkv","mimeType":"video/x-matroska","size":"2500000000","modifiedTime":"2025-01-01T00:00:00Z"},
                    {"id":"v2","name":"Interstellar.mp4","mimeType":"video/mp4","size":"4100000000"}
                  ],
                  "incompleteSearch": false
                }
                """.trimIndent()
            )
        )

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        val videos = result.getOrNull()!!
        assertEquals(2, videos.size)
        assertEquals("v1", videos[0].id)
        assertEquals(2500000000L, videos[0].sizeBytes)
        assertEquals(2, fakeDao.count())
        assertEquals("Interstellar.mp4", repo.getVideoById("v2")?.name)
    }

    @Test
    fun `03 multiple page library follows nextPageToken sequentially`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"p1_v1","name":"Movie1.mkv","mimeType":"video/x-matroska","size":"1000"}],"nextPageToken":"token_page_2","incompleteSearch":false}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"p2_v1","name":"Movie2.mp4","mimeType":"video/mp4","size":"2000"}],"nextPageToken":"token_page_3","incompleteSearch":false}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"p3_v1","name":"Movie3.avi","mimeType":"video/x-msvideo","size":"3000"}],"incompleteSearch":false}"""
            )
        )

        val repo = createRepository()
        val progressEvents = repo.scanLibrary().toList()

        val completed = progressEvents.filterIsInstance<DriveScanProgress.Completed>().single()
        assertEquals(listOf("p1_v1", "p2_v1", "p3_v1"), completed.videos.map { it.id })
        assertEquals(3, fakeDao.count())

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        val req3 = server.takeRequest()
        assertNull(req1.requestUrl?.queryParameter("pageToken"))
        assertEquals("token_page_2", req2.requestUrl?.queryParameter("pageToken"))
        assertEquals("token_page_3", req3.requestUrl?.queryParameter("pageToken"))
    }

    @Test
    fun `04 duplicate file IDs are deduplicated across pages`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "files":[
                    {"id":"dup_1","name":"MovieA.mkv","mimeType":"video/x-matroska","size":"100"},
                    {"id":"dup_1","name":"MovieA_Duplicate.mkv","mimeType":"video/x-matroska","size":"100"}
                  ],
                  "nextPageToken":"p2"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "files":[
                    {"id":"dup_1","name":"MovieA_Page2.mkv","mimeType":"video/x-matroska","size":"100"},
                    {"id":"unique_2","name":"MovieB.mp4","mimeType":"video/mp4","size":"200"}
                  ]
                }
                """.trimIndent()
            )
        )

        val repo = createRepository()
        val events = repo.scanLibrary().toList()
        val completed = events.filterIsInstance<DriveScanProgress.Completed>().single()

        assertEquals(2, completed.videos.size)
        assertEquals(2, completed.duplicatesSkipped)
        assertEquals("MovieA.mkv", completed.videos.first().name)
        assertEquals(2, fakeDao.count())
    }

    @Test
    fun `05 invalid file metadata is skipped without crashing`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "files":[
                    {"id":"","name":"NoId.mkv","mimeType":"video/x-matroska","size":"100"},
                    {"id":"bad_name","name":"  ","mimeType":"video/mp4","size":"100"},
                    {"id":"not_video","name":"Subtitles.srt","mimeType":"text/plain","size":"100"},
                    {"id":"neg_size","name":"Corrupt.mkv","mimeType":"video/x-matroska","size":"-5"},
                    {"id":"valid_1","name":"Valid.mkv","mimeType":"video/x-matroska","size":"5000"}
                  ]
                }
                """.trimIndent()
            )
        )

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        val videos = result.getOrNull()!!
        assertEquals(1, videos.size)
        assertEquals("valid_1", videos.single().id)
    }

    @Test
    fun `06 missing file size is mapped safely as null`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"no_size","name":"Streamable.mp4","mimeType":"video/mp4"}]}"""
            )
        )

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        val video = result.getOrNull()!!.single()
        assertEquals("no_size", video.id)
        assertNull(video.sizeBytes)
        assertNull(repo.getVideoById("no_size")?.sizeBytes)
    }

    @Test
    fun `07 repeated pagination token terminates safely without infinite loop`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"v1","name":"Movie1.mp4","mimeType":"video/mp4","size":"100"}],"nextPageToken":"repeat_tok"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"v2","name":"Movie2.mp4","mimeType":"video/mp4","size":"200"}],"nextPageToken":"repeat_tok"}"""
            )
        )

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        assertEquals(2, result.getOrNull()!!.size)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `08 http 401 triggers reauthorization and clears revoked credentials`() = runBlocking {
        val storage = FakeSecureTokenStorage(
            initialTokens = AuthTokenBundle("stale_access", "stale_refresh"),
            initialUser = UserAccount("u1", "user@example.com")
        )
        var reauthCallbackCalled = false
        val authBridge = SecureDriveAuthBridge(storage) { reauthCallbackCalled = true }

        server.enqueue(
            MockResponse().setResponseCode(401).setBody(
                """{"error":{"code":401,"message":"Token has been revoked","errors":[{"reason":"invalid_grant"}]}}"""
            )
        )

        val repo = createRepository(tokenProvider = authBridge, authStateListener = authBridge)
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        val err = result as NetworkResult.Error
        assertEquals(401, err.code)
        assertTrue(err.driveError is DriveError.Unauthorized)
        assertTrue(reauthCallbackCalled)
        assertFalse("Revoked credentials must be wiped", storage.hasValidTokens())
        assertNull(storage.getTokens())
        assertEquals(SyncStateEntity.STATUS_FAILED, fakeDao.getSyncState()?.status)
    }

    @Test
    fun `09 http 403 returns QuotaExceeded or Forbidden and does not mark scan complete`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"error":{"code":403,"message":"Daily Limit Exceeded","errors":[{"reason":"dailyLimitExceeded"}]}}"""
            )
        )

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        val err = result as NetworkResult.Error
        assertEquals(403, err.code)
        assertTrue(err.driveError is DriveError.QuotaExceeded)
        assertEquals(0, fakeDao.commitCount)
        assertEquals(SyncStateEntity.STATUS_FAILED, fakeDao.getSyncState()?.status)
    }

    @Test
    fun `10 http 429 retries with bounded backoff and succeeds when recovered`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(429).setHeader("Retry-After", "1")
                .setBody("""{"error":{"code":429,"message":"Rate limit exceeded"}}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"v_after_429","name":"Recovered.mp4","mimeType":"video/mp4","size":"123"}]}"""
            )
        )

        val repo = createRepository(maxRetries = 2)
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Success)
        assertEquals("v_after_429", result.getOrNull()!!.single().id)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `11 http 500 retries up to limit then fails with ServerError`() = runBlocking {
        repeat(3) {
            server.enqueue(
                MockResponse().setResponseCode(500).setBody("""{"error":{"code":500,"message":"Internal Error"}}""")
            )
        }

        val repo = createRepository(maxRetries = 2)
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        val err = result as NetworkResult.Error
        assertEquals(500, err.code)
        assertTrue(err.driveError is DriveError.ServerError)
        assertEquals(3, server.requestCount) // initial + 2 retries
        assertEquals(SyncStateEntity.STATUS_FAILED, fakeDao.getSyncState()?.status)
    }

    @Test
    fun `12 incomplete search triggers scoped recovery across My Drive and Shared Drives`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                val corpora = request.requestUrl?.queryParameter("corpora")
                val driveId = request.requestUrl?.queryParameter("driveId")

                return when {
                    path.endsWith("/files") && corpora == "allDrives" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"my_1","name":"Partial.mkv","mimeType":"video/x-matroska","size":"100"}],"incompleteSearch":true}"""
                        )
                    }
                    path.endsWith("/files") && corpora == "user" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"my_1","name":"Partial.mkv","mimeType":"video/x-matroska","size":"100"},{"id":"my_2","name":"MyDriveMovie.mp4","mimeType":"video/mp4","size":"200"}],"incompleteSearch":false}"""
                        )
                    }
                    path.endsWith("/drives") -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"drives":[{"id":"sd_1","name":"4K Archive"}]}"""
                        )
                    }
                    path.endsWith("/files") && corpora == "drive" && driveId == "sd_1" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"sd_v1","name":"SharedMovie.mkv","mimeType":"video/x-matroska","size":"5000","driveId":"sd_1","parents":["sd_folder_1"]}],"incompleteSearch":false}"""
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val repo = createRepository()
        val events = repo.scanLibrary().toList()

        assertTrue(events.any { it is DriveScanProgress.RecoveringIncompleteSearch })
        assertTrue(events.any { it is DriveScanProgress.DiscoveringSharedDrives && it.sharedDrivesFound == 1 })
        val completed = events.filterIsInstance<DriveScanProgress.Completed>().single()

        assertTrue(completed.usedScopedRecovery)
        assertEquals(1, completed.sharedDrivesDiscovered)
        assertEquals(3, completed.videos.size)
        val sharedVideo = completed.videos.first { it.id == "sd_v1" }
        assertEquals("sd_1", sharedVideo.driveId)
        assertEquals(listOf("sd_folder_1"), sharedVideo.parents)
        assertTrue(sharedVideo.isInSharedDrive)
    }

    @Test
    fun `12b incomplete search persisting in scoped fallback fails scan cleanly`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[],"incompleteSearch":true}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[],"incompleteSearch":true}"""))

        val repo = createRepository()
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        assertTrue((result as NetworkResult.Error).driveError is DriveError.IncompleteSearch)
        assertEquals(0, fakeDao.commitCount)
        assertEquals(SyncStateEntity.STATUS_FAILED, fakeDao.getSyncState()?.status)
    }

    @Test
    fun `13 coroutine cancellation mid-scan does not publish partial results or mark complete`() = runBlocking {
        // Seed existing cached library
        fakeDao.commitCompletedScan(
            files = listOf(DriveFileEntity(fileId = "cached_1", name = "Old.mp4", mimeType = "video/mp4")),
            syncState = SyncStateEntity(
                status = SyncStateEntity.STATUS_COMPLETED,
                lastStartedAtEpochMs = 100L,
                lastCompletedAtEpochMs = 200L,
                syncedFileCount = 1
            )
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"partial_1","name":"Partial.mp4","mimeType":"video/mp4","size":"100"}],"nextPageToken":"page_2"}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"partial_2","name":"Page2.mp4","mimeType":"video/mp4","size":"200"}]}"""
            )
        )

        val repo = createRepository()
        val collected = mutableListOf<DriveScanProgress>()

        val job = launch {
            repo.scanLibrary().collect { progress ->
                collected.add(progress)
                if (progress is DriveScanProgress.ScanningPage && progress.pageNumber == 2) {
                    cancel(CancellationException("User cancelled scan"))
                }
            }
        }
        job.join()

        assertFalse("Cancelled scan must not emit Completed", collected.any { it is DriveScanProgress.Completed })
        assertEquals(listOf("cached_1"), fakeDao.getAll().map { it.fileId })
        assertEquals(SyncStateEntity.STATUS_CANCELLED, fakeDao.getSyncState()?.status)
        assertEquals(200L, fakeDao.getSyncState()?.lastCompletedAtEpochMs)
    }

    @Test
    fun `14 partial scan failure on page 2 preserves existing library and does not mark complete`() = runBlocking {
        fakeDao.commitCompletedScan(
            files = listOf(DriveFileEntity(fileId = "cached_1", name = "Cached.mp4", mimeType = "video/mp4")),
            syncState = SyncStateEntity(
                status = SyncStateEntity.STATUS_COMPLETED,
                lastStartedAtEpochMs = 100L,
                lastCompletedAtEpochMs = 200L,
                syncedFileCount = 1
            )
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"files":[{"id":"new_partial","name":"NewPartial.mp4","mimeType":"video/mp4","size":"100"}],"nextPageToken":"page_2"}"""
            )
        )
        // Page 2 fails even after retries
        repeat(3) {
            server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"code":503,"message":"Unavailable"}}"""))
        }

        val repo = createRepository(maxRetries = 2)
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        assertEquals(listOf("cached_1"), fakeDao.getAll().map { it.fileId })
        val syncState = fakeDao.getSyncState()
        assertEquals(SyncStateEntity.STATUS_FAILED, syncState?.status)
        assertEquals(200L, syncState?.lastCompletedAtEpochMs)
    }

    @Test
    fun `15 explicit Shared Drive discovery retains drive and parent info and supports per-drive queries`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                val corpora = request.requestUrl?.queryParameter("corpora")
                val driveId = request.requestUrl?.queryParameter("driveId")
                val pageToken = request.requestUrl?.queryParameter("pageToken")

                return when {
                    path.endsWith("/files") && corpora == "user" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"my_movie","name":"MyMovie.mp4","mimeType":"video/mp4","size":"1000","parents":["root"]}]}"""
                        )
                    }
                    path.endsWith("/drives") && pageToken == null -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"drives":[{"id":"drive_alpha","name":"Cinema Alpha"}],"nextPageToken":"drives_p2"}"""
                        )
                    }
                    path.endsWith("/drives") && pageToken == "drives_p2" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"drives":[{"id":"drive_beta","name":"Cinema Beta"}]}"""
                        )
                    }
                    path.endsWith("/files") && corpora == "drive" && driveId == "drive_alpha" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"alpha_1","name":"Alpha.mkv","mimeType":"video/x-matroska","size":"2000","driveId":"drive_alpha","parents":["folder_a1","folder_a2"]}]}"""
                        )
                    }
                    path.endsWith("/files") && corpora == "drive" && driveId == "drive_beta" -> {
                        MockResponse().setResponseCode(200).setBody(
                            """{"files":[{"id":"beta_1","name":"Beta.mkv","mimeType":"video/x-matroska","size":"3000","driveId":"drive_beta","parents":["folder_b1"]}]}"""
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val repo = createRepository()
        val events = repo.scanLibrary(discoverSharedDrivesExplicitly = true).toList()
        val completed = events.filterIsInstance<DriveScanProgress.Completed>().single()

        assertEquals(2, completed.sharedDrivesDiscovered)
        assertEquals(3, completed.videos.size)

        val alphaVideos = repo.getVideosByDriveId("drive_alpha")
        assertEquals(1, alphaVideos.size)
        assertEquals(listOf("folder_a1", "folder_a2"), alphaVideos.single().parents)
        assertTrue(alphaVideos.single().isInSharedDrive)

        val myVideo = repo.getVideoById("my_movie")
        assertNotNull(myVideo)
        assertFalse(myVideo!!.isInSharedDrive)
        assertEquals(listOf("root"), myVideo.parents)
    }

    @Test
    fun `16 expired access token triggers reauthorization immediately without network calls`() = runBlocking {
        val expiredTokens = AuthTokenBundle(
            accessToken = "expired_token",
            refreshToken = "refresh_token",
            expiresInSeconds = 1L,
            issuedAtEpochMs = System.currentTimeMillis() - 120_000L
        )
        val storage = FakeSecureTokenStorage(
            initialTokens = expiredTokens,
            initialUser = UserAccount("u1", "user@example.com")
        )
        var reauthTriggered = false
        val authBridge = SecureDriveAuthBridge(storage) { reauthTriggered = true }

        val repo = createRepository(tokenProvider = authBridge, authStateListener = authBridge)
        val result = repo.syncLibrary()

        assertTrue(result is NetworkResult.Error)
        assertTrue((result as NetworkResult.Error).driveError is DriveError.Unauthorized)
        assertTrue(reauthTriggered)
        assertEquals(0, server.requestCount)
        assertFalse(storage.hasValidTokens())
    }
}
