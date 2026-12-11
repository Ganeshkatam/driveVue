package com.drivevue.tv.ui.login

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.core.common.model.UserAccount
import com.drivevue.feature.authentication.ui.TvAuthState
import com.drivevue.tv.ui.theme.DriveVueCardBg
import com.drivevue.tv.ui.theme.DriveVueCardBorder
import com.drivevue.tv.ui.theme.DriveVueDarkBg
import com.drivevue.tv.ui.theme.DriveVueFocusRing
import com.drivevue.tv.ui.theme.DriveVueGold
import com.drivevue.tv.ui.theme.DriveVueRedAccent
import com.drivevue.tv.ui.theme.DriveVueRedHover
import com.drivevue.tv.ui.theme.DriveVueTextPrimary
import com.drivevue.tv.ui.theme.DriveVueTextSecondary

@Composable
fun TvLoginScreen(
    state: TvAuthState,
    onRefreshCode: () -> Unit,
    onDisconnect: () -> Unit,
    onEnterLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
            .padding(48.dp)
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tv_auth_screen"
        ) { targetState ->
            when (targetState) {
                is TvAuthState.Initial -> {
                    LoadingView()
                }
                is TvAuthState.PairingReady -> {
                    PairingView(
                        state = targetState,
                        onRefreshCode = onRefreshCode
                    )
                }
                is TvAuthState.PairingSuccess -> {
                    AuthenticatedView(
                        user = targetState.user,
                        isNewlyPaired = true,
                        onEnterLibrary = onEnterLibrary,
                        onDisconnect = onDisconnect
                    )
                }
                is TvAuthState.Authenticated -> {
                    AuthenticatedView(
                        user = targetState.user,
                        isNewlyPaired = false,
                        onEnterLibrary = onEnterLibrary,
                        onDisconnect = onDisconnect
                    )
                }
                is TvAuthState.Error -> {
                    ErrorView(
                        message = targetState.message,
                        onRetry = onRefreshCode
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingView(
    state: TvAuthState.PairingReady,
    onRefreshCode: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Column: Branding and Instructions
        Column(
            modifier = Modifier
                .weight(1.2f)
                .padding(end = 48.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "DRIVE",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    color = DriveVueTextPrimary,
                    letterSpacing = 2.sp
                )
                Text(
                    text = "VUE",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    color = DriveVueRedAccent,
                    letterSpacing = 2.sp
                )
            }

            Text(
                text = "Your Personal Cloud Cinema — Serverless Google Drive Streaming",
                fontSize = 18.sp,
                fontWeight = FontWeight.Normal,
                color = DriveVueTextSecondary,
                modifier = Modifier.padding(top = 8.dp, bottom = 32.dp)
            )

            // Step 1
            StepInstructionRow(
                stepNumber = "1",
                title = "Open DriveVue Companion",
                description = "Launch the DriveVue Companion application on your Android phone."
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Step 2
            StepInstructionRow(
                stepNumber = "2",
                title = "Scan the QR Code",
                description = "Point your phone camera at the screen or enter the 6-digit PIN below."
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Step 3
            StepInstructionRow(
                stepNumber = "3",
                title = "Stream Directly",
                description = "Grant read-only access to browse and stream your movies seamlessly."
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Fallback PIN and Action Buttons
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(DriveVueCardBg, RoundedCornerShape(8.dp))
                        .border(1.dp, DriveVueCardBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "PAIRING PIN: ",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DriveVueTextSecondary
                        )
                        Text(
                            text = state.pin.chunked(3).joinToString(" "),
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = DriveVueGold,
                            letterSpacing = 4.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(20.dp))

                DpadButton(
                    text = "Refresh QR Code",
                    onClick = onRefreshCode
                )
            }
        }

        // Right Column: QR Code Display Card
        Column(
            modifier = Modifier.weight(0.8f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .border(3.dp, DriveVueCardBorder, RoundedCornerShape(20.dp))
                    .padding(24.dp)
            ) {
                Image(
                    bitmap = state.qrBitmap.asImageBitmap(),
                    contentDescription = "Pairing QR Code",
                    modifier = Modifier.size(280.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF00E676))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "LAN Ready · ${state.ipAddress}:${state.port}",
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    color = DriveVueTextSecondary
                )
            }
        }
    }
}

@Composable
private fun StepInstructionRow(
    stepNumber: String,
    title: String,
    description: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(DriveVueRedAccent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = DriveVueTextPrimary
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column {
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = DriveVueTextPrimary
            )
            Text(
                text = description,
                fontSize = 14.sp,
                color = DriveVueTextSecondary
            )
        }
    }
}

@Composable
private fun AuthenticatedView(
    user: UserAccount,
    isNewlyPaired: Boolean,
    onEnterLibrary: () -> Unit,
    onDisconnect: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(DriveVueRedAccent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = user.displayName.take(1).ifBlank { user.email.take(1) }.uppercase(),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = DriveVueTextPrimary
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = if (isNewlyPaired) "Pairing Successful!" else "Welcome Back,",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = DriveVueTextPrimary
        )

        Text(
            text = user.displayName.ifBlank { user.email },
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            color = DriveVueGold,
            modifier = Modifier.padding(top = 4.dp)
        )

        Text(
            text = "Connected Google Account: ${user.email}",
            fontSize = 14.sp,
            color = DriveVueTextSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 32.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            DpadButton(
                text = "Enter Cinema Library",
                isPrimary = true,
                onClick = onEnterLibrary
            )

            DpadButton(
                text = "Disconnect Account",
                isPrimary = false,
                onClick = onDisconnect
            )
        }
    }
}

@Composable
private fun ErrorView(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Pairing Error",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = DriveVueRedAccent
        )
        Text(
            text = message,
            fontSize = 16.sp,
            color = DriveVueTextSecondary,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )
        DpadButton(
            text = "Try Again",
            onClick = onRetry
        )
    }
}

@Composable
private fun LoadingView() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = DriveVueRedAccent)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Initializing DriveVue TV...",
                fontSize = 16.sp,
                color = DriveVueTextSecondary
            )
        }
    }
}

@Composable
fun DpadButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val bgColor = when {
        isFocused -> if (isPrimary) DriveVueRedHover else Color.White
        isPrimary -> DriveVueRedAccent
        else -> DriveVueCardBg
    }

    val textColor = when {
        isFocused && !isPrimary -> Color.Black
        else -> DriveVueTextPrimary
    }

    Box(
        modifier = modifier
            .scale(if (isFocused) 1.08f else 1.0f)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (isFocused) 3.dp else 1.dp,
                color = if (isFocused) DriveVueFocusRing else DriveVueCardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
            color = textColor
        )
    }
}

