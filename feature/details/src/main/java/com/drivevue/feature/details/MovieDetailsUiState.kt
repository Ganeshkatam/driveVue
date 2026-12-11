package com.drivevue.feature.details

import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.metadata.model.TmdbMovieCandidate

data class MovieDetailsUiState(
    val item: MovieCatalogItem? = null,
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val isFixMatchOpen: Boolean = false,
    val fixMatchQuery: String = "",
    val isSearchingCandidates: Boolean = false,
    val isApplyingCorrection: Boolean = false,
    val candidates: List<TmdbMovieCandidate> = emptyList(),
    val actionMessage: String? = null,
    val actionError: String? = null
)
