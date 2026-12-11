package com.drivevue.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.ui.components.MoviePosterCard
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvButtonStyle
import com.drivevue.core.ui.components.TvMetaBadge
import com.drivevue.core.ui.theme.DriveVueAmber
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueGold
import com.drivevue.core.ui.theme.DriveVueRedAccent
import com.drivevue.core.ui.theme.DriveVueSurfaceElevated
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary

@Composable
fun HomeScreen(
    state: HomeUiState,
    onMovieClick: (MovieCatalogItem) -> Unit,
    onPlayMovie: (MovieCatalogItem) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onRescanClick: (discoverSharedDrives: Boolean) -> Unit,
    onRetryMetadataClick: () -> Unit,
    onReconnectAccountClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.isEmptyLibrary, state.heroItem?.driveFileId) {
        if (!state.isScanningDrive && (state.heroItem != null || state.isEmptyLibrary)) {
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
    ) {
        HomeTopBar(
            state = state,
            onSearchClick = onSearchClick,
            onRescanClick = { onRescanClick(false) },
            onSettingsClick = onSettingsClick
        )

        when {
            !state.hasCompletedInitialLoad || (state.isScanningDrive && state.allItems.isEmpty()) -> {
                FullScreenScanningState(
                    statusMessage = state.scanStatusMessage ?: "Scanning your Google Drive video library..."
                )
            }

            state.isEmptyLibrary -> {
                EmptyLibraryGuidance(
                    state = state,
                    primaryFocusRequester = primaryFocusRequester,
                    onRescanMyDrive = { onRescanClick(false) },
                    onScanSharedDrives = { onRescanClick(true) },
                    onReconnectAccount = onReconnectAccountClick,
                    onSettingsClick = onSettingsClick
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_rows_list"),
                    contentPadding = PaddingValues(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    if (!state.isOnline) {
                        item(key = "offline_banner") {
                            OfflineModeBanner()
                        }
                    }

                    if (state.requiresReauth || state.driveError != null || state.metadataError != null) {
                        item(key = "error_banner") {
                            HomeWarningBanner(
                                state = state,
                                onReconnectClick = onReconnectAccountClick,
                                onRetryScanClick = { onRescanClick(false) },
                                onRetryMetadataClick = onRetryMetadataClick
                            )
                        }
                    }

                    state.heroItem?.let { hero ->
                        item(key = "hero_${hero.driveFileId}") {
                            HeroBanner(
                                item = hero,
                                playFocusRequester = primaryFocusRequester,
                                onPlayClick = { onPlayMovie(hero) },
                                onDetailsClick = { onMovieClick(hero) }
                            )
                        }
                    }

                    if (state.continueWatching.isNotEmpty()) {
                        item(key = "row_continue_watching") {
                            MovieCarouselRow(
                                title = "Continue Watching",
                                items = state.continueWatching,
                                onMovieClick = onMovieClick
                            )
                        }
                    }

                    if (state.recentlyAdded.isNotEmpty()) {
                        item(key = "row_recently_added") {
                            MovieCarouselRow(
                                title = "Recently Added",
                                items = state.recentlyAdded,
                                onMovieClick = onMovieClick
                            )
                        }
                    }

                    if (state.popularMovies.isNotEmpty()) {
                        item(key = "row_popular") {
                            MovieCarouselRow(
                                title = "Popular Movies",
                                items = state.popularMovies,
                                onMovieClick = onMovieClick
                            )
                        }
                    }

                    items(
                        items = state.genreRows,
                        key = { it.id }
                    ) { row ->
                        MovieCarouselRow(
                            title = row.title,
                            items = row.items,
                            onMovieClick = onMovieClick
                        )
                    }

                    if (state.unmatchedItems.isNotEmpty()) {
                        item(key = "row_unmatched") {
                            MovieCarouselRow(
                                title = "Drive Files Needing Match Review",
                                items = state.unmatchedItems,
                                onMovieClick = onMovieClick
                            )
                        }
                    }

                    item(key = "tmdb_attribution") {
                        Text(
                            text = MovieMetadata.TMDB_ATTRIBUTION_NOTICE,
                            color = DriveVueTextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    state: HomeUiState,
    onSearchClick: () -> Unit,
    onRescanClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "DRIVE",
                color = DriveVueTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )
            Text(
                text = "VUE",
                color = DriveVueRedAccent,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )

            if (!state.isOnline) {
                Spacer(modifier = Modifier.width(16.dp))
                TvMetaBadge(
                    text = "Offline Mode",
                    containerColor = Color(0xCC3B2A0C),
                    contentColor = DriveVueAmber,
                    modifier = Modifier.testTag("offline_mode_badge")
                )
            } else if (state.isBusy) {
                Spacer(modifier = Modifier.width(20.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(DriveVueSurfaceElevated)
                        .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = DriveVueRedAccent,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isScanningDrive) {
                            state.scanStatusMessage ?: "Syncing Drive..."
                        } else {
                            state.metadataStatusMessage ?: "Matching TMDB..."
                        },
                        color = DriveVueTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                text = "Search",
                icon = Icons.Default.Search,
                onClick = onSearchClick,
                modifier = Modifier.testTag("nav_search_btn")
            )
            TvActionButton(
                text = if (state.isScanningDrive) "Scanning..." else "Rescan",
                icon = Icons.Default.Refresh,
                onClick = onRescanClick,
                enabled = !state.isScanningDrive && state.isOnline,
                modifier = Modifier.testTag("nav_rescan_btn")
            )
            TvActionButton(
                text = "Settings",
                icon = Icons.Default.Settings,
                onClick = onSettingsClick,
                modifier = Modifier.testTag("nav_settings_btn")
            )
        }
    }
}

@Composable
private fun HeroBanner(
    item: MovieCatalogItem,
    playFocusRequester: FocusRequester,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp)
            .height(330.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DriveVueCardBg)
            .border(1.dp, DriveVueCardBorder, RoundedCornerShape(14.dp))
            .testTag("hero_banner")
    ) {
        val artworkUrl = item.backdropUrl ?: item.posterUrl
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Left-to-right and bottom-up cinematic gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF50A0B0F),
                            Color(0xD90A0B0F),
                            Color(0x660A0B0F)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xCC0A0B0F))
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.68f)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.title,
                color = DriveVueTextPrimary,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.releaseYear?.let { TvMetaBadge(text = it.toString()) }
                item.formattedRuntime()?.let { TvMetaBadge(text = it) }
                item.formattedRating()?.let { rating ->
                    TvMetaBadge(
                        text = "★ $rating",
                        containerColor = Color(0xCC2C240B),
                        contentColor = DriveVueGold
                    )
                }
                item.technicalBadges.take(3).forEach { badge ->
                    TvMetaBadge(text = badge)
                }
            }

            if (!item.overview.isNullOrBlank()) {
                Text(
                    text = item.overview.orEmpty(),
                    color = DriveVueTextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "Source file: ${item.fileName}",
                    color = DriveVueTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val playLabel = item.formattedResumeTimestamp()?.let { "Resume ($it)" } ?: "Play"
                TvActionButton(
                    text = playLabel,
                    icon = Icons.Default.PlayArrow,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onPlayClick,
                    modifier = Modifier
                        .focusRequester(playFocusRequester)
                        .testTag("hero_play_btn")
                )
                TvActionButton(
                    text = "More Info",
                    icon = Icons.Default.Info,
                    style = TvButtonStyle.SECONDARY,
                    onClick = onDetailsClick,
                    modifier = Modifier.testTag("hero_details_btn")
                )
            }
        }
    }
}

@Composable
private fun MovieCarouselRow(
    title: String,
    items: List<MovieCatalogItem>,
    onMovieClick: (MovieCatalogItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = DriveVueTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${items.size}",
                color = DriveVueTextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(
                items = items,
                key = { "${title}_${it.driveFileId}" }
            ) { movie ->
                MoviePosterCard(
                    item = movie,
                    onClick = { onMovieClick(movie) }
                )
            }
        }
    }
}

@Composable
private fun FullScreenScanningState(statusMessage: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_loading_state"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(color = DriveVueRedAccent)
            Text(
                text = statusMessage,
                color = DriveVueTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Discovering MP4, MKV, and video files across your Google Drive...",
                color = DriveVueTextSecondary,
                fontSize = 14.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyLibraryGuidance(
    state: HomeUiState,
    primaryFocusRequester: FocusRequester,
    onRescanMyDrive: () -> Unit,
    onScanSharedDrives: () -> Unit,
    onReconnectAccount: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp)
            .testTag("empty_library_state"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueCardBg)
                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                .padding(36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = if (state.driveError != null) Icons.Default.CloudOff else Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = if (state.driveError != null) DriveVueAmber else DriveVueRedAccent,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = if (state.driveError != null) {
                        "Unable to Load Google Drive Library"
                    } else {
                        "No Videos Found in Google Drive"
                    },
                    color = DriveVueTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = state.driveError?.message ?: (
                    "DriveVue scans your authorized Google Drive account (My Drive and Shared Drives) " +
                        "for non-trashed video files (MP4, MKV, AVI, MOV). Upload movies to your Drive " +
                        "or confirm this TV is paired with the right Google account."
                    ),
                color = DriveVueTextSecondary,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.requiresReauth) {
                    TvActionButton(
                        text = "Reconnect Google Account",
                        style = TvButtonStyle.PRIMARY,
                        onClick = onReconnectAccount,
                        modifier = Modifier.focusRequester(primaryFocusRequester)
                    )
                } else {
                    TvActionButton(
                        text = "Rescan Google Drive",
                        icon = Icons.Default.Refresh,
                        style = TvButtonStyle.PRIMARY,
                        onClick = onRescanMyDrive,
                        modifier = Modifier
                            .focusRequester(primaryFocusRequester)
                            .testTag("empty_rescan_btn")
                    )
                }

                TvActionButton(
                    text = "Scan All Shared Drives",
                    onClick = onScanSharedDrives,
                    modifier = Modifier.testTag("empty_shared_drives_btn")
                )

                TvActionButton(
                    text = "Settings",
                    icon = Icons.Default.Settings,
                    onClick = onSettingsClick
                )
            }
        }
    }
}

@Composable
private fun OfflineModeBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1F2330))
            .border(1.dp, DriveVueAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("home_offline_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            tint = DriveVueAmber,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "Offline Mode — Browsing your cached library & watch progress. Connect to Wi-Fi to rescan Drive or stream video.",
            color = DriveVueTextPrimary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeWarningBanner(
    state: HomeUiState,
    onReconnectClick: () -> Unit,
    onRetryScanClick: () -> Unit,
    onRetryMetadataClick: () -> Unit
) {
    val message = when {
        state.requiresReauth -> "Google Drive authorization expired. Reconnect your account via Companion to sync."
        state.driveError != null -> "Drive sync warning: ${state.driveError.message}"
        state.metadataError != null ->
            "TMDB metadata sync note: ${state.metadataError.message}. Showing parsed Drive filenames."
        else -> return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF281F12))
            .border(1.dp, DriveVueAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = DriveVueAmber,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                color = DriveVueTextPrimary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        when {
            state.requiresReauth -> TvActionButton(text = "Reconnect", onClick = onReconnectClick)
            state.driveError != null -> TvActionButton(text = "Retry Scan", onClick = onRetryScanClick)
            else -> TvActionButton(text = "Retry TMDB", onClick = onRetryMetadataClick)
        }
    }
}
