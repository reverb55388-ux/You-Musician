package com.example.network.spotify

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class SpotifyPkceChallenge(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
    val authorizationUrl: String,
)

sealed class SpotifyTokenOutcome {
    data class Success(val expiresInSec: Long) : SpotifyTokenOutcome()
    data class Failed(val message: String) : SpotifyTokenOutcome()
}

/**
 * Implements official Spotify OAuth 2.0 Authorization Code with PKCE (no Client Secret in APK).
 *
 * Security invariants:
 * - Generates cryptographically random code_verifier, SHA-256 S256 code_challenge, and CSRF state.
 * - Verifies returned OAuth `state` before exchanging authorization code.
 * - Holds short-lived access/refresh tokens strictly in memory (never logged or written in plain text).
 * - Requests minimal scopes needed for metadata/playlists and optional Connect handoff status.
 */
class SpotifyAuthManager {

    private val accessTokenRef = AtomicReference<String?>(null)
    private val refreshTokenRef = AtomicReference<String?>(null)
    private val pendingChallengeRef = AtomicReference<SpotifyPkceChallenge?>(null)
    private val activeClientIdRef = AtomicReference<String>("")

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun currentAccessToken(): String? = accessTokenRef.get()?.takeIf { it.isNotBlank() }

    fun hasActiveSession(): Boolean = currentAccessToken() != null

    fun setSessionTokenForTesting(token: String?) {
        accessTokenRef.set(token?.trim()?.takeIf { it.isNotEmpty() })
    }

    fun startPkceFlow(clientId: String): Result<SpotifyPkceChallenge> {
        val cleanId = clientId.trim()
        if (!isValidClientId(cleanId)) {
            return Result.failure(
                IllegalArgumentException("Enter a valid Spotify Client ID from the Spotify Developer Dashboard."),
            )
        }
        val challenge = buildPkceChallenge(cleanId)
        activeClientIdRef.set(cleanId)
        pendingChallengeRef.set(challenge)
        return Result.success(challenge)
    }

    suspend fun handleRedirectUri(uri: Uri): SpotifyTokenOutcome = withContext(Dispatchers.IO) {
        if (uri.scheme != REDIRECT_SCHEME || uri.host != REDIRECT_HOST) {
            return@withContext SpotifyTokenOutcome.Failed("Unexpected Spotify redirect URI.")
        }
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            pendingChallengeRef.set(null)
            return@withContext SpotifyTokenOutcome.Failed("Spotify authorization denied: $error")
        }
        val code = uri.getQueryParameter("code")?.trim().orEmpty()
        val returnedState = uri.getQueryParameter("state")?.trim().orEmpty()
        val pending = pendingChallengeRef.getAndSet(null)
            ?: return@withContext SpotifyTokenOutcome.Failed("No active Spotify authorization session. Please try Connect again.")
        if (returnedState != pending.state) {
            return@withContext SpotifyTokenOutcome.Failed("Security check failed: OAuth state mismatch.")
        }
        if (code.isBlank()) {
            return@withContext SpotifyTokenOutcome.Failed("Spotify did not return an authorization code.")
        }
        exchangeCodeForTokens(activeClientIdRef.get(), code, pending.codeVerifier)
    }

    private fun exchangeCodeForTokens(
        clientId: String,
        code: String,
        codeVerifier: String,
    ): SpotifyTokenOutcome {
        return runCatching {
            val form = FormBody.Builder()
                .add("client_id", clientId)
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", REDIRECT_URI)
                .add("code_verifier", codeVerifier)
                .build()
            val req = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(form)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val desc = runCatching { JSONObject(raw).optString("error_description") }.getOrDefault("")
                    return SpotifyTokenOutcome.Failed(
                        desc.ifBlank { "Spotify token exchange failed (HTTP ${resp.code}). Verify redirect URI $REDIRECT_URI." },
                    )
                }
                val json = JSONObject(raw)
                val access = json.optString("access_token").trim()
                val refresh = json.optString("refresh_token").trim()
                val expiresIn = json.optLong("expires_in", 3600L)
                if (access.isBlank()) {
                    return SpotifyTokenOutcome.Failed("Spotify token response missing access token.")
                }
                accessTokenRef.set(access)
                if (refresh.isNotBlank()) refreshTokenRef.set(refresh)
                SpotifyTokenOutcome.Success(expiresIn)
            }
        }.getOrElse { err ->
            SpotifyTokenOutcome.Failed(err.message ?: "Unable to exchange Spotify authorization code.")
        }
    }

    suspend fun refreshAccessToken(clientId: String): Boolean = withContext(Dispatchers.IO) {
        val refresh = refreshTokenRef.get()?.takeIf { it.isNotBlank() } ?: return@withContext false
        val cleanId = clientId.trim().ifBlank { activeClientIdRef.get() }
        if (cleanId.isBlank()) return@withContext false
        runCatching {
            val form = FormBody.Builder()
                .add("client_id", cleanId)
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .build()
            val req = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    clearSession()
                    return@withContext false
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token").trim()
                val newRefresh = json.optString("refresh_token").trim()
                if (newAccess.isBlank()) return@withContext false
                accessTokenRef.set(newAccess)
                if (newRefresh.isNotBlank()) refreshTokenRef.set(newRefresh)
                true
            }
        }.getOrDefault(false)
    }

    fun clearSession() {
        accessTokenRef.set(null)
        refreshTokenRef.set(null)
        pendingChallengeRef.set(null)
    }

    companion object {
        const val REDIRECT_SCHEME = "youmusician"
        const val REDIRECT_HOST = "spotify-callback"
        const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"
        const val AUTHORIZE_ENDPOINT = "https://accounts.spotify.com/authorize"
        const val TOKEN_ENDPOINT = "https://accounts.spotify.com/api/token"
        const val SCOPES = "user-read-private user-library-read playlist-read-private"

        fun isValidClientId(clientId: String): Boolean =
            Regex("^[A-Za-z0-9]{16,64}$").matches(clientId.trim())

        fun buildPkceChallenge(clientId: String): SpotifyPkceChallenge {
            val verifier = generateRandomUrlSafe(64)
            val challenge = sha256Base64Url(verifier)
            val state = generateRandomUrlSafe(24)
            val authUrl = Uri.parse(AUTHORIZE_ENDPOINT).buildUpon()
                .appendQueryParameter("client_id", clientId.trim())
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("redirect_uri", REDIRECT_URI)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("state", state)
                .appendQueryParameter("scope", SCOPES)
                .build()
                .toString()
            return SpotifyPkceChallenge(
                codeVerifier = verifier,
                codeChallenge = challenge,
                state = state,
                authorizationUrl = authUrl,
            )
        }

        private fun generateRandomUrlSafe(byteCount: Int): String {
            val bytes = ByteArray(byteCount)
            SecureRandom().nextBytes(bytes)
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        }

        fun sha256Base64Url(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
            return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        }
    }
}
