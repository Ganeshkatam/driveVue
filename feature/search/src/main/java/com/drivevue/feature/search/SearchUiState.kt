package com.drivevue.feature.search

import com.drivevue.core.metadata.model.MovieCatalogItem

data class SearchUiState(
    val query: String = "",
    val selectedGenre: String? = null,
    val availableGenres: List<String> = emptyList(),
    val results: List<MovieCatalogItem> = emptyList(),
    val totalCatalogCount: Int = 0
)
