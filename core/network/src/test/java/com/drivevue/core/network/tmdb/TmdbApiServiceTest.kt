package com.drivevue.core.network.tmdb

import com.google.gson.GsonBuilder
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class TmdbApiServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var api: TmdbApiService

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        api = Retrofit.Builder()
            .baseUrl(server.url("/3/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()
            .create(TmdbApiService::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `searchMovies parses TMDB movie results`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "page": 1,
                  "results": [
                    {
                      "id": 438631,
                      "title": "Dune",
                      "original_title": "Dune",
                      "overview": "Paul Atreides travels to Arrakis.",
                      "release_date": "2021-09-15",
                      "poster_path": "/d5NXSklXo0qyIYkgV94XAgMIckC.jpg",
                      "backdrop_path": "/jYEW5xZkZk2WTrdbMGAPFuBqbDc.jpg",
                      "genre_ids": [878, 12],
                      "vote_average": 7.8,
                      "popularity": 125.4
                    }
                  ],
                  "total_pages": 1,
                  "total_results": 1
                }
                """.trimIndent()
            )
        )

        val response = api.searchMovies(query = "Dune", year = 2021)
        assertEquals(1, response.results.size)
        val movie = response.results.single()
        assertEquals(438631, movie.id)
        assertEquals("Dune", movie.title)
        assertEquals("2021-09-15", movie.releaseDate)
        assertEquals(listOf(878, 12), movie.genreIds)

        val req = server.takeRequest()
        assertEquals("Dune", req.requestUrl?.queryParameter("query"))
        assertEquals("2021", req.requestUrl?.queryParameter("year"))
    }

    @Test
    fun `getMovieDetails and getMovieGenres parse TMDB responses`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "id": 438631,
                  "title": "Dune",
                  "runtime": 155,
                  "release_date": "2021-09-15",
                  "genres": [{"id": 878, "name": "Science Fiction"}, {"id": 12, "name": "Adventure"}],
                  "poster_path": "/poster.jpg",
                  "backdrop_path": "/backdrop.jpg"
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"genres":[{"id":28,"name":"Action"},{"id":878,"name":"Science Fiction"}]}"""
            )
        )

        val details = api.getMovieDetails(438631)
        assertEquals(155, details.runtime)
        assertEquals(2, details.genres.size)
        assertEquals("Science Fiction", details.genres.first().name)

        val genres = api.getMovieGenres()
        assertEquals(2, genres.genres.size)
    }

    @Test
    fun `TmdbAuthInterceptor injects Bearer for v4 token and api_key for v3 key`() {
        val v4Chain = FakeChain("https://api.themoviedb.org/3/search/movie?query=Dune")
        TmdbAuthInterceptor { "eyJhbGciOiJIUzI1NiJ9.tmdb_v4_read_token_payload.sig" }.intercept(v4Chain)
        assertEquals(
            "Bearer eyJhbGciOiJIUzI1NiJ9.tmdb_v4_read_token_payload.sig",
            v4Chain.sentRequest?.header("Authorization")
        )

        val v3Chain = FakeChain("https://api.themoviedb.org/3/search/movie?query=Dune")
        TmdbAuthInterceptor { "0123456789abcdef0123456789abcdef" }.intercept(v3Chain)
        assertNull(v3Chain.sentRequest?.header("Authorization"))
        assertEquals("0123456789abcdef0123456789abcdef", v3Chain.sentRequest?.url?.queryParameter("api_key"))

        val nonTmdbChain = FakeChain("https://www.googleapis.com/drive/v3/files")
        TmdbAuthInterceptor { "secret_key" }.intercept(nonTmdbChain)
        assertNull(nonTmdbChain.sentRequest?.header("Authorization"))
        assertNull(nonTmdbChain.sentRequest?.url?.queryParameter("api_key"))
    }

    @Test
    fun `TmdbAuthInterceptor throws IOException when key missing`() {
        val chain = FakeChain("https://api.themoviedb.org/3/search/movie?query=Dune")
        try {
            TmdbAuthInterceptor { null }.intercept(chain)
            fail("Expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("TMDB"))
        }
    }

    @Test
    fun `TmdbImageUrls constructs poster and backdrop URLs safely`() {
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
            TmdbImageUrls.posterUrl("/abc.jpg")
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w1280/bg.jpg",
            TmdbImageUrls.backdropUrl("bg.jpg")
        )
        assertNull(TmdbImageUrls.posterUrl(null))
        assertNull(TmdbImageUrls.backdropUrl("  "))
    }

    private class FakeChain(private val url: String) : Interceptor.Chain {
        var sentRequest: Request? = null
        override fun request(): Request = Request.Builder().url(url).build()
        override fun proceed(request: Request): Response {
            sentRequest = request
            return Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .build()
        }
        override fun connection() = null
        override fun call() = throw UnsupportedOperationException()
        override fun connectTimeoutMillis() = 1000
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit) = this
        override fun readTimeoutMillis() = 1000
        override fun withReadTimeout(timeout: Int, unit: TimeUnit) = this
        override fun writeTimeoutMillis() = 1000
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit) = this
    }
}
