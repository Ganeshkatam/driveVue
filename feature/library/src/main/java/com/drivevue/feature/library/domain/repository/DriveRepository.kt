package com.drivevue.feature.library.domain.repository

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.model.IncrementalSyncSummary
import kotlinx.coroutines.flow.Flow

interface DriveRepository {
    fun observeLibrary(): Flow<List<DriveVideo>>
    fun observeSyncState(): Flow<SyncStateEntity?>
    fun scanLibrary(discoverSharedDrivesExplicitly: Boolean = false): Flow<DriveScanProgress>
    suspend fun syncLibrary(discoverSharedDrivesExplicitly: Boolean = false): NetworkResult<List<DriveVideo>>
    suspend fun syncIncremental(): NetworkResult<IncrementalSyncSummary>
    suspend fun getVideoById(fileId: String): DriveVideo?
    suspend fun getVideosByDriveId(driveId: String): List<DriveVideo>
    suspend fun clearLibrary()
}
