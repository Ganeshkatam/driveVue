package com.drivevue.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    val syncKey: String = LIBRARY_SYNC_KEY,
    val status: String,
    val lastStartedAtEpochMs: Long,
    val lastCompletedAtEpochMs: Long? = null,
    val syncedFileCount: Int = 0,
    val sharedDriveCount: Int = 0,
    val lastErrorMessage: String? = null,
    val changesPageToken: String? = null,
    val lastIncrementalSyncAtEpochMs: Long? = null
) {
    companion object {
        const val LIBRARY_SYNC_KEY = "drive_video_library"
        const val STATUS_IDLE = "IDLE"
        const val STATUS_IN_PROGRESS = "IN_PROGRESS"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}
