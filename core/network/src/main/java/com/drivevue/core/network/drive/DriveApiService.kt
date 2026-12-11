package com.drivevue.core.network.drive

import com.drivevue.core.network.drive.model.DriveChangeListDto
import com.drivevue.core.network.drive.model.DriveFileListDto
import com.drivevue.core.network.drive.model.DriveStartPageTokenDto
import com.drivevue.core.network.drive.model.SharedDriveListDto
import retrofit2.http.GET
import retrofit2.http.Query

interface DriveApiService {

    @GET("files")
    suspend fun listVideos(
        @Query("q") query: String =
            "mimeType contains 'video/' and trashed = false",

        @Query("pageSize") pageSize: Int = 1000,

        @Query("pageToken") pageToken: String? = null,

        @Query("corpora") corpora: String = "allDrives",

        @Query("driveId") driveId: String? = null,

        @Query("spaces") spaces: String = "drive",

        @Query("includeItemsFromAllDrives")
        includeItemsFromAllDrives: Boolean = true,

        @Query("supportsAllDrives")
        supportsAllDrives: Boolean = true,

        @Query("orderBy")
        orderBy: String = "modifiedTime desc",

        @Query("fields")
        fields: String =
            "nextPageToken,incompleteSearch," +
            "files(id,name,mimeType,size,modifiedTime," +
            "createdTime,thumbnailLink,webViewLink," +
            "md5Checksum,parents,driveId,capabilities(canDownload))"
    ): DriveFileListDto

    @GET("drives")
    suspend fun listSharedDrives(
        @Query("pageSize") pageSize: Int = 100,

        @Query("pageToken") pageToken: String? = null,

        @Query("fields")
        fields: String = "nextPageToken,drives(id,name)"
    ): SharedDriveListDto

    @GET("changes/startPageToken")
    suspend fun getStartPageToken(
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true
    ): DriveStartPageTokenDto

    @GET("changes")
    suspend fun listChanges(
        @Query("pageToken") pageToken: String,

        @Query("pageSize") pageSize: Int = 1000,

        @Query("spaces") spaces: String = "drive",

        @Query("includeItemsFromAllDrives")
        includeItemsFromAllDrives: Boolean = true,

        @Query("supportsAllDrives")
        supportsAllDrives: Boolean = true,

        @Query("includeRemoved")
        includeRemoved: Boolean = true,

        @Query("fields")
        fields: String =
            "nextPageToken,newStartPageToken," +
            "changes(fileId,removed,file(id,name,mimeType,size,modifiedTime," +
            "createdTime,thumbnailLink,webViewLink,md5Checksum,parents,driveId,trashed,capabilities(canDownload)))"
    ): DriveChangeListDto
}
