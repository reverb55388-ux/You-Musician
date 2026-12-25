package com.example.network

/**
 * Pure evaluator guaranteeing the app NEVER displays "Connected"
 * until live official Telegram Bot API checks actually pass.
 */
object ChannelConnectionEvaluator {

    sealed class Evaluation {
        data class Verified(val status: ChannelStatusDto) : Evaluation()
        data class Unverified(val status: ChannelStatusDto, val reason: String) : Evaluation()
    }

    fun evaluate(status: ChannelStatusDto): Evaluation {
        val v = status.verification
        if (v == null) {
            return Evaluation.Unverified(
                status = status,
                reason = "Backend did not return live Telegram verification checks. Upgrade backend to v2.2+.",
            )
        }
        if (!status.connected || !v.verified) {
            val detail = when {
                v.errors.isNotEmpty() -> v.errors.first()
                !v.botOk -> "Telegram bot token check (getMe) failed."
                !v.channelOk -> "Channel lookup (getChat) for @YouMusicianLibrary failed."
                !v.botIsAdmin -> "Add ${v.botUsername.ifBlank { "@YouMusician_bot" }} as Administrator in @YouMusicianLibrary (status: ${v.botMemberStatus})."
                else -> "Live Telegram verification did not pass."
            }
            return Evaluation.Unverified(status = status, reason = detail)
        }
        return Evaluation.Verified(status = status)
    }

    /**
     * Validates and normalizes user-supplied JSON for Workflow A (POST /api/tracks/batch-import).
     * Accepts either a JSON array `[...]` or an object `{ "items": [...] }`.
     */
    fun normalizeBatchImportJson(rawJson: String): Result<String> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Paste authorized channel export JSON before importing." }
        val wrapped = when {
            trimmed.startsWith("[") -> """{"items":$trimmed}"""
            trimmed.startsWith("{") -> {
                require(trimmed.contains("\"items\"")) {
                    "JSON object must contain an \"items\" array, or paste a JSON array [...]."
                }
                trimmed
            }
            else -> throw IllegalArgumentException("Expected a JSON array [...] or {\"items\": [...]}.")
        }
        wrapped
    }
}
