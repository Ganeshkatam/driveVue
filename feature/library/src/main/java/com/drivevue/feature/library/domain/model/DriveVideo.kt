package com.drivevue.feature.library.domain.model

import com.drivevue.core.common.model.DriveError

data class DriveVideo(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val modifiedTimeIso: String?,
    val modifiedTimeEpochMs: Long?,
    val createdTimeIso: String?,
    val thumbnailLink: String?,
    val webViewLink: String?,
    val md5Checksum: String?,
    val parents: List<String>,
    val driveId: String?,
    val canDownload: Boolean
) {
    val isInSharedDrive: Boolean
        get() = !driveId.isNullOrBlank()
}

data class SharedDrive(
    val id: String,
    val name: String
)

sealed interface DriveScanProgress {
    data object Idle : DriveScanProgress

    data object ValidatingAuth : DriveScanProgress

    data class ScanningPage(
        val scopeName: String,
        val pageNumber: Int,
        val discoveredCount: Int
    ) : DriveScanProgress

    data class RecoveringIncompleteSearch(
        val discoveredCountBeforeRecovery: Int
    ) : DriveScanProgress

    data class DiscoveringSharedDrives(
        val sharedDrivesFound: Int
    ) : DriveScanProgress

    data class ScanningSharedDrive(
        val driveName: String,
        val driveIndex: Int,
        val totalDrives: Int,
        val discoveredCount: Int
    ) : DriveScanProgress

    data object SavingToLibrary : DriveScanProgress

    data class Completed(
        val videos: List<DriveVideo>,
        val sharedDrivesDiscovered: Int,
        val duplicatesSkipped: Int,
        val usedScopedRecovery: Boolean
    ) : DriveScanProgress

    data class Failed(
        val error: DriveError
    ) : DriveScanProgress
}

data class IncrementalSyncSummary(
    val addedOrUpdatedCount: Int,
    val removedCount: Int,
    val totalLibraryCount: Int,
    val usedFullScanFallback: Boolean,
    val changesPageToken: String?
)
