package com.drivevue.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvButtonStyle
import com.drivevue.core.ui.components.TvMetaBadge
import com.drivevue.core.ui.theme.DriveVueAmber
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueGreen
import com.drivevue.core.ui.theme.DriveVueRedAccent
import com.drivevue.core.ui.theme.DriveVueSurfaceElevated
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary
import com.drivevue.feature.home.HomeUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSettingsScreen(
    user: UserAccount?,
    homeState: HomeUiState,
    isTmdbConfigured: Boolean,
    onRescanMyDrive: () -> Unit,
    onScanSharedDrives: () -> Unit,
    onRefreshAllMetadata: () -> Unit,
    onDisconnectConfirmed: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDisconnectDialog by remember { mutableStateOf(false) }
    val primaryFocus = remember { FocusRequester() }
    val cancelDisconnectFocus = remember { FocusRequester() }

    LaunchedEffect(showDisconnectDialog) {
        if (showDisconnectDialog) {
            runCatching { cancelDisconnectFocus.requestFocus() }
        } else {
            runCatching { primaryFocus.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
            .testTag("settings_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionButton(
                        text = "Back",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        onClick = onBackClick,
                        modifier = Modifier.testTag("settings_back_btn")
                    )
                    Text(
                        text = "Settings & Account",
                        color = DriveVueTextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                if (homeState.isBusy) {
                    TvMetaBadge(
                        text = homeState.scanStatusMessage
                            ?: homeState.metadataStatusMessage
                            ?: "Sync in progress..."
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Account Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DriveVueCardBg)
                        .border(1.dp, DriveVueCardBorder, RoundedCornerShape(14.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = DriveVueRedAccent,
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = user?.displayName?.ifBlank { "Google Account" } ?: "Not Signed In",
                                color = DriveVueTextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = user?.email ?: "No connected Google account",
                                color = DriveVueTextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Text(
                        text = "Authorization uses least-privilege drive.readonly access via encrypted Android Keystore storage. Your tokens never leave this device.",
                        color = DriveVueTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    TvActionButton(
                        text = "Disconnect Google Account",
                        icon = Icons.AutoMirrored.Filled.Logout,
                        style = TvButtonStyle.DANGER,
                        onClick = { showDisconnectDialog = true },
                        modifier = Modifier.testTag("settings_disconnect_btn")
                    )
                }

                // Library & TMDB Card
                Column(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DriveVueCardBg)
                        .border(1.dp, DriveVueCardBorder, RoundedCornerShape(14.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = DriveVueTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Library & Metadata Cache",
                            color = DriveVueTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TvMetaBadge(text = "${homeState.allItems.size} Videos")
                        TvMetaBadge(text = "${homeState.matchedCount} TMDB Matched")
                        TvMetaBadge(text = "${homeState.sharedDriveCount} Shared Drives")
                        TvMetaBadge(
                            text = if (homeState.isOnline) "Online" else "Offline Mode",
                            containerColor = if (homeState.isOnline) Color(0xCC162B1D) else Color(0xCC3B2A0C),
                            contentColor = if (homeState.isOnline) DriveVueGreen else DriveVueAmber
                        )
                        TvMetaBadge(
                            text = if (isTmdbConfigured) "TMDB Configured" else "TMDB Key Not Set",
                            containerColor = if (isTmdbConfigured) Color(0xCC162B1D) else Color(0xCC3B2A0C),
                            contentColor = if (isTmdbConfigured) DriveVueGreen else DriveVueAmber
                        )
                    }

                    val syncText = homeState.lastSyncAtEpochMs?.let { epoch ->
                        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                        "Last sync: ${fmt.format(Date(epoch))}"
                    } ?: "Last sync: Not yet completed"

                    Text(
                        text = syncText,
                        color = DriveVueTextSecondary,
                        fontSize = 13.sp
                    )

                    if (!isTmdbConfigured) {
                        Text(
                            text = "Add TMDB_API_KEY or TMDB_READ_ACCESS_TOKEN to local.properties to download posters, backdrops, and genres.",
                            color = DriveVueAmber,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TvActionButton(
                            text = "Rescan My Drive",
                            icon = Icons.Default.Refresh,
                            style = TvButtonStyle.PRIMARY,
                            onClick = onRescanMyDrive,
                            enabled = !homeState.isScanningDrive && homeState.isOnline,
                            modifier = Modifier
                                .focusRequester(primaryFocus)
                                .testTag("settings_rescan_btn")
                        )
                        TvActionButton(
                            text = "Scan Shared Drives",
                            onClick = onScanSharedDrives,
                            enabled = !homeState.isScanningDrive && homeState.isOnline
                        )
                        TvActionButton(
                            text = "Refresh TMDB Metadata",
                            onClick = onRefreshAllMetadata,
                            enabled = !homeState.isBusy && homeState.isOnline && homeState.allItems.isNotEmpty()
                        )
                    }
                }
            }

            Text(
                text = MovieMetadata.TMDB_ATTRIBUTION_NOTICE,
                color = DriveVueTextMuted,
                fontSize = 11.sp
            )
        }

        if (showDisconnectDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC050609))
                    .testTag("disconnect_confirm_dialog"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.54f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DriveVueSurfaceElevated)
                        .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Disconnect Google Account?",
                        color = DriveVueTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "DriveVue will revoke local OAuth tokens, clear the Android Keystore credential vault, and remove cached library metadata and watch history from this TV.",
                        color = DriveVueTextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvActionButton(
                            text = "Cancel",
                            onClick = { showDisconnectDialog = false },
                            modifier = Modifier
                                .focusRequester(cancelDisconnectFocus)
                                .testTag("disconnect_cancel_btn")
                        )
                        TvActionButton(
                            text = "Disconnect & Clear",
                            style = TvButtonStyle.DANGER,
                            onClick = {
                                showDisconnectDialog = false
                                onDisconnectConfirmed()
                            },
                            modifier = Modifier.testTag("disconnect_confirm_btn")
                        )
                    }
                }
            }
        }
    }
}
