package com.drivevue.feature.playback.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.drivevue.feature.playback.data.Media3TrackMapper
import com.drivevue.feature.playback.data.PlaybackErrorClassifier
import com.drivevue.feature.playback.domain.model.MediaTrackOption
import com.drivevue.feature.playback.domain.model.PlaybackGuidanceError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaybackEngineSnapshot(
    val isBuffering: Boolean = true,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = true,
    val error: PlaybackGuidanceError? = null
)

interface PlaybackEngine {
    val snapshot: StateFlow<PlaybackEngineSnapshot>

    fun prepare(
        mediaUri: String,
        mimeType: String?,
        startPositionMs: Long,
        containerHint: String?,
        codecHint: String?
    )

    fun refreshTimeline()
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun selectAudioTrack(groupIndex: Int, trackIndex: Int)
    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int)
    fun disableSubtitles()
    fun retry(startPositionMs: Long)
    fun release()
}

@OptIn(UnstableApi::class)
class ExoPlayerPlaybackEngine(
    context: Context,
    dataSourceFactory: DataSource.Factory
) : PlaybackEngine {

    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 15_000,
            /* maxBufferMs = */ 50_000,
            /* bufferForPlaybackMs = */ 2_500,
            /* bufferForPlaybackAfterRebufferMs = */ 5_000
        )
        .build()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
        .setLoadControl(loadControl)
        .build()
        .apply {
            // Subtitles off by default until user picks a track, or respect embedded forced track if preferred
            trackSelectionParameters = trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }

    private val _snapshot = MutableStateFlow(PlaybackEngineSnapshot())
    override val snapshot: StateFlow<PlaybackEngineSnapshot> = _snapshot.asStateFlow()

    private var lastTracks: Tracks = Tracks.EMPTY
    private var lastContainerHint: String? = null
    private var lastCodecHint: String? = null
    private var released = false

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            updateTimelineAndState(playbackState = playbackState)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateTimelineAndState(isPlayingOverride = isPlaying)
        }

        override fun onTracksChanged(tracks: Tracks) {
            lastTracks = tracks
            val extracted = Media3TrackMapper.extractTracks(tracks)
            _snapshot.update {
                it.copy(
                    audioTracks = extracted.audioTracks,
                    subtitleTracks = extracted.subtitleTracks,
                    subtitlesDisabled = extracted.subtitlesDisabled
                )
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _snapshot.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val classified = PlaybackErrorClassifier.classify(
                exception = error,
                containerHint = lastContainerHint,
                codecHint = lastCodecHint
            )
            _snapshot.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    error = classified
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override fun prepare(
        mediaUri: String,
        mimeType: String?,
        startPositionMs: Long,
        containerHint: String?,
        codecHint: String?
    ) {
        lastContainerHint = containerHint
        lastCodecHint = codecHint
        _snapshot.update {
            it.copy(
                isBuffering = true,
                isEnded = false,
                error = null
            )
        }

        val mediaItemBuilder = MediaItem.Builder().setUri(mediaUri)
        if (!mimeType.isNullOrBlank()) {
            mediaItemBuilder.setMimeType(mimeType)
        }

        exoPlayer.setMediaItem(mediaItemBuilder.build(), startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    override fun refreshTimeline() {
        updateTimelineAndState()
    }

    override fun play() {
        exoPlayer.playWhenReady = true
        exoPlayer.play()
    }

    override fun pause() {
        exoPlayer.pause()
        updateTimelineAndState()
    }

    override fun seekTo(positionMs: Long) {
        val duration = exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, duration)
        exoPlayer.seekTo(target)
        updateTimelineAndState(positionOverride = target)
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        exoPlayer.setPlaybackSpeed(clamped)
        _snapshot.update { it.copy(playbackSpeed = clamped) }
    }

    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val group = lastTracks.groups.getOrNull(groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
    }

    override fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        val group = lastTracks.groups.getOrNull(groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
    }

    override fun disableSubtitles() {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    override fun retry(startPositionMs: Long) {
        _snapshot.update { it.copy(isBuffering = true, isEnded = false, error = null) }
        if (startPositionMs > 0L) {
            exoPlayer.seekTo(startPositionMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    override fun release() {
        if (released) return
        released = true
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }

    private fun updateTimelineAndState(
        playbackState: Int = exoPlayer.playbackState,
        isPlayingOverride: Boolean? = null,
        positionOverride: Long? = null
    ) {
        val duration = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val currentPos = (positionOverride ?: exoPlayer.currentPosition).coerceAtLeast(0L)
        val buffered = exoPlayer.bufferedPosition.coerceAtLeast(currentPos)

        _snapshot.update {
            it.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING,
                isPlaying = isPlayingOverride ?: exoPlayer.isPlaying,
                isEnded = playbackState == Player.STATE_ENDED,
                currentPositionMs = currentPos,
                durationMs = duration,
                bufferedPositionMs = buffered
            )
        }
    }
}
