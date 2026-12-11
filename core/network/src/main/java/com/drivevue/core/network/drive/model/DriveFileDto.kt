package com.drivevue.core.network.drive.model

data class DriveFileDto(
    val id: String,
    val name: String,
    val mimeType: String,
    val size: String? = null,
    val modifiedTime: String? = null,
    val createdTime: String? = null,
    val thumbnailLink: String? = null,
    val webViewLink: String? = null,
    val md5Checksum: String? = null,
    val parents: List<String> = emptyList(),
    val driveId: String? = null,
    val capabilities: DriveCapabilitiesDto? = null
)

data class DriveCapabilitiesDto(
    val canDownload: Boolean? = null
)

data class DriveFileListDto(
    val files: List<DriveFileDto> = emptyList(),
    val nextPageToken: String? = null,
    val incompleteSearch: Boolean = false
)

data class SharedDriveDto(
    val id: String,
    val name: String
)

data class SharedDriveListDto(
    val drives: List<SharedDriveDto> = emptyList(),
    val nextPageToken: String? = null
)
