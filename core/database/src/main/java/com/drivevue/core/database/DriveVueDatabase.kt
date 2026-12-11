package com.drivevue.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.drivevue.core.database.converter.DatabaseConverters
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.MovieDao
import com.drivevue.core.database.dao.WatchProgressDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.GenreEntity
import com.drivevue.core.database.entity.MovieEntity
import com.drivevue.core.database.entity.SyncStateEntity
import com.drivevue.core.database.entity.WatchProgressEntity

@Database(
    entities = [
        DriveFileEntity::class,
        SyncStateEntity::class,
        MovieEntity::class,
        GenreEntity::class,
        WatchProgressEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(DatabaseConverters::class)
abstract class DriveVueDatabase : RoomDatabase() {

    abstract fun driveFileDao(): DriveFileDao
    abstract fun movieDao(): MovieDao
    abstract fun watchProgressDao(): WatchProgressDao

    companion object {
        private const val DATABASE_NAME = "drivevue.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `movies` (
                        `driveFileId` TEXT NOT NULL,
                        `tmdbId` INTEGER,
                        `normalizedTitle` TEXT NOT NULL,
                        `parsedYear` INTEGER,
                        `resolution` TEXT,
                        `container` TEXT,
                        `codecHint` TEXT,
                        `title` TEXT NOT NULL,
                        `originalTitle` TEXT,
                        `overview` TEXT,
                        `releaseDate` TEXT,
                        `releaseYear` INTEGER,
                        `runtimeMinutes` INTEGER,
                        `posterPath` TEXT,
                        `backdropPath` TEXT,
                        `voteAverage` REAL,
                        `popularity` REAL,
                        `genreIds` TEXT NOT NULL,
                        `matchConfidence` REAL NOT NULL,
                        `matchStatus` TEXT NOT NULL,
                        `isManualOverride` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`driveFileId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_movies_tmdbId` ON `movies` (`tmdbId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_movies_matchStatus` ON `movies` (`matchStatus`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_movies_releaseYear` ON `movies` (`releaseYear`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `genres` (
                        `id` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_progress` (
                        `driveFileId` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `lastWatchedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`driveFileId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_progress_lastWatchedAtEpochMs` ON `watch_progress` (`lastWatchedAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_progress_isCompleted` ON `watch_progress` (`isCompleted`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sync_state` ADD COLUMN `changesPageToken` TEXT")
                db.execSQL("ALTER TABLE `sync_state` ADD COLUMN `lastIncrementalSyncAtEpochMs` INTEGER")
            }
        }

        @Volatile
        private var instance: DriveVueDatabase? = null

        fun getInstance(context: Context): DriveVueDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DriveVueDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): DriveVueDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                DriveVueDatabase::class.java
            ).allowMainThreadQueries().build()
        }
    }
}
