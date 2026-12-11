package com.drivevue.core.metadata.model

import com.drivevue.core.common.model.DriveError
import com.drivevue.core.network.tmdb.TmdbImageUrls

enum class MatchStatus {
    MATCHED,
    LOW_CONFIDENCE,
    UNMATCHED,
    MANUAL_OVERRIDE
}

data class MovieMetadata(
    val driveFileId: String,
    val tmdbId: Int?,
    val normalizedTitle: String,
    val parsedYear: Int?,
    val resolution: String?,
    val container: String?,
    val codecHint: String?,
    val title: String,
    val originalTitle: String?,
    val overview: String?,
    val releaseDate: String?,
    val releaseYear: Int?,
    val runtimeMinutes: Int?,
    val posterPath: String?,
    val backdropPath: String?,
    val voteAverage: Double?,
    val popularity: Double?,
    val genres: List<String>,
    val matchConfidence: Double,
    val matchStatus: MatchStatus,
    val isManualOverride: Boolean,
    val updatedAtEpochMs: Long
) {
    val posterUrl: String?
        get() = TmdbImageUrls.posterUrl(posterPath)

    val backdropUrl: String?
        get() = TmdbImageUrls.backdropUrl(backdropPath)

    companion object {
        const val TMDB_ATTRIBUTION_NOTICE =
            "This product uses the TMDB API but is not endorsed or certified by TMDB."
    }
}

data class TmdbMovieCandidate(
    val tmdbId: Int,
    val title: String,
    val originalTitle: String?,
    val overview: String?,
    val releaseDate: String?,
    val releaseYear: Int?,
    val posterPath: String?,
    val backdropPath: String?,
    val genreIds: List<Int>,
    val voteAverage: Double?,
    val popularity: Double?,
    val confidence: Double
) {
    val posterUrl: String?
        get() = TmdbImageUrls.posterUrl(posterPath)
}

sealed interface MetadataSyncProgress {
    data object Idle : MetadataSyncProgress
    data class Processing(val current: Int, val total: Int, val currentTitle: String) : MetadataSyncProgress
    data class Completed(
        val totalProcessed: Int,
        val matchedCount: Int,
        val lowConfidenceCount: Int,
        val unmatchedCount: Int,
        val skippedManualOverrides: Int
    ) : MetadataSyncProgress
    data class Failed(val error: DriveError) : MetadataSyncProgress
}
