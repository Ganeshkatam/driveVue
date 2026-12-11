package com.drivevue.feature.details

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.ui.theme.DriveVueTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MovieDetailsTest {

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
    fun fixMatchWorkflowSearchesAndAppliesManualCorrection() = runTest(testDispatcher) {
        val driveDao = DetailsFakeDriveDao(
            listOf(DriveFileEntity("f1", "Dune.1984.mkv", "video/x-matroska", 2_000_000_000L))
        )
        val metadataRepo = DetailsFakeMetadataRepo()
        val progressDao = DetailsFakeWatchProgressDao()

        val vm = MovieDetailsViewModel("f1", driveDao, metadataRepo, progressDao)
        advanceUntilIdle()

        vm.openFixMatch()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isFixMatchOpen)
        assertEquals(1, vm.uiState.value.candidates.size)

        vm.selectCandidate(438631)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isFixMatchOpen)
        assertEquals(438631, metadataRepo.appliedTmdbId)
        assertEquals("Matched as Dune (2021)", vm.uiState.value.actionMessage)
    }

    @Test
    fun detailsScreenShowsResumeStartOverAndFixMatchActions() {
        var playStartFromBeginning: Boolean? = null
        var fixMatchOpened = false
        val item = MovieCatalogItem(
            driveFileId = "f1",
            fileName = "Dune.2021.1080p.mkv",
            mimeType = "video/x-matroska",
            sizeBytes = 3_200_000_000L,
            modifiedTimeEpochMs = 100L,
            driveId = null,
            title = "Dune",
            originalTitle = null,
            overview = "Paul Atreides travels to Arrakis.",
            releaseYear = 2021,
            runtimeMinutes = 155,
            posterUrl = null,
            backdropUrl = null,
            voteAverage = 8.0,
            popularity = 90.0,
            genres = listOf("Sci-Fi", "Adventure"),
            resolution = "1080p",
            container = "MKV",
            codecHint = "x265",
            matchStatus = MatchStatus.MATCHED,
            matchConfidence = 0.95,
            isManualOverride = false,
            watchPositionMs = 125_000L,
            watchDurationMs = 7_200_000L
        )

        composeRule.setContent {
            DriveVueTheme {
                MovieDetailsScreen(
                    state = MovieDetailsUiState(item = item, isLoading = false),
                    onPlayClick = { _, startFresh -> playStartFromBeginning = startFresh },
                    onBackClick = {},
                    onOpenFixMatch = { fixMatchOpened = true },
                    onCloseFixMatch = {},
                    onFixMatchQueryChange = {},
                    onSearchCandidates = {},
                    onSelectCandidate = {},
                    onResetManualMatch = {},
                    onClearProgress = {}
                )
            }
        }

        composeRule.onAllNodesWithText("Dune")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Resume 2:05").assertIsDisplayed()
        composeRule.onNodeWithTag("details_play_btn").performClick()
        assertEquals(false, playStartFromBeginning)

        composeRule.onNodeWithTag("details_restart_btn").performClick()
        assertEquals(true, playStartFromBeginning)

        composeRule.onNodeWithTag("details_fix_match_btn").performClick()
        assertTrue(fixMatchOpened)
    }

    @Test
    fun offlineDetailsShowsOfflineNoticeAndDisablesFixMatch() {
        var fixMatchOpened = false
        val item = MovieCatalogItem(
            driveFileId = "f1",
            fileName = "Dune.2021.1080p.mkv",
            mimeType = "video/x-matroska",
            sizeBytes = 3_200_000_000L,
            modifiedTimeEpochMs = 100L,
            driveId = null,
            title = "Dune",
            originalTitle = null,
            overview = "Cached offline synopsis.",
            releaseYear = 2021,
            runtimeMinutes = 155,
            posterUrl = null,
            backdropUrl = null,
            voteAverage = 8.0,
            popularity = 90.0,
            genres = listOf("Sci-Fi"),
            resolution = "1080p",
            container = "MKV",
            codecHint = "x265",
            matchStatus = MatchStatus.MATCHED,
            matchConfidence = 0.95,
            isManualOverride = false
        )

        composeRule.setContent {
            DriveVueTheme {
                MovieDetailsScreen(
                    state = MovieDetailsUiState(item = item, isLoading = false, isOnline = false),
                    onPlayClick = { _, _ -> },
                    onBackClick = {},
                    onOpenFixMatch = { fixMatchOpened = true },
                    onCloseFixMatch = {},
                    onFixMatchQueryChange = {},
                    onSearchCandidates = {},
                    onSelectCandidate = {},
                    onResetManualMatch = {},
                    onClearProgress = {}
                )
            }
        }

        composeRule.onNodeWithTag("details_offline_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("details_fix_match_btn").performClick()
        assertFalse(fixMatchOpened)
    }
}

private class DetailsFakeDriveDao(
    initial: List<DriveFileEntity>
) : DriveFileDao {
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

private class DetailsFakeWatchProgressDao : WatchProgressDao {
    private val flow = MutableStateFlow<WatchProgressEntity?>(null)
    override fun observeAll(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?> = flow.asStateFlow()
    override suspend fun getByFileId(driveFileId: String): WatchProgressEntity? = flow.value
    override suspend fun upsert(progress: WatchProgressEntity) { flow.value = progress }
    override suspend fun deleteByFileId(driveFileId: String) { flow.value = null }
    override suspend fun pruneOrphanedProgress(): Int = 0
    override suspend fun clearAll() { flow.value = null }
}

private class DetailsFakeMetadataRepo : MetadataRepository {
    var appliedTmdbId: Int? = null
    private val movieFlow = MutableStateFlow<MovieMetadata?>(null)

    override fun observeMovies(): Flow<List<MovieMetadata>> = movieFlow.map { listOfNotNull(it) }
    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> = movieFlow.asStateFlow()
    override fun observeGenres(): Flow<Map<Int, String>> = MutableStateFlow(emptyMap())
    override fun matchAndCacheLibrary(files: List<DriveFileEntity>, forceRefresh: Boolean): Flow<MetadataSyncProgress> = emptyFlow()
    override suspend fun searchManualCandidates(query: String, year: Int?): NetworkResult<List<TmdbMovieCandidate>> {
        return NetworkResult.Success(
            listOf(
                TmdbMovieCandidate(
                    tmdbId = 438631,
                    title = "Dune (2021)",
                    originalTitle = "Dune",
                    overview = "Modern adaptation",
                    releaseDate = "2021-09-15",
                    releaseYear = 2021,
                    posterPath = "/dune.jpg",
                    backdropPath = "/dune_bg.jpg",
                    genreIds = listOf(878),
                    voteAverage = 7.8,
                    popularity = 92.0,
                    confidence = 0.91
                )
            )
        )
    }
    override suspend fun applyManualCorrection(driveFileId: String, tmdbMovieId: Int): NetworkResult<MovieMetadata> {
        appliedTmdbId = tmdbMovieId
        val updated = MovieMetadata(
            driveFileId = driveFileId,
            tmdbId = tmdbMovieId,
            normalizedTitle = "Dune",
            parsedYear = 2021,
            resolution = "1080p",
            container = "MKV",
            codecHint = "x265",
            title = "Dune (2021)",
            originalTitle = "Dune",
            overview = "Modern adaptation",
            releaseDate = "2021-09-15",
            releaseYear = 2021,
            runtimeMinutes = 155,
            posterPath = "/dune.jpg",
            backdropPath = "/dune_bg.jpg",
            voteAverage = 7.8,
            popularity = 92.0,
            genres = listOf("Sci-Fi"),
            matchConfidence = 1.0,
            matchStatus = MatchStatus.MANUAL_OVERRIDE,
            isManualOverride = true,
            updatedAtEpochMs = 1L
        )
        movieFlow.value = updated
        return NetworkResult.Success(updated)
    }
    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not implemented")
    override suspend fun getMovie(driveFileId: String): MovieMetadata? = movieFlow.value
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = listOfNotNull(movieFlow.value)
    override suspend fun pruneOrphanedMetadata(): Int = 0
    override suspend fun clearMetadata() { movieFlow.value = null }
}
