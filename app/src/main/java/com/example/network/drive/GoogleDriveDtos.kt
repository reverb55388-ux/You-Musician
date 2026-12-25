package com.example.network.drive

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DriveUserDto(
    @Json(name = "displayName") val displayName: String = "",
    @Json(name = "emailAddress") val emailAddress: String = "",
    @Json(name = "photoLink") val photoLink: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveStorageQuotaDto(
    @Json(name = "limit") val limit: String? = null,
    @Json(name = "usage") val usage: String? = null,
    @Json(name = "usageInDrive") val usageInDrive: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveAboutDto(
    @Json(name = "user") val user: DriveUserDto? = null,
    @Json(name = "storageQuota") val storageQuota: DriveStorageQuotaDto? = null,
)

@JsonClass(generateAdapter = true)
data class DriveVideoMetadataDto(
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "durationMillis") val durationMillis: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveImageMetadataDto(
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
)

@JsonClass(generateAdapter = true)
data class DriveFileDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "mimeType") val mimeType: String = "",
    @Json(name = "size") val size: String? = null,
    @Json(name = "md5Checksum") val md5Checksum: String? = null,
    @Json(name = "thumbnailLink") val thumbnailLink: String? = null,
    @Json(name = "webViewLink") val webViewLink: String? = null,
    @Json(name = "modifiedTime") val modifiedTime: String? = null,
    @Json(name = "parents") val parents: List<String> = emptyList(),
    @Json(name = "description") val description: String? = null,
    @Json(name = "videoMediaMetadata") val videoMediaMetadata: DriveVideoMetadataDto? = null,
    @Json(name = "imageMediaMetadata") val imageMediaMetadata: DriveImageMetadataDto? = null,
)

@JsonClass(generateAdapter = true)
data class DriveFilesListResponseDto(
    @Json(name = "nextPageToken") val nextPageToken: String? = null,
    @Json(name = "files") val files: List<DriveFileDto> = emptyList(),
)

data class DriveFolderItem(
    val id: String,
    val name: String,
    val modifiedTime: String = "",
)

data class DriveVerificationInfo(
    val verified: Boolean,
    val email: String,
    val displayName: String,
    val usageBytes: Long = 0L,
    val limitBytes: Long = 0L,
    val checkedAt: String = "",
)
