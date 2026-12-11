package com.drivevue.feature.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.drivevue.feature.playback.data.PlaybackErrorClassifier
import com.drivevue.feature.playback.domain.model.PlaybackErrorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackErrorClassifierTest {

    @Test
    fun classifies401AsAuthExpiredWithReauthPrompt() {
        val dataSpec = DataSpec(Uri.parse("https://www.googleapis.com/drive/v3/files/1?alt=media"))
        val httpEx = HttpDataSource.InvalidResponseCodeException(
            401,
            "Unauthorized",
            null,
            emptyMap(),
            dataSpec,
            ByteArray(0)
        )
        val playbackEx = PlaybackException("HTTP 401", httpEx, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

        val classified = PlaybackErrorClassifier.classify(playbackEx)
        assertEquals(PlaybackErrorCategory.AUTH_EXPIRED, classified.category)
        assertTrue(classified.requiresReauth)
        assertFalse(classified.canRetry)
    }

    @Test
    fun classifies403And404AsPermissionOrQuota() {
        val dataSpec = DataSpec(Uri.parse("https://www.googleapis.com/drive/v3/files/1?alt=media"))
        val http403 = HttpDataSource.InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), dataSpec, ByteArray(0))
        val ex403 = PlaybackException("HTTP 403", http403, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        val res403 = PlaybackErrorClassifier.classify(ex403)
        assertEquals(PlaybackErrorCategory.PERMISSION_OR_QUOTA, res403.category)
        assertTrue(res403.canRetry)

        val http404 = HttpDataSource.InvalidResponseCodeException(404, "Not Found", null, emptyMap(), dataSpec, ByteArray(0))
        val ex404 = PlaybackException("HTTP 404", http404, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        val res404 = PlaybackErrorClassifier.classify(ex404)
        assertEquals(PlaybackErrorCategory.PERMISSION_OR_QUOTA, res404.category)
        assertFalse(res404.canRetry)
    }

    @Test
    fun classifiesUnsupportedCodecOrContainerHonestly() {
        val ex = PlaybackException(
            "Decoder init failed",
            null,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        )

        val classified = PlaybackErrorClassifier.classify(
            exception = ex,
            containerHint = "AVI",
            codecHint = "XviD"
        )
        assertEquals(PlaybackErrorCategory.UNSUPPORTED_CODEC_OR_CONTAINER, classified.category)
        assertFalse(classified.canRetry)
        assertTrue(classified.message.contains("AVI / XviD"))
    }

    @Test
    fun classifiesNetworkTimeoutAsRetryable() {
        val ex = PlaybackException(
            "Connection timeout",
            null,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        )
        val classified = PlaybackErrorClassifier.classify(ex)
        assertEquals(PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE, classified.category)
        assertTrue(classified.canRetry)
    }
}
