package com.drivevue.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "movies",
    indices = [
        Index(value = ["tmdbId"]),
        Index(value = ["matchStatus"]),
        Index(value = ["releaseYear"])
    ]
)
data class MovieEntity(
    @PrimaryKey
    val driveFileId: String,
    val tmdbId: Int? = null,
    val normalizedTitle: String,
    val parsedYear: Int? = null,
    val resolution: String? = null,
    val container: String? = null,
    val codecHint: String? = null,
    val title: String,
    val originalTitle: String? = null,
    val overview: String? = null,
    val releaseDate: String? = null,
    val releaseYear: Int? = null,
    val runtimeMinutes: Int? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: Double? = null,
    val popularity: Double? = null,
    val genreIds: List<Int> = emptyList(),
    val matchConfidence: Double = 0.0,
    val matchStatus: String = STATUS_UNMATCHED,
    val isManualOverride: Boolean = false,
    val updatedAtEpochMs: Long = 0L
) {
    companion object {
        const val STATUS_MATCHED = "MATCHED"
        const val STATUS_LOW_CONFIDENCE = "LOW_CONFIDENCE"
        const val STATUS_UNMATCHED = "UNMATCHED"
        const val STATUS_MANUAL_OVERRIDE = "MANUAL_OVERRIDE"
    }
}
