package com.drivevue.core.metadata.testutil

import com.drivevue.core.database.dao.MovieDao
import com.drivevue.core.database.entity.GenreEntity
import com.drivevue.core.database.entity.MovieEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeMovieDao : MovieDao {
    private val movies = LinkedHashMap<String, MovieEntity>()
    private val moviesFlow = MutableStateFlow<List<MovieEntity>>(emptyList())
    private val genres = LinkedHashMap<Int, GenreEntity>()
    private val genresFlow = MutableStateFlow<List<GenreEntity>>(emptyList())

    override fun observeAllMovies(): Flow<List<MovieEntity>> = moviesFlow.asStateFlow()

    override fun observeMovieByFileId(driveFileId: String): Flow<MovieEntity?> =
        moviesFlow.map { list -> list.firstOrNull { it.driveFileId == driveFileId } }

    override suspend fun getAllMovies(): List<MovieEntity> = movies.values.toList()

    override suspend fun getMovieByFileId(driveFileId: String): MovieEntity? = movies[driveFileId]

    override suspend fun getMoviesByMatchStatus(status: String): List<MovieEntity> =
        movies.values.filter { it.matchStatus == status }

    override suspend fun searchMovies(query: String): List<MovieEntity> =
        movies.values.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.normalizedTitle.contains(query, ignoreCase = true)
        }

    override suspend fun upsertMovie(movie: MovieEntity) {
        movies[movie.driveFileId] = movie
        moviesFlow.value = movies.values.toList()
    }

    override suspend fun upsertMovies(movies: List<MovieEntity>) {
        movies.forEach { this.movies[it.driveFileId] = it }
        moviesFlow.value = this.movies.values.toList()
    }

    override suspend fun deleteByFileId(driveFileId: String) {
        movies.remove(driveFileId)
        moviesFlow.value = movies.values.toList()
    }

    override suspend fun pruneOrphanedMovies(): Int = 0

    override suspend fun clearMovies() {
        movies.clear()
        moviesFlow.value = emptyList()
    }

    override fun observeGenres(): Flow<List<GenreEntity>> = genresFlow.asStateFlow()

    override suspend fun getGenres(): List<GenreEntity> = genres.values.toList()

    override suspend fun upsertGenres(genres: List<GenreEntity>) {
        genres.forEach { this.genres[it.id] = it }
        genresFlow.value = this.genres.values.toList()
    }

    override suspend fun clearGenres() {
        genres.clear()
        genresFlow.value = emptyList()
    }
}
