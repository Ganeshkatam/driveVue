package com.drivevue.feature.library.data.mapper

import com.drivevue.core.database.entity.DriveFileEntity
import com.drivevue.core.network.drive.model.DriveFileDto
import com.drivevue.core.network.drive.model.SharedDriveDto
import com.drivevue.feature.library.domain.model.DriveVideo
import com.drivevue.feature.library.domain.model.SharedDrive
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

/**
 * Validates and normalizes Google Drive API DTOs into domain and database models.
 */
class DriveFileMapper @Inject constructor() {

    /**
     * Maps a [DriveFileDto] to a [DriveVideo], returning `null` if required metadata is invalid
     * or the file is not a video MIME type. Missing file size is preserved safely as `null`.
     */
    fun toDomain(dto: DriveFileDto): DriveVideo? {
        val rawId: String? = dto.id
        val cleanId = rawId?.trim().orEmpty()
        if (cleanId.isEmpty()) return null

        val rawName: String? = dto.name
        val cleanName = rawName?.trim().orEmpty()
        if (cleanName.isEmpty()) return null

        val rawMime: String? = dto.mimeType
        val cleanMime = rawMime?.trim().orEmpty()
        if (!cleanMime.lowercase(Locale.US).startsWith(VIDEO_MIME_PREFIX)) return null

        val parsedSize: Long? = when {
            dto.size.isNullOrBlank() -> null
            else -> {
                val value = dto.size?.trim()?.toLongOrNull() ?: return null
                if (value < 0L) return null
                value
            }
        }

        val cleanModifiedIso = dto.modifiedTime?.trim()?.takeIf { it.isNotEmpty() }
        val modifiedEpochMs = parseIso8601UtcMillis(cleanModifiedIso)

        val rawParents: List<String>? = dto.parents
        val cleanParents = rawParents.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val cleanDriveId = dto.driveId?.trim()?.takeIf { it.isNotEmpty() }

        return DriveVideo(
            id = cleanId,
            name = cleanName,
            mimeType = cleanMime,
            sizeBytes = parsedSize,
            modifiedTimeIso = cleanModifiedIso,
            modifiedTimeEpochMs = modifiedEpochMs,
            createdTimeIso = dto.createdTime?.trim()?.takeIf { it.isNotEmpty() },
            thumbnailLink = dto.thumbnailLink?.trim()?.takeIf { it.isNotEmpty() },
            webViewLink = dto.webViewLink?.trim()?.takeIf { it.isNotEmpty() },
            md5Checksum = dto.md5Checksum?.trim()?.takeIf { it.isNotEmpty() },
            parents = cleanParents,
            driveId = cleanDriveId,
            canDownload = dto.capabilities?.canDownload ?: true
        )
    }

    fun toSharedDrive(dto: SharedDriveDto): SharedDrive? {
        val id = dto.id.trim()
        val name = dto.name.trim()
        if (id.isEmpty() || name.isEmpty()) return null
        return SharedDrive(id = id, name = name)
    }

    fun toEntity(video: DriveVideo, syncedAtEpochMs: Long): DriveFileEntity {
        return DriveFileEntity(
            fileId = video.id,
            name = video.name,
            mimeType = video.mimeType,
            sizeBytes = video.sizeBytes,
            modifiedTimeIso = video.modifiedTimeIso,
            modifiedTimeEpochMs = video.modifiedTimeEpochMs,
            createdTimeIso = video.createdTimeIso,
            thumbnailLink = video.thumbnailLink,
            webViewLink = video.webViewLink,
            md5Checksum = video.md5Checksum,
            parents = video.parents,
            driveId = video.driveId,
            canDownload = video.canDownload,
            lastSyncedAtEpochMs = syncedAtEpochMs
        )
    }

    fun fromEntity(entity: DriveFileEntity): DriveVideo {
        return DriveVideo(
            id = entity.fileId,
            name = entity.name,
            mimeType = entity.mimeType,
            sizeBytes = entity.sizeBytes,
            modifiedTimeIso = entity.modifiedTimeIso,
            modifiedTimeEpochMs = entity.modifiedTimeEpochMs,
            createdTimeIso = entity.createdTimeIso,
            thumbnailLink = entity.thumbnailLink,
            webViewLink = entity.webViewLink,
            md5Checksum = entity.md5Checksum,
            parents = entity.parents,
            driveId = entity.driveId,
            canDownload = entity.canDownload
        )
    }

    private fun parseIso8601UtcMillis(isoString: String?): Long? {
        if (isoString.isNullOrBlank()) return null
        for (pattern in ISO_PATTERNS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = sdf.parse(isoString)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next ISO format
            }
        }
        return null
    }

    companion object {
        private const val VIDEO_MIME_PREFIX = "video/"
        private val ISO_PATTERNS = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
    }
}
