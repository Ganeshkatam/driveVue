package com.drivevue.tv.ui.splash

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueRedAccent
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary
import com.drivevue.feature.authentication.ui.TvAuthState

@Composable
fun TvSplashScreen(
    authState: TvAuthState,
    onAuthenticated: () -> Unit,
    onUnpaired: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(authState) {
        when (authState) {
            is TvAuthState.Initial -> Unit
            is TvAuthState.Authenticated,
            is TvAuthState.PairingSuccess -> onAuthenticated()
            is TvAuthState.PairingReady,
            is TvAuthState.Error -> onUnpaired()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "splash_pulse")
    val alpha by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
            .testTag("tv_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(modifier = Modifier.alpha(alpha)) {
                Text(
                    text = "DRIVE",
                    color = DriveVueTextPrimary,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "VUE",
                    color = DriveVueRedAccent,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Checking Google Drive pairing session...",
                color = DriveVueTextSecondary,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            CircularProgressIndicator(
                modifier = Modifier.size(32.dp),
                color = DriveVueRedAccent,
                strokeWidth = 3.dp
            )
        }
    }
}
