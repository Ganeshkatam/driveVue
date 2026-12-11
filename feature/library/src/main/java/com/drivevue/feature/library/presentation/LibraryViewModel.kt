package com.drivevue.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drivevue.core.common.model.DriveError
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.repository.DriveRepository
import com.drivevue.feature.library.domain.usecase.ScanDriveLibraryUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class LibraryViewModel @Inject constructor(
    private val driveRepository: DriveRepository,
    private val scanDriveLibraryUseCase: ScanDriveLibraryUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    init {
        observeCachedLibrary()
        observeSyncMetadata()
    }

    private fun observeCachedLibrary() {
        driveRepository.observeLibrary()
            .onEach { videos ->
                _uiState.update { it.copy(videos = videos) }
            }
            .launchIn(viewModelScope)
    }

    private fun observeSyncMetadata() {
        driveRepository.observeSyncState()
            .onEach { syncState ->
                if (syncState != null) {
                    _uiState.update {
                        it.copy(
                            lastCompletedAtEpochMs = syncState.lastCompletedAtEpochMs,
                            sharedDriveCount = syncState.sharedDriveCount
                        )
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun startScan(discoverSharedDrivesExplicitly: Boolean = false) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    error = null,
                    requiresReauth = false,
                    scanStatusMessage = "Starting Google Drive scan..."
                )
            }

            scanDriveLibraryUseCase(discoverSharedDrivesExplicitly).collect { progress ->
                when (progress) {
                    is DriveScanProgress.Idle -> Unit
                    is DriveScanProgress.ValidatingAuth -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Validating Google Drive authorization...")
                        }
                    }
                    is DriveScanProgress.ScanningPage -> {
                        _uiState.update {
                            it.copy(
                                discoveredCount = progress.discoveredCount,
                                scanStatusMessage = "Scanning ${progress.scopeName} (page ${progress.pageNumber})..."
                            )
                        }
                    }
                    is DriveScanProgress.RecoveringIncompleteSearch -> {
                        _uiState.update {
                            it.copy(
                                discoveredCount = progress.discoveredCountBeforeRecovery,
                                scanStatusMessage = "Incomplete search detected, scanning individual drives..."
                            )
                        }
                    }
                    is DriveScanProgress.DiscoveringSharedDrives -> {
                        _uiState.update {
                            it.copy(
                                sharedDriveCount = progress.sharedDrivesFound,
                                scanStatusMessage = "Discovered ${progress.sharedDrivesFound} Shared Drives..."
                            )
                        }
                    }
                    is DriveScanProgress.ScanningSharedDrive -> {
                        _uiState.update {
                            it.copy(
                                discoveredCount = progress.discoveredCount,
                                scanStatusMessage = "Scanning Shared Drive ${progress.driveIndex}/${progress.totalDrives}: ${progress.driveName}"
                            )
                        }
                    }
                    is DriveScanProgress.SavingToLibrary -> {
                        _uiState.update {
                            it.copy(scanStatusMessage = "Saving library to local database...")
                        }
                    }
                    is DriveScanProgress.Completed -> {
                        _uiState.update {
                            it.copy(
                                videos = progress.videos,
                                isScanning = false,
                                discoveredCount = progress.videos.size,
                                sharedDriveCount = progress.sharedDrivesDiscovered,
                                duplicatesSkipped = progress.duplicatesSkipped,
                                scanStatusMessage = "Sync complete: ${progress.videos.size} videos",
                                error = null,
                                requiresReauth = false
                            )
                        }
                    }
                    is DriveScanProgress.Failed -> {
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                error = progress.error,
                                requiresReauth = progress.error is DriveError.Unauthorized,
                                scanStatusMessage = progress.error.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update {
            it.copy(
                isScanning = false,
                scanStatusMessage = "Scan cancelled"
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
    }
}
