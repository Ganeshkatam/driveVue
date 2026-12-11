package com.drivevue.tv.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drivevue.core.database.DriveVueDatabase
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.library.domain.repository.DriveRepository

interface LibrarySyncDependenciesProvider {
    val secureTokenStorage: SecureTokenStorage
    val driveRepository: DriveRepository
    val database: DriveVueDatabase
    val metadataRepository: MetadataRepository
    val networkMonitor: NetworkMonitor
}

class DriveLibrarySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? LibrarySyncDependenciesProvider
            ?: return Result.failure()

        val coordinator = LibrarySyncCoordinator(
            secureTokenStorage = provider.secureTokenStorage,
            driveRepository = provider.driveRepository,
            driveFileDao = provider.database.driveFileDao(),
            metadataRepository = provider.metadataRepository,
            watchProgressDao = provider.database.watchProgressDao(),
            networkMonitor = provider.networkMonitor
        )

        return when (coordinator.runBackgroundSync()) {
            SyncOutcome.SUCCESS,
            SyncOutcome.SKIPPED_UNPAIRED -> Result.success()
            SyncOutcome.RETRY -> Result.retry()
            SyncOutcome.FAILED_PERMANENT -> Result.failure()
        }
    }
}
