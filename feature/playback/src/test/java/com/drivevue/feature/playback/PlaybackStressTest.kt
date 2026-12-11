package com.drivevue.feature.playback

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.feature.playback.data.WatchProgressTracker
import com.drivevue.feature.playback.domain.model.PlaybackErrorCategory
import com.drivevue.feature.playback.domain.model.PlaybackGuidanceError
import com.drivevue.feature.playback.player.PlaybackEngine
import com.drivevue.feature.playback.player.PlaybackEngineSnapshot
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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackStressTest {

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
    fun recoversFromNetworkInterruptionSavingResumeOffsetAndMarkingCompleteAtEnd() = runTest(testDispatcher) {
        val driveDao = StressDriveDao(listOf(DriveFileEntity("f_stress", "Interstellar.2014.4K.mkv", "video/x-matroska")))
        val progressDao = InMemoryWatchProgressDao()
        val engine = StressPlaybackEngine()

        val vm = PlaybackViewModel(
            driveFileId = "f_stress",
            startFromBeginning = false,
            driveFileDao = driveDao,
            metadataRepository = StressMetadataRepo(),
            watchProgressTracker = WatchProgressTracker(progressDao),
            tokenProvider = { "valid_token" },
            playbackEngine = engine,
            enableTimelinePolling = false
        )
        advanceUntilIdle()

        // Rapid seek stress forward/backward
        repeat(6) { vm.seekForward() }
        repeat(2) { vm.seekBackward() }
        advanceUntilIdle()
        assertEquals(40_000L, engine.snapshot.value.currentPositionMs)

        // Simulate mid-stream Range network failure
        engine.emitNetworkInterruption()
        advanceUntilIdle()
        assertEquals(PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE, vm.uiState.value.error?.category)
        assertTrue(vm.uiState.value.error?.canRetry == true)
        assertEquals(40_000L, progressDao.getByFileId("f_stress")?.positionMs)

        // Retry recovers cleanly at exact saved offset 40_000ms
        vm.retryPlayback()
        advanceUntilIdle()
        assertNull(vm.uiState.value.error)
        assertEquals(40_000L, engine.lastRetryPositionMs)

        // Finish playback -> persists completed = true
        engine.emitEnded()
        advanceUntilIdle()
        val completed = progressDao.getByFileId("f_stress")
        assertNotNull(completed)
        assertTrue(completed!!.isCompleted)

        vm.stopPlayback()
    }
}

private class StressPlaybackEngine : PlaybackEngine {
    private val _snapshot = MutableStateFlow(PlaybackEngineSnapshot())
    override val snapshot: StateFlow<PlaybackEngineSnapshot> = _snapshot.asStateFlow()
    var lastRetryPositionMs: Long = -1L

    override fun prepare(
        mediaUri: String,
        mimeType: String?,
        startPositionMs: Long,
        containerHint: String?,
        codecHint: String?
    ) {
        _snapshot.update {
            it.copy(
                isBuffering = false,
                isPlaying = true,
                currentPositionMs = startPositionMs,
                durationMs = 1_000_000L
            )
        }
    }

    fun emitNetworkInterruption() {
        _snapshot.update {
            it.copy(
                isPlaying = false,
                error = PlaybackGuidanceError(
                    category = PlaybackErrorCategory.NETWORK_OR_SEEK_FAILURE,
                    title = "Streaming Connection Interrupted",
                    message = "Connection lost during byte-range seek.",
                    guidanceSteps = listOf("Retry"),
                    canRetry = true
                )
            )
        }
    }

    fun emitEnded() {
        _snapshot.update {
            it.copy(
                isPlaying = false,
                isEnded = true,
                currentPositionMs = it.durationMs,
                error = null
            )
        }
    }

    override fun refreshTimeline() {}
    override fun play() { _snapshot.update { it.copy(isPlaying = true) } }
    override fun pause() { _snapshot.update { it.copy(isPlaying = false) } }
    override fun seekTo(positionMs: Long) {
        _snapshot.update { it.copy(currentPositionMs = positionMs.coerceIn(0L, it.durationMs)) }
    }
    override fun seekBy(deltaMs: Long) { seekTo(_snapshot.value.currentPositionMs + deltaMs) }
    override fun setPlaybackSpeed(speed: Float) { _snapshot.update { it.copy(playbackSpeed = speed) } }
    override fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {}
    override fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {}
    override fun disableSubtitles() {}
    override fun retry(startPositionMs: Long) {
        lastRetryPositionMs = startPositionMs
        _snapshot.update {
            it.copy(
                isPlaying = true,
                currentPositionMs = startPositionMs,
                error = null
            )
        }
    }
    override fun release() {}
}

private class StressDriveDao(initial: List<DriveFileEntity>) : DriveFileDao {
    private val flow = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<DriveFileEntity>> = flow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = flow.value
    override suspend fun getById(fileId: String): DriveFileEntity? = flow.value.firstOrNull { it.fileId == fileId }
    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> = emptyList()
    override suspend fun count(): Int = flow.value.size
    override suspend fun upsertAll(files: List<DriveFileEntity>) {}
    override suspend fun deleteByIds(fileIds: List<String>) {}
    override suspend fun clearAll() {}
    override fun observeSyncState(syncKey: String): Flow<SyncStateEntity?> = MutableStateFlow(null)
    override suspend fun getSyncState(syncKey: String): SyncStateEntity? = null
    override suspend fun upsertSyncState(state: SyncStateEntity) {}
    override suspend fun clearSyncState() {}
}

private class StressMetadataRepo : MetadataRepository {
    override fun observeMovies(): Flow<List<MovieMetadata>> = MutableStateFlow(emptyList())
    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> = MutableStateFlow(null)
    override fun observeGenres(): Flow<Map<Int, String>> = MutableStateFlow(emptyMap())
    override fun matchAndCacheLibrary(files: List<DriveFileEntity>, forceRefresh: Boolean): Flow<MetadataSyncProgress> = emptyFlow()
    override suspend fun searchManualCandidates(query: String, year: Int?): NetworkResult<List<TmdbMovieCandidate>> =
        NetworkResult.Success(emptyList())
    override suspend fun applyManualCorrection(driveFileId: String, tmdbMovieId: Int): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun getMovie(driveFileId: String): MovieMetadata? = null
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = emptyList()
    override suspend fun pruneOrphanedMetadata(): Int = 0
    override suspend fun clearMetadata() {}
}
