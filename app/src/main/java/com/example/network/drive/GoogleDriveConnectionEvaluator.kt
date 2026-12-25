package com.example.network.drive

/**
 * Pure evaluator ensuring Google Drive NEVER shows "Connected" until a real
 * Drive API v3 /about check succeeds with a verified Google account.
 */
object GoogleDriveConnectionEvaluator {

    sealed class Evaluation {
        data class Verified(val info: DriveVerificationInfo) : Evaluation()
        data class Unverified(val reason: String, val tokenExpired: Boolean = false) : Evaluation()
    }

    fun evaluateAbout(about: DriveAboutDto, checkedAt: String): Evaluation {
        val user = about.user
            ?: return Evaluation.Unverified("Google Drive did not return verified account details.")
        val email = user.emailAddress.trim()
        if (email.isBlank()) {
            return Evaluation.Unverified("Google account email could not be verified. Check userinfo.email scope.")
        }
        val usage = about.storageQuota?.usageInDrive?.toLongOrNull()
            ?: about.storageQuota?.usage?.toLongOrNull()
            ?: 0L
        val limit = about.storageQuota?.limit?.toLongOrNull() ?: 0L
        return Evaluation.Verified(
            DriveVerificationInfo(
                verified = true,
                email = email,
                displayName = user.displayName.trim().ifBlank { email },
                usageBytes = usage.coerceAtLeast(0L),
                limitBytes = limit.coerceAtLeast(0L),
                checkedAt = checkedAt,
            ),
        )
    }

    fun evaluateError(error: Throwable): Evaluation {
        val mapped = GoogleDriveClient.mapError(error)
        return Evaluation.Unverified(
            reason = mapped.message ?: "Unable to verify Google Drive connection.",
            tokenExpired = mapped is DriveApiException.TokenExpired,
        )
    }
}
