package com.drivevue.tv

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.drivevue.core.common.model.AuthTokenBundle
import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.common.model.UserAccount
import com.drivevue.core.database.DriveVueDatabase
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.repository.MetadataRepository
import com.drivevue.core.network.util.FixedNetworkMonitor
import com.drivevue.core.network.util.NetworkMonitor
import com.drivevue.core.security.storage.SecureTokenStorage
import com.drivevue.feature.library.domain.model.DriveScanProgress
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.model.IncrementalSyncSummary
import com.drivevue.feature.library.domain.repository.DriveRepository
import com.drivevue.tv.sync.DriveLibrarySyncWorker
import com.drivevue.tv.sync.DriveSyncScheduler
import com.drivevue.tv.sync.LibrarySyncCoordinator
import com.drivevue.tv.sync.LibrarySyncDependenciesProvider
import com.drivevue.tv.sync.SyncOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Phase6TestApp::class)
class Phase6OfflineAndSyncTest {

    @Test
    fun syncCoordinatorReturnsSkippedWhenUnpairedAndRetryWhenOffline() = runBlocking {
        val storage = InMemoryTokenStorage()
        val netMonitor = FixedNetworkMonitor(initialOnline = false)
        val driveDao = InMemoryDriveDao(
            listOf(DriveFileEntity("f1", "Dune.2021.mkv", "video/x-matroska"))
        )
        val progressDao = InMemoryProgressDao()
        val metadataRepo = InMemoryMetadataRepo()
        val driveRepo = FakeSyncDriveRepo(driveDao)

        val coordinator = LibrarySyncCoordinator(storage, driveRepo, driveDao, metadataRepo, progressDao, netMonitor)
        assertEquals(SyncOutcome.SKIPPED_UNPAIRED, coordinator.runBackgroundSync())

        storage.saveTokens(
            AuthTokenBundle(accessToken = "acc", refreshToken = "ref"),
            UserAccount("u1", "user@example.com", "User")
        )
        assertEquals(SyncOutcome.RETRY, coordinator.runBackgroundSync())

        netMonitor.setOnline(true)
        assertEquals(SyncOutcome.SUCCESS, coordinator.runBackgroundSync())
        assertTrue(metadataRepo.pruned)
        assertTrue(progressDao.pruned)
        assertTrue(metadataRepo.matched)
    }

    @Test
    fun driveLibrarySyncWorkerExecutesSuccessfullyAndSchedulerEnqueuesAndCancels() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)

        val worker = TestListenableWorkerBuilder<DriveLibrarySyncWorker>(context).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)

        DriveSyncScheduler.schedulePeriodicSync(context)
        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(DriveSyncScheduler.PERIODIC_SYNC_WORK_NAME)
            .get()
        assertEquals(1, workInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos[0].state)

        DriveSyncScheduler.cancelScheduledSync(context)
        val afterCancel = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(DriveSyncScheduler.PERIODIC_SYNC_WORK_NAME)
            .get()
        assertEquals(WorkInfo.State.CANCELLED, afterCancel[0].state)
    }
}

class Phase6TestApp : Application(), LibrarySyncDependenciesProvider {
    override val secureTokenStorage: SecureTokenStorage = InMemoryTokenStorage().apply {
        runBlocking {
            saveTokens(
                AuthTokenBundle(accessToken = "tok", refreshToken = "ref"),
                UserAccount("u1", "tv@example.com", "TV")
            )
        }
    }
    private val inMemoryDriveDao = InMemoryDriveDao(
        listOf(DriveFileEntity("f1", "Dune.2021.mkv", "video/x-matroska"))
    )
    override val driveRepository: DriveRepository = FakeSyncDriveRepo(inMemoryDriveDao)
    override val database: DriveVueDatabase by lazy { DriveVueDatabase.createInMemory(this) }
    override val metadataRepository: MetadataRepository = InMemoryMetadataRepo()
    override val networkMonitor: NetworkMonitor = FixedNetworkMonitor(true)
}

private class InMemoryTokenStorage : SecureTokenStorage {
    private var tokens: AuthTokenBundle? = null
    private var user: UserAccount? = null
    override suspend fun saveTokens(tokens: AuthTokenBundle, user: UserAccount) {
        this.tokens = tokens
        this.user = user
    }
    override suspend fun getTokens(): AuthTokenBundle? = tokens
    override suspend fun getUser(): UserAccount? = user
    override suspend fun clearAll() { tokens = null; user = null }
    override fun hasValidTokens(): Boolean = tokens?.let { !it.isExpired() } ?: false
}

private class InMemoryDriveDao(initial: List<DriveFileEntity> = emptyList()) : DriveFileDao {
    private val flow = MutableStateFlow(initial)
    override fun observeAll(): Flow<List<DriveFileEntity>> = flow.asStateFlow()
    override suspend fun getAll(): List<DriveFileEntity> = flow.value
    override suspend fun getById(fileId: String): DriveFileEntity? = flow.value.firstOrNull { it.fileId == fileId }
    override suspend fun getByDriveId(driveId: String): List<DriveFileEntity> = emptyList()
    override suspend fun count(): Int = flow.value.size
    override suspend fun upsertAll(files: List<DriveFileEntity>) { flow.value = files }
    override suspend fun deleteByIds(fileIds: List<String>) { flow.value = flow.value.filterNot { it.fileId in fileIds } }
    override suspend fun clearAll() { flow.value = emptyList() }
    override fun observeSyncState(syncKey: String): Flow<SyncStateEntity?> = MutableStateFlow(null)
    override suspend fun getSyncState(syncKey: String): SyncStateEntity? = null
    override suspend fun upsertSyncState(state: SyncStateEntity) {}
    override suspend fun clearSyncState() {}
}

private class InMemoryProgressDao : WatchProgressDao {
    var pruned = false
    override fun observeAll(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeActiveContinueWatching(): Flow<List<WatchProgressEntity>> = MutableStateFlow(emptyList())
    override fun observeByFileId(driveFileId: String): Flow<WatchProgressEntity?> = MutableStateFlow(null)
    override suspend fun getByFileId(driveFileId: String): WatchProgressEntity? = null
    override suspend fun upsert(progress: WatchProgressEntity) {}
    override suspend fun deleteByFileId(driveFileId: String) {}
    override suspend fun pruneOrphanedProgress(): Int { pruned = true; return 0 }
    override suspend fun clearAll() {}
}

private class FakeSyncDriveRepo(private val dao: InMemoryDriveDao) : DriveRepository {
    override fun observeLibrary(): Flow<List<DriveVideo>> = MutableStateFlow(emptyList())
    override fun observeSyncState(): Flow<SyncStateEntity?> = MutableStateFlow(null)
    override fun scanLibrary(discoverSharedDrivesExplicitly: Boolean): Flow<DriveScanProgress> = emptyFlow()
    override suspend fun syncLibrary(discoverSharedDrivesExplicitly: Boolean): NetworkResult<List<DriveVideo>> =
        NetworkResult.Success(emptyList())
    override suspend fun syncIncremental(): NetworkResult<IncrementalSyncSummary> =
        NetworkResult.Success(IncrementalSyncSummary(1, 0, dao.count(), false, "cp_2"))
    override suspend fun getVideoById(fileId: String): DriveVideo? = null
    override suspend fun getVideosByDriveId(driveId: String): List<DriveVideo> = emptyList()
    override suspend fun clearLibrary() {}
}

private class InMemoryMetadataRepo : MetadataRepository {
    var pruned = false
    var matched = false
    override fun observeMovies(): Flow<List<MovieMetadata>> = MutableStateFlow(emptyList())
    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> = MutableStateFlow(null)
    override fun observeGenres(): Flow<Map<Int, String>> = MutableStateFlow(emptyMap())
    override fun matchAndCacheLibrary(files: List<DriveFileEntity>, forceRefresh: Boolean): Flow<MetadataSyncProgress> = flow {
        matched = true
        emit(MetadataSyncProgress.Completed(files.size, files.size, 0, 0, 0))
    }
    override suspend fun searchManualCandidates(query: String, year: Int?): NetworkResult<List<TmdbMovieCandidate>> =
        NetworkResult.Success(emptyList())
    override suspend fun applyManualCorrection(driveFileId: String, tmdbMovieId: Int): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> =
        NetworkResult.Error(404, "Not found")
    override suspend fun getMovie(driveFileId: String): MovieMetadata? = null
    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> = emptyList()
    override suspend fun pruneOrphanedMetadata(): Int { pruned = true; return 0 }
    override suspend fun clearMetadata() {}
}
