package com.drivevue.feature.home

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.metadata.model.MovieCatalogItem

data class MovieRow(
    val id: String,
    val title: String,
    val items: List<MovieCatalogItem>
)

data class HomeUiState(
    val allItems: List<MovieCatalogItem> = emptyList(),
    val heroItem: MovieCatalogItem? = null,
    val continueWatching: List<MovieCatalogItem> = emptyList(),
    val recentlyAdded: List<MovieCatalogItem> = emptyList(),
    val popularMovies: List<MovieCatalogItem> = emptyList(),
    val genreRows: List<MovieRow> = emptyList(),
    val unmatchedItems: List<MovieCatalogItem> = emptyList(),
    val isScanningDrive: Boolean = false,
    val isSyncingMetadata: Boolean = false,
    val scanStatusMessage: String? = null,
    val metadataStatusMessage: String? = null,
    val lastSyncAtEpochMs: Long? = null,
    val sharedDriveCount: Int = 0,
    val driveError: DriveError? = null,
    val metadataError: DriveError? = null,
    val requiresReauth: Boolean = false,
    val isOnline: Boolean = true,
    val hasCompletedInitialLoad: Boolean = false
) {
    val isBusy: Boolean
        get() = isScanningDrive || isSyncingMetadata

    val isEmptyLibrary: Boolean
        get() = hasCompletedInitialLoad && !isScanningDrive && allItems.isEmpty()

    val matchedCount: Int
        get() = allItems.count { !it.needsMatchReview }
}
