package com.example.network

/**
 * Pure validator and parser for multi-channel Telegram links.
 * Accurately distinguishes public channel links from private invite links and
 * never claims an invite link alone grants Bot API access.
 */
object TelegramChannelParser {

    data class ParsedChannel(
        val canonicalUrl: String,
        val handle: String,
        val isPrivate: Boolean,
        val setupGuidance: String,
    )

    private val PUBLIC_URL_REGEX = Regex("^https?://(?:t\\.me|telegram\\.me)/([A-Za-z][A-Za-z0-9_]{3,31})/?$", RegexOption.IGNORE_CASE)
    private val AT_HANDLE_REGEX = Regex("^@([A-Za-z][A-Za-z0-9_]{3,31})$")
    private val PRIVATE_INVITE_REGEX = Regex("^https?://(?:t\\.me|telegram\\.me)/(?:\\+|joinchat/)([A-Za-z0-9_-]{8,})/?$", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): Result<ParsedChannel> {
        val clean = rawInput.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a Telegram channel link (https://t.me/ChannelName) or @username."))
        }
        PRIVATE_INVITE_REGEX.matchEntire(clean)?.let {
            return Result.success(
                ParsedChannel(
                    canonicalUrl = clean.replace("http://", "https://", ignoreCase = true),
                    handle = "Private Channel",
                    isPrivate = true,
                    setupGuidance = "A private invite link alone does NOT grant Bot API access. Add @YouMusician_bot as a channel Administrator with Read/Post permissions, configure the channel chat ID on your backend, and run live verification.",
                ),
            )
        }
        PUBLIC_URL_REGEX.matchEntire(clean)?.let { match ->
            val name = match.groupValues[1]
            return Result.success(
                ParsedChannel(
                    canonicalUrl = "https://t.me/$name",
                    handle = "@$name",
                    isPrivate = false,
                    setupGuidance = "Add @YouMusician_bot as an Administrator inside @$name and verify live via your HTTPS backend proxy. Historical posts before bot installation require JSON batch import.",
                ),
            )
        }
        AT_HANDLE_REGEX.matchEntire(clean)?.let { match ->
            val name = match.groupValues[1]
            return Result.success(
                ParsedChannel(
                    canonicalUrl = "https://t.me/$name",
                    handle = "@$name",
                    isPrivate = false,
                    setupGuidance = "Add @YouMusician_bot as an Administrator inside @$name and verify live via your HTTPS backend proxy.",
                ),
            )
        }
        return Result.failure(
            IllegalArgumentException("Invalid Telegram link. Use https://t.me/ChannelName, @ChannelName, or a https://t.me/+... invite link."),
        )
    }
}
