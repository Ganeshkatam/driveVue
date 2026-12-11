package com.drivevue.feature.library.presentation

import com.drivevue.core.common.model.DriveError
import com.drivevue.feature.library.domain.model.DriveVideo

data class LibraryUiState(
    val videos: List<DriveVideo> = emptyList(),
    val isScanning: Boolean = false,
    val scanStatusMessage: String? = null,
    val discoveredCount: Int = 0,
    val sharedDriveCount: Int = 0,
    val duplicatesSkipped: Int = 0,
    val lastCompletedAtEpochMs: Long? = null,
    val error: DriveError? = null,
    val requiresReauth: Boolean = false
)
