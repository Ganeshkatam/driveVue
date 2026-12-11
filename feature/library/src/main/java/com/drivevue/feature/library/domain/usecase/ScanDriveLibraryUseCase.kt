package com.drivevue.feature.library.domain.usecase

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.repository.DriveRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ScanDriveLibraryUseCase @Inject constructor(
    private val driveRepository: DriveRepository
) {
    operator fun invoke(discoverSharedDrivesExplicitly: Boolean = false): Flow<DriveScanProgress> {
        return driveRepository.scanLibrary(discoverSharedDrivesExplicitly)
    }

    suspend fun sync(discoverSharedDrivesExplicitly: Boolean = false): NetworkResult<List<DriveVideo>> {
        return driveRepository.syncLibrary(discoverSharedDrivesExplicitly)
    }
}
