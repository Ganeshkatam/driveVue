package com.drivevue.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DriveFileDao {

    @Query("SELECT * FROM drive_files ORDER BY modifiedTimeEpochMs DESC, name ASC")
    fun observeAll(): Flow<List<DriveFileEntity>>

    @Query("SELECT * FROM drive_files ORDER BY modifiedTimeEpochMs DESC, name ASC")
    suspend fun getAll(): List<DriveFileEntity>

    @Query("SELECT * FROM drive_files WHERE fileId = :fileId LIMIT 1")
    suspend fun getById(fileId: String): DriveFileEntity?

    @Query("SELECT * FROM drive_files WHERE driveId = :driveId ORDER BY modifiedTimeEpochMs DESC, name ASC")
    suspend fun getByDriveId(driveId: String): List<DriveFileEntity>

    @Query("SELECT COUNT(*) FROM drive_files")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(files: List<DriveFileEntity>)

    @Query("DELETE FROM drive_files WHERE fileId IN (:fileIds)")
    suspend fun deleteByIds(fileIds: List<String>)

    @Query("DELETE FROM drive_files")
    suspend fun clearAll()

    @Query("SELECT * FROM sync_state WHERE syncKey = :syncKey LIMIT 1")
    fun observeSyncState(syncKey: String = SyncStateEntity.LIBRARY_SYNC_KEY): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE syncKey = :syncKey LIMIT 1")
    suspend fun getSyncState(syncKey: String = SyncStateEntity.LIBRARY_SYNC_KEY): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncState(state: SyncStateEntity)

    @Query("DELETE FROM sync_state")
    suspend fun clearSyncState()

    /**
     * Atomically replaces the cached library and records sync completion inside a single Room transaction.
     * Never called on failed or cancelled scans so partial data cannot be marked complete.
     */
    @Transaction
    suspend fun commitCompletedScan(
        files: List<DriveFileEntity>,
        syncState: SyncStateEntity
    ) {
        clearAll()
        if (files.isNotEmpty()) {
            upsertAll(files)
        }
        upsertSyncState(syncState)
    }

    /**
     * Applies an incremental Google Drive changes delta inside a single Room transaction.
     */
    @Transaction
    suspend fun applyIncrementalDelta(
        upserts: List<DriveFileEntity>,
        removedFileIds: List<String>,
        syncState: SyncStateEntity
    ) {
        if (removedFileIds.isNotEmpty()) {
            removedFileIds.chunked(500).forEach { batch ->
                deleteByIds(batch)
            }
        }
        if (upserts.isNotEmpty()) {
            upsertAll(upserts)
        }
        upsertSyncState(syncState)
    }

    @Transaction
    suspend fun clearLibraryAndSyncState() {
        clearAll()
        clearSyncState()
    }
}
