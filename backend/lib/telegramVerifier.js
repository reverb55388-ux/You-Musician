"use strict";

const { TELEGRAM_MAX_DOWNLOAD_BYTES, cleanText } = require("./catalog");

const DEFAULT_CACHE_MS = 30_000;

/**
 * Verifies real connectivity against the official Telegram Bot API.
 * Never returns verified=true unless:
 *  1. getMe succeeds (valid bot token),
 *  2. getChat succeeds for the configured channel,
 *  3. getChatMember confirms the bot is administrator or creator in that channel.
 */
function createTelegramVerifier({ telegramApi, getSampleTrack, cacheMs = DEFAULT_CACHE_MS }) {
  let cached = null;
  let cachedAt = 0;

  async function verify({ botToken, channelId, channelUsername, expectedWebhookUrl = "", forceFresh = false }) {
    const now = Date.now();
    if (!forceFresh && cached && now - cachedAt < cacheMs) {
      return cached;
    }

    const errors = [];
    const targetChannel = String(channelId || (channelUsername ? `@${channelUsername}` : "")).trim();
    const result = {
      verified: false,
      botOk: false,
      botId: null,
      botUsername: "",
      channelOk: false,
      channelId: "",
      channelTitle: "",
      channelUsername: "",
      botIsAdmin: false,
      botMemberStatus: "unknown",
      webhookOk: false,
      webhookUrl: "",
      webhookPendingUpdates: 0,
      webhookLastError: "",
      sampleStreamOk: null,
      sampleStreamMessage: "",
      checkedAt: new Date().toISOString(),
      errors,
    };

    if (!botToken) {
      errors.push("TELEGRAM_BOT_TOKEN is not configured on the server.");
      cached = result;
      cachedAt = now;
      return result;
    }
    if (!targetChannel) {
      errors.push("TELEGRAM_CHANNEL_ID or TELEGRAM_CHANNEL_USERNAME is not configured.");
      cached = result;
      cachedAt = now;
      return result;
    }

    // 1. Validate bot token via getMe
    let me;
    try {
      me = await telegramApi("getMe", {}, 2, botToken);
      if (me && me.id) {
        result.botOk = true;
        result.botId = me.id;
        result.botUsername = me.username ? `@${me.username}` : "";
      } else {
        errors.push("Telegram getMe returned an empty response.");
      }
    } catch (err) {
      errors.push(`Bot token check failed (getMe): ${cleanText(err.message || "Unauthorized", 180)}`);
      cached = result;
      cachedAt = now;
      return result;
    }

    // 2. Validate channel accessibility via getChat
    try {
      const chat = await telegramApi("getChat", { chat_id: targetChannel }, 2, botToken);
      if (chat && chat.id) {
        result.channelOk = true;
        result.channelId = String(chat.id);
        result.channelTitle = cleanText(chat.title || "", 120);
        result.channelUsername = cleanText(chat.username || "", 80);
      } else {
        errors.push(`Channel lookup returned empty response for ${targetChannel}.`);
      }
    } catch (err) {
      errors.push(`Channel access failed (getChat ${targetChannel}): ${cleanText(err.message || "Not accessible", 180)}`);
    }

    // 3. Confirm bot is administrator or creator in the channel
    if (result.channelOk && result.botId) {
      try {
        const member = await telegramApi(
          "getChatMember",
          { chat_id: result.channelId || targetChannel, user_id: result.botId },
          2,
          botToken
        );
        const status = String(member?.status || "unknown").toLowerCase();
        result.botMemberStatus = status;
        result.botIsAdmin = status === "administrator" || status === "creator";
        if (!result.botIsAdmin) {
          errors.push(
            `Bot ${result.botUsername || ""} status in channel is "${status}". Add the bot as Administrator to receive new posts and stream media.`
          );
        }
      } catch (err) {
        errors.push(
          `Admin verification failed (getChatMember): ${cleanText(err.message || "Bot may not be a channel administrator", 180)}`
        );
      }
    }

    // 4. Inspect webhook delivery state (non-blocking for polling mode)
    try {
      const info = await telegramApi("getWebhookInfo", {}, 2, botToken);
      const url = cleanText(info?.url || "", 240);
      result.webhookUrl = url;
      result.webhookPendingUpdates = Number(info?.pending_update_count || 0);
      result.webhookLastError = cleanText(info?.last_error_message || "", 180);
      if (url) {
        const matchesExpected = !expectedWebhookUrl || url.startsWith(expectedWebhookUrl);
        result.webhookOk = matchesExpected && !result.webhookLastError;
        if (result.webhookLastError) {
          errors.push(`Webhook last error: ${result.webhookLastError}`);
        }
      }
    } catch (err) {
      result.webhookLastError = cleanText(err.message || "Unable to read webhook info", 180);
    }

    // 5. Optional metadata-only streamability check on one indexed <=20 MB item
    const sample = typeof getSampleTrack === "function" ? getSampleTrack() : null;
    if (sample && sample.fileId) {
      if (sample.fileSizeBytes && sample.fileSizeBytes > TELEGRAM_MAX_DOWNLOAD_BYTES) {
        result.sampleStreamOk = false;
        result.sampleStreamMessage = `Sample item "${sample.title}" exceeds Telegram's 20 MB Bot API limit.`;
      } else {
        try {
          const fileInfo = await telegramApi("getFile", { file_id: sample.fileId }, 2, botToken);
          if (fileInfo && fileInfo.file_path) {
            result.sampleStreamOk = true;
            result.sampleStreamMessage = `Verified getFile access for "${sample.title}" (${sample.mediaType}).`;
          } else {
            result.sampleStreamOk = false;
            result.sampleStreamMessage = `Telegram returned no file path for "${sample.title}".`;
          }
        } catch (err) {
          result.sampleStreamOk = false;
          result.sampleStreamMessage = `Sample getFile failed for "${sample.title}": ${cleanText(err.message || "Error", 140)}`;
        }
      }
    }

    result.verified = Boolean(result.botOk && result.channelOk && result.botIsAdmin);
    cached = result;
    cachedAt = now;
    return result;
  }

  function clearCache() {
    cached = null;
    cachedAt = 0;
  }

  return { verify, clearCache };
}

module.exports = { createTelegramVerifier };
