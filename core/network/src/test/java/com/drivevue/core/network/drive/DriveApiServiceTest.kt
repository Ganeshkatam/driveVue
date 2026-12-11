package com.drivevue.core.network.drive

import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class DriveApiServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var api: DriveApiService

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/drive/v3/"))
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(
                GsonConverterFactory.create(
                    GsonBuilder().create()
                )
            )
            .build()

        api = retrofit.create(DriveApiService::class.java)
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun parsesVideoFilesCorrectly() = kotlinx.coroutines.runBlocking {

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "files": [
                        {
                          "id": "file123",
                          "name": "Dune.2021.mkv",
                          "mimeType": "video/x-matroska",
                          "size": "2500000000"
                        }
                      ],
                      "nextPageToken": "page2",
                      "incompleteSearch": false
                    }
                    """.trimIndent()
                )
        )

        val result = api.listVideos()

        assertEquals(1, result.files.size)
        assertEquals("file123", result.files[0].id)
        assertEquals("Dune.2021.mkv", result.files[0].name)
        assertEquals("2500000000", result.files[0].size)
        assertEquals("page2", result.nextPageToken)
        assertFalse(result.incompleteSearch)
    }

    @Test
    fun handlesEmptyLibrary() = kotlinx.coroutines.runBlocking {

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[]}""")
        )

        val result = api.listVideos()

        assertTrue(result.files.isEmpty())
        assertNull(result.nextPageToken)
    }

    @Test
    fun handlesIncompleteSearch() = kotlinx.coroutines.runBlocking {

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "files": [],
                      "incompleteSearch": true
                    }
                    """.trimIndent()
                )
        )

        val result = api.listVideos()

        assertTrue(result.incompleteSearch)
    }

    @Test
    fun handlesGoogleApiError() = kotlinx.coroutines.runBlocking {

        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody(
                    """
                    {
                      "error": {
                        "code": 403,
                        "message": "Quota exceeded"
                      }
                    }
                    """.trimIndent()
                )
        )

        try {
            api.listVideos()
            fail("Expected HTTP 403")
        } catch (exception: retrofit2.HttpException) {
            assertEquals(403, exception.code())
        }
    }
}
