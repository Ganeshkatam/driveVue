package com.drivevue.feature.playback.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.metadata.parser.FilenameParser
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.drive.DriveAccessTokenProvider
import com.drivevue.core.network.util.FixedNetworkMonitor
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.feature.playback.data.DriveMediaDataSourceFactory
import com.drivevue.feature.playback.data.PlaybackErrorClassifier
import com.drivevue.feature.playback.data.WatchProgressTracker
import com.drivevue.feature.playback.domain.model.PlaybackPanel
import com.drivevue.feature.playback.domain.model.PlaybackUiState
import com.drivevue.feature.playback.player.PlaybackEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class PlaybackViewModel(
    private val driveFileId: String,
    private val startFromBeginning: Boolean,
    private val driveFileDao: DriveFileDao,
    private val metadataRepository: MetadataRepository,
    private val watchProgressTracker: WatchProgressTracker,
    private val tokenProvider: DriveAccessTokenProvider,
    private val playbackEngine: PlaybackEngine,
    private val networkMonitor: NetworkMonitor = FixedNetworkMonitor(true),
    private val filenameParser: FilenameParser = FilenameParser(),
    private val driveBaseUrl: String = "https://www.googleapis.com/drive/v3/",
    private val enableTimelinePolling: Boolean = true
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaybackUiState(driveFileId = driveFileId))
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private var timelineJob: Job? = null
    private var lastSavedAtMs: Long = 0L
    private var hasPreparedMedia = false
    private var endProgressRecorded = false

    init {
        observeEngineSnapshots()
        initializePlayback()
    }

    private fun observeEngineSnapshots() {
        playbackEngine.snapshot
            .onEach { snap ->
                _uiState.update { current ->
                    current.copy(
                        isBuffering = snap.isBuffering,
                        isPlaying = snap.isPlaying,
                        isEnded = snap.isEnded,
                        currentPositionMs = snap.currentPositionMs,
                        durationMs = snap.durationMs,
                        bufferedPositionMs = snap.bufferedPositionMs,
                        playbackSpeed = snap.playbackSpeed,
                        audioTracks = snap.audioTracks,
                        subtitleTracks = snap.subtitleTracks,
                        subtitlesDisabled = snap.subtitlesDisabled,
                        error = snap.error ?: current.error
                    )
                }

                if (snap.isEnded && !endProgressRecorded) {
                    endProgressRecorded = true
                    persistProgress(forceCompleted = true)
                } else if (!snap.isEnded) {
                    endProgressRecorded = false
                }
            }
            .launchIn(viewModelScope)
    }

    private fun initializePlayback() {
        viewModelScope.launch {
            val driveFile = driveFileDao.getById(driveFileId)
            val metadata = metadataRepository.getMovie(driveFileId)
            val parsed = driveFile?.let { filenameParser.parse(it.name) }

            val title = metadata?.title
                ?: parsed?.title?.takeIf { it.isNotBlank() }
                ?: driveFile?.name
                ?: driveFileId
            val fileName = driveFile?.name ?: metadata?.normalizedTitle ?: driveFileId
            val container = metadata?.container ?: parsed?.container
            val resolution = metadata?.resolution ?: parsed?.resolution
            val codecHint = metadata?.codecHint ?: parsed?.codecHint

            val resumePosition = watchProgressTracker.loadResumePositionMs(
                driveFileId = driveFileId,
                startFromBeginning = startFromBeginning
            )

            _uiState.update {
                it.copy(
                    title = title,
                    fileName = fileName,
                    container = container,
                    resolution = resolution,
                    codecHint = codecHint,
                    isLoading = false,
                    resumedFromMs = resumePosition.takeIf { pos -> pos > 0L },
                    currentPositionMs = resumePosition
                )
            }

            if (!networkMonitor.currentOnline()) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        error = PlaybackErrorClassifier.classifyOffline()
                    )
                }
                return@launch
            }

            val token = tokenProvider.getAccessToken()
            if (token.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        error = PlaybackErrorClassifier.classifyMissingToken()
                    )
                }
                return@launch
            }

            hasPreparedMedia = true
            playbackEngine.prepare(
                mediaUri = DriveMediaDataSourceFactory.buildMediaUrl(
                    fileId = driveFileId,
                    baseUrl = driveBaseUrl
                ),
                mimeType = driveFile?.mimeType,
                startPositionMs = resumePosition,
                containerHint = container,
                codecHint = codecHint
            )

            if (enableTimelinePolling) {
                startTimelineLoop()
            }
        }
    }

    private fun startTimelineLoop() {
        timelineJob?.cancel()
        timelineJob = viewModelScope.launch {
            while (isActive) {
                playbackEngine.refreshTimeline()
                val snap = playbackEngine.snapshot.value
                val now = System.currentTimeMillis()
                if (snap.isPlaying && now - lastSavedAtMs >= PROGRESS_SAVE_INTERVAL_MS) {
                    lastSavedAtMs = now
                    watchProgressTracker.saveProgress(
                        driveFileId = driveFileId,
                        positionMs = snap.currentPositionMs,
                        durationMs = snap.durationMs
                    )
                }
                delay(TIMELINE_POLL_MS)
            }
        }
    }

    fun togglePlayPause() {
        val snap = playbackEngine.snapshot.value
        if (snap.isEnded) {
            endProgressRecorded = false
            playbackEngine.seekTo(0L)
            playbackEngine.play()
        } else if (snap.isPlaying) {
            playbackEngine.pause()
            persistProgressAsync()
        } else {
            playbackEngine.play()
        }
        showHud()
    }

    fun seekForward() {
        playbackEngine.seekBy(SEEK_STEP_MS)
        persistProgressAsync()
        showHud()
    }

    fun seekBackward() {
        playbackEngine.seekBy(-SEEK_STEP_MS)
        persistProgressAsync()
        showHud()
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackEngine.setPlaybackSpeed(speed)
        _uiState.update { it.copy(activePanel = PlaybackPanel.NONE) }
        showHud()
    }

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        playbackEngine.selectAudioTrack(groupIndex, trackIndex)
        _uiState.update { it.copy(activePanel = PlaybackPanel.NONE) }
        showHud()
    }

    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        playbackEngine.selectSubtitleTrack(groupIndex, trackIndex)
        _uiState.update { it.copy(activePanel = PlaybackPanel.NONE) }
        showHud()
    }

    fun disableSubtitles() {
        playbackEngine.disableSubtitles()
        _uiState.update { it.copy(activePanel = PlaybackPanel.NONE) }
        showHud()
    }

    fun replayFromBeginning() {
        endProgressRecorded = false
        _uiState.update { it.copy(error = null, resumedFromMs = null) }
        playbackEngine.seekTo(0L)
        playbackEngine.play()
        showHud()
    }

    fun retryPlayback() {
        if (!networkMonitor.currentOnline()) {
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    error = PlaybackErrorClassifier.classifyOffline()
                )
            }
            return
        }

        val token = tokenProvider.getAccessToken()
        if (token.isNullOrBlank()) {
            _uiState.update {
                it.copy(error = PlaybackErrorClassifier.classifyMissingToken())
            }
            return
        }

        val currentPos = playbackEngine.snapshot.value.currentPositionMs
            .takeIf { it > 0L }
            ?: _uiState.value.currentPositionMs

        _uiState.update { it.copy(error = null, isBuffering = true) }
        if (hasPreparedMedia) {
            playbackEngine.retry(startPositionMs = currentPos)
        } else {
            val state = _uiState.value
            hasPreparedMedia = true
            playbackEngine.prepare(
                mediaUri = DriveMediaDataSourceFactory.buildMediaUrl(
                    fileId = driveFileId,
                    baseUrl = driveBaseUrl
                ),
                mimeType = null,
                startPositionMs = currentPos,
                containerHint = state.container,
                codecHint = state.codecHint
            )
            if (enableTimelinePolling) {
                startTimelineLoop()
            }
        }
    }

    fun showHud() {
        _uiState.update { it.copy(isHudVisible = true) }
    }

    fun hideHud() {
        _uiState.update { it.copy(isHudVisible = false, activePanel = PlaybackPanel.NONE) }
    }

    fun togglePanel(panel: PlaybackPanel) {
        _uiState.update { current ->
            val next = if (current.activePanel == panel) PlaybackPanel.NONE else panel
            current.copy(isHudVisible = true, activePanel = next)
        }
    }

    fun closePanel() {
        _uiState.update { it.copy(activePanel = PlaybackPanel.NONE) }
    }

    fun persistProgressBeforeExit() {
        val snap = playbackEngine.snapshot.value
        runBlocking {
            watchProgressTracker.saveProgress(
                driveFileId = driveFileId,
                positionMs = snap.currentPositionMs,
                durationMs = snap.durationMs,
                forceCompleted = snap.isEnded
            )
        }
    }

    private fun persistProgressAsync() {
        viewModelScope.launch {
            persistProgress(forceCompleted = false)
        }
    }

    private suspend fun persistProgress(forceCompleted: Boolean) {
        val snap = playbackEngine.snapshot.value
        watchProgressTracker.saveProgress(
            driveFileId = driveFileId,
            positionMs = snap.currentPositionMs,
            durationMs = snap.durationMs,
            forceCompleted = forceCompleted
        )
    }

    fun stopPlayback() {
        timelineJob?.cancel()
        timelineJob = null
        persistProgressBeforeExit()
        playbackEngine.release()
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
        private const val TIMELINE_POLL_MS = 500L
        private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L

        val SUPPORTED_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}
