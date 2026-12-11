package com.drivevue.tv.sync

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.library.domain.repository.DriveRepository
import kotlinx.coroutines.flow.collect

enum class SyncOutcome {
    SUCCESS,
    SKIPPED_UNPAIRED,
    RETRY,
    FAILED_PERMANENT
}

class LibrarySyncCoordinator(
    private val secureTokenStorage: SecureTokenStorage,
    private val driveRepository: DriveRepository,
    private val driveFileDao: DriveFileDao,
    private val metadataRepository: MetadataRepository,
    private val watchProgressDao: WatchProgressDao,
    private val networkMonitor: NetworkMonitor
) {

    suspend fun runBackgroundSync(): SyncOutcome {
        val tokens = secureTokenStorage.getTokens() ?: return SyncOutcome.SKIPPED_UNPAIRED
        if (tokens.isExpired()) {
            return SyncOutcome.FAILED_PERMANENT
        }

        if (!networkMonitor.currentOnline()) {
            return SyncOutcome.RETRY
        }

        return when (val driveResult = driveRepository.syncIncremental()) {
            is NetworkResult.Success -> {
                metadataRepository.pruneOrphanedMetadata()
                watchProgressDao.pruneOrphanedProgress()

                val files = driveFileDao.getAll()
                if (files.isNotEmpty()) {
                    var failedPermanent = false
                    metadataRepository.matchAndCacheLibrary(files, forceRefresh = false).collect { progress ->
                        if (progress is MetadataSyncProgress.Failed && progress.error is DriveError.Unauthorized) {
                            failedPermanent = true
                        }
                    }
                    if (failedPermanent) return SyncOutcome.FAILED_PERMANENT
                }
                SyncOutcome.SUCCESS
            }

            is NetworkResult.Error -> {
                if (driveResult.driveError is DriveError.Unauthorized) {
                    SyncOutcome.FAILED_PERMANENT
                } else {
                    SyncOutcome.RETRY
                }
            }

            is NetworkResult.Failure -> SyncOutcome.RETRY
        }
    }
}
