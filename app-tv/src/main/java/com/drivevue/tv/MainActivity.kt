package com.drivevue.tv

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.drivevue.feature.authentication.ui.TvAuthViewModel
import com.drivevue.tv.ui.login.TvLoginScreen
import com.drivevue.tv.ui.theme.DriveVueDarkBg
import com.drivevue.tv.ui.theme.DriveVueTvTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: TvAuthViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as DriveVueTvApp
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TvAuthViewModel(
                    secureTokenStorage = app.secureTokenStorage,
                    tokenBrokerServer = app.tokenBrokerServer,
                    tokenRevocationManager = app.tokenRevocationManager
                ) as T
            }
        })[TvAuthViewModel::class.java]

        setContent {
            DriveVueTvTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DriveVueDarkBg
                ) {
                    val state by viewModel.uiState.collectAsState()

                    TvLoginScreen(
                        state = state,
                        onRefreshCode = { viewModel.refreshCode() },
                        onDisconnect = { viewModel.disconnect() },
                        onEnterLibrary = {
                            Toast.makeText(this, "Entering DriveVue Library...", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }
}

