package com.drivevue.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "watch_progress",
    indices = [
        Index(value = ["lastWatchedAtEpochMs"]),
        Index(value = ["isCompleted"])
    ]
)
data class WatchProgressEntity(
    @PrimaryKey
    val driveFileId: String,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastWatchedAtEpochMs: Long = 0L
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val shouldShowInContinueWatching: Boolean
        get() = positionMs > 0L && !isCompleted
}
