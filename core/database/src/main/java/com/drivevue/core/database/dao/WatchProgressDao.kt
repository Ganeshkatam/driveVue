package com.drivevue.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drivevue.core.database.entity.WatchProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchProgressDao {

    @Query("SELECT * FROM watch_progress ORDER BY lastWatchedAtEpochMs DESC")
    fun observeAll(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE isCompleted = 0 AND positionMs > 0 ORDER BY lastWatchedAtEpochMs DESC")
    fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE driveFileId = :driveFileId LIMIT 1")
    fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?>

    @Query("SELECT * FROM watch_progress WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun getByFileId(driveFileId: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE driveFileId = :driveFileId")
    suspend fun deleteByFileId(driveFileId: String)

    @Query("DELETE FROM watch_progress WHERE driveFileId NOT IN (SELECT fileId FROM drive_files)")
    suspend fun pruneOrphanedProgress(): Int

    @Query("DELETE FROM watch_progress")
    suspend fun clearAll()
}
