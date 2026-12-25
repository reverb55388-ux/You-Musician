"use strict";

/**
 * Live Telegram Channel Connectivity & Playback Self-Test
 * Usage (on your deployed server or local machine with your NEW rotated token):
 *   TELEGRAM_BOT_TOKEN=... TELEGRAM_CHANNEL_USERNAME=YouMusicianLibrary npm run verify
 *
 * Optional: pass BACKEND_URL and CLIENT_API_KEY to also test the proxy's
 * /api/channel/verify endpoint and an HTTP Range (206) media stream read.
 * Never prints or logs the bot token.
 */

const BOT_TOKEN = (process.env.TELEGRAM_BOT_TOKEN || "").trim();
const CHANNEL = (process.env.TELEGRAM_CHANNEL_ID || process.env.TELEGRAM_CHANNEL_USERNAME || "YouMusicianLibrary").trim();
const BACKEND_URL = (process.env.BACKEND_URL || "").trim().replace(/\/+$/, "");
const CLIENT_API_KEY = (process.env.CLIENT_API_KEY || "").trim();

async function callTelegram(method, params = {}) {
  const url = new URL(`https://api.telegram.org/bot${BOT_TOKEN}/${method}`);
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null) url.searchParams.set(k, String(v));
  }
  const resp = await fetch(url.toString());
  const json = await resp.json().catch(() => null);
  if (!resp.ok || !json?.ok) {
    throw new Error(json?.description || `HTTP ${resp.status}`);
  }
  return json.result;
}

async function main() {
  if (!BOT_TOKEN) {
    console.error("ERROR: Set TELEGRAM_BOT_TOKEN in your environment (never paste tokens in chat).");
    process.exit(1);
  }
  const chatId = CHANNEL.startsWith("-100") || CHANNEL.startsWith("@") ? CHANNEL : `@${CHANNEL}`;
  console.log(`Checking Telegram channel ${chatId}...`);

  const me = await callTelegram("getMe");
  console.log(`OK [getMe] Bot: @${me.username} (id: ${me.id})`);

  const chat = await callTelegram("getChat", { chat_id: chatId });
  console.log(`OK [getChat] Title: "${chat.title}" (id: ${chat.id}, type: ${chat.type})`);

  const member = await callTelegram("getChatMember", { chat_id: chat.id, user_id: me.id });
  const isAdmin = member.status === "administrator" || member.status === "creator";
  console.log(`${isAdmin ? "OK" : "FAIL"} [getChatMember] Bot status: ${member.status}`);
  if (!isAdmin) {
    console.error("ACTION REQUIRED: Add @" + me.username + " as Administrator inside " + chat.title);
    process.exit(2);
  }

  const webhook = await callTelegram("getWebhookInfo");
  console.log(`INFO [getWebhookInfo] url=${webhook.url || "(none - polling mode)"}, pending=${webhook.pending_update_count || 0}`);
  if (webhook.last_error_message) {
    console.warn(`WARN [getWebhookInfo] last_error=${webhook.last_error_message}`);
  }

  if (BACKEND_URL && CLIENT_API_KEY) {
    console.log(`\nChecking backend proxy at ${BACKEND_URL}...`);
    const vResp = await fetch(`${BACKEND_URL}/api/channel/verify`, {
      method: "POST",
      headers: { "X-Client-Key": CLIENT_API_KEY },
    });
    const vJson = await vResp.json().catch(() => ({}));
    console.log(`${vJson.connected ? "OK" : "FAIL"} [POST /api/channel/verify] connected=${vJson.connected}, trackCount=${vJson.trackCount}`);

    const tResp = await fetch(`${BACKEND_URL}/api/tracks?limit=5`, {
      headers: { "X-Client-Key": CLIENT_API_KEY },
    });
    const tJson = await tResp.json().catch(() => ({}));
    const sample = (tJson.tracks || []).find((t) => t.downloadable !== false);
    if (sample) {
      const sResp = await fetch(`${BACKEND_URL}${sample.streamUrl}`, {
        headers: { "X-Client-Key": CLIENT_API_KEY, Range: "bytes=0-1023" },
      });
      console.log(
        `${sResp.status === 200 || sResp.status === 206 ? "OK" : "FAIL"} [Stream Range] HTTP ${sResp.status} for "${sample.title}" (${sample.mediaType})`
      );
      if (sResp.body) await sResp.body.cancel();
    } else {
      console.log("INFO [Stream Range] No downloadable media items indexed yet.");
    }
  }
}

main().catch((err) => {
  console.error("FAIL:", err.message);
  process.exit(1);
});
