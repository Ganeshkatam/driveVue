package com.drivevue.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.companion.auth.GoogleAuthManager
import com.drivevue.companion.pairing.CompanionState
import com.drivevue.companion.ui.theme.CompanionCardBg
import com.drivevue.companion.ui.theme.CompanionCardBorder
import com.drivevue.companion.ui.theme.CompanionDarkBg
import com.drivevue.companion.ui.theme.CompanionGold
import com.drivevue.companion.ui.theme.CompanionGreen
import com.drivevue.companion.ui.theme.CompanionRed
import com.drivevue.companion.ui.theme.CompanionTextPrimary
import com.drivevue.companion.ui.theme.CompanionTextSecondary

@Composable
fun CompanionScreen(
    state: CompanionState,
    configuredClientId: String,
    onSignInGoogle: (clientId: String) -> Unit,
    onSignOut: () -> Unit,
    onPairWithQrUri: (uri: String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var qrUriInput by remember { mutableStateOf("") }
    var clientIdInput by remember(configuredClientId) { mutableStateOf(configuredClientId) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CompanionDarkBg)
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        // App Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "DRIVE",
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                color = CompanionTextPrimary
            )
            Text(
                text = "VUE",
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                color = CompanionRed
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(CompanionCardBorder)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "COMPANION",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = CompanionGold
                )
            }
        }

        Text(
            text = "Connect Google Drive and pair with Android TV / Fire TV without a central server.",
            fontSize = 14.sp,
            color = CompanionTextSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 28.dp)
        )

        // Step 1: Google OAuth Authorization Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CompanionCardBg)
                .border(1.dp, CompanionCardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(CompanionRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Google Drive Authorization",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = CompanionTextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Uses OAuth 2.0 + PKCE (drive.readonly scope) via Chrome Custom Tabs. Tokens are stored encrypted in Android Keystore.",
                    fontSize = 13.sp,
                    color = CompanionTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                when (state) {
                    is CompanionState.Authenticated -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CompanionCardBorder.copy(alpha = 0.5f))
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(CompanionGreen)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Connected as ${state.user.displayName}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CompanionTextPrimary
                                    )
                                    Text(
                                        text = state.user.email,
                                        fontSize = 12.sp,
                                        color = CompanionTextSecondary
                                    )
                                }
                            }
                            OutlinedButton(onClick = onSignOut) {
                                Text("Disconnect", color = CompanionTextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                    else -> {
                        if (configuredClientId.isBlank()) {
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text("Android OAuth Client ID") },
                                placeholder = { Text("123456-abc.apps.googleusercontent.com") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CompanionRed,
                                    unfocusedBorderColor = CompanionCardBorder,
                                    focusedTextColor = CompanionTextPrimary,
                                    unfocusedTextColor = CompanionTextPrimary
                                )
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Tip: Set GOOGLE_OAUTH_CLIENT_ID in local.properties. Redirect URI: ${
                                    GoogleAuthManager.defaultRedirectUri(clientIdInput.ifBlank { "com.drivevue.companion" })
                                }",
                                fontSize = 11.sp,
                                color = CompanionTextSecondary
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Button(
                            onClick = { onSignInGoogle(clientIdInput) },
                            enabled = clientIdInput.isNotBlank() && state !is CompanionState.PairingInProgress,
                            colors = ButtonDefaults.buttonColors(containerColor = CompanionRed),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Continue with Google", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Step 2: TV Pairing Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CompanionCardBg)
                .border(1.dp, CompanionCardBorder, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(CompanionRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Pair with DriveVue TV",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = CompanionTextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Scan the QR code displayed on your TV screen or paste the pairing URI below.",
                    fontSize = 13.sp,
                    color = CompanionTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = qrUriInput,
                    onValueChange = { qrUriInput = it },
                    label = { Text("Pairing URI (drivevue://pair?...)") },
                    placeholder = { Text("drivevue://pair?sid=...") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CompanionRed,
                        unfocusedBorderColor = CompanionCardBorder,
                        focusedTextColor = CompanionTextPrimary,
                        unfocusedTextColor = CompanionTextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        if (qrUriInput.isNotBlank()) {
                            onPairWithQrUri(qrUriInput.trim())
                        }
                    },
                    enabled = qrUriInput.isNotBlank() && (state is CompanionState.Authenticated),
                    colors = ButtonDefaults.buttonColors(containerColor = CompanionRed),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Transmit Encrypted Tokens to TV", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Status / Feedback
        when (state) {
            is CompanionState.PairingInProgress -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CompanionCardBg)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = CompanionRed, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = state.statusMessage,
                        fontSize = 14.sp,
                        color = CompanionTextPrimary
                    )
                }
            }
            is CompanionState.PairingSuccess -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CompanionCardBg)
                        .border(1.dp, CompanionGreen, RoundedCornerShape(12.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Pairing Succeeded!",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = CompanionGreen
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Encrypted tokens transmitted to TV at ${state.tvIp}. You can now put down your phone and control DriveVue with your TV remote.",
                        fontSize = 14.sp,
                        color = CompanionTextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onReset,
                        colors = ButtonDefaults.buttonColors(containerColor = CompanionCardBorder)
                    ) {
                        Text("Pair Another TV", color = Color.White)
                    }
                }
            }
            is CompanionState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CompanionCardBg)
                        .border(1.dp, CompanionRed, RoundedCornerShape(12.dp))
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Error",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = CompanionRed
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.message,
                        fontSize = 14.sp,
                        color = CompanionTextSecondary
                    )
                }
            }
            else -> {}
        }
    }
}
