package com.drivevue.feature.search

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchTest {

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
    fun filtersCatalogByQueryAndGenreAndClearsFilters() = runTest(testDispatcher) {
        val driveDao = SearchFakeDriveDao(
            listOf(
                DriveFileEntity("f1", "Dune.2021.mkv", "video/x-matroska"),
                DriveFileEntity("f2", "The.Batman.2022.mp4", "video/mp4")
            )
        )
        val metadataRepo = SearchFakeMetadataRepo(
            listOf(
                movie("f1", "Dune", 2021, listOf("Sci-Fi", "Adventure")),
                movie("f2", "The Batman", 2022, listOf("Action", "Crime"))
            )
        )
        val vm = SearchViewModel(driveDao, metadataRepo, SearchFakeWatchDao())
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.results.size)

        vm.updateQuery("Batman")
        advanceUntilIdle()
        assertEquals(listOf("f2"), vm.uiState.value.results.map { it.driveFileId })

        vm.clearFilters()
        advanceUntilIdle()
        vm.selectGenre("Sci-Fi")
        advanceUntilIdle()
        assertEquals(listOf("f1"), vm.uiState.value.results.map { it.driveFileId })
    }

    @Test
    fun searchScreenRendersGenreChipsAndEmptyResultsAction() {
        var cleared = false

        composeRule.setContent {
            DriveVueTheme {
                SearchScreen(
                    state = SearchUiState(
                        query = "NonExistent",
                        availableGenres = listOf("Sci-Fi", "Action"),
                        results = emptyList(),
                        totalCatalogCount = 3
                    ),
                    onQueryChange = {},
                    onGenreSelect = {},
                    onClearFilters = { cleared = true },
                    onMovieClick = {},
                    onBackClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("search_empty_results").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Filters").performClick()
        assertTrue(cleared)
    }

    private fun movie(id: String, title: String, year: Int, genres: List<String>) = MovieMetadata(
        driveFileId = id,
        tmdbId = 1,
        normalizedTitle = title,
        parsedYear = year,
        resolution = "1080p",
        container = "MKV",
        codecHint = null,
        title = title,
        originalTitle = title,
        overview = null,
        releaseDate = "$year-01-01",
        releaseYear = year,
        runtimeMinutes = 120,
        posterPath = null,
        backdropPath = null,
        voteAverage = 8.0,
        popularity = 50.0,
        genres = genres,
        matchConfidence = 0.9,
        matchStatus = MatchStatus.MATCHED,
        isManualOverride = false,
        updatedAtEpochMs = 1L
    )
}

private class SearchFakeDriveDao(initial: List<DriveFileEntity>) : DriveFileDao {
    private val flow = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<DriveFileEntity>> = flow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = flow.value
    override suspend fun getById(fileId: String): DriveFileEntity? = null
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

private class SearchFakeWatchDao : WatchProgressDao {
    override fun observeAll(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?> = MutableStateFlow(null)
    override suspend fun getByFileId(driveFileId: String): WatchProgressEntity? = null
    override suspend fun upsert(progress: WatchProgressEntity) {}
    override suspend fun deleteByFileId(driveFileId: String) {}
    override suspend fun pruneOrphanedProgress(): Int = 0
    override suspend fun clearAll() {}
}

private class SearchFakeMetadataRepo(initial: List<MovieMetadata>) : MetadataRepository {
    private val flow = MutableStateFlow(initial)
    override fun observeMovies(): Flow<List<MovieMetadata>> = flow.asStateFlow()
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
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = flow.value
    override suspend fun pruneOrphanedMetadata(): Int = 0
    override suspend fun clearMetadata() {}
}
