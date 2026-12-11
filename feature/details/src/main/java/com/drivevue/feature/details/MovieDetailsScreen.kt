package com.drivevue.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvButtonStyle
import com.drivevue.core.ui.components.TvMetaBadge
import com.drivevue.core.ui.theme.DriveVueAmber
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueFocusRing
import com.drivevue.core.ui.theme.DriveVueGold
import com.drivevue.core.ui.theme.DriveVueGreen
import com.drivevue.core.ui.theme.DriveVueRedAccent
import com.drivevue.core.ui.theme.DriveVueSurfaceElevated
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieDetailsScreen(
    state: MovieDetailsUiState,
    onPlayClick: (MovieCatalogItem, startFromBeginning: Boolean) -> Unit,
    onBackClick: () -> Unit,
    onOpenFixMatch: () -> Unit,
    onCloseFixMatch: () -> Unit,
    onFixMatchQueryChange: (String) -> Unit,
    onSearchCandidates: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onResetManualMatch: () -> Unit,
    onClearProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.item?.driveFileId, state.isFixMatchOpen) {
        if (state.item != null && !state.isFixMatchOpen) {
            runCatching { playFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
    ) {
        val item = state.item
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DriveVueRedAccent)
                }
            }

            item == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Movie not found in local cache.",
                            color = DriveVueTextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TvActionButton(
                            text = "Back to Home",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            style = TvButtonStyle.PRIMARY,
                            onClick = onBackClick
                        )
                    }
                }
            }

            else -> {
                // Full-bleed darkened backdrop
                val backdrop = item.backdropUrl ?: item.posterUrl
                if (!backdrop.isNullOrBlank()) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xF80A0B0F),
                                    Color(0xEA0A0B0F),
                                    Color(0xB30A0B0F)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 48.dp, vertical = 32.dp)
                        .testTag("movie_details_screen"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top bar with Back button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            text = "Back",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            onClick = onBackClick,
                            modifier = Modifier.testTag("details_back_btn")
                        )

                        if (state.actionMessage != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xCC162B1D))
                                    .border(1.dp, DriveVueGreen.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = DriveVueGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = state.actionMessage,
                                    color = DriveVueTextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    // Main poster + info row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Poster Card
                        Box(
                            modifier = Modifier
                                .width(220.dp)
                                .height(326.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DriveVueCardBg)
                                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(12.dp))
                        ) {
                            if (!item.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.posterUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Movie,
                                        contentDescription = null,
                                        tint = DriveVueTextMuted,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = item.title,
                                        color = DriveVueTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Metadata & CTA Column
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = DriveVueTextPrimary,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (!item.originalTitle.isNullOrBlank() && item.originalTitle != item.title) {
                                Text(
                                    text = "Original title: ${item.originalTitle}",
                                    color = DriveVueTextMuted,
                                    fontSize = 13.sp
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                item.technicalBadges.forEach { badge ->
                                    TvMetaBadge(text = badge)
                                }
                                item.formattedFileSize()?.let { TvMetaBadge(text = it) }
                                val statusLabel = when (item.matchStatus) {
                                    MatchStatus.MANUAL_OVERRIDE -> "Manual Match"
                                    MatchStatus.LOW_CONFIDENCE -> "Low Confidence"
                                    MatchStatus.UNMATCHED -> "Unmatched File"
                                    MatchStatus.MATCHED -> null
                                }
                                if (statusLabel != null) {
                                    TvMetaBadge(
                                        text = statusLabel,
                                        containerColor = Color(0xCC3B2A0C),
                                        contentColor = DriveVueAmber
                                    )
                                }
                            }

                            if (item.genres.isNotEmpty()) {
                                Text(
                                    text = item.genres.joinToString("  •  "),
                                    color = DriveVueTextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Text(
                                text = item.overview?.takeIf { it.isNotBlank() }
                                    ?: "No TMDB synopsis cached yet. You can stream directly from Google Drive or use Fix Match to link TMDB metadata.",
                                color = DriveVueTextSecondary,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "Google Drive file: ${item.fileName}",
                                color = DriveVueTextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (item.canResume) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { item.watchProgressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth(0.55f)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = DriveVueRedAccent,
                                        trackColor = Color(0x44FFFFFF)
                                    )
                                    Text(
                                        text = "Resume available at ${item.formattedResumeTimestamp()}",
                                        color = DriveVueTextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            if (!state.isOnline) {
                                Text(
                                    text = "Offline Mode — Connect to Wi-Fi to stream from Google Drive or search TMDB.",
                                    color = DriveVueAmber,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("details_offline_notice")
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val playLabel = item.formattedResumeTimestamp()?.let { "Resume $it" } ?: "Play"
                                TvActionButton(
                                    text = playLabel,
                                    icon = Icons.Default.PlayArrow,
                                    style = TvButtonStyle.PRIMARY,
                                    onClick = { onPlayClick(item, false) },
                                    modifier = Modifier
                                        .focusRequester(playFocusRequester)
                                        .testTag("details_play_btn")
                                )

                                if (item.canResume) {
                                    TvActionButton(
                                        text = "Start Over",
                                        icon = Icons.Default.Replay,
                                        onClick = { onPlayClick(item, true) },
                                        modifier = Modifier.testTag("details_restart_btn")
                                    )
                                    TvActionButton(
                                        text = "Clear Progress",
                                        onClick = onClearProgress
                                    )
                                }

                                TvActionButton(
                                    text = "Fix Match",
                                    icon = Icons.Default.Edit,
                                    onClick = onOpenFixMatch,
                                    enabled = state.isOnline,
                                    modifier = Modifier.testTag("details_fix_match_btn")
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

                if (state.isFixMatchOpen) {
                    FixMatchOverlay(
                        state = state,
                        isManualOverride = item.isManualOverride,
                        onQueryChange = onFixMatchQueryChange,
                        onSearch = onSearchCandidates,
                        onSelectCandidate = onSelectCandidate,
                        onResetAutoMatch = onResetManualMatch,
                        onClose = onCloseFixMatch
                    )
                }
            }
        }
    }
}

@Composable
private fun FixMatchOverlay(
    state: MovieDetailsUiState,
    isManualOverride: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onResetAutoMatch: () -> Unit,
    onClose: () -> Unit
) {
    val searchFieldFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { searchFieldFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC050609))
            .padding(48.dp)
            .testTag("fix_match_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(16.dp))
                .background(DriveVueSurfaceElevated)
                .border(1.dp, DriveVueCardBorder, RoundedCornerShape(16.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Fix TMDB Match",
                        color = DriveVueTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select the correct movie from TMDB for this Drive file.",
                        color = DriveVueTextSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isManualOverride) {
                        TvActionButton(
                            text = "Reset Auto-Match",
                            icon = Icons.Default.Refresh,
                            onClick = onResetAutoMatch,
                            enabled = !state.isApplyingCorrection
                        )
                    }
                    TvActionButton(
                        text = "Close",
                        icon = Icons.Default.Close,
                        onClick = onClose,
                        modifier = Modifier.testTag("fix_match_close_btn")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.fixMatchQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(searchFieldFocus)
                        .testTag("fix_match_query_input"),
                    singleLine = true,
                    placeholder = { Text("Enter movie title...", color = DriveVueTextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = DriveVueTextPrimary,
                        unfocusedTextColor = DriveVueTextPrimary,
                        focusedBorderColor = DriveVueFocusRing,
                        unfocusedBorderColor = DriveVueCardBorder,
                        focusedContainerColor = DriveVueCardBg,
                        unfocusedContainerColor = DriveVueCardBg
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() })
                )

                TvActionButton(
                    text = if (state.isSearchingCandidates) "Searching..." else "Search",
                    icon = Icons.Default.Search,
                    style = TvButtonStyle.PRIMARY,
                    onClick = onSearch,
                    enabled = !state.isSearchingCandidates && !state.isApplyingCorrection,
                    modifier = Modifier.testTag("fix_match_search_btn")
                )
            }

            state.actionError?.let { errorMsg ->
                Text(
                    text = errorMsg,
                    color = DriveVueAmber,
                    fontSize = 13.sp
                )
            }

            if (state.isSearchingCandidates || state.isApplyingCorrection) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = DriveVueRedAccent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = state.candidates,
                        key = { it.tmdbId }
                    ) { candidate ->
                        FixMatchCandidateRow(
                            candidate = candidate,
                            onClick = { onSelectCandidate(candidate.tmdbId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FixMatchCandidateRow(
    candidate: TmdbMovieCandidate,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) Color(0xFF282E42) else DriveVueCardBg)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DriveVueFocusRing else DriveVueCardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(12.dp)
            .testTag("candidate_row_${candidate.tmdbId}"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(84.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(DriveVueDarkBg),
            contentAlignment = Alignment.Center
        ) {
            if (!candidate.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = candidate.posterUrl,
                    contentDescription = candidate.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = DriveVueTextMuted
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = candidate.title,
                    color = DriveVueTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                candidate.releaseYear?.let { TvMetaBadge(text = it.toString()) }
                TvMetaBadge(text = "${(candidate.confidence * 100).roundToInt()}% match")
            }

            if (!candidate.overview.isNullOrBlank()) {
                Text(
                    text = candidate.overview.orEmpty(),
                    color = DriveVueTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
