package com.drivevue.feature.library.testutil

import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FakeDriveFileDao : DriveFileDao {
    private val mutex = Mutex()
    private val filesMap = LinkedHashMap<String, DriveFileEntity>()
    private val filesFlow = MutableStateFlow<List<DriveFileEntity>>(emptyList())
    private val syncStateFlow = MutableStateFlow<SyncStateEntity?>(null)

    var commitCount: Int = 0
        private set

    override fun observeAll(): Flow<List<DriveFileEntity>> = filesFlow.asStateFlow()

    override suspend fun getAll(): List<DriveFileEntity> = mutex.withLock {
        filesMap.values.toList()
    }

    override suspend fun getById(fileId: String): DriveFileEntity? = mutex.withLock {
        filesMap[fileId]
    }

    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> = mutex.withLock {
        filesMap.values.filter { it.driveId == driveId }
    }

    override suspend fun count(): Int = mutex.withLock {
        filesMap.size
    }

    override suspend fun upsertAll(files: List<DriveFileEntity>) {
        mutex.withLock {
            files.forEach { filesMap[it.fileId] = it }
            filesFlow.value = filesMap.values.toList()
        }
    }

    override suspend fun deleteByIds(fileIds: List<String>) {
        mutex.withLock {
            fileIds.forEach { filesMap.remove(it) }
            filesFlow.value = filesMap.values.toList()
        }
    }

    override suspend fun clearAll() {
        mutex.withLock {
            filesMap.clear()
            filesFlow.value = emptyList()
        }
    }

    override fun observeSyncState(syncKey: String): Flow<SyncStateEntity?> = syncStateFlow.asStateFlow()

    override suspend fun getSyncState(syncKey: String): SyncStateEntity? = syncStateFlow.value

    override suspend fun upsertSyncState(state: SyncStateEntity) {
        syncStateFlow.value = state
    }

    override suspend fun clearSyncState() {
        syncStateFlow.value = null
    }

    override suspend fun commitCompletedScan(files: List<DriveFileEntity>, syncState: SyncStateEntity) {
        mutex.withLock {
            filesMap.clear()
            files.forEach { filesMap[it.fileId] = it }
            filesFlow.value = filesMap.values.toList()
            syncStateFlow.value = syncState
            commitCount++
        }
    }

    override suspend fun clearLibraryAndSyncState() {
        mutex.withLock {
            filesMap.clear()
            filesFlow.value = emptyList()
            syncStateFlow.value = null
        }
    }
}
