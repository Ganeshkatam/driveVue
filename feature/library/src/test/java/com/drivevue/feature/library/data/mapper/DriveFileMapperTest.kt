package com.drivevue.feature.library.data.mapper

import com.drivevue.core.network.drive.model.DriveCapabilitiesDto
import com.drivevue.core.network.drive.model.DriveFileDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveFileMapperTest {

    private val mapper = DriveFileMapper()

    @Test
    fun `maps valid video file with all metadata including driveId and parents`() {
        val dto = DriveFileDto(
            id = "file_1",
            name = "Dune.2021.1080p.mkv",
            mimeType = "video/x-matroska",
            size = "4500000000",
            modifiedTime = "2025-02-10T18:30:00.000Z",
            createdTime = "2025-02-01T10:00:00Z",
            thumbnailLink = "https://lh3.googleusercontent.com/thumb",
            webViewLink = "https://drive.google.com/file/d/file_1/view",
            md5Checksum = "abc123",
            parents = listOf("folder_movies", "drive_root"),
            driveId = "shared_drive_99",
            capabilities = DriveCapabilitiesDto(canDownload = false)
        )

        val video = mapper.toDomain(dto)
        assertNotNull(video)
        video!!
        assertEquals("file_1", video.id)
        assertEquals("Dune.2021.1080p.mkv", video.name)
        assertEquals("video/x-matroska", video.mimeType)
        assertEquals(4500000000L, video.sizeBytes)
        assertNotNull(video.modifiedTimeEpochMs)
        assertEquals(listOf("folder_movies", "drive_root"), video.parents)
        assertEquals("shared_drive_99", video.driveId)
        assertTrue(video.isInSharedDrive)
        assertFalse(video.canDownload)

        val entity = mapper.toEntity(video, syncedAtEpochMs = 123456L)
        val roundtrip = mapper.fromEntity(entity)
        assertEquals(video, roundtrip)
    }

    @Test
    fun `missing file size maps safely to null without crashing`() {
        val dtoNullSize = DriveFileDto(
            id = "file_no_size",
            name = "Sample.mp4",
            mimeType = "video/mp4",
            size = null
        )
        val dtoBlankSize = DriveFileDto(
            id = "file_blank_size",
            name = "Sample2.mp4",
            mimeType = "video/mp4",
            size = "   "
        )

        val video1 = mapper.toDomain(dtoNullSize)
        val video2 = mapper.toDomain(dtoBlankSize)

        assertNotNull(video1)
        assertNull(video1?.sizeBytes)
        assertNotNull(video2)
        assertNull(video2?.sizeBytes)
    }

    @Test
    fun `invalid file metadata is rejected cleanly`() {
        assertNull(mapper.toDomain(DriveFileDto(id = "", name = "Movie.mp4", mimeType = "video/mp4")))
        assertNull(mapper.toDomain(DriveFileDto(id = "123", name = "   ", mimeType = "video/mp4")))
        assertNull(mapper.toDomain(DriveFileDto(id = "123", name = "Doc.pdf", mimeType = "application/pdf")))
        assertNull(mapper.toDomain(DriveFileDto(id = "123", name = "Folder", mimeType = "application/vnd.google-apps.folder")))
        assertNull(mapper.toDomain(DriveFileDto(id = "123", name = "BadSize.mkv", mimeType = "video/x-matroska", size = "-50")))
        assertNull(mapper.toDomain(DriveFileDto(id = "123", name = "CorruptSize.mkv", mimeType = "video/x-matroska", size = "NaN")))
    }
}
