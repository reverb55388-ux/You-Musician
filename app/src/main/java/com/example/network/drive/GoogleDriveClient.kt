package com.example.network.drive

import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class DriveApiException(
    message: String,
    val statusCode: Int = 0,
    cause: Throwable? = null,
) : IOException(message, cause) {
    class TokenExpired(message: String = "Google Drive session expired. Please reconnect your account.") :
        DriveApiException(message, 401)

    class AccessDenied(message: String = "Access denied. Check Drive sharing permissions or re-authorize read-only access.") :
        DriveApiException(message, 403)

    class QuotaExceeded(message: String = "Google Drive API quota reached. Please wait a moment and try again.") :
        DriveApiException(message, 429)

    class NotFound(message: String = "The requested Google Drive folder or file was not found.") :
        DriveApiException(message, 404)

    class Network(message: String = "Unable to reach Google Drive. Check your internet connection.", cause: Throwable? = null) :
        DriveApiException(message, 0, cause)
}

/**
 * Creates secure Retrofit clients for Google Drive API v3.
 *
 * Security safeguards:
 * - Strictly HTTPS (https://www.googleapis.com/).
 * - Host-scoped Authorization: Bearer header (never sent to third-party hosts).
 * - Never logs access tokens, refresh tokens, or Authorization headers.
 * - Bounded retry/backoff on HTTP 429 / 5xx respecting Drive API quotas.
 */
object GoogleDriveClient {
    const val DRIVE_API_HOST = "www.googleapis.com"
    const val DRIVE_BASE_URL = "https://www.googleapis.com/"
    const val SCOPE_DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"
    const val SCOPE_USER_EMAIL = "https://www.googleapis.com/auth/userinfo.email"

    private val moshi: Moshi = Moshi.Builder().build()

    fun isGoogleApiHost(host: String): Boolean =
        host.equals(DRIVE_API_HOST, ignoreCase = true)

    fun create(tokenProvider: () -> String?): GoogleDriveApi {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder().header("Accept", "application/json")
                val token = tokenProvider()
                if (!token.isNullOrBlank() && isGoogleApiHost(original.url.host)) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
                val request = reqBuilder.build()
                var response: Response = chain.proceed(request)
                var attempt = 0
                while ((response.code == 429 || response.code == 503 || response.code == 500) && attempt < 2) {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L)
                    val waitMs = (retryAfterSec ?: (attempt + 1L)) * 600L
                    response.close()
                    runCatching { Thread.sleep(waitMs) }
                    attempt++
                    response = chain.proceed(request)
                }
                response
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(DRIVE_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GoogleDriveApi::class.java)
    }

    fun mapError(error: Throwable): DriveApiException {
        if (error is DriveApiException) return error
        if (error is HttpException) {
            val body = runCatching { error.response()?.errorBody()?.string().orEmpty() }.getOrDefault("")
            val lowered = body.lowercase()
            return when (error.code()) {
                401 -> DriveApiException.TokenExpired()
                403 -> if (lowered.contains("ratelimitexceeded") || lowered.contains("quotaexceeded")) {
                    DriveApiException.QuotaExceeded()
                } else {
                    DriveApiException.AccessDenied()
                }
                429 -> DriveApiException.QuotaExceeded()
                404 -> DriveApiException.NotFound()
                else -> DriveApiException.Network("Google Drive returned HTTP ${error.code()}.", error)
            }
        }
        return DriveApiException.Network(error.message ?: "Unable to connect to Google Drive.", error)
    }
}
