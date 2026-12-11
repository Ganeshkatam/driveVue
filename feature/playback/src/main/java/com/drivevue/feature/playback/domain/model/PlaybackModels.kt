package com.drivevue.feature.playback.domain.model

enum class PlaybackErrorCategory {
    AUTH_EXPIRED,
    PERMISSION_OR_QUOTA,
    UNSUPPORTED_CODEC_OR_CONTAINER,
    NETWORK_OR_SEEK_FAILURE,
    UNKNOWN
}

data class PlaybackGuidanceError(
    val category: PlaybackErrorCategory,
    val title: String,
    val message: String,
    val guidanceSteps: List<String>,
    val canRetry: Boolean,
    val requiresReauth: Boolean = false
)

enum class PlaybackPanel {
    NONE,
    AUDIO,
    SUBTITLES,
    SPEED
}

data class MediaTrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val mimeType: String?,
    val channelCount: Int,
    val isSelected: Boolean,
    val isSupported: Boolean
)

data class PlaybackUiState(
    val driveFileId: String,
    val title: String = "Loading...",
    val fileName: String = "",
    val container: String? = null,
    val resolution: String? = null,
    val codecHint: String? = null,
    val isLoading: Boolean = true,
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = true,
    val resumedFromMs: Long? = null,
    val error: PlaybackGuidanceError? = null,
    val isHudVisible: Boolean = true,
    val activePanel: PlaybackPanel = PlaybackPanel.NONE
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
