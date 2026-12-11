package com.drivevue.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.ui.components.MoviePosterCard
import com.drivevue.core.ui.components.TvActionButton
import com.drivevue.core.ui.components.TvFilterChip
import com.drivevue.core.ui.theme.DriveVueCardBg
import com.drivevue.core.ui.theme.DriveVueCardBorder
import com.drivevue.core.ui.theme.DriveVueDarkBg
import com.drivevue.core.ui.theme.DriveVueFocusRing
import com.drivevue.core.ui.theme.DriveVueTextMuted
import com.drivevue.core.ui.theme.DriveVueTextPrimary
import com.drivevue.core.ui.theme.DriveVueTextSecondary

@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onGenreSelect: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onMovieClick: (MovieCatalogItem) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val searchFieldFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { searchFieldFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DriveVueDarkBg)
            .padding(horizontal = 48.dp, vertical = 28.dp)
            .testTag("search_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                text = "Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onBackClick,
                modifier = Modifier.testTag("search_back_btn")
            )

            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFieldFocus)
                    .testTag("search_query_input"),
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = DriveVueTextSecondary
                    )
                },
                placeholder = {
                    Text(
                        text = "Search titles, filenames, years, or genres...",
                        color = DriveVueTextMuted
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = DriveVueTextPrimary,
                    unfocusedTextColor = DriveVueTextPrimary,
                    focusedBorderColor = DriveVueFocusRing,
                    unfocusedBorderColor = DriveVueCardBorder,
                    focusedContainerColor = DriveVueCardBg,
                    unfocusedContainerColor = DriveVueCardBg
                )
            )

            if (state.query.isNotEmpty() || state.selectedGenre != null) {
                TvActionButton(
                    text = "Clear",
                    icon = Icons.Default.Clear,
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("search_clear_btn")
                )
            }
        }

        if (state.availableGenres.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                item(key = "genre_all") {
                    TvFilterChip(
                        label = "All",
                        selected = state.selectedGenre == null,
                        onClick = { onGenreSelect(null) }
                    )
                }
                items(
                    items = state.availableGenres,
                    key = { it }
                ) { genre ->
                    TvFilterChip(
                        label = genre,
                        selected = state.selectedGenre == genre,
                        onClick = { onGenreSelect(genre) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (state.query.isBlank() && state.selectedGenre == null) {
                "All Cached Movies (${state.results.size})"
            } else {
                "Search Results (${state.results.size})"
            },
            color = DriveVueTextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search_empty_results"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (state.totalCatalogCount == 0) {
                            "No cached movies available yet."
                        } else {
                            "No movies matched \"${state.query.ifBlank { state.selectedGenre.orEmpty() }}\"."
                        },
                        color = DriveVueTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (state.query.isNotEmpty() || state.selectedGenre != null) {
                        TvActionButton(
                            text = "Clear Filters",
                            onClick = onClearFilters
                        )
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search_results_grid"),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(
                    items = state.results,
                    key = { it.driveFileId }
                ) { item ->
                    MoviePosterCard(
                        item = item,
                        onClick = { onMovieClick(item) }
                    )
                }
            }
        }
    }
}
