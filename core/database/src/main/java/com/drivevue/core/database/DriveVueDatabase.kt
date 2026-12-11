package com.drivevue.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.drivevue.core.database.converter.DatabaseConverters
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.SyncStateEntity

@Database(
    entities = [
        DriveFileEntity::class,
        SyncStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class DriveVueDatabase : RoomDatabase() {

    abstract fun driveFileDao(): DriveFileDao

    companion object {
        private const val DATABASE_NAME = "drivevue.db"

        @Volatile
        private var instance: DriveVueDatabase? = null

        fun getInstance(context: Context): DriveVueDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DriveVueDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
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
