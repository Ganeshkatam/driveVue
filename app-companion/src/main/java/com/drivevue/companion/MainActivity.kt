package com.drivevue.companion

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.drivevue.companion.pairing.CompanionPairingViewModel
import com.drivevue.companion.ui.CompanionScreen
import com.drivevue.companion.ui.theme.CompanionDarkBg
import com.drivevue.companion.ui.theme.DriveVueCompanionTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: CompanionPairingViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as DriveVueCompanionApp
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CompanionPairingViewModel(
                    googleAuthManager = app.googleAuthManager,
                    pairingClient = app.companionPairingClient,
                    secureTokenStorage = app.secureTokenStorage,
                    pendingAuthStore = app.pendingAuthStore,
                    tokenRevocationManager = app.tokenRevocationManager,
                    defaultOAuthClientId = BuildConfig.GOOGLE_OAUTH_CLIENT_ID
                ) as T
            }
        })[CompanionPairingViewModel::class.java]

        handlePotentialOAuthIntent(intent)

        setContent {
            DriveVueCompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CompanionDarkBg
                ) {
                    val state by viewModel.state.collectAsState()

                    CompanionScreen(
                        state = state,
                        configuredClientId = BuildConfig.GOOGLE_OAUTH_CLIENT_ID,
                        onSignInGoogle = { clientId ->
                            val pending = viewModel.startGoogleOAuth(clientId) ?: return@CompanionScreen
                            launchOAuthBrowser(pending.authUriString)
                        },
                        onSignOut = {
                            viewModel.signOutAndRevoke()
                        },
                        onPairWithQrUri = { uri ->
                            viewModel.pairWithQrContent(uri)
                        },
                        onReset = {
                            viewModel.resetState()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePotentialOAuthIntent(intent)
    }

    private fun handlePotentialOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.path == "/oauth2redirect") {
            val uriString = data.toString()
            intent.data = null
            viewModel.handleOAuthRedirect(uriString)
        }
    }

    private fun launchOAuthBrowser(authUrl: String) {
        val uri = Uri.parse(authUrl)
        try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(this, uri)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: Exception) {
                viewModel.onBrowserLaunchFailed(
                    "Unable to open browser for Google OAuth: ${e.message ?: "No browser available"}"
                )
            }
        }
    }
}
