package com.drivevue.feature.library.data.repository

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.feature.library.data.mapper.DriveFileMapper
import com.drivevue.feature.library.data.scanner.DriveScanner
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.repository.DriveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class DriveRepositoryImpl @Inject constructor(
    private val driveScanner: DriveScanner,
    private val driveFileDao: DriveFileDao,
    private val mapper: DriveFileMapper = DriveFileMapper()
) : DriveRepository {

    override fun observeLibrary(): Flow<List<DriveVideo>> {
        return driveFileDao.observeAll().map { entities ->
            entities.map(mapper::fromEntity)
        }
    }

    override fun observeSyncState(): Flow<SyncStateEntity?> {
        return driveFileDao.observeSyncState()
    }

    override fun scanLibrary(discoverSharedDrivesExplicitly: Boolean): Flow<DriveScanProgress> = flow {
        val scanStartedAtMs = System.currentTimeMillis()
        val previousSyncState = driveFileDao.getSyncState()
        var terminalStateReached = false

        try {
            driveScanner.scanLibrary(discoverSharedDrivesExplicitly).collect { progress ->
                currentCoroutineContext().ensureActive()

                when (progress) {
                    is DriveScanProgress.Completed -> {
                        emit(DriveScanProgress.SavingToLibrary)
                        val completedAtMs = System.currentTimeMillis()
                        val entities = progress.videos.map { video ->
                            mapper.toEntity(video, syncedAtEpochMs = completedAtMs)
                        }
                        val completedSyncState = SyncStateEntity(
                            syncKey = SyncStateEntity.LIBRARY_SYNC_KEY,
                            status = SyncStateEntity.STATUS_COMPLETED,
                            lastStartedAtEpochMs = scanStartedAtMs,
                            lastCompletedAtEpochMs = completedAtMs,
                            syncedFileCount = entities.size,
                            sharedDriveCount = progress.sharedDrivesDiscovered,
                            lastErrorMessage = null
                        )
                        driveFileDao.commitCompletedScan(entities, completedSyncState)
                        terminalStateReached = true
                        emit(progress)
                    }

                    is DriveScanProgress.Failed -> {
                        terminalStateReached = true
                        driveFileDao.upsertSyncState(
                            SyncStateEntity(
                                syncKey = SyncStateEntity.LIBRARY_SYNC_KEY,
                                status = SyncStateEntity.STATUS_FAILED,
                                lastStartedAtEpochMs = scanStartedAtMs,
                                lastCompletedAtEpochMs = previousSyncState?.lastCompletedAtEpochMs,
                                syncedFileCount = previousSyncState?.syncedFileCount ?: 0,
                                sharedDriveCount = previousSyncState?.sharedDriveCount ?: 0,
                                lastErrorMessage = progress.error.message
                            )
                        )
                        emit(progress)
                    }

                    else -> {
                        emit(progress)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            if (!terminalStateReached) {
                withContext(NonCancellable) {
                    driveFileDao.upsertSyncState(
                        SyncStateEntity(
                            syncKey = SyncStateEntity.LIBRARY_SYNC_KEY,
                            status = SyncStateEntity.STATUS_CANCELLED,
                            lastStartedAtEpochMs = scanStartedAtMs,
                            lastCompletedAtEpochMs = previousSyncState?.lastCompletedAtEpochMs,
                            syncedFileCount = previousSyncState?.syncedFileCount ?: 0,
                            sharedDriveCount = previousSyncState?.sharedDriveCount ?: 0,
                            lastErrorMessage = "Scan cancelled"
                        )
                    )
                }
            }
            throw cancelled
        }
    }

    override suspend fun syncLibrary(discoverSharedDrivesExplicitly: Boolean): NetworkResult<List<DriveVideo>> {
        var result: NetworkResult<List<DriveVideo>>? = null

        scanLibrary(discoverSharedDrivesExplicitly).collect { progress ->
            when (progress) {
                is DriveScanProgress.Completed -> {
                    result = NetworkResult.Success(progress.videos)
                }
                is DriveScanProgress.Failed -> {
                    val code = when (progress.error) {
                        is DriveError.Unauthorized -> 401
                        is DriveError.Forbidden, is DriveError.QuotaExceeded -> 403
                        is DriveError.RateLimited -> 429
                        is DriveError.ServerError -> progress.error.code
                        else -> -1
                    }
                    result = NetworkResult.Error(
                        code = code,
                        message = progress.error.message,
                        driveError = progress.error
                    )
                }
                else -> Unit
            }
        }

        return result ?: NetworkResult.Error(
            code = -1,
            message = "Drive scan terminated without producing a result"
        )
    }

    override suspend fun getVideoById(fileId: String): DriveVideo? {
        return driveFileDao.getById(fileId)?.let(mapper::fromEntity)
    }

    override suspend fun getVideosByDriveId(driveId: String): List<DriveVideo> {
        return driveFileDao.getByDriveId(driveId).map(mapper::fromEntity)
    }

    override suspend fun clearLibrary() {
        driveFileDao.clearLibraryAndSyncState()
    }
}
