package com.drivevue.feature.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.drivevue.feature.playback.data.DriveMediaDataSourceFactory
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveMediaDataSourceTest {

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
    fun buildsOfficialDriveAltMediaUrlWithSharedDriveSupport() {
        val url = DriveMediaDataSourceFactory.buildMediaUrl("file_abc123")
        assertEquals(
            "https://www.googleapis.com/drive/v3/files/file_abc123?alt=media&supportsAllDrives=true",
            url
        )
    }

    @Test
    fun okHttpDataSourceForwardsByteRangeHeadersAndReadsPartialContent() {
        val payload = "HEADER_BYTES_MEDIA_STREAM_CHUNK_DATA".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .addHeader("Content-Range", "bytes 10-29/1000")
                .addHeader("Content-Length", payload.size.toString())
                .setBody(String(payload))
        )

        val client = DriveMediaDataSourceFactory.createMediaOkHttpClient { "token_123" }
        val factory = DriveMediaDataSourceFactory.createDataSourceFactory(client)
        val dataSource = factory.createDataSource()

        val uri = Uri.parse(
            DriveMediaDataSourceFactory.buildMediaUrl(
                fileId = "movie_1",
                baseUrl = server.url("/drive/v3/").toString()
            )
        )
        val dataSpec = DataSpec.Builder()
            .setUri(uri)
            .setPosition(10L)
            .setLength(20L)
            .build()

        val openedLength = dataSource.open(dataSpec)
        val buffer = ByteArray(payload.size)
        val read = dataSource.read(buffer, 0, buffer.size)
        dataSource.close()

        val recorded = server.takeRequest()
        assertEquals("/drive/v3/files/movie_1?alt=media&supportsAllDrives=true", recorded.path)
        assertEquals("bytes=10-29", recorded.getHeader("Range"))
        // Localhost MockWebServer is not www.googleapis.com, so DriveAuthInterceptor must NOT attach bearer tokens to non-Google hosts
        assertNull(recorded.getHeader("Authorization"))
        assertTrue(openedLength > 0)
        assertTrue(read > 0)
    }
}
