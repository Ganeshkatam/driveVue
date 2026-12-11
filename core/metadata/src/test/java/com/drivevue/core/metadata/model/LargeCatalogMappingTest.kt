package com.drivevue.core.metadata.model

import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.database.entity.WatchProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeCatalogMappingTest {

    @Test
    fun builds1500ItemCatalogDeterministicallyWithPartialMetadataAndProgress() {
        val driveFiles = (1..1500).map { idx ->
            DriveFileEntity(
                fileId = "file_$idx",
                name = "Sample.Movie.$idx.2021.1080p.BluRay.x265.mkv",
                mimeType = "video/x-matroska",
                sizeBytes = 2_000_000_000L,
                modifiedTimeEpochMs = idx.toLong()
            )
        }
        val metadata = (1..750).map { idx ->
            MovieMetadata(
                driveFileId = "file_$idx",
                tmdbId = idx,
                normalizedTitle = "Sample Movie $idx",
                parsedYear = 2021,
                resolution = "1080p",
                container = "MKV",
                codecHint = "x265",
                title = "Sample Movie $idx",
                originalTitle = null,
                overview = "Overview $idx",
                releaseDate = "2021-01-01",
                releaseYear = 2021,
                runtimeMinutes = 120,
                posterPath = "/p_$idx.jpg",
                backdropPath = "/b_$idx.jpg",
                voteAverage = 7.5,
                popularity = idx.toDouble(),
                genres = listOf("Action"),
                matchConfidence = 0.95,
                matchStatus = MatchStatus.MATCHED,
                isManualOverride = false,
                updatedAtEpochMs = 1L
            )
        }
        val progress = (1..100).map { idx ->
            WatchProgressEntity(
                driveFileId = "file_$idx",
                positionMs = 300_000L,
                durationMs = 7_200_000L,
                isCompleted = false,
                lastWatchedAtEpochMs = idx.toLong()
            )
        }

        val catalog = MovieCatalogMapper.buildCatalog(driveFiles, metadata, progress)
        assertEquals(1500, catalog.size)
        assertEquals(750, catalog.count { it.matchStatus == MatchStatus.MATCHED })
        assertEquals(750, catalog.count { it.matchStatus == MatchStatus.UNMATCHED })
        assertEquals(100, catalog.count { it.canResume })
        assertTrue(catalog[1499].title.contains("Sample Movie 1500"))
    }
}
