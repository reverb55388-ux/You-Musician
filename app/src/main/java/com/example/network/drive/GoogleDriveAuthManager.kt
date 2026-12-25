package com.example.network.drive

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

sealed class DriveAuthOutcome {
    data class Authorized(val hasToken: Boolean) : DriveAuthOutcome()
    data class ResolutionRequired(val intentSender: IntentSender) : DriveAuthOutcome()
    data class Failed(val message: String, val isConfigError: Boolean = false) : DriveAuthOutcome()
}

/**
 * Manages official Google Identity Services OAuth 2.0 authorization for Google Drive.
 *
 * Security design:
 * - Requests minimum necessary scopes: drive.readonly and userinfo.email.
 * - Zero client secrets embedded in the APK.
 * - Short-lived OAuth access tokens are kept strictly in memory (AtomicReference)
 *   and NEVER written to logs, DataStore, SharedPreferences, or Room.
 * - Supports clearing invalidated tokens (HTTP 401) and full access revocation on disconnect.
 */
class GoogleDriveAuthManager(private val appContext: Context) {

    private val accessTokenRef = AtomicReference<String?>(null)

    private val requestedScopes: List<Scope> = listOf(
        Scope(GoogleDriveClient.SCOPE_DRIVE_READONLY),
        Scope(GoogleDriveClient.SCOPE_USER_EMAIL),
    )

    fun currentAccessToken(): String? = accessTokenRef.get()?.takeIf { it.isNotBlank() }

    fun hasActiveSession(): Boolean = currentAccessToken() != null

    fun setSessionTokenForTesting(token: String?) {
        accessTokenRef.set(token?.trim()?.takeIf { it.isNotEmpty() })
    }

    fun clearMemorySession() {
        accessTokenRef.set(null)
    }

    suspend fun authorize(accountEmail: String? = null): DriveAuthOutcome {
        return try {
            val builder = AuthorizationRequest.builder()
                .setRequestedScopes(requestedScopes)
            if (!accountEmail.isNullOrBlank()) {
                builder.setAccount(Account(accountEmail.trim(), "com.google"))
            }
            val result = suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(appContext)
                    .authorize(builder.build())
                    .addOnSuccessListener { res -> if (cont.isActive) cont.resume(Result.success(res)) }
                    .addOnFailureListener { err -> if (cont.isActive) cont.resume(Result.failure(err)) }
            }.getOrThrow()

            if (result.hasResolution()) {
                val pending = result.pendingIntent
                    ?: return DriveAuthOutcome.Failed("Google authorization screen could not be opened.")
                DriveAuthOutcome.ResolutionRequired(pending.intentSender)
            } else {
                val token = result.accessToken?.takeIf { it.isNotBlank() }
                if (token != null) {
                    accessTokenRef.set(token)
                    DriveAuthOutcome.Authorized(hasToken = true)
                } else {
                    DriveAuthOutcome.Failed("Google did not return an access token.")
                }
            }
        } catch (e: ApiException) {
            DriveAuthOutcome.Failed(
                message = mapApiException(e),
                isConfigError = e.statusCode == 10 || e.statusCode == 12500,
            )
        } catch (e: Throwable) {
            DriveAuthOutcome.Failed(e.message ?: "Google Drive authorization failed.")
        }
    }

    fun handleAuthorizationIntentResult(data: Intent?): DriveAuthOutcome {
        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken?.takeIf { it.isNotBlank() }
            if (token != null) {
                accessTokenRef.set(token)
                DriveAuthOutcome.Authorized(hasToken = true)
            } else {
                DriveAuthOutcome.Failed("Authorization completed without an access token.")
            }
        } catch (e: ApiException) {
            DriveAuthOutcome.Failed(
                message = mapApiException(e),
                isConfigError = e.statusCode == 10 || e.statusCode == 12500,
            )
        } catch (e: Throwable) {
            DriveAuthOutcome.Failed(e.message ?: "Google Drive sign-in was cancelled.")
        }
    }

    /**
     * Clears an expired/invalidated cached token so the next authorize() call fetches a fresh one.
     */
    suspend fun clearInvalidToken() {
        val oldToken = accessTokenRef.getAndSet(null) ?: return
        runCatching {
            kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine { cont ->
                    Identity.getAuthorizationClient(appContext)
                        .clearToken(ClearTokenRequest.builder().setToken(oldToken).build())
                        .addOnCompleteListener { if (cont.isActive) cont.resume(Unit) }
                }
            }
        }
    }

    /**
     * Revokes granted Drive read-only access for the selected account and wipes in-memory token.
     */
    suspend fun revokeAndDisconnect(accountEmail: String?): Boolean {
        accessTokenRef.set(null)
        if (accountEmail.isNullOrBlank()) return true
        return runCatching {
            val revokeRequest = RevokeAccessRequest.builder()
                .setAccount(Account(accountEmail.trim(), "com.google"))
                .setScopes(requestedScopes)
                .build()
            suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(appContext)
                    .revokeAccess(revokeRequest)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(true) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(false) }
            }
        }.getOrDefault(false)
    }

    private fun mapApiException(e: ApiException): String = when (e.statusCode) {
        10 -> "Google OAuth setup incomplete for this APK signing certificate (DEVELOPER_ERROR 10). Register package com.aistudio.youmusician.kvrtxm and SHA-1 in Google Cloud Console."
        12500 -> "Google Play Services sign-in configuration error (12500). Verify Drive API is enabled and SHA-1 matches."
        12501 -> "Google Drive sign-in cancelled."
        7 -> "Network error while contacting Google Play Services."
        else -> "Google authorization failed (code ${e.statusCode})."
    }

    companion object {
        const val CLOUD_PROJECT_ID = "gen-lang-client-0640860748"
        const val OAUTH_WEB_CLIENT_ID = "724200843159-o1b3095b0fdmbhi82tnarufnehrbjat5.apps.googleusercontent.com"
    }
}
