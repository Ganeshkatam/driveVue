package com.drivevue.core.metadata.repository

import com.google.gson.GsonBuilder
import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.MovieEntity
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.testutil.FakeDriveFileDao
import com.drivevue.core.metadata.testutil.FakeMovieDao
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.core.network.tmdb.TmdbApiService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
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

class MetadataRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var tmdbApi: TmdbApiService
    private lateinit var movieDao: FakeMovieDao
    private lateinit var driveFileDao: FakeDriveFileDao
    private lateinit var repository: MetadataRepositoryImpl

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        tmdbApi = Retrofit.Builder()
            .baseUrl(server.url("/3/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()
            .create(TmdbApiService::class.java)

        movieDao = FakeMovieDao()
        driveFileDao = FakeDriveFileDao()
        val errorHandler = DriveErrorHandler()
        val retryPolicy = RetryPolicy(
            maxRetries = 2,
            initialDelayMs = 1L,
            maxDelayMs = 5L,
            errorHandler = errorHandler,
            delayFn = {}
        )
        repository = MetadataRepositoryImpl(
            tmdbApiService = tmdbApi,
            movieDao = movieDao,
            driveFileDao = driveFileDao,
            errorHandler = errorHandler,
            retryPolicy = retryPolicy,
            throttleDelayMs = 0L,
            delayFn = {}
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `matches Drive files, syncs genres, caches metadata and resolves image URLs`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                val query = request.requestUrl?.queryParameter("query")
                return when {
                    path.endsWith("/genre/movie/list") -> MockResponse().setResponseCode(200).setBody(
                        """{"genres":[{"id":878,"name":"Science Fiction"},{"id":12,"name":"Adventure"}]}"""
                    )
                    path.endsWith("/search/movie") && query == "Dune" -> MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "results": [{
                            "id": 438631,
                            "title": "Dune",
                            "overview": "A mythic hero's journey.",
                            "release_date": "2021-09-15",
                            "poster_path": "/dune_poster.jpg",
                            "backdrop_path": "/dune_backdrop.jpg",
                            "genre_ids": [878, 12],
                            "vote_average": 7.8,
                            "popularity": 100.0
                          }]
                        }
                        """.trimIndent()
                    )
                    path.endsWith("/movie/438631") -> MockResponse().setResponseCode(200).setBody(
                        """
                        {
                          "id": 438631,
                          "title": "Dune",
                          "overview": "A mythic hero's journey.",
                          "release_date": "2021-09-15",
                          "runtime": 155,
                          "poster_path": "/dune_poster.jpg",
                          "backdrop_path": "/dune_backdrop.jpg",
                          "genres": [{"id":878,"name":"Science Fiction"},{"id":12,"name":"Adventure"}],
                          "vote_average": 7.8
                        }
                        """.trimIndent()
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val files = listOf(
            DriveFileEntity(fileId = "drive_id_1", name = "Dune.2021.1080p.BluRay.x265.mkv", mimeType = "video/x-matroska")
        )
        driveFileDao.upsertAll(files)

        val events = repository.matchAndCacheLibrary(files).toList()
        val completed = events.filterIsInstance<MetadataSyncProgress.Completed>().single()

        assertEquals(1, completed.matchedCount)
        assertEquals(0, completed.unmatchedCount)

        val cached = repository.getMovie("drive_id_1")
        assertNotNull(cached)
        cached!!
        assertEquals(438631, cached.tmdbId)
        assertEquals("Dune", cached.title)
        assertEquals(2021, cached.releaseYear)
        assertEquals(155, cached.runtimeMinutes)
        assertEquals("1080p", cached.resolution)
        assertEquals("MKV", cached.container)
        assertEquals("x265", cached.codecHint)
        assertEquals(listOf("Science Fiction", "Adventure"), cached.genres)
        assertEquals("https://image.tmdb.org/t/p/w500/dune_poster.jpg", cached.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w1280/dune_backdrop.jpg", cached.backdropUrl)
        assertEquals(MatchStatus.MATCHED, cached.matchStatus)

        // Reactive flow emits cached movies offline
        val observed = repository.observeMovies().first()
        assertEquals(1, observed.size)
        assertEquals("drive_id_1", observed.single().driveFileId)
    }

    @Test
    fun `falls back to year-less TMDB search when year-scoped search returns empty`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                val year = request.requestUrl?.queryParameter("year")
                return when {
                    path.endsWith("/genre/movie/list") -> MockResponse().setResponseCode(200).setBody("""{"genres":[]}""")
                    path.endsWith("/search/movie") && year == "2020" -> MockResponse().setResponseCode(200).setBody("""{"results":[]}""")
                    path.endsWith("/search/movie") && year == null -> MockResponse().setResponseCode(200).setBody(
                        """{"results":[{"id":600354,"title":"The Father","release_date":"2021-02-26","popularity":50.0}]}"""
                    )
                    path.endsWith("/movie/600354") -> MockResponse().setResponseCode(200).setBody(
                        """{"id":600354,"title":"The Father","release_date":"2021-02-26","runtime":97,"genres":[]}"""
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val files = listOf(
            DriveFileEntity(fileId = "df_father", name = "The.Father.2020.1080p.mkv", mimeType = "video/x-matroska")
        )
        val events = repository.matchAndCacheLibrary(files).toList()
        val completed = events.filterIsInstance<MetadataSyncProgress.Completed>().single()

        assertEquals(1, completed.matchedCount)
        assertEquals(600354, repository.getMovie("df_father")?.tmdbId)
    }

    @Test
    fun `manual correction overrides match and is preserved across subsequent scans`() = runBlocking {
        val driveFile = DriveFileEntity(
            fileId = "df_manual",
            name = "Unknown.Cut.mkv",
            mimeType = "video/x-matroska"
        )
        driveFileDao.upsertAll(listOf(driveFile))

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                return when {
                    path.endsWith("/genre/movie/list") -> MockResponse().setResponseCode(200).setBody("""{"genres":[{"id":18,"name":"Drama"}]}""")
                    path.endsWith("/search/movie") -> MockResponse().setResponseCode(200).setBody(
                        """{"results":[{"id":550,"title":"Fight Club","release_date":"1999-10-15","popularity":90.0}]}"""
                    )
                    path.endsWith("/movie/550") -> MockResponse().setResponseCode(200).setBody(
                        """{"id":550,"title":"Fight Club","release_date":"1999-10-15","runtime":139,"genres":[{"id":18,"name":"Drama"}]}"""
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        // User manually searches and applies correction
        val candidates = repository.searchManualCandidates("Fight Club", 1999)
        assertTrue(candidates is NetworkResult.Success)
        assertEquals(550, candidates.getOrNull()!!.first().tmdbId)

        val corrected = repository.applyManualCorrection("df_manual", 550)
        assertTrue(corrected is NetworkResult.Success)
        val movie = corrected.getOrNull()!!
        assertEquals(MatchStatus.MANUAL_OVERRIDE, movie.matchStatus)
        assertTrue(movie.isManualOverride)
        assertEquals("Fight Club", movie.title)

        // Subsequent automatic sync (even with forceRefresh = true) must preserve manual override!
        val beforeCount = server.requestCount
        val events = repository.matchAndCacheLibrary(listOf(driveFile), forceRefresh = true).toList()
        val completed = events.filterIsInstance<MetadataSyncProgress.Completed>().single()
        assertEquals(1, completed.skippedManualOverrides)
        assertEquals(beforeCount, server.requestCount)

        // Clearing manual override reverts to automatic matching
        val cleared = repository.clearManualOverride("df_manual")
        assertTrue(cleared is NetworkResult.Success)
        assertFalse(cleared.getOrNull()!!.isManualOverride)
    }

    @Test
    fun `already matched files are skipped unless forceRefresh is true`() = runBlocking {
        movieDao.upsertMovie(
            MovieEntity(
                driveFileId = "df_cached",
                tmdbId = 157336,
                normalizedTitle = "Interstellar",
                title = "Interstellar",
                matchConfidence = 1.0,
                matchStatus = MovieEntity.STATUS_MATCHED
            )
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"genres":[]}"""))

        val files = listOf(DriveFileEntity(fileId = "df_cached", name = "Interstellar.2014.mkv", mimeType = "video/x-matroska"))
        val events = repository.matchAndCacheLibrary(files, forceRefresh = false).toList()
        val completed = events.filterIsInstance<MetadataSyncProgress.Completed>().single()

        assertEquals(1, completed.matchedCount)
        assertEquals(1, server.requestCount) // only genre sync, zero movie search calls
    }

    @Test
    fun `handles TMDB 401 unauthorized cleanly without crashing`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"status_message":"Invalid API key"}"""))

        val files = listOf(DriveFileEntity(fileId = "df_1", name = "Dune.2021.mkv", mimeType = "video/x-matroska"))
        val events = repository.matchAndCacheLibrary(files).toList()
        val failed = events.filterIsInstance<MetadataSyncProgress.Failed>().single()

        assertTrue(failed.error is DriveError.Unauthorized)
        assertNull(repository.getMovie("df_1"))
    }
}
