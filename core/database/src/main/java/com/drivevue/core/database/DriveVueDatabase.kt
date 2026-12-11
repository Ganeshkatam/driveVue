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
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.GenreEntity
import com.drivevue.core.database.entity.MovieEntity
import com.drivevue.core.database.entity.SyncStateEntity

@Database(
    entities = [
        DriveFileEntity::class,
        SyncStateEntity::class,
        MovieEntity::class,
        GenreEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class DriveVueDatabase : RoomDatabase() {

    abstract fun driveFileDao(): DriveFileDao
    abstract fun movieDao(): MovieDao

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

        @Volatile
        private var instance: DriveVueDatabase? = null

        fun getInstance(context: Context): DriveVueDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DriveVueDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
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
