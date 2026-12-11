package com.drivevue.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
                    secureTokenStorage = app.secureTokenStorage
                ) as T
            }
        })[CompanionPairingViewModel::class.java]

        setContent {
            DriveVueCompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CompanionDarkBg
                ) {
                    val state by viewModel.state.collectAsState()

                    CompanionScreen(
                        state = state,
                        onSignInGoogle = { email, name ->
                            viewModel.signInWithGoogle(email, name)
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
}

