package com.drivevue.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.common.model.DriveError
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieCatalogItem
import com.drivevue.core.metadata.model.MovieCatalogMapper
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.util.FixedNetworkMonitor
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.repository.DriveRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val driveRepository: DriveRepository,
    private val driveFileDao: DriveFileDao,
    private val metadataRepository: MetadataRepository,
    private val watchProgressDao: WatchProgressDao,
    private val networkMonitor: NetworkMonitor = FixedNetworkMonitor(true),
    private val staleThresholdMs: Long = 6L * 60L * 60L * 1000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isOnline = networkMonitor.currentOnline()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null
    private var initialCheckDone = false

    init {
        observeConnectivity()
        observeCatalog()
    }

    private fun observeConnectivity() {
        networkMonitor.isOnline
            .onEach { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
            .launchIn(viewModelScope)
    }

    private fun observeCatalog() {
        combine(
            driveFileDao.observeAll(),
            metadataRepository.observeMovies(),
            watchProgressDao.observeAll(),
            driveRepository.observeSyncState()
        ) { driveFiles, movies, watchProgress, syncState ->
            val items = MovieCatalogMapper.buildCatalog(
                driveFiles = driveFiles,
                metadataList = movies,
                watchProgressList = watchProgress
            )
            val continueWatching = items
                .filter { it.canResume }
                .sortedByDescending { it.lastWatchedAtEpochMs }

            val recentlyAdded = items
                .sortedWith(
                    compareByDescending<MovieCatalogItem> { it.modifiedTimeEpochMs ?: 0L }
                        .thenBy { it.title.lowercase() }
                )

            val popularMovies = items
                .filter { !it.needsMatchReview && ((it.popularity ?: 0.0) > 0.0 || (it.voteAverage ?: 0.0) > 0.0) }
                .sortedWith(
                    compareByDescending<MovieCatalogItem> { it.popularity ?: 0.0 }
                        .thenByDescending { it.voteAverage ?: 0.0 }
                )

            val genreRows = buildGenreRows(items)
            val unmatched = items.filter { it.needsMatchReview }

            val hero = continueWatching.firstOrNull { !it.backdropUrl.isNullOrBlank() }
                ?: popularMovies.firstOrNull { !it.backdropUrl.isNullOrBlank() }
                ?: recentlyAdded.firstOrNull { !it.backdropUrl.isNullOrBlank() }
                ?: continueWatching.firstOrNull()
                ?: recentlyAdded.firstOrNull()

            _uiState.update { current ->
                current.copy(
                    allItems = items,
                    heroItem = hero,
                    continueWatching = continueWatching,
                    recentlyAdded = recentlyAdded,
                    popularMovies = popularMovies,
                    genreRows = genreRows,
                    unmatchedItems = unmatched,
                    lastSyncAtEpochMs = syncState?.lastCompletedAtEpochMs,
                    sharedDriveCount = syncState?.sharedDriveCount ?: 0,
                    hasCompletedInitialLoad = true
                )
            }
        }.launchIn(viewModelScope)
    }

    fun syncIfNeeded() {
        if (initialCheckDone) return
        initialCheckDone = true
        viewModelScope.launch {
            if (!networkMonitor.currentOnline()) {
                _uiState.update {
                    it.copy(
                        isOnline = false,
                        scanStatusMessage = "Offline mode — browsing cached library"
                    )
                }
                return@launch
            }
            val cachedFiles = driveFileDao.getAll()
            val lastCompleted = driveFileDao.getSyncState()?.lastCompletedAtEpochMs
            val isStale = lastCompleted == null || (clockMs() - lastCompleted) > staleThresholdMs
            if (cachedFiles.isEmpty() || isStale) {
                refreshLibrary(discoverSharedDrivesExplicitly = false, forceMetadataRefresh = false)
            } else {
                // Ensure any new Drive files without metadata entries still run TMDB match
                val existingMovies = metadataRepository.searchCachedMovies("").associateBy { it.driveFileId }
                val missingMetadata = cachedFiles.any { !existingMovies.containsKey(it.fileId) }
                if (missingMetadata) {
                    runMetadataSync(cachedFiles, forceRefresh = false)
                }
            }
        }
    }

    fun refreshLibrary(
        discoverSharedDrivesExplicitly: Boolean = false,
        forceMetadataRefresh: Boolean = false
    ) {
        if (!networkMonitor.currentOnline()) {
            _uiState.update {
                it.copy(
                    isOnline = false,
                    scanStatusMessage = "Offline — connect to Wi-Fi to rescan Google Drive"
                )
            }
            return
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningDrive = true,
                    driveError = null,
                    metadataError = null,
                    requiresReauth = false,
                    scanStatusMessage = "Scanning Google Drive..."
                )
            }

            var scanCompleted = false
            driveRepository.scanLibrary(discoverSharedDrivesExplicitly).collect { progress ->
                when (progress) {
                    is DriveScanProgress.Idle -> Unit
                    is DriveScanProgress.ValidatingAuth -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Checking Google Drive authorization...")
                        }
                    }
                    is DriveScanProgress.ScanningPage -> {
                        _uiState.update {
                            it.copy(
                                scanStatusMessage = "Scanning ${progress.scopeName} (${progress.discoveredCount} videos)..."
                            )
                        }
                    }
                    is DriveScanProgress.RecoveringIncompleteSearch -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Recovering scoped Shared Drive results...")
                        }
                    }
                    is DriveScanProgress.DiscoveringSharedDrives -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Found ${progress.sharedDrivesFound} Shared Drives...")
                        }
                    }
                    is DriveScanProgress.ScanningSharedDrive -> {
                        _uiState.update {
                            it.copy(
                                scanStatusMessage = "Scanning ${progress.driveName} (${progress.driveIndex}/${progress.totalDrives})..."
                            )
                        }
                    }
                    is DriveScanProgress.SavingToLibrary -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Saving video library...")
                        }
                    }
                    is DriveScanProgress.Completed -> {
                        scanCompleted = true
                        _uiState.update {
                            it.copy(
                                isScanningDrive = false,
                                scanStatusMessage = "Found ${progress.videos.size} Drive videos",
                                driveError = null,
                                requiresReauth = false
                            )
                        }
                    }
                    is DriveScanProgress.Failed -> {
                        _uiState.update {
                            it.copy(
                                isScanningDrive = false,
                                driveError = progress.error,
                                requiresReauth = progress.error is DriveError.Unauthorized,
                                scanStatusMessage = progress.error.message
                            )
                        }
                    }
                }
            }

            if (scanCompleted) {
                metadataRepository.pruneOrphanedMetadata()
                watchProgressDao.pruneOrphanedProgress()
                val files = driveFileDao.getAll()
                if (files.isNotEmpty()) {
                    runMetadataSync(files, forceRefresh = forceMetadataRefresh)
                }
            }
        }
    }

    fun retryMetadataSync(forceRefresh: Boolean = false) {
        if (!networkMonitor.currentOnline()) {
            _uiState.update {
                it.copy(
                    isOnline = false,
                    metadataStatusMessage = "Offline — connect to Wi-Fi to refresh TMDB metadata"
                )
            }
            return
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val files = driveFileDao.getAll()
            if (files.isNotEmpty()) {
                runMetadataSync(files, forceRefresh = forceRefresh)
            }
        }
    }

    private suspend fun runMetadataSync(
        files: List<com.drivevue.core.database.entity.DriveFileEntity>,
        forceRefresh: Boolean
    ) {
        _uiState.update {
            it.copy(
                isSyncingMetadata = true,
                metadataError = null,
                metadataStatusMessage = "Matching TMDB metadata..."
            )
        }

        metadataRepository.matchAndCacheLibrary(files, forceRefresh = forceRefresh).collect { progress ->
            when (progress) {
                is MetadataSyncProgress.Idle -> Unit
                is MetadataSyncProgress.Processing -> {
                    _uiState.update {
                        it.copy(
                            metadataStatusMessage = "Matching ${progress.current}/${progress.total}: ${progress.currentTitle}"
                        )
                    }
                }
                is MetadataSyncProgress.Completed -> {
                    _uiState.update {
                        it.copy(
                            isSyncingMetadata = false,
                            metadataError = null,
                            metadataStatusMessage = "Matched ${progress.matchedCount} movies"
                        )
                    }
                }
                is MetadataSyncProgress.Failed -> {
                    _uiState.update {
                        it.copy(
                            isSyncingMetadata = false,
                            metadataError = progress.error,
                            metadataStatusMessage = progress.error.message
                        )
                    }
                }
            }
        }
    }

    private fun buildGenreRows(items: List<MovieCatalogItem>): List<MovieRow> {
        val buckets = linkedMapOf<String, MutableList<MovieCatalogItem>>()
        items.forEach { item ->
            item.genres.forEach { genre ->
                buckets.getOrPut(genre) { mutableListOf() }.add(item)
            }
        }
        return buckets.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, MutableList<MovieCatalogItem>>> { it.value.size }
                    .thenBy { it.key }
            )
            .map { (genre, list) ->
                MovieRow(
                    id = "genre_${genre.lowercase().replace(" ", "_")}",
                    title = genre,
                    items = list.sortedByDescending { it.popularity ?: 0.0 }
                )
            }
    }

    override fun onCleared() {
        super.onCleared()
        syncJob?.cancel()
    }
}
