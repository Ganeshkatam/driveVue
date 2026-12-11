package com.drivevue.core.metadata.model

import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import com.drivevue.core.metadata.parser.FilenameParser
import java.util.Locale

data class MovieCatalogItem(
    val driveFileId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long?,
    val modifiedTimeEpochMs: Long?,
    val driveId: String?,
    val title: String,
    val originalTitle: String?,
    val overview: String?,
    val releaseYear: Int?,
    val runtimeMinutes: Int?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val voteAverage: Double?,
    val popularity: Double?,
    val genres: List<String>,
    val resolution: String?,
    val container: String?,
    val codecHint: String?,
    val matchStatus: MatchStatus,
    val matchConfidence: Double,
    val isManualOverride: Boolean,
    val watchPositionMs: Long = 0L,
    val watchDurationMs: Long = 0L,
    val isWatchedCompleted: Boolean = false,
    val lastWatchedAtEpochMs: Long = 0L
) {
    val canResume: Boolean
        get() = watchPositionMs > 0L && !isWatchedCompleted

    val watchProgressFraction: Float
        get() = if (watchDurationMs > 0L) {
            (watchPositionMs.toFloat() / watchDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val needsMatchReview: Boolean
        get() = matchStatus == MatchStatus.UNMATCHED || matchStatus == MatchStatus.LOW_CONFIDENCE

    val technicalBadges: List<String>
        get() = buildList {
            resolution?.let { add(it) }
            container?.let { add(it) }
            codecHint?.let { add(it) }
            if (!driveId.isNullOrBlank()) add("Shared Drive")
        }

    fun formattedRuntime(): String? {
        val mins = runtimeMinutes ?: return null
        if (mins <= 0) return null
        val hours = mins / 60
        val rem = mins % 60
        return if (hours > 0) "${hours}h ${rem}m" else "${rem}m"
    }

    fun formattedRating(): String? {
        val rating = voteAverage ?: return null
        if (rating <= 0.0) return null
        return String.format(Locale.US, "%.1f", rating)
    }

    fun formattedFileSize(): String? {
        val bytes = sizeBytes ?: return null
        if (bytes <= 0L) return null
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.0f MB", mb)
    }

    fun formattedResumeTimestamp(): String? {
        if (!canResume) return null
        val totalSeconds = (watchPositionMs / 1000L).coerceAtLeast(1L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

object MovieCatalogMapper {

    fun buildCatalog(
        driveFiles: List<DriveFileEntity>,
        metadataList: List<MovieMetadata>,
        watchProgressList: List<WatchProgressEntity>,
        filenameParser: FilenameParser = FilenameParser()
    ): List<MovieCatalogItem> {
        val metadataByFileId = metadataList.associateBy { it.driveFileId }
        val progressByFileId = watchProgressList.associateBy { it.driveFileId }

        if (driveFiles.isNotEmpty()) {
            return driveFiles.map { file ->
                fromParts(
                    driveFile = file,
                    metadata = metadataByFileId[file.fileId],
                    progress = progressByFileId[file.fileId],
                    filenameParser = filenameParser
                )
            }
        }

        // If drive_files table is empty in tests or transient states, fall back to cached movies
        return metadataList.map { metadata ->
            fromMetadataOnly(
                metadata = metadata,
                progress = progressByFileId[metadata.driveFileId]
            )
        }
    }

    fun fromParts(
        driveFile: DriveFileEntity,
        metadata: MovieMetadata?,
        progress: WatchProgressEntity?,
        filenameParser: FilenameParser = FilenameParser()
    ): MovieCatalogItem {
        val parsed = if (metadata == null) filenameParser.parse(driveFile.name) else null
        return MovieCatalogItem(
            driveFileId = driveFile.fileId,
            fileName = driveFile.name,
            mimeType = driveFile.mimeType,
            sizeBytes = driveFile.sizeBytes,
            modifiedTimeEpochMs = driveFile.modifiedTimeEpochMs,
            driveId = driveFile.driveId,
            title = metadata?.title ?: parsed?.title?.ifBlank { driveFile.name } ?: driveFile.name,
            originalTitle = metadata?.originalTitle,
            overview = metadata?.overview,
            releaseYear = metadata?.releaseYear ?: parsed?.year,
            runtimeMinutes = metadata?.runtimeMinutes,
            posterUrl = metadata?.posterUrl,
            backdropUrl = metadata?.backdropUrl,
            voteAverage = metadata?.voteAverage,
            popularity = metadata?.popularity,
            genres = metadata?.genres.orEmpty(),
            resolution = metadata?.resolution ?: parsed?.resolution,
            container = metadata?.container ?: parsed?.container,
            codecHint = metadata?.codecHint ?: parsed?.codecHint,
            matchStatus = metadata?.matchStatus ?: MatchStatus.UNMATCHED,
            matchConfidence = metadata?.matchConfidence ?: 0.0,
            isManualOverride = metadata?.isManualOverride ?: false,
            watchPositionMs = progress?.positionMs ?: 0L,
            watchDurationMs = progress?.durationMs ?: 0L,
            isWatchedCompleted = progress?.isCompleted ?: false,
            lastWatchedAtEpochMs = progress?.lastWatchedAtEpochMs ?: 0L
        )
    }

    fun fromMetadataOnly(
        metadata: MovieMetadata,
        progress: WatchProgressEntity?
    ): MovieCatalogItem {
        return MovieCatalogItem(
            driveFileId = metadata.driveFileId,
            fileName = metadata.normalizedTitle,
            mimeType = "video/*",
            sizeBytes = null,
            modifiedTimeEpochMs = metadata.updatedAtEpochMs,
            driveId = null,
            title = metadata.title,
            originalTitle = metadata.originalTitle,
            overview = metadata.overview,
            releaseYear = metadata.releaseYear,
            runtimeMinutes = metadata.runtimeMinutes,
            posterUrl = metadata.posterUrl,
            backdropUrl = metadata.backdropUrl,
            voteAverage = metadata.voteAverage,
            popularity = metadata.popularity,
            genres = metadata.genres,
            resolution = metadata.resolution,
            container = metadata.container,
            codecHint = metadata.codecHint,
            matchStatus = metadata.matchStatus,
            matchConfidence = metadata.matchConfidence,
            isManualOverride = metadata.isManualOverride,
            watchPositionMs = progress?.positionMs ?: 0L,
            watchDurationMs = progress?.durationMs ?: 0L,
            isWatchedCompleted = progress?.isCompleted ?: false,
            lastWatchedAtEpochMs = progress?.lastWatchedAtEpochMs ?: 0L
        )
    }
}
