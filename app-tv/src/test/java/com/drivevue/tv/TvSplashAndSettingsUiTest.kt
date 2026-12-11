package com.drivevue.tv

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.ui.theme.DriveVueTheme
import com.drivevue.feature.authentication.ui.TvAuthState
import com.drivevue.feature.home.HomeUiState
import com.drivevue.tv.ui.settings.TvSettingsScreen
import com.drivevue.tv.ui.splash.TvSplashScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp", application = Application::class)
class TvSplashAndSettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun splashNavigatesToHomeWhenAuthenticated() {
        var routedHome = false
        composeRule.setContent {
            DriveVueTheme {
                TvSplashScreen(
                    authState = TvAuthState.Authenticated(UserAccount("u1", "user@example.com", "Alex")),
                    onAuthenticated = { routedHome = true },
                    onUnpaired = {}
                )
            }
        }

        composeRule.onNodeWithTag("tv_splash_screen").assertIsDisplayed()
        assertTrue(routedHome)
    }

    @Test
    fun settingsDisconnectShowsConfirmationDialogAndInvokesDisconnectCallback() {
        var disconnected = false

        composeRule.setContent {
            DriveVueTheme {
                TvSettingsScreen(
                    user = UserAccount("u1", "cinema@example.com", "Ganesh"),
                    homeState = HomeUiState(sharedDriveCount = 2),
                    isTmdbConfigured = false,
                    onRescanMyDrive = {},
                    onScanSharedDrives = {},
                    onRefreshAllMetadata = {},
                    onDisconnectConfirmed = { disconnected = true },
                    onBackClick = {}
                )
            }
        }

        composeRule.onNodeWithText("cinema@example.com").assertIsDisplayed()
        composeRule.onNodeWithText("TMDB Key Not Set").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_disconnect_btn").performClick()

        composeRule.onNodeWithTag("disconnect_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("disconnect_confirm_btn").performClick()
        assertTrue(disconnected)
    }
}
