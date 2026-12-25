package com.example.network.drive

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Official Google Drive API v3 endpoints (read-only least-privilege scope: drive.readonly).
 */
interface GoogleDriveApi {

    @GET("drive/v3/about")
    suspend fun getAbout(
        @Query("fields") fields: String = "user(displayName,emailAddress,photoLink),storageQuota(limit,usage,usageInDrive)",
    ): DriveAboutDto

    @GET("drive/v3/files")
    suspend fun listFiles(
        @Query("q") query: String,
        @Query("fields") fields: String = DEFAULT_FILE_FIELDS,
        @Query("pageSize") pageSize: Int = 100,
        @Query("pageToken") pageToken: String? = null,
        @Query("orderBy") orderBy: String = "folder,modifiedTime desc",
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
        @Query("includeItemsFromAllDrives") includeItemsFromAllDrives: Boolean = true,
    ): DriveFilesListResponseDto

    @GET("drive/v3/files/{fileId}")
    suspend fun getFileMetadata(
        @Path("fileId") fileId: String,
        @Query("fields") fields: String = SINGLE_FILE_FIELDS,
        @Query("supportsAllDrives") supportsAllDrives: Boolean = true,
    ): DriveFileDto

    companion object {
        const val SINGLE_FILE_FIELDS =
            "id,name,mimeType,size,md5Checksum,thumbnailLink,webViewLink,modifiedTime,parents,description,videoMediaMetadata,imageMediaMetadata"
        const val DEFAULT_FILE_FIELDS = "nextPageToken,files($SINGLE_FILE_FIELDS)"
    }
}
