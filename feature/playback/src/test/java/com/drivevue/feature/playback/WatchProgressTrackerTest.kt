package com.drivevue.feature.playback

import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.feature.playback.data.WatchProgressTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProgressTrackerTest {

    @Test
    fun savesProgressOnlyAboveMinimumAndMarks95PercentAsCompleted() = runTest {
        val dao = InMemoryWatchProgressDao()
        val tracker = WatchProgressTracker(dao, clockMs = { 12345L })

        // Too short (< 5s): ignored
        tracker.saveProgress("f1", positionMs = 2_000L, durationMs = 1_000_000L)
        assertNull(dao.getByFileId("f1"))

        // Mid-movie: saved as incomplete for Continue Watching
        tracker.saveProgress("f1", positionMs = 300_000L, durationMs = 1_000_000L)
        val mid = dao.getByFileId("f1")
        assertNotNull(mid)
        assertEquals(300_000L, mid!!.positionMs)
        assertFalse(mid.isCompleted)

        // >= 95%: marked completed
        tracker.saveProgress("f1", positionMs = 960_000L, durationMs = 1_000_000L)
        val done = dao.getByFileId("f1")
        assertNotNull(done)
        assertTrue(done!!.isCompleted)
    }

    @Test
    fun loadsSavedResumePositionUnlessCompletedOrStartFreshRequested() = runTest {
        val dao = InMemoryWatchProgressDao().apply {
            seed(WatchProgressEntity("f1", positionMs = 120_000L, durationMs = 600_000L, isCompleted = false))
            seed(WatchProgressEntity("f2", positionMs = 600_000L, durationMs = 600_000L, isCompleted = true))
        }
        val tracker = WatchProgressTracker(dao)

        assertEquals(120_000L, tracker.loadResumePositionMs("f1", startFromBeginning = false))
        assertEquals(0L, tracker.loadResumePositionMs("f1", startFromBeginning = true))
        assertEquals(0L, tracker.loadResumePositionMs("f2", startFromBeginning = false))
    }
}

internal class InMemoryWatchProgressDao : WatchProgressDao {
    private val map = LinkedHashMap<String, WatchProgressEntity>()
    private val flow = MutableStateFlow<List<WatchProgressEntity>>(emptyList())

    fun seed(entity: WatchProgressEntity) {
        map[entity.driveFileId] = entity
        flow.value = map.values.toList()
    }

    override fun observeAll(): Flow<List<WatchProgressEntity>> = flow.asStateFlow()
    override fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>> =
        flow.map { list -> list.filter { it.shouldShowInContinueWatching } }
    override fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?> =
        flow.map { list -> list.firstOrNull { it.driveFileId == driveFileId } }
    override suspend fun getByFileId(driveFileId: String): WatchProgressEntity? = map[driveFileId]
    override suspend fun upsert(progress: WatchProgressEntity) {
        map[progress.driveFileId] = progress
        flow.value = map.values.toList()
    }
    override suspend fun deleteByFileId(driveFileId: String) {
        map.remove(driveFileId)
        flow.value = map.values.toList()
    }
    override suspend fun pruneOrphanedProgress(): Int = 0
    override suspend fun clearAll() {
        map.clear()
        flow.value = emptyList()
    }
}
