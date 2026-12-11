package com.drivevue.feature.home

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.model.IncrementalSyncSummary
import com.drivevue.feature.library.domain.repository.DriveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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
    fun buildsHeroContinueWatchingRecentlyAddedPopularAndGenreRows() = runTest(testDispatcher) {
        val driveDao = TestDriveFileDao(
            listOf(
                DriveFileEntity("f1", "Dune.2021.1080p.mkv", "video/x-matroska", 4_000_000_000L, modifiedTimeEpochMs = 100L),
                DriveFileEntity("f2", "Interstellar.2014.4K.mp4", "video/mp4", 8_000_000_000L, modifiedTimeEpochMs = 300L),
                DriveFileEntity("f3", "HomeVideo.avi", "video/x-msvideo", 500_000_000L, modifiedTimeEpochMs = 200L)
            )
        )
        val metadataRepo = TestMetadataRepository(
            listOf(
                movie("f1", "Dune", popularity = 88.0, genres = listOf("Sci-Fi", "Adventure"), backdropPath = "/dune.jpg"),
                movie("f2", "Interstellar", popularity = 95.0, genres = listOf("Sci-Fi", "Drama"), backdropPath = "/interstellar.jpg"),
                movie("f3", "HomeVideo", popularity = null, genres = emptyList(), status = MatchStatus.UNMATCHED, backdropPath = null)
            )
        )
        val progressDao = TestWatchProgressDao(
            listOf(
                WatchProgressEntity("f1", positionMs = 1_800_000L, durationMs = 7_200_000L, isCompleted = false, lastWatchedAtEpochMs = 999L),
                WatchProgressEntity("f2", positionMs = 9_000_000L, durationMs = 9_000_000L, isCompleted = true, lastWatchedAtEpochMs = 500L)
            )
        )
        val driveRepo = TestDriveRepository(driveDao)

        val vm = HomeViewModel(driveRepo, driveDao, metadataRepo, progressDao)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(3, state.allItems.size)
        assertEquals("f1", state.heroItem?.driveFileId)
        assertEquals(listOf("f1"), state.continueWatching.map { it.driveFileId })
        assertEquals(listOf("f2", "f3", "f1"), state.recentlyAdded.map { it.driveFileId })
        assertEquals(listOf("f2", "f1"), state.popularMovies.map { it.driveFileId })
        assertEquals(listOf("Sci-Fi", "Adventure", "Drama"), state.genreRows.map { it.title })
        assertEquals(listOf("f3"), state.unmatchedItems.map { it.driveFileId })
    }

    @Test
    fun refreshLibraryRunsDriveScanThenTriggersTmdbMetadataMatching() = runTest(testDispatcher) {
        val driveDao = TestDriveFileDao()
        val metadataRepo = TestMetadataRepository()
        val progressDao = TestWatchProgressDao()
        val driveRepo = TestDriveRepository(driveDao).apply {
            scanEmission = listOf(
                DriveScanProgress.ValidatingAuth,
                DriveScanProgress.ScanningPage("My Drive", 1, 1),
                DriveScanProgress.Completed(
                    videos = listOf(
                        DriveVideo("f10", "Arrival.2016.mkv", "video/x-matroska", 2_000_000L, null, 123L, null, null, null, null, emptyList(), null, true)
                    ),
                    sharedDrivesDiscovered = 0,
                    duplicatesSkipped = 0,
                    usedScopedRecovery = false
                )
            )
        }

        val vm = HomeViewModel(driveRepo, driveDao, metadataRepo, progressDao)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmptyLibrary)

        vm.refreshLibrary()
        advanceUntilIdle()

        assertTrue(metadataRepo.matchedCalled)
        assertFalse(vm.uiState.value.isBusy)
        assertFalse(vm.uiState.value.isEmptyLibrary)
        assertEquals(1, vm.uiState.value.allItems.size)
    }

    @Test
    fun unauthorizedDriveErrorSetsRequiresReauthAndPreservesEmptyGuidance() = runTest(testDispatcher) {
        val driveDao = TestDriveFileDao()
        val metadataRepo = TestMetadataRepository()
        val progressDao = TestWatchProgressDao()
        val driveRepo = TestDriveRepository(driveDao).apply {
            scanEmission = listOf(DriveScanProgress.Failed(DriveError.Unauthorized("Token revoked")))
        }

        val vm = HomeViewModel(driveRepo, driveDao, metadataRepo, progressDao)
        advanceUntilIdle()
        vm.refreshLibrary()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.requiresReauth)
        assertNotNull(state.driveError)
        assertTrue(state.isEmptyLibrary)
        assertFalse(metadataRepo.matchedCalled)
    }

    private fun movie(
        id: String,
        title: String,
        popularity: Double?,
        genres: List<String>,
        status: MatchStatus = MatchStatus.MATCHED,
        backdropPath: String?
    ) = MovieMetadata(
        driveFileId = id,
        tmdbId = if (status == MatchStatus.UNMATCHED) null else 100,
        normalizedTitle = title,
        parsedYear = 2021,
        resolution = "1080p",
        container = "MKV",
        codecHint = "x265",
        title = title,
        originalTitle = title,
        overview = "Synopsis for $title",
        releaseDate = "2021-01-01",
        releaseYear = 2021,
        runtimeMinutes = 120,
        posterPath = if (status == MatchStatus.UNMATCHED) null else "/poster.jpg",
        backdropPath = backdropPath,
        voteAverage = if (status == MatchStatus.UNMATCHED) null else 8.1,
        popularity = popularity,
        genres = genres,
        matchConfidence = if (status == MatchStatus.UNMATCHED) 0.0 else 0.95,
        matchStatus = status,
        isManualOverride = false,
        updatedAtEpochMs = 1L
    )
}

private class TestDriveFileDao(
    initial: List<DriveFileEntity> = emptyList()
) : DriveFileDao {
    private val map = LinkedHashMap<String, DriveFileEntity>().apply {
        initial.forEach { put(it.fileId, it) }
    }
    private val flow = MutableStateFlow(map.values.toList())
    private val syncFlow = MutableStateFlow<SyncStateEntity?>(null)

    override fun observeAll(): Flow<List<DriveFileEntity>> = flow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = map.values.toList()
    override suspend fun getById(fileId: String): DriveFileEntity? = map[fileId]
    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> = map.values.filter { it.driveId == driveId }
    override suspend fun count(): Int = map.size
    override suspend fun upsertAll(files: List<DriveFileEntity>) {
        files.forEach { map[it.fileId] = it }
        flow.value = map.values.toList()
    }
    override suspend fun deleteByIds(fileIds: List<String>) {
        fileIds.forEach { map.remove(it) }
        flow.value = map.values.toList()
    }
    override suspend fun clearAll() {
        map.clear()
        flow.value = emptyList()
    }
    override fun observeSyncState(syncKey: String): Flow<SyncStateEntity?> = syncFlow.asStateFlow()
    override suspend fun getSyncState(syncKey: String): SyncStateEntity? = syncFlow.value
    override suspend fun upsertSyncState(state: SyncStateEntity) { syncFlow.value = state }
    override suspend fun clearSyncState() { syncFlow.value = null }
}

private class TestWatchProgressDao(
    initial: List<WatchProgressEntity> = emptyList()
) : WatchProgressDao {
    private val map = LinkedHashMap<String, WatchProgressEntity>().apply {
        initial.forEach { put(it.driveFileId, it) }
    }
    private val flow = MutableStateFlow(map.values.toList())

    override fun observeAll(): Flow<List<WatchProgressEntity>> = flow.asStateFlow()
    override fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>> =
        flow.map { list -> list.filter { it.shouldShowInContinueWatching } }
    override fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?> =
        flow.map { list -> list.firstOrNull { it.driveFileId == driveFileId } }
    override suspend fun getByFileId(driveFileId: String): WatchProgressEntity? = map[driveFileId]
    override suspend fun upsert(progress: WatchProgressEntity) {
        map[progress.driveFileId] = progress
        flow.value = map.values.toList()
    }
    override suspend fun deleteByFileId(driveFileId: String) {
        map.remove(driveFileId)
        flow.value = map.values.toList()
    }
    override suspend fun pruneOrphanedProgress(): Int = 0
    override suspend fun clearAll() {
        map.clear()
        flow.value = emptyList()
    }
}

private class TestDriveRepository(
    private val dao: TestDriveFileDao
) : DriveRepository {
    var scanEmission: List<DriveScanProgress> = emptyList()

    override fun observeLibrary(): Flow<List<DriveVideo>> = dao.observeAll().map { emptyList() }
    override fun observeSyncState(): Flow<SyncStateEntity?> = dao.observeSyncState()
    override fun scanLibrary(discoverSharedDrivesExplicitly: Boolean): Flow<DriveScanProgress> = flow {
        for (event in scanEmission) {
            if (event is DriveScanProgress.Completed) {
                dao.commitCompletedScan(
                    event.videos.map {
                        DriveFileEntity(
                            fileId = it.id,
                            name = it.name,
                            mimeType = it.mimeType,
                            sizeBytes = it.sizeBytes,
                            modifiedTimeEpochMs = it.modifiedTimeEpochMs
                        )
                    },
                    SyncStateEntity(
                        syncKey = SyncStateEntity.LIBRARY_SYNC_KEY,
                        status = SyncStateEntity.STATUS_COMPLETED,
                        lastStartedAtEpochMs = 900L,
                        lastCompletedAtEpochMs = 1_000L,
                        syncedFileCount = event.videos.size
                    )
                )
            }
            emit(event)
        }
    }
    override suspend fun syncLibrary(discoverSharedDrivesExplicitly: Boolean): NetworkResult<List<DriveVideo>> =
        NetworkResult.Success(emptyList())
    override suspend fun syncIncremental(): NetworkResult<IncrementalSyncSummary> =
        NetworkResult.Success(IncrementalSyncSummary(0, 0, dao.count(), false, null))
    override suspend fun getVideoById(fileId: String): DriveVideo? = null
    override suspend fun getVideosByDriveId(driveId: String): List<DriveVideo> = emptyList()
    override suspend fun clearLibrary() = dao.clearLibraryAndSyncState()
}

private class TestMetadataRepository(
    initial: List<MovieMetadata> = emptyList()
) : MetadataRepository {
    private val flow = MutableStateFlow(initial)
    var matchedCalled = false

    override fun observeMovies(): Flow<List<MovieMetadata>> = flow.asStateFlow()
    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> =
        flow.map { list -> list.firstOrNull { it.driveFileId == driveFileId } }
    override fun observeGenres(): Flow<Map<Int, String>> = MutableStateFlow(emptyMap())
    override fun matchAndCacheLibrary(files: List<DriveFileEntity>, forceRefresh: Boolean): Flow<MetadataSyncProgress> = flow {
        matchedCalled = true
        emit(MetadataSyncProgress.Completed(files.size, files.size, 0, 0, 0))
    }
    override suspend fun searchManualCandidates(query: String, year: Int?): NetworkResult<List<TmdbMovieCandidate>> =
        NetworkResult.Success(emptyList())
    override suspend fun applyManualCorrection(driveFileId: String, tmdbMovieId: Int): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun getMovie(driveFileId: String): MovieMetadata? =
        flow.value.firstOrNull { it.driveFileId == driveFileId }
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = flow.value
    override suspend fun pruneOrphanedMetadata(): Int = 0
    override suspend fun clearMetadata() { flow.value = emptyList() }
}
