package com.drivevue.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.metadata.model.MovieCatalogMapper
import com.drivevue.core.metadata.repository.MetadataRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class SearchViewModel(
    private val driveFileDao: DriveFileDao,
    private val metadataRepository: MetadataRepository,
    private val watchProgressDao: WatchProgressDao
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val selectedGenreFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        observeFilteredCatalog()
    }

    private fun observeFilteredCatalog() {
        combine(
            driveFileDao.observeAll(),
            metadataRepository.observeMovies(),
            watchProgressDao.observeAll(),
            queryFlow,
            selectedGenreFlow
        ) { files, movies, progress, query, selectedGenre ->
            val allItems = MovieCatalogMapper.buildCatalog(
                driveFiles = files,
                metadataList = movies,
                watchProgressList = progress
            )
            val genres = allItems
                .flatMap { it.genres }
                .distinct()
                .sorted()

            val activeGenre = selectedGenre?.takeIf { it in genres }
            val trimmedQuery = query.trim().lowercase()

            val filtered = allItems.filter { item ->
                val matchesGenre = activeGenre == null || activeGenre in item.genres
                val matchesQuery = trimmedQuery.isEmpty() ||
                    item.title.lowercase().contains(trimmedQuery) ||
                    (item.originalTitle?.lowercase()?.contains(trimmedQuery) == true) ||
                    item.fileName.lowercase().contains(trimmedQuery) ||
                    (item.releaseYear?.toString()?.contains(trimmedQuery) == true) ||
                    item.genres.any { it.lowercase().contains(trimmedQuery) }
                matchesGenre && matchesQuery
            }.sortedBy { it.title.lowercase() }

            SearchUiState(
                query = query,
                selectedGenre = activeGenre,
                availableGenres = genres,
                results = filtered,
                totalCatalogCount = allItems.size
            )
        }.onEach { next ->
            _uiState.value = next
        }.launchIn(viewModelScope)
    }

    fun updateQuery(query: String) {
        queryFlow.value = query
    }

    fun selectGenre(genre: String?) {
        selectedGenreFlow.value = if (selectedGenreFlow.value == genre) null else genre
    }

    fun clearFilters() {
        queryFlow.value = ""
        selectedGenreFlow.value = null
    }
}
