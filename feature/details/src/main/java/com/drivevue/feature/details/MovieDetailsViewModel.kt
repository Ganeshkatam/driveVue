package com.drivevue.feature.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.model.MovieCatalogMapper
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.util.FixedNetworkMonitor
import com.drivevue.core.network.util.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MovieDetailsViewModel(
    private val driveFileId: String,
    private val driveFileDao: DriveFileDao,
    private val metadataRepository: MetadataRepository,
    private val watchProgressDao: WatchProgressDao,
    private val networkMonitor: NetworkMonitor = FixedNetworkMonitor(true)
) : ViewModel() {

    private val _uiState = MutableStateFlow(MovieDetailsUiState(isOnline = networkMonitor.currentOnline()))
    val uiState: StateFlow<MovieDetailsUiState> = _uiState.asStateFlow()

    init {
        observeConnectivity()
        observeDetails()
    }

    private fun observeConnectivity() {
        networkMonitor.isOnline
            .onEach { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
            .launchIn(viewModelScope)
    }

    private fun observeDetails() {
        combine(
            driveFileDao.observeAll(),
            metadataRepository.observeMovie(driveFileId),
            watchProgressDao.observeByFileId(driveFileId)
        ) { files, metadata, progress ->
            val driveFile = files.firstOrNull { it.fileId == driveFileId }
            val catalogItem = when {
                driveFile != null -> MovieCatalogMapper.fromParts(
                    driveFile = driveFile,
                    metadata = metadata,
                    progress = progress
                )
                metadata != null -> MovieCatalogMapper.fromMetadataOnly(
                    metadata = metadata,
                    progress = progress
                )
                else -> null
            }

            _uiState.update { current ->
                current.copy(
                    item = catalogItem,
                    isLoading = false,
                    fixMatchQuery = current.fixMatchQuery.ifBlank { catalogItem?.title.orEmpty() }
                )
            }
        }.launchIn(viewModelScope)
    }

    fun openFixMatch() {
        if (!networkMonitor.currentOnline()) {
            _uiState.update {
                it.copy(
                    isOnline = false,
                    actionError = "Connect to Wi-Fi to search TMDB for manual match."
                )
            }
            return
        }
        val initialQuery = _uiState.value.item?.title.orEmpty()
        _uiState.update {
            it.copy(
                isFixMatchOpen = true,
                fixMatchQuery = initialQuery,
                actionError = null,
                actionMessage = null
            )
        }
        if (initialQuery.isNotBlank()) {
            searchCandidates(initialQuery)
        }
    }

    fun closeFixMatch() {
        _uiState.update {
            it.copy(
                isFixMatchOpen = false,
                isSearchingCandidates = false,
                actionError = null
            )
        }
    }

    fun updateFixMatchQuery(query: String) {
        _uiState.update { it.copy(fixMatchQuery = query) }
    }

    fun searchCandidates(queryOverride: String? = null) {
        val query = (queryOverride ?: _uiState.value.fixMatchQuery).trim()
        if (query.isEmpty()) {
            _uiState.update { it.copy(candidates = emptyList(), actionError = "Enter a movie title to search.") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingCandidates = true,
                    actionError = null
                )
            }
            when (val result = metadataRepository.searchManualCandidates(query)) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSearchingCandidates = false,
                            candidates = result.data,
                            actionError = if (result.data.isEmpty()) "No TMDB matches found for \"$query\"." else null
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSearchingCandidates = false,
                            actionError = result.message
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSearchingCandidates = false,
                            actionError = result.throwable.message ?: "Unable to search TMDB"
                        )
                    }
                }
            }
        }
    }

    fun selectCandidate(tmdbMovieId: Int) {
        executeMatchUpdate(
            fallbackError = "Unable to apply manual match",
            action = { metadataRepository.applyManualCorrection(driveFileId, tmdbMovieId) },
            successMessage = { movie -> "Matched as ${movie.title}" }
        )
    }

    fun resetManualMatch() {
        executeMatchUpdate(
            fallbackError = "Unable to reset match",
            action = { metadataRepository.clearManualOverride(driveFileId) },
            successMessage = { "Reset to automatic TMDB match" }
        )
    }

    private fun executeMatchUpdate(
        fallbackError: String,
        action: suspend () -> NetworkResult<com.drivevue.core.metadata.model.MovieMetadata>,
        successMessage: (com.drivevue.core.metadata.model.MovieMetadata) -> String
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isApplyingCorrection = true,
                    actionError = null,
                    actionMessage = null
                )
            }
            when (val result = action()) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isApplyingCorrection = false,
                            isFixMatchOpen = false,
                            actionMessage = successMessage(result.data)
                        )
                    }
                }
                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isApplyingCorrection = false,
                            actionError = result.message
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isApplyingCorrection = false,
                            actionError = result.throwable.message ?: fallbackError
                        )
                    }
                }
            }
        }
    }

    fun clearWatchProgress() {
        viewModelScope.launch {
            watchProgressDao.deleteByFileId(driveFileId)
            _uiState.update { it.copy(actionMessage = "Watch progress cleared") }
        }
    }

    fun saveWatchProgress(positionMs: Long, durationMs: Long, isCompleted: Boolean = false) {
        viewModelScope.launch {
            watchProgressDao.upsert(
                WatchProgressEntity(
                    driveFileId = driveFileId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isCompleted = isCompleted,
                    lastWatchedAtEpochMs = System.currentTimeMillis()
                )
            )
            _uiState.update {
                it.copy(
                    actionMessage = if (isCompleted) "Marked as watched" else "Saved resume progress"
                )
            }
        }
    }
}
