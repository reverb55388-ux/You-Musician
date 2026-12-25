package com.example.network

import java.net.URI

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult()
    data class Invalid(val reason: String) : UrlValidationResult()
}

/**
 * Security guardrails enforcing HTTPS-only backend URLs and preventing accidental
 * direct Telegram Bot API calls (which would leak Bot Tokens into the Android client).
 */
object SecurityValidator {

    private val botTokenPattern = Regex("""\b\d{6,12}:[A-Za-z0-9_-]{25,}\b""")

    fun validateBackendBaseUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return UrlValidationResult.Invalid("Enter your deployed HTTPS backend URL.")
        }
        if (trimmed.contains("api.telegram.org", ignoreCase = true)) {
            return UrlValidationResult.Invalid(
                "Do not enter api.telegram.org directly. Point to your secure backend proxy instead."
            )
        }
        if (botTokenPattern.containsMatchIn(trimmed)) {
            return UrlValidationResult.Invalid(
                "Never enter a Telegram Bot Token in the app. Keep tokens strictly on your backend server."
            )
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlValidationResult.Invalid("URL format is invalid.")

        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return UrlValidationResult.Invalid("Backend URL must include a valid host name.")
        }
        if (scheme != "https") {
            return UrlValidationResult.Invalid("Only secure https:// backend URLs are allowed.")
        }
        return UrlValidationResult.Valid(trimmed)
    }

    fun isSafeExternalHttpsUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() == "https" && !uri.host.isNullOrBlank()
    }

    fun sanitizeStreamUrl(baseUrl: String, streamPathOrUrl: String): String? {
        val candidate = if (streamPathOrUrl.startsWith("https://", ignoreCase = true)) {
            streamPathOrUrl.trim()
        } else {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val cleanPath = streamPathOrUrl.trim().let { if (it.startsWith("/")) it else "/$it" }
            "$cleanBase$cleanPath"
        }
        if (candidate.contains("api.telegram.org", ignoreCase = true)) return null
        if (botTokenPattern.containsMatchIn(candidate)) return null
        return if (isSafeExternalHttpsUrl(candidate)) candidate else null
    }
}
