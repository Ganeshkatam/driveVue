package com.drivevue.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.drivevue.core.database.entity.GenreEntity
import com.drivevue.core.database.entity.MovieEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MovieDao {

    @Query("SELECT * FROM movies ORDER BY title ASC")
    fun observeAllMovies(): Flow<List<MovieEntity>>

    @Query("SELECT * FROM movies WHERE driveFileId = :driveFileId LIMIT 1")
    fun observeMovieByFileId(driveFileId: String): Flow<MovieEntity?>

    @Query("SELECT * FROM movies ORDER BY title ASC")
    suspend fun getAllMovies(): List<MovieEntity>

    @Query("SELECT * FROM movies WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun getMovieByFileId(driveFileId: String): MovieEntity?

    @Query("SELECT * FROM movies WHERE matchStatus = :status ORDER BY title ASC")
    suspend fun getMoviesByMatchStatus(status: String): List<MovieEntity>

    @Query("SELECT * FROM movies WHERE title LIKE '%' || :query || '%' OR normalizedTitle LIKE '%' || :query || '%' ORDER BY title ASC")
    suspend fun searchMovies(query: String): List<MovieEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMovie(movie: MovieEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMovies(movies: List<MovieEntity>)

    @Query("DELETE FROM movies WHERE driveFileId = :driveFileId")
    suspend fun deleteByFileId(driveFileId: String)

    @Query("DELETE FROM movies WHERE driveFileId NOT IN (SELECT fileId FROM drive_files)")
    suspend fun pruneOrphanedMovies(): Int

    @Query("DELETE FROM movies")
    suspend fun clearMovies()

    @Query("SELECT * FROM genres ORDER BY name ASC")
    fun observeGenres(): Flow<List<GenreEntity>>

    @Query("SELECT * FROM genres ORDER BY name ASC")
    suspend fun getGenres(): List<GenreEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenres(genres: List<GenreEntity>)

    @Query("DELETE FROM genres")
    suspend fun clearGenres()

    @Transaction
    suspend fun replaceGenres(genres: List<GenreEntity>) {
        clearGenres()
        if (genres.isNotEmpty()) {
            upsertGenres(genres)
        }
    }
}
