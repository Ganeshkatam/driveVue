package com.drivevue.core.network.drive

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

class DriveAuthInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `test interceptor does not attach authorization header to non-drive endpoints`() {
        server.enqueue(MockResponse().setResponseCode(200))

        val client = OkHttpClient.Builder()
            .addInterceptor(DriveAuthInterceptor { "secret_token_123" })
            .build()

        val request = Request.Builder()
            .url(server.url("/other/api/resource"))
            .build()

        client.newCall(request).execute().close()

        val recorded = server.takeRequest()
        assertNull(
            "Authorization header must NOT be attached to non-drive endpoints",
            recorded.getHeader("Authorization")
        )
    }

    @Test
    fun `test throws IOException when token provider returns null for drive api`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(DriveAuthInterceptor { null })
            .build()

        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files")
            .build()

        try {
            client.newCall(request).execute()
            fail("Expected IOException when token is null")
        } catch (e: IOException) {
            assertEquals("Google Drive authorization unavailable", e.message)
        }
    }

    @Test
    fun `test attaches Bearer token header to Google Drive requests`() {
        val interceptor = DriveAuthInterceptor { "valid_access_token_abc" }

        // Test with custom interceptor chain / simulated request to googleapis.com/drive/v3/files
        val chain = object : okhttp3.Interceptor.Chain {
            var sentRequest: Request? = null
            override fun request(): Request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=video")
                .build()

            override fun proceed(request: Request): okhttp3.Response {
                sentRequest = request
                return okhttp3.Response.Builder()
                    .request(request)
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .build()
            }

            override fun connection(): okhttp3.Connection? = null
            override fun call(): okhttp3.Call = throw UnsupportedOperationException()
            override fun connectTimeoutMillis(): Int = 1000
            override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): okhttp3.Interceptor.Chain = this
            override fun readTimeoutMillis(): Int = 1000
            override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): okhttp3.Interceptor.Chain = this
            override fun writeTimeoutMillis(): Int = 1000
            override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): okhttp3.Interceptor.Chain = this
        }

        interceptor.intercept(chain)
        val header = chain.sentRequest?.header("Authorization")
        assertEquals("Bearer valid_access_token_abc", header)
    }
}
