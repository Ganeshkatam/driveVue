package com.drivevue.core.network.drive

import com.drivevue.core.common.model.DriveError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class DriveErrorHandlerTest {

    private fun httpException(code: Int, jsonBody: String, headers: Map<String, String> = emptyMap()): HttpException {
        val body = jsonBody.toResponseBody("application/json".toMediaType())
        val builder = okhttp3.Headers.Builder()
        headers.forEach { (k, v) -> builder.add(k, v) }
        val errorResponse = Response.error<Any>(
            body,
            okhttp3.Response.Builder()
                .code(code)
                .message("HTTP $code")
                .headers(builder.build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .request(okhttp3.Request.Builder().url("https://www.googleapis.com/drive/v3/files").build())
                .build()
        )
        return HttpException(errorResponse)
    }

    @Test
    fun `401 unauthorized triggers onAuthorizationExpired`() = runBlocking {
        var expiredCalled = false
        var revokedCalled = false
        val listener = object : DriveAuthStateListener {
            override suspend fun onAuthorizationExpired() { expiredCalled = true }
            override suspend fun onAuthorizationRevoked() { revokedCalled = true }
        }
        val handler = DriveErrorHandler(listener)

        val err = handler.handleAndClassify(
            httpException(401, """{"error":{"code":401,"message":"Invalid Credentials"}}""")
        )

        assertTrue(err is DriveError.Unauthorized)
        assertTrue(expiredCalled)
        assertEquals(false, revokedCalled)
    }

    @Test
    fun `401 invalid_grant triggers onAuthorizationRevoked`() = runBlocking {
        var expiredCalled = false
        var revokedCalled = false
        val listener = object : DriveAuthStateListener {
            override suspend fun onAuthorizationExpired() { expiredCalled = true }
            override suspend fun onAuthorizationRevoked() { revokedCalled = true }
        }
        val handler = DriveErrorHandler(listener)

        val err = handler.handleAndClassify(
            httpException(
                401,
                """{"error":{"code":401,"message":"Token has been revoked","errors":[{"reason":"invalid_grant"}]}}"""
            )
        )

        assertTrue(err is DriveError.Unauthorized && err.isRevoked)
        assertTrue(revokedCalled)
        assertEquals(false, expiredCalled)
    }

    @Test
    fun `403 transient userRateLimitExceeded is classified as retryable RateLimited`() {
        val handler = DriveErrorHandler()
        val err = handler.classify(
            httpException(
                403,
                """{"error":{"code":403,"message":"User rate limit exceeded","errors":[{"reason":"userRateLimitExceeded"}]}}"""
            )
        )
        assertTrue(err is DriveError.RateLimited)
        assertTrue(err.isRetryable)
    }

    @Test
    fun `429 parses Retry-After header and retries bounded times`() = runBlocking {
        val recordedDelays = mutableListOf<Long>()
        val policy = RetryPolicy(
            maxRetries = 2,
            initialDelayMs = 100L,
            maxDelayMs = 5000L,
            delayFn = { recordedDelays.add(it) }
        )

        var attempts = 0
        val result = policy.execute {
            attempts++
            if (attempts < 3) {
                throw httpException(429, """{"error":{"code":429,"message":"Too Many Requests"}}""", mapOf("Retry-After" to "2"))
            }
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(3, attempts)
        assertEquals(listOf(2000L, 2000L), recordedDelays)
    }

    @Test
    fun `500 server error uses exponential backoff and throws DriveApiException after max retries`() = runBlocking {
        val recordedDelays = mutableListOf<Long>()
        val policy = RetryPolicy(
            maxRetries = 3,
            initialDelayMs = 100L,
            multiplier = 2.0,
            maxDelayMs = 1000L,
            delayFn = { recordedDelays.add(it) }
        )

        var attempts = 0
        try {
            policy.execute {
                attempts++
                throw httpException(500, """{"error":{"code":500,"message":"Backend Error"}}""")
            }
            fail("Expected DriveApiException")
        } catch (ex: DriveApiException) {
            assertTrue(ex.error is DriveError.ServerError)
            assertEquals(500, (ex.error as DriveError.ServerError).code)
            assertEquals(4, attempts) // initial + 3 retries
            assertEquals(listOf(100L, 200L, 400L), recordedDelays)
        }
    }

    @Test
    fun `CancellationException propagates immediately without retry`() = runBlocking {
        val policy = RetryPolicy(maxRetries = 3, delayFn = {})
        var attempts = 0
        try {
            policy.execute {
                attempts++
                throw CancellationException("Cancelled")
            }
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            assertEquals(1, attempts)
        }
    }

    @Test
    fun `missing auth IOException from interceptor classifies as non-retryable Unauthorized`() = runBlocking {
        val policy = RetryPolicy(maxRetries = 3, delayFn = {})
        var attempts = 0
        try {
            policy.execute {
                attempts++
                throw IOException("Google Drive authorization unavailable")
            }
            fail("Expected DriveApiException")
        } catch (ex: DriveApiException) {
            assertTrue(ex.error is DriveError.Unauthorized)
            assertEquals(1, attempts)
        }
    }
}
