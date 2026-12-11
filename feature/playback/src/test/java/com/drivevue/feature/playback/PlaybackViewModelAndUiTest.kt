package com.drivevue.feature.playback

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.ui.theme.DriveVueTheme
import com.drivevue.core.network.util.FixedNetworkMonitor
import com.drivevue.feature.playback.data.WatchProgressTracker
import com.drivevue.feature.playback.domain.model.MediaTrackOption
import com.drivevue.feature.playback.domain.model.PlaybackErrorCategory
import com.drivevue.feature.playback.domain.model.PlaybackGuidanceError
import com.drivevue.feature.playback.domain.model.PlaybackPanel
import com.drivevue.feature.playback.domain.model.PlaybackUiState
import com.drivevue.feature.playback.player.PlaybackEngine
import com.drivevue.feature.playback.player.PlaybackEngineSnapshot
import com.drivevue.feature.playback.presentation.PlaybackScreen
import com.drivevue.feature.playback.presentation.PlaybackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp")
class PlaybackViewModelAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun preparesDriveStreamAtSavedResumePositionAndPersistsUpdates() = runTest(testDispatcher) {
        val driveDao = PlaybackFakeDriveDao(
            listOf(DriveFileEntity("f1", "Dune.2021.1080p.mkv", "video/x-matroska"))
        )
        val progressDao = InMemoryWatchProgressDao().apply {
            seed(WatchProgressEntity("f1", positionMs = 90_000L, durationMs = 7_200_000L, isCompleted = false))
        }
        val engine = FakePlaybackEngine()

        val vm = PlaybackViewModel(
            driveFileId = "f1",
            startFromBeginning = false,
            driveFileDao = driveDao,
            metadataRepository = PlaybackFakeMetadataRepo(movie("f1", "Dune")),
            watchProgressTracker = WatchProgressTracker(progressDao),
            tokenProvider = { "valid_token" },
            playbackEngine = engine,
            enableTimelinePolling = false
        )

        advanceUntilIdle()

        assertEquals(
            "https://www.googleapis.com/drive/v3/files/f1?alt=media&supportsAllDrives=true",
            engine.preparedUri
        )
        assertEquals(90_000L, engine.preparedStartPos)
        assertEquals(90_000L, vm.uiState.value.resumedFromMs)

        vm.seekForward()
        advanceUntilIdle()
        assertEquals(100_000L, engine.snapshot.value.currentPositionMs)

        val saved = progressDao.getByFileId("f1")
        assertNotNull(saved)
        assertEquals(100_000L, saved!!.positionMs)

        vm.setPlaybackSpeed(1.5f)
        assertEquals(1.5f, engine.snapshot.value.playbackSpeed)

        vm.stopPlayback()
    }

    @Test
    fun missingAccessTokenSurfacesAuthExpiredGuidanceBeforePrepare() = runTest(testDispatcher) {
        val driveDao = PlaybackFakeDriveDao(
            listOf(DriveFileEntity("f1", "Arrival.2016.mp4", "video/mp4"))
        )
        val engine = FakePlaybackEngine()

        val vm = PlaybackViewModel(
            driveFileId = "f1",
            startFromBeginning = false,
            driveFileDao = driveDao,
            metadataRepository = PlaybackFakeMetadataRepo(),
            watchProgressTracker = WatchProgressTracker(InMemoryWatchProgressDao()),
            tokenProvider = { null },
            playbackEngine = engine,
            enableTimelinePolling = false
        )

        advanceUntilIdle()

        assertEquals(PlaybackErrorCategory.AUTH_EXPIRED, vm.uiState.value.error?.category)
        assertTrue(vm.uiState.value.error?.requiresReauth == true)
        assertEquals(null, engine.preparedUri)
    }

    @Test
    fun offlineDeviceSurfacesOfflineGuidanceBeforePrepare() = runTest(testDispatcher) {
        val driveDao = PlaybackFakeDriveDao(
            listOf(DriveFileEntity("f1", "Arrival.2016.mp4", "video/mp4"))
        )
        val engine = FakePlaybackEngine()

        val vm = PlaybackViewModel(
            driveFileId = "f1",
            startFromBeginning = false,
            driveFileDao = driveDao,
            metadataRepository = PlaybackFakeMetadataRepo(),
            watchProgressTracker = WatchProgressTracker(InMemoryWatchProgressDao()),
            tokenProvider = { "valid_token" },
            playbackEngine = engine,
            networkMonitor = FixedNetworkMonitor(initialOnline = false),
            enableTimelinePolling = false
        )

        advanceUntilIdle()

        assertEquals(PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE, vm.uiState.value.error?.category)
        assertTrue(vm.uiState.value.error?.title?.contains("Offline") == true)
        assertEquals(null, engine.preparedUri)
    }

    @Test
    fun playbackScreenShowsHudControlsPanelsAndErrorOverlay() {
        var seekForwardCalled = false
        var selectedSpeed: Float? = null
        var disabledSubtitles = false
        var openedPanel: PlaybackPanel? = null

        val audio = MediaTrackOption("a0", 0, 0, "English • AC-3 • 5.1", "en", "audio/ac3", 6, true, true)
        val sub = MediaTrackOption("s0", 1, 0, "English • SRT", "en", "application/x-subrip", 0, false, true)

        composeRule.setContent {
            DriveVueTheme {
                PlaybackScreen(
                    state = PlaybackUiState(
                        driveFileId = "f1",
                        title = "Dune",
                        container = "MKV",
                        resolution = "1080p",
                        codecHint = "x265",
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = true,
                        currentPositionMs = 125_000L,
                        durationMs = 7_200_000L,
                        resumedFromMs = 120_000L,
                        audioTracks = listOf(audio),
                        subtitleTracks = listOf(sub),
                        activePanel = PlaybackPanel.SPEED
                    ),
                    player = null,
                    onTogglePlayPause = {},
                    onSeekBackward = {},
                    onSeekForward = { seekForwardCalled = true },
                    onSetSpeed = { selectedSpeed = it },
                    onSelectAudioTrack = { _, _ -> },
                    onSelectSubtitleTrack = { _, _ -> },
                    onDisableSubtitles = { disabledSubtitles = true },
                    onTogglePanel = { openedPanel = it },
                    onClosePanel = {},
                    onShowHud = {},
                    onHideHud = {},
                    onRetry = {},
                    onReplay = {},
                    onReconnectAccount = {},
                    onBackClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("playback_hud").assertIsDisplayed()
        composeRule.onNodeWithText("Dune").assertIsDisplayed()
        composeRule.onNodeWithText("Resumed 2:00").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_forward_btn").performClick()
        assertTrue(seekForwardCalled)

        composeRule.onNodeWithTag("speed_option_1.5").performClick()
        assertEquals(1.5f, selectedSpeed)

        composeRule.onNodeWithTag("playback_subtitles_btn").performClick()
        assertEquals(PlaybackPanel.SUBTITLES, openedPanel)
    }

    @Test
    fun playbackScreenRendersErrorGuidanceActions() {
        var retried = false
        composeRule.setContent {
            DriveVueTheme {
                PlaybackScreen(
                    state = PlaybackUiState(
                        driveFileId = "f1",
                        title = "Dune",
                        isLoading = false,
                        isBuffering = false,
                        error = PlaybackGuidanceError(
                            category = PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE,
                            title = "Streaming Connection Interrupted",
                            message = "Network interruption during Range seek.",
                            guidanceSteps = listOf("Check Wi-Fi and press Retry."),
                            canRetry = true
                        )
                    ),
                    player = null,
                    onTogglePlayPause = {},
                    onSeekBackward = {},
                    onSeekForward = {},
                    onSetSpeed = {},
                    onSelectAudioTrack = { _, _ -> },
                    onSelectSubtitleTrack = { _, _ -> },
                    onDisableSubtitles = {},
                    onTogglePanel = {},
                    onClosePanel = {},
                    onShowHud = {},
                    onHideHud = {},
                    onRetry = { retried = true },
                    onReplay = {},
                    onReconnectAccount = {},
                    onBackClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("playback_error_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("playback_error_retry_btn").performClick()
        assertTrue(retried)
    }

    private fun movie(id: String, title: String) = MovieMetadata(
        driveFileId = id,
        tmdbId = 438631,
        normalizedTitle = title,
        parsedYear = 2021,
        resolution = "1080p",
        container = "MKV",
        codecHint = "x265",
        title = title,
        originalTitle = title,
        overview = null,
        releaseDate = "2021-09-15",
        releaseYear = 2021,
        runtimeMinutes = 155,
        posterPath = null,
        backdropPath = null,
        voteAverage = 8.0,
        popularity = 90.0,
        genres = listOf("Sci-Fi"),
        matchConfidence = 0.95,
        matchStatus = MatchStatus.MATCHED,
        isManualOverride = false,
        updatedAtEpochMs = 1L
    )
}

private class FakePlaybackEngine : PlaybackEngine {
    private val _snapshot = MutableStateFlow(PlaybackEngineSnapshot())
    override val snapshot: StateFlow<PlaybackEngineSnapshot> = _snapshot.asStateFlow()

    var preparedUri: String? = null
    var preparedStartPos: Long = 0L

    override fun prepare(
        mediaUri: String,
        mimeType: String?,
        startPositionMs: Long,
        containerHint: String?,
        codecHint: String?
    ) {
        preparedUri = mediaUri
        preparedStartPos = startPositionMs
        _snapshot.update {
            it.copy(
                isBuffering = false,
                isPlaying = true,
                currentPositionMs = startPositionMs,
                durationMs = 7_200_000L
            )
        }
    }

    override fun refreshTimeline() {}
    override fun play() { _snapshot.update { it.copy(isPlaying = true) } }
    override fun pause() { _snapshot.update { it.copy(isPlaying = false) } }
    override fun seekTo(positionMs: Long) {
        _snapshot.update { it.copy(currentPositionMs = positionMs.coerceIn(0L, it.durationMs)) }
    }
    override fun seekBy(deltaMs: Long) {
        seekTo(_snapshot.value.currentPositionMs + deltaMs)
    }
    override fun setPlaybackSpeed(speed: Float) {
        _snapshot.update { it.copy(playbackSpeed = speed) }
    }
    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {}
    override fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        _snapshot.update { it.copy(subtitlesDisabled = false) }
    }
    override fun disableSubtitles() {
        _snapshot.update { it.copy(subtitlesDisabled = true) }
    }
    override fun retry(startPositionMs: Long) {}
    override fun release() {}
}

private class PlaybackFakeDriveDao(initial: List<DriveFileEntity>) : DriveFileDao {
    private val flow = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<DriveFileEntity>> = flow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = flow.value
    override suspend fun getById(fileId: String): DriveFileEntity? = flow.value.firstOrNull { it.fileId == fileId }
    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> = emptyList()
    override suspend fun count(): Int = flow.value.size
    override suspend fun upsertAll(files: List<DriveFileEntity>) { flow.value = files }
    override suspend fun deleteByIds(fileIds: List<String>) { flow.value = flow.value.filterNot { it.fileId in fileIds } }
    override suspend fun clearAll() { flow.value = emptyList() }
    override fun observeSyncState(syncKey: String): Flow<SyncStateEntity?> = MutableStateFlow(null)
    override suspend fun getSyncState(syncKey: String): SyncStateEntity? = null
    override suspend fun upsertSyncState(state: SyncStateEntity) {}
    override suspend fun clearSyncState() {}
}

private class PlaybackFakeMetadataRepo(private val movie: MovieMetadata? = null) : MetadataRepository {
    override fun observeMovies(): Flow<List<MovieMetadata>> = MutableStateFlow(listOfNotNull(movie))
    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> = MutableStateFlow(movie)
    override fun observeGenres(): Flow<Map<Int, String>> = MutableStateFlow(emptyMap())
    override fun matchAndCacheLibrary(files: List<DriveFileEntity>, forceRefresh: Boolean): Flow<MetadataSyncProgress> = emptyFlow()
    override suspend fun searchManualCandidates(query: String, year: Int?): NetworkResult<List<TmdbMovieCandidate>> =
        NetworkResult.Success(emptyList())
    override suspend fun applyManualCorrection(driveFileId: String, tmdbMovieId: Int): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun getMovie(driveFileId: String): MovieMetadata? = movie
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = listOfNotNull(movie)
    override suspend fun pruneOrphanedMetadata(): Int = 0
    override suspend fun clearMetadata() {}
}
