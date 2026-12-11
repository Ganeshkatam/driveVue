package com.drivevue.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.MovieEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveVueDatabaseMigrationTest {

    private lateinit var context: Context
    private val dbName = "drivevue_migration_test.db"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun teardown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migratesFromV1ThroughV4PreservingDriveFilesAndSyncState() = runBlocking {
        // 1. Create a genuine SQLite database matching Room v1 schema and seed data
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `drive_files` (
                                `fileId` TEXT NOT NULL,
                                `name` TEXT NOT NULL,
                                `mimeType` TEXT NOT NULL,
                                `sizeBytes` INTEGER,
                                `modifiedTimeIso` TEXT,
                                `modifiedTimeEpochMs` INTEGER,
                                `createdTimeIso` TEXT,
                                `thumbnailLink` TEXT,
                                `webViewLink` TEXT,
                                `md5Checksum` TEXT,
                                `parents` TEXT NOT NULL,
                                `driveId` TEXT,
                                `canDownload` INTEGER NOT NULL,
                                `lastSyncedAtEpochMs` INTEGER NOT NULL,
                                PRIMARY KEY(`fileId`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_drive_files_driveId` ON `drive_files` (`driveId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_drive_files_modifiedTimeEpochMs` ON `drive_files` (`modifiedTimeEpochMs`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `sync_state` (
                                `syncKey` TEXT NOT NULL,
                                `status` TEXT NOT NULL,
                                `lastStartedAtEpochMs` INTEGER NOT NULL,
                                `lastCompletedAtEpochMs` INTEGER,
                                `syncedFileCount` INTEGER NOT NULL,
                                `sharedDriveCount` INTEGER NOT NULL,
                                `lastErrorMessage` TEXT,
                                PRIMARY KEY(`syncKey`)
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        helper.writableDatabase.use { v1Db ->
            v1Db.execSQL(
                """
                INSERT INTO `drive_files` (
                    fileId, name, mimeType, sizeBytes, modifiedTimeIso, modifiedTimeEpochMs,
                    createdTimeIso, thumbnailLink, webViewLink, md5Checksum, parents,
                    driveId, canDownload, lastSyncedAtEpochMs
                ) VALUES (
                    'legacy_file_1', 'Blade.Runner.1982.mkv', 'video/x-matroska', 1500000000,
                    NULL, 1700000000000, NULL, NULL, NULL, NULL, '["root"]',
                    NULL, 1, 1700000000000
                )
                """.trimIndent()
            )
            v1Db.execSQL(
                """
                INSERT INTO `sync_state` (
                    syncKey, status, lastStartedAtEpochMs, lastCompletedAtEpochMs,
                    syncedFileCount, sharedDriveCount, lastErrorMessage
                ) VALUES (
                    'drive_video_library', 'COMPLETED', 1700000000000, 1700000001000, 1, 0, NULL
                )
                """.trimIndent()
            )
        }
        helper.close()

        // 2. Reopen via Room v4 applying MIGRATION_1_2 -> MIGRATION_2_3 -> MIGRATION_3_4
        val upgradedDb = Room.databaseBuilder(context, DriveVueDatabase::class.java, dbName)
            .addMigrations(
                DriveVueDatabase.MIGRATION_1_2,
                DriveVueDatabase.MIGRATION_2_3,
                DriveVueDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        try {
            val migratedFile = upgradedDb.driveFileDao().getById("legacy_file_1")
            assertNotNull(migratedFile)
            assertEquals("Blade.Runner.1982.mkv", migratedFile!!.name)

            val migratedSync = upgradedDb.driveFileDao().getSyncState()
            assertNotNull(migratedSync)
            assertEquals(SyncStateEntity.STATUS_COMPLETED, migratedSync!!.status)
            assertNull(migratedSync.changesPageToken)

            // Verify newly migrated v2/v3/v4 tables & columns accept writes and reads cleanly
            upgradedDb.movieDao().upsertMovie(
                MovieEntity(
                    driveFileId = "legacy_file_1",
                    tmdbId = 78,
                    normalizedTitle = "Blade Runner",
                    title = "Blade Runner"
                )
            )
            upgradedDb.watchProgressDao().upsert(
                WatchProgressEntity(
                    driveFileId = "legacy_file_1",
                    positionMs = 45_000L,
                    durationMs = 7_000_000L,
                    isCompleted = false,
                    lastWatchedAtEpochMs = 123L
                )
            )
            upgradedDb.driveFileDao().upsertSyncState(
                migratedSync.copy(changesPageToken = "token_99", lastIncrementalSyncAtEpochMs = 1700005000000L)
            )

            assertEquals("Blade Runner", upgradedDb.movieDao().getMovieByFileId("legacy_file_1")?.title)
            assertEquals(45_000L, upgradedDb.watchProgressDao().getByFileId("legacy_file_1")?.positionMs)
            assertEquals("token_99", upgradedDb.driveFileDao().getSyncState()?.changesPageToken)
        } finally {
            upgradedDb.close()
        }
    }

    @Test
    fun prunesOrphanedMoviesAndProgressAfterIncrementalDeltaRemovesFiles() = runBlocking {
        val db = DriveVueDatabase.createInMemory(context)
        try {
            val file1 = DriveFileEntity("f1", "Dune.2021.mkv", "video/x-matroska")
            val file2 = DriveFileEntity("f2", "DeletedFromDrive.mkv", "video/x-matroska")
            db.driveFileDao().upsertAll(listOf(file1, file2))

            db.movieDao().upsertMovies(
                listOf(
                    MovieEntity("f1", 438631, "Dune", title = "Dune"),
                    MovieEntity("f2", 999, "Deleted", title = "Deleted")
                )
            )
            db.watchProgressDao().upsert(WatchProgressEntity("f1", 60_000L, 600_000L))
            db.watchProgressDao().upsert(WatchProgressEntity("f2", 30_000L, 600_000L))

            db.driveFileDao().applyIncrementalDelta(
                upserts = emptyList(),
                removedFileIds = listOf("f2"),
                syncState = SyncStateEntity(
                    status = SyncStateEntity.STATUS_COMPLETED,
                    lastStartedAtEpochMs = 100L,
                    lastCompletedAtEpochMs = 200L,
                    syncedFileCount = 1,
                    changesPageToken = "page_2"
                )
            )

            val prunedMovies = db.movieDao().pruneOrphanedMovies()
            val prunedProgress = db.watchProgressDao().pruneOrphanedProgress()

            assertEquals(1, prunedMovies)
            assertEquals(1, prunedProgress)
            assertNotNull(db.movieDao().getMovieByFileId("f1"))
            assertNull(db.movieDao().getMovieByFileId("f2"))
            assertNotNull(db.watchProgressDao().getByFileId("f1"))
            assertNull(db.watchProgressDao().getByFileId("f2"))
        } finally {
            db.close()
        }
    }
}
