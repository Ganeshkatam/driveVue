package com.drivevue.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.ui.theme.DriveVueTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp")
class HomeScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsEmptyLibraryGuidanceAndTriggersRescanCallbacks() {
        var rescanSharedFlag: Boolean? = null

        composeRule.setContent {
            DriveVueTheme {
                HomeScreen(
                    state = HomeUiState(hasCompletedInitialLoad = true),
                    onMovieClick = {},
                    onPlayMovie = {},
                    onSearchClick = {},
                    onSettingsClick = {},
                    onRescanClick = { rescanSharedFlag = it },
                    onRetryMetadataClick = {},
                    onReconnectAccountClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("empty_library_state").assertIsDisplayed()
        composeRule.onNodeWithText("No Videos Found in Google Drive").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_rescan_btn").performClick()
        assertEquals(false, rescanSharedFlag)

        composeRule.onNodeWithTag("empty_shared_drives_btn").performClick()
        assertEquals(true, rescanSharedFlag)
    }

    @Test
    fun showsHeroBannerContinueWatchingAndGenreRows() {
        var clickedMovieId: String? = null
        var searchClicked = false
        val item = MovieCatalogItem(
            driveFileId = "f1",
            fileName = "Dune.2021.1080p.mkv",
            mimeType = "video/x-matroska",
            sizeBytes = 4_000_000_000L,
            modifiedTimeEpochMs = 100L,
            driveId = null,
            title = "Dune",
            originalTitle = "Dune",
            overview = "A mythic journey.",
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
            matchConfidence = 0.96,
            isManualOverride = false,
            watchPositionMs = 600_000L,
            watchDurationMs = 7_200_000L
        )

        composeRule.setContent {
            DriveVueTheme {
                HomeScreen(
                    state = HomeUiState(
                        allItems = listOf(item),
                        heroItem = item,
                        continueWatching = listOf(item),
                        recentlyAdded = listOf(item),
                        popularMovies = listOf(item),
                        genreRows = listOf(MovieRow("genre_sci_fi", "Sci-Fi", listOf(item))),
                        hasCompletedInitialLoad = true
                    ),
                    onMovieClick = { clickedMovieId = it.driveFileId },
                    onPlayMovie = {},
                    onSearchClick = { searchClicked = true },
                    onSettingsClick = {},
                    onRescanClick = {},
                    onRetryMetadataClick = {},
                    onReconnectAccountClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("hero_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Continue Watching").assertIsDisplayed()
        composeRule.onNodeWithTag("home_rows_list").performScrollToKey("row_recently_added")
        composeRule.onNodeWithText("Recently Added").assertIsDisplayed()
        composeRule.onNodeWithTag("home_rows_list").performScrollToKey("genre_sci_fi")
        composeRule.onNodeWithText("Sci-Fi").assertIsDisplayed()

        composeRule.onNodeWithTag("home_rows_list").performScrollToKey("hero_f1")
        composeRule.onNodeWithTag("hero_details_btn").performClick()
        assertEquals("f1", clickedMovieId)

        composeRule.onNodeWithTag("nav_search_btn").performClick()
        assertTrue(searchClicked)
    }

    @Test
    fun showsOfflineModeBadgeAndBannerWhilePreservingCachedRows() {
        val item = MovieCatalogItem(
            driveFileId = "f1",
            fileName = "Dune.2021.mkv",
            mimeType = "video/x-matroska",
            sizeBytes = 2_000_000_000L,
            modifiedTimeEpochMs = 100L,
            driveId = null,
            title = "Dune",
            originalTitle = null,
            overview = "Cached offline synopsis",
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
            matchConfidence = 0.96,
            isManualOverride = false
        )

        composeRule.setContent {
            DriveVueTheme {
                HomeScreen(
                    state = HomeUiState(
                        allItems = listOf(item),
                        heroItem = item,
                        recentlyAdded = listOf(item),
                        isOnline = false,
                        hasCompletedInitialLoad = true
                    ),
                    onMovieClick = {},
                    onPlayMovie = {},
                    onSearchClick = {},
                    onSettingsClick = {},
                    onRescanClick = {},
                    onRetryMetadataClick = {},
                    onReconnectAccountClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("offline_mode_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("home_offline_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_banner").assertIsDisplayed()
    }
}
