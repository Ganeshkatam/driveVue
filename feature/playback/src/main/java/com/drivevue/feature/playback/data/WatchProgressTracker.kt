package com.drivevue.feature.playback.data

import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.WatchProgressEntity

/**
 * Handles loading and persisting watch progress in Room (`watch_progress`)
 * for automatic resume and Continue Watching updates.
 */
class WatchProgressTracker(
    private val watchProgressDao: WatchProgressDao,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun loadResumePositionMs(
        driveFileId: String,
        startFromBeginning: Boolean
    ): Long {
        if (startFromBeginning) return 0L
        val saved = watchProgressDao.getByFileId(driveFileId) ?: return 0L
        if (saved.isCompleted || saved.positionMs < MIN_RESUME_POSITION_MS) {
            return 0L
        }
        // If position is very near duration, don't jump straight to EOF credits
        if (saved.durationMs > 0L && shouldMarkCompleted(saved.positionMs, saved.durationMs)) {
            return 0L
        }
        return saved.positionMs
    }

    suspend fun saveProgress(
        driveFileId: String,
        positionMs: Long,
        durationMs: Long,
        forceCompleted: Boolean = false
    ) {
        val safePosition = positionMs.coerceAtLeast(0L)
        val safeDuration = durationMs.coerceAtLeast(0L)
        val completed = forceCompleted || shouldMarkCompleted(safePosition, safeDuration)

        if (!completed && safePosition < MIN_RESUME_POSITION_MS) {
            return
        }

        watchProgressDao.upsert(
            WatchProgressEntity(
                driveFileId = driveFileId,
                positionMs = if (completed && safeDuration > 0L) safeDuration else safePosition,
                durationMs = safeDuration,
                isCompleted = completed,
                lastWatchedAtEpochMs = clockMs()
            )
        )
    }

    fun shouldMarkCompleted(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        return positionMs.toDouble() / durationMs.toDouble() >= COMPLETION_THRESHOLD
    }

    companion object {
        const val MIN_RESUME_POSITION_MS = 5_000L
        const val COMPLETION_THRESHOLD = 0.95
    }
}
