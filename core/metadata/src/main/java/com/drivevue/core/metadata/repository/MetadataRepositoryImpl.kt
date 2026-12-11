package com.drivevue.core.metadata.repository

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.common.model.NetworkResult
import com.drivevue.core.database.dao.DriveFileDao
import com.drivevue.core.database.dao.MovieDao
import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.GenreEntity
import com.drivevue.core.database.entity.MovieEntity
import com.drivevue.core.metadata.matcher.TmdbMatcher
import com.drivevue.core.metadata.model.MatchStatus
import com.drivevue.core.metadata.model.MetadataSyncProgress
import com.drivevue.core.metadata.model.MovieMetadata
import com.drivevue.core.metadata.model.TmdbMovieCandidate
import com.drivevue.core.metadata.parser.FilenameParser
import com.drivevue.core.metadata.parser.ParsedMediaFilename
import com.drivevue.core.network.drive.DriveApiException
import com.drivevue.core.network.drive.DriveErrorHandler
import com.drivevue.core.network.drive.RetryPolicy
import com.drivevue.core.network.tmdb.TmdbApiService
import com.drivevue.core.network.tmdb.model.TmdbGenreDto
import com.drivevue.core.network.tmdb.model.TmdbMovieDetailsDto
import com.drivevue.core.network.tmdb.model.TmdbMovieSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class MetadataRepositoryImpl @Inject constructor(
    private val tmdbApiService: TmdbApiService,
    private val movieDao: MovieDao,
    private val driveFileDao: DriveFileDao,
    private val filenameParser: FilenameParser = FilenameParser(),
    private val tmdbMatcher: TmdbMatcher = TmdbMatcher(),
    private val errorHandler: DriveErrorHandler = DriveErrorHandler(),
    private val retryPolicy: RetryPolicy = RetryPolicy(errorHandler = errorHandler),
    private val throttleDelayMs: Long = 120L,
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) : MetadataRepository {

    override fun observeMovies(): Flow<List<MovieMetadata>> {
        return combine(
            movieDao.observeAllMovies(),
            observeGenres()
        ) { movies, genreMap ->
            movies.map { entity -> entity.toDomain(genreMap) }
        }
    }

    override fun observeMovie(driveFileId: String): Flow<MovieMetadata?> {
        return combine(
            movieDao.observeMovieByFileId(driveFileId),
            observeGenres()
        ) { entity, genreMap ->
            entity?.toDomain(genreMap)
        }
    }

    override fun observeGenres(): Flow<Map<Int, String>> {
        return movieDao.observeGenres().map { list ->
            list.associate { it.id to it.name }
        }
    }

    override fun matchAndCacheLibrary(
        files: List<DriveFileEntity>,
        forceRefresh: Boolean
    ): Flow<MetadataSyncProgress> = flow {
        if (files.isEmpty()) {
            emit(
                MetadataSyncProgress.Completed(
                    totalProcessed = 0,
                    matchedCount = 0,
                    lowConfidenceCount = 0,
                    unmatchedCount = 0,
                    skippedManualOverrides = 0
                )
            )
            return@flow
        }

        var matchedCount = 0
        var lowConfidenceCount = 0
        var unmatchedCount = 0
        var skippedManualOverrides = 0

        try {
            ensureGenresSynced()

            val total = files.size
            files.forEachIndexed { index, driveFile ->
                currentCoroutineContext().ensureActive()

                val existing = movieDao.getMovieByFileId(driveFile.fileId)
                if (existing?.isManualOverride == true) {
                    skippedManualOverrides++
                    emit(
                        MetadataSyncProgress.Processing(
                            current = index + 1,
                            total = total,
                            currentTitle = existing.title
                        )
                    )
                    return@forEachIndexed
                }

                if (!forceRefresh && existing != null && existing.matchStatus == MovieEntity.STATUS_MATCHED) {
                    matchedCount++
                    emit(
                        MetadataSyncProgress.Processing(
                            current = index + 1,
                            total = total,
                            currentTitle = existing.title
                        )
                    )
                    return@forEachIndexed
                }

                val parsed = filenameParser.parse(driveFile.name)
                emit(
                    MetadataSyncProgress.Processing(
                        current = index + 1,
                        total = total,
                        currentTitle = parsed.title.ifBlank { driveFile.name }
                    )
                )

                val entity = matchSingleFile(driveFile.fileId, parsed)
                movieDao.upsertMovie(entity)

                when (entity.matchStatus) {
                    MovieEntity.STATUS_MATCHED -> matchedCount++
                    MovieEntity.STATUS_LOW_CONFIDENCE -> lowConfidenceCount++
                    else -> unmatchedCount++
                }

                if (throttleDelayMs > 0L && index < total - 1) {
                    delayFn(throttleDelayMs)
                }
            }

            emit(
                MetadataSyncProgress.Completed(
                    totalProcessed = files.size,
                    matchedCount = matchedCount,
                    lowConfidenceCount = lowConfidenceCount,
                    unmatchedCount = unmatchedCount,
                    skippedManualOverrides = skippedManualOverrides
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiEx: DriveApiException) {
            emit(MetadataSyncProgress.Failed(apiEx.error))
        } catch (throwable: Throwable) {
            emit(MetadataSyncProgress.Failed(errorHandler.classify(throwable)))
        }
    }

    override suspend fun searchManualCandidates(
        query: String,
        year: Int?
    ): NetworkResult<List<TmdbMovieCandidate>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return NetworkResult.Success(emptyList())
        }

        return try {
            val response = retryPolicy.execute {
                tmdbApiService.searchMovies(query = cleanQuery, year = year)
            }
            val parsed = ParsedMediaFilename(
                rawFilename = cleanQuery,
                title = cleanQuery,
                year = year
            )
            val rawResults: List<TmdbMovieSummaryDto>? = response.results
            val decision = tmdbMatcher.evaluate(parsed, rawResults.orEmpty())
            NetworkResult.Success(decision.rankedCandidates)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiEx: DriveApiException) {
            NetworkResult.Error(
                code = apiEx.httpStatusCode ?: -1,
                message = apiEx.error.message,
                driveError = apiEx.error
            )
        } catch (throwable: Throwable) {
            val err = errorHandler.classify(throwable)
            NetworkResult.Error(code = -1, message = err.message, driveError = err)
        }
    }

    override suspend fun applyManualCorrection(
        driveFileId: String,
        tmdbMovieId: Int
    ): NetworkResult<MovieMetadata> {
        val driveFile = driveFileDao.getById(driveFileId)
        val existing = movieDao.getMovieByFileId(driveFileId)
        val parsed = when {
            driveFile != null -> filenameParser.parse(driveFile.name)
            existing != null -> ParsedMediaFilename(
                rawFilename = existing.normalizedTitle,
                title = existing.normalizedTitle,
                year = existing.parsedYear,
                resolution = existing.resolution,
                container = existing.container,
                codecHint = existing.codecHint
            )
            else -> return NetworkResult.Error(404, "Drive file '$driveFileId' not found")
        }

        return try {
            ensureGenresSynced(ignoreNonAuthErrors = true)
            val details = retryPolicy.execute {
                tmdbApiService.getMovieDetails(tmdbMovieId)
            }
            val entity = buildEntityFromDetails(
                driveFileId = driveFileId,
                parsed = parsed,
                details = details,
                confidence = 1.0,
                status = MovieEntity.STATUS_MANUAL_OVERRIDE,
                isManualOverride = true
            )
            movieDao.upsertMovie(entity)
            val genreMap = loadGenreMap()
            NetworkResult.Success(entity.toDomain(genreMap))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiEx: DriveApiException) {
            NetworkResult.Error(
                code = apiEx.httpStatusCode ?: -1,
                message = apiEx.error.message,
                driveError = apiEx.error
            )
        } catch (throwable: Throwable) {
            val err = errorHandler.classify(throwable)
            NetworkResult.Error(code = -1, message = err.message, driveError = err)
        }
    }

    override suspend fun clearManualOverride(driveFileId: String): NetworkResult<MovieMetadata> {
        val driveFile = driveFileDao.getById(driveFileId)
            ?: return NetworkResult.Error(404, "Drive file '$driveFileId' not found")

        return try {
            val parsed = filenameParser.parse(driveFile.name)
            val entity = matchSingleFile(driveFile.fileId, parsed)
            movieDao.upsertMovie(entity)
            NetworkResult.Success(entity.toDomain(loadGenreMap()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiEx: DriveApiException) {
            NetworkResult.Error(
                code = apiEx.httpStatusCode ?: -1,
                message = apiEx.error.message,
                driveError = apiEx.error
            )
        } catch (throwable: Throwable) {
            val err = errorHandler.classify(throwable)
            NetworkResult.Error(code = -1, message = err.message, driveError = err)
        }
    }

    override suspend fun getMovie(driveFileId: String): MovieMetadata? {
        val entity = movieDao.getMovieByFileId(driveFileId) ?: return null
        return entity.toDomain(loadGenreMap())
    }

    override suspend fun searchCachedMovies(query: String): List<MovieMetadata> {
        val clean = query.trim()
        val genreMap = loadGenreMap()
        val entities = if (clean.isEmpty()) {
            movieDao.getAllMovies()
        } else {
            movieDao.searchMovies(clean)
        }
        return entities.map { it.toDomain(genreMap) }
    }

    override suspend fun pruneOrphanedMetadata(): Int {
        return movieDao.pruneOrphanedMovies()
    }

    override suspend fun clearMetadata() {
        movieDao.clearMovies()
        movieDao.clearGenres()
    }

    private suspend fun matchSingleFile(
        driveFileId: String,
        parsed: ParsedMediaFilename
    ): MovieEntity {
        if (parsed.title.isBlank()) {
            return buildUnmatchedEntity(driveFileId, parsed)
        }

        val initialResponse = retryPolicy.execute {
            tmdbApiService.searchMovies(query = parsed.title, year = parsed.year)
        }
        var results: List<TmdbMovieSummaryDto> =
            (initialResponse.results as List<TmdbMovieSummaryDto>?).orEmpty()

        // Retry without year filter if year-scoped search yielded no candidates
        if (results.isEmpty() && parsed.year != null) {
            val fallbackResponse = retryPolicy.execute {
                tmdbApiService.searchMovies(query = parsed.title, year = null)
            }
            results = (fallbackResponse.results as List<TmdbMovieSummaryDto>?).orEmpty()
        }

        val decision = tmdbMatcher.evaluate(parsed, results)
        val best = decision.bestCandidate
            ?: return buildUnmatchedEntity(driveFileId, parsed)

        if (decision.status == MatchStatus.MATCHED) {
            val details = try {
                retryPolicy.execute { tmdbApiService.getMovieDetails(best.tmdbId) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }

            if (details != null) {
                return buildEntityFromDetails(
                    driveFileId = driveFileId,
                    parsed = parsed,
                    details = details,
                    confidence = best.confidence,
                    status = MovieEntity.STATUS_MATCHED,
                    isManualOverride = false
                )
            }
        }

        return MovieEntity(
            driveFileId = driveFileId,
            tmdbId = best.tmdbId,
            normalizedTitle = parsed.title,
            parsedYear = parsed.year,
            resolution = parsed.resolution,
            container = parsed.container,
            codecHint = parsed.codecHint,
            title = best.title,
            originalTitle = best.originalTitle,
            overview = best.overview,
            releaseDate = best.releaseDate,
            releaseYear = best.releaseYear ?: parsed.year,
            runtimeMinutes = null,
            posterPath = best.posterPath,
            backdropPath = best.backdropPath,
            voteAverage = best.voteAverage,
            popularity = best.popularity,
            genreIds = best.genreIds,
            matchConfidence = best.confidence,
            matchStatus = decision.status.name,
            isManualOverride = false,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private suspend fun ensureGenresSynced(ignoreNonAuthErrors: Boolean = false) {
        if (movieDao.getGenres().isNotEmpty()) return
        try {
            val response = retryPolicy.execute { tmdbApiService.getMovieGenres() }
            val rawGenres: List<TmdbGenreDto>? = response.genres
            val entities = rawGenres.orEmpty().map { GenreEntity(id = it.id, name = it.name) }
            if (entities.isNotEmpty()) {
                movieDao.replaceGenres(entities)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (apiEx: DriveApiException) {
            if (apiEx.error is DriveError.Unauthorized || !ignoreNonAuthErrors) {
                if (apiEx.error is DriveError.Unauthorized) throw apiEx
            }
        }
    }

    private fun buildEntityFromDetails(
        driveFileId: String,
        parsed: ParsedMediaFilename,
        details: TmdbMovieDetailsDto,
        confidence: Double,
        status: String,
        isManualOverride: Boolean
    ): MovieEntity {
        val rawGenres: List<TmdbGenreDto>? = details.genres
        val genreIds = rawGenres.orEmpty().map { it.id }
        val releaseYear = tmdbMatcher.extractReleaseYear(details.releaseDate) ?: parsed.year

        return MovieEntity(
            driveFileId = driveFileId,
            tmdbId = details.id,
            normalizedTitle = parsed.title,
            parsedYear = parsed.year,
            resolution = parsed.resolution,
            container = parsed.container,
            codecHint = parsed.codecHint,
            title = details.title,
            originalTitle = details.originalTitle,
            overview = details.overview,
            releaseDate = details.releaseDate,
            releaseYear = releaseYear,
            runtimeMinutes = details.runtime,
            posterPath = details.posterPath,
            backdropPath = details.backdropPath,
            voteAverage = details.voteAverage,
            popularity = details.popularity,
            genreIds = genreIds,
            matchConfidence = confidence,
            matchStatus = status,
            isManualOverride = isManualOverride,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun buildUnmatchedEntity(
        driveFileId: String,
        parsed: ParsedMediaFilename
    ): MovieEntity {
        return MovieEntity(
            driveFileId = driveFileId,
            tmdbId = null,
            normalizedTitle = parsed.title,
            parsedYear = parsed.year,
            resolution = parsed.resolution,
            container = parsed.container,
            codecHint = parsed.codecHint,
            title = parsed.title.ifBlank { parsed.rawFilename },
            originalTitle = null,
            overview = null,
            releaseDate = null,
            releaseYear = parsed.year,
            runtimeMinutes = null,
            posterPath = null,
            backdropPath = null,
            voteAverage = null,
            popularity = null,
            genreIds = emptyList(),
            matchConfidence = 0.0,
            matchStatus = MovieEntity.STATUS_UNMATCHED,
            isManualOverride = false,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private suspend fun loadGenreMap(): Map<Int, String> {
        return movieDao.getGenres().associate { it.id to it.name }
    }

    private fun MovieEntity.toDomain(genreMap: Map<Int, String>): MovieMetadata {
        val resolvedStatus = try {
            MatchStatus.valueOf(matchStatus)
        } catch (_: Exception) {
            MatchStatus.UNMATCHED
        }
        val rawGenreIds: List<Int>? = genreIds
        val genreNames = rawGenreIds.orEmpty().mapNotNull { genreMap[it] }

        return MovieMetadata(
            driveFileId = driveFileId,
            tmdbId = tmdbId,
            normalizedTitle = normalizedTitle,
            parsedYear = parsedYear,
            resolution = resolution,
            container = container,
            codecHint = codecHint,
            title = title,
            originalTitle = originalTitle,
            overview = overview,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            runtimeMinutes = runtimeMinutes,
            posterPath = posterPath,
            backdropPath = backdropPath,
            voteAverage = voteAverage,
            popularity = popularity,
            genres = genreNames,
            matchConfidence = matchConfidence,
            matchStatus = resolvedStatus,
            isManualOverride = isManualOverride,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }
}
