package com.drivevue.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "drive_files",
    indices = [
        Index(value = ["driveId"]),
        Index(value = ["modifiedTimeEpochMs"])
    ]
)
data class DriveFileEntity(
    @PrimaryKey
    val fileId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val modifiedTimeIso: String? = null,
    val modifiedTimeEpochMs: Long? = null,
    val createdTimeIso: String? = null,
    val thumbnailLink: String? = null,
    val webViewLink: String? = null,
    val md5Checksum: String? = null,
    val parents: List<String> = emptyList(),
    val driveId: String? = null,
    val canDownload: Boolean = true,
    val lastSyncedAtEpochMs: Long = 0L
)
