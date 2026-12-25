package com.example.network

import com.example.network.drive.GoogleDriveClient
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Host-scoped authentication interceptor shared by Coil, Media3 audio service,
 * and the in-app Media3 video player.
 *
 * Security invariants:
 * - X-Client-Key is ONLY attached to the user's configured HTTPS Telegram backend host.
 * - Authorization: Bearer <token> is ONLY attached to www.googleapis.com.
 * - Never leaks credentials across origins or logs header values.
 */
class DualSourceAuthInterceptor(
    private val backendHostProvider: () -> String,
    private val backendClientKeyProvider: () -> String,
    private val driveAccessTokenProvider: () -> String?,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val host = original.url.host
        val isHttps = original.url.isHttps
        val builder = original.newBuilder()

        if (isHttps) {
            val configuredHost = backendHostProvider().trim()
            val key = backendClientKeyProvider().trim()
            if (configuredHost.isNotBlank() &&
                key.isNotBlank() &&
                host.equals(configuredHost, ignoreCase = true)
            ) {
                builder.header("X-Client-Key", key)
            } else if (GoogleDriveClient.isGoogleApiHost(host)) {
                val token = driveAccessTokenProvider()?.trim()
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                }
            }
        }

        return chain.proceed(builder.build())
    }
}
