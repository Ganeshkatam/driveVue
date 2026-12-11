package com.drivevue.feature.playback.data

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import com.drivevue.feature.playback.domain.model.PlaybackErrorCategory
import com.drivevue.feature.playback.domain.model.PlaybackGuidanceError
import java.io.IOException

/**
 * Translates Media3 [PlaybackException] codes and HTTP status responses into honest,
 * TV-friendly recovery guidance without making false codec guarantees.
 */
object PlaybackErrorClassifier {

    @OptIn(UnstableApi::class)
    fun classify(
        exception: PlaybackException,
        containerHint: String? = null,
        codecHint: String? = null
    ): PlaybackGuidanceError {
        val httpStatus = findHttpStatusCode(exception)
        if (httpStatus != null) {
            return classifyHttpStatus(httpStatus)
        }

        val messageLower = (exception.cause?.message ?: exception.message).orEmpty().lowercase()
        if (messageLower.contains("authorization unavailable") || messageLower.contains("unauthorized")) {
            return authExpiredError()
        }

        return when (exception.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> {
                unsupportedCodecError(
                    containerHint = containerHint,
                    codecHint = codecHint,
                    errorName = exception.errorCodeName
                )
            }

            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT -> {
                networkError(exception.errorCodeName)
            }

            else -> {
                val rootCause = findRootCause(exception)
                if (rootCause is IOException) {
                    networkError(rootCause.message ?: exception.errorCodeName)
                } else {
                    PlaybackGuidanceError(
                        category = PlaybackErrorCategory.UNKNOWN,
                        title = "Playback Interrupted",
                        message = "Media3 encountered an error (${exception.errorCodeName}).",
                        guidanceSteps = listOf(
                            "Retry playback from your saved watch position.",
                            "If this persists for a specific file, inspect its container or codec on Details."
                        ),
                        canRetry = true
                    )
                }
            }
        }
    }

    fun classifyMissingToken(): PlaybackGuidanceError = authExpiredError()

    fun classifyOffline(): PlaybackGuidanceError = PlaybackGuidanceError(
        category = PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE,
        title = "Offline — Internet Connection Required",
        message = "Your TV does not currently have internet access to stream from Google Drive.",
        guidanceSteps = listOf(
            "Connect your TV to Wi-Fi or Ethernet.",
            "Your cached movie metadata and saved resume position remain intact — press Retry once online."
        ),
        canRetry = true
    )

    private fun classifyHttpStatus(statusCode: Int): PlaybackGuidanceError {
        return when (statusCode) {
            401 -> authExpiredError()
            403 -> PlaybackGuidanceError(
                category = PlaybackErrorCategory.PERMISSION_OR_QUOTA,
                title = "Google Drive Access Denied (403)",
                message = "Google Drive rejected streaming for this file (permission denied or download quota reached).",
                guidanceSteps = listOf(
                    "Confirm your paired Google account still has read permission for this video.",
                    "If Drive download quota was temporarily exceeded, try again later."
                ),
                canRetry = true
            )
            404 -> PlaybackGuidanceError(
                category = PlaybackErrorCategory.PERMISSION_OR_QUOTA,
                title = "Video Not Found on Drive (404)",
                message = "This video may have been moved to Trash or removed from Google Drive.",
                guidanceSteps = listOf(
                    "Return to Home and run Rescan to update your local library."
                ),
                canRetry = false
            )
            else -> networkError("HTTP $statusCode")
        }
    }

    private fun authExpiredError(): PlaybackGuidanceError = PlaybackGuidanceError(
        category = PlaybackErrorCategory.AUTH_EXPIRED,
        title = "Google Drive Authorization Expired",
        message = "Your Google Drive access token is missing or expired.",
        guidanceSteps = listOf(
            "Open Settings or Reconnect Account to re-pair via the DriveVue Companion app."
        ),
        canRetry = false,
        requiresReauth = true
    )

    private fun unsupportedCodecError(
        containerHint: String?,
        codecHint: String?,
        errorName: String
    ): PlaybackGuidanceError {
        val formatSummary = listOfNotNull(containerHint, codecHint)
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" / ")
            ?: "this video's container or codec"

        return PlaybackGuidanceError(
            category = PlaybackErrorCategory.UNSUPPORTED_CODEC_OR_CONTAINER,
            title = "Unsupported Decoder or Container",
            message = "This TV device could not decode $formatSummary ($errorName). Container support (MP4, MKV, AVI) and hardware codec decoders depend on your TV firmware.",
            guidanceSteps = listOf(
                "Ensure the file uses H.264/HEVC or a codec supported by your Android TV / Fire TV hardware.",
                "For AVI or legacy encodes, re-mux or transcode to MP4 (H.264 + AAC) if your TV lacks the decoder."
            ),
            canRetry = false
        )
    }

    private fun networkError(detail: String): PlaybackGuidanceError = PlaybackGuidanceError(
        category = PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE,
        title = "Streaming Connection Interrupted",
        message = "Unable to stream bytes or complete an HTTP Range seek from Google Drive ($detail).",
        guidanceSteps = listOf(
            "Check your TV's Wi-Fi or Ethernet connection.",
            "Your watch position was saved locally — press Retry to resume."
        ),
        canRetry = true
    )

    @OptIn(UnstableApi::class)
    private fun findHttpStatusCode(throwable: Throwable?): Int? {
        var current = throwable
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            current = current.cause
        }
        return null
    }

    private fun findRootCause(throwable: Throwable): Throwable {
        var current = throwable
        while (current.cause != null && current.cause !== current) {
            current = current.cause!!
        }
        return current
    }
}
