package com.drivevue.core.metadata.repository

import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import kotlinx.coroutines.flow.Flow

interface MetadataRepository {
    fun observeMovies(): Flow<List<MovieMetadata>>
    fun observeMovie(driveFileId: String): Flow<MovieMetadata?>
    fun observeGenres(): Flow<Map<Int, String>>

    fun matchAndCacheLibrary(
        files: List<DriveFileEntity>,
        forceRefresh: Boolean = false
    ): Flow<MetadataSyncProgress>

    suspend fun searchManualCandidates(
        query: String,
        year: Int? = null
    ): NetworkResult<List<TmdbMovieCandidate>>

    suspend fun applyManualCorrection(
        driveFileId: String,
        tmdbMovieId: Int
    ): NetworkResult<MovieMetadata>

    suspend fun clearManualOverride(
        driveFileId: String
    ): NetworkResult<MovieMetadata>

    suspend fun getMovie(driveFileId: String): MovieMetadata?
    suspend fun searchCachedMovies(query: String): List<MovieMetadata>
    suspend fun pruneOrphanedMetadata(): Int
    suspend fun clearMetadata()
}
