package com.drivevue.core.metadata.testutil

import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeDriveFileDao(
    initialFiles: List<DriveFileEntity> = emptyList()
) : DriveFileDao {
    private val files = LinkedHashMap<String, DriveFileEntity>().apply {
        initialFiles.forEach { put(it.fileId, it) }
    }
    private val filesFlow = MutableStateFlow(files.values.toList())
    private val syncStateFlow = MutableStateFlow<SyncStateEntity?>(null)

    override fun observeAll(): Flow<List<DriveFileEntity>> = filesFlow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = files.values.toList()
    override suspend fun getById(fileId: String): DriveFileEntity? = files[fileId]
    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> =
        files.values.filter { it.driveId == driveId }
    override suspend fun count(): Int = files.size

    override suspend fun upsertAll(files: List<DriveFileEntity>) {
        files.forEach { this.files[it.fileId] = it }
        filesFlow.value = this.files.values.toList()
    }

    override suspend fun deleteByIds(fileIds: List<String>) {
        fileIds.forEach { files.remove(it) }
        filesFlow.value = files.values.toList()
    }

    override suspend fun clearAll() {
        files.clear()
        filesFlow.value = emptyList()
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
        clearAll()
        upsertAll(files)
        upsertSyncState(syncState)
    }
    override suspend fun clearLibraryAndSyncState() {
        clearAll()
        clearSyncState()
    }
}
