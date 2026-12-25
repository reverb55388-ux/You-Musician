"use strict";

const express = require("express");
const fs = require("fs");
const path = require("path");
const { Readable } = require("stream");
const {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  TELEGRAM_ALLOWED_FILE_ID,
  UNKNOWN,
  MEDIA_TYPES,
  timingSafeEquals,
  cleanText,
  extractMediaFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
  countByMediaType,
} = require("./lib/catalog");
const { createTelegramVerifier } = require("./lib/telegramVerifier");

const PORT = Number(process.env.PORT || 8080);
const BOT_TOKEN = (process.env.TELEGRAM_BOT_TOKEN || "").trim();
const BOT_USERNAME = (process.env.BOT_USERNAME || "@YouMusician_bot").trim();
const CHANNEL_TITLE_DEFAULT = (process.env.TELEGRAM_CHANNEL_TITLE || "YOU MUSICIAN LIBRARY").trim();
const CHANNEL_USERNAME = (process.env.TELEGRAM_CHANNEL_USERNAME || "YouMusicianLibrary").trim().replace(/^@/, "");
const CHANNEL_ID = (process.env.TELEGRAM_CHANNEL_ID || "").trim();
const CHANNEL_URL = (
  process.env.TELEGRAM_CHANNEL_URL ||
  process.env.TELEGRAM_CHANNEL_INVITE_URL ||
  `https://t.me/${CHANNEL_USERNAME}`
).trim();
const WEBHOOK_SECRET = (process.env.TELEGRAM_WEBHOOK_SECRET || "").trim();
const CLIENT_API_KEY = (process.env.CLIENT_API_KEY || "").trim();
const ALLOW_UNAUTHENTICATED_READ =
  String(process.env.ALLOW_UNAUTHENTICATED_READ || "false").toLowerCase() === "true";
const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const INDEX_FILE = path.join(DATA_DIR, "tracks-index.json");

const TELEGRAM_API_HOST = "api.telegram.org";
const MAX_PROCESSED_UPDATES = 2000;
const MAX_FAILED_UPLOADS = 100;

function createInitialState() {
  return {
    lastUpdateId: 0,
    lastSyncedAt: null,
    syncMode: WEBHOOK_SECRET ? "webhook" : "polling",
    syncStatus: "idle",
    channelTitle: CHANNEL_TITLE_DEFAULT,
    channelUsername: CHANNEL_USERNAME,
    duplicateCount: 0,
    processedUpdateIds: [],
    failedUploads: [],
    tracks: [],
  };
}

let state = createInitialState();

function loadState() {
  try {
    if (fs.existsSync(INDEX_FILE)) {
      const parsed = JSON.parse(fs.readFileSync(INDEX_FILE, "utf8"));
      if (parsed && Array.isArray(parsed.tracks)) {
        state = {
          ...createInitialState(),
          ...parsed,
          processedUpdateIds: Array.isArray(parsed.processedUpdateIds)
            ? parsed.processedUpdateIds.slice(-MAX_PROCESSED_UPDATES)
            : [],
          failedUploads: Array.isArray(parsed.failedUploads)
            ? parsed.failedUploads.slice(0, MAX_FAILED_UPLOADS)
            : [],
        };
      }
    }
  } catch (err) {
    console.error("Failed to read media catalog index:", err.message);
  }
}

function saveState() {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  const tempPath = `${INDEX_FILE}.tmp`;
  fs.writeFileSync(tempPath, JSON.stringify(state, null, 2), "utf8");
  fs.renameSync(tempPath, INDEX_FILE);
}

function recordFailedUpload(entry) {
  const safeEntry = {
    id: `${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
    messageId: Number(entry.messageId || 0),
    reason: cleanText(entry.reason || "Unknown error", 240),
    fileName: cleanText(entry.fileName || UNKNOWN, 160),
    timestamp: new Date().toISOString(),
  };
  state.failedUploads.unshift(safeEntry);
  if (state.failedUploads.length > MAX_FAILED_UPLOADS) {
    state.failedUploads.length = MAX_FAILED_UPLOADS;
  }
}

function markUpdateProcessed(updateId) {
  const numId = Number(updateId || 0);
  if (numId <= 0) return false;
  if (state.processedUpdateIds.includes(numId)) return true;
  state.processedUpdateIds.push(numId);
  if (state.processedUpdateIds.length > MAX_PROCESSED_UPDATES) {
    state.processedUpdateIds.splice(0, state.processedUpdateIds.length - MAX_PROCESSED_UPDATES);
  }
  if (numId > state.lastUpdateId) {
    state.lastUpdateId = numId;
  }
  return false;
}

function channelMatches(chat, configuredId, configuredUsername) {
  if (!chat) return false;
  if (configuredId) {
    if (String(chat.id) === String(configuredId)) return true;
    const cleanTarget = String(configuredId).replace(/^@/, "").toLowerCase();
    if (chat.username && chat.username.toLowerCase() === cleanTarget) return true;
    return false;
  }
  if (configuredUsername && chat.username) {
    return chat.username.toLowerCase() === String(configuredUsername).replace(/^@/, "").toLowerCase();
  }
  return true;
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function telegramApi(method, params = {}, maxRetries = 3, tokenOverride = "") {
  const token = (tokenOverride || BOT_TOKEN || "").trim();
  if (!token) {
    throw new Error("TELEGRAM_BOT_TOKEN is not configured on the server.");
  }
  const url = new URL(`https://${TELEGRAM_API_HOST}/bot${token}/${method}`);
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null) {
      url.searchParams.set(k, String(v));
    }
  }

  let lastErr;
  for (let attempt = 1; attempt <= maxRetries; attempt++) {
    try {
      const resp = await fetch(url.toString(), { method: "GET" });
      if (resp.status === 429 || resp.status >= 500) {
        const retryAfter = Number(resp.headers.get("retry-after") || 0);
        const delayMs = retryAfter > 0 ? Math.min(retryAfter * 1000, 10_000) : attempt * 750;
        lastErr = new Error(`Telegram API HTTP ${resp.status}`);
        if (attempt < maxRetries) {
          await sleep(delayMs);
          continue;
        }
        throw lastErr;
      }
      const json = await resp.json().catch(() => null);
      if (!resp.ok || !json || !json.ok) {
        const desc = json && json.description ? json.description : `Telegram API HTTP ${resp.status}`;
        const err = new Error(desc);
        err.statusCode = resp.status;
        throw err;
      }
      return json.result;
    } catch (err) {
      lastErr = err;
      if (err.statusCode && err.statusCode >= 400 && err.statusCode < 500 && err.statusCode !== 429) {
        throw err;
      }
      if (attempt < maxRetries) {
        await sleep(attempt * 750);
      }
    }
  }
  throw lastErr || new Error("Telegram API request failed");
}

function processIncomingUpdate(update, options = {}) {
  if (!update || typeof update !== "object") {
    return { status: "ignored", reason: "empty_update" };
  }
  if (update.update_id && markUpdateProcessed(update.update_id)) {
    return { status: "duplicate_update" };
  }

  const post = update.channel_post || update.edited_channel_post;
  if (!post || !post.chat) {
    return { status: "ignored", reason: "not_channel_post" };
  }
  const targetChannelId = options.channelId !== undefined ? options.channelId : CHANNEL_ID;
  const targetUsername = options.channelUsername !== undefined ? options.channelUsername : CHANNEL_USERNAME;
  if (!channelMatches(post.chat, targetChannelId, targetUsername)) {
    return { status: "ignored", reason: "channel_mismatch" };
  }
  if (post.chat.title) {
    state.channelTitle = cleanText(post.chat.title, 120);
  }
  if (post.chat.username) {
    state.channelUsername = cleanText(post.chat.username, 80);
  }

  const extracted = extractMediaFromPost(post, { channelUsername: state.channelUsername });
  if (!extracted) {
    return { status: "ignored", reason: "unsupported_post" };
  }
  if (extracted.error) {
    recordFailedUpload({
      messageId: extracted.messageId,
      reason: extracted.error,
      fileName: post.document?.file_name || post.audio?.file_name || post.video?.file_name || UNKNOWN,
    });
    return { status: "failed", reason: extracted.error };
  }

  const candidate = extracted.track;
  const dup = findDuplicateTrack(state.tracks, candidate);
  if (dup) {
    if (update.edited_channel_post && dup.track.fileUniqueId === candidate.fileUniqueId) {
      Object.assign(dup.track, {
        ...dup.track,
        fileId: candidate.fileId,
        caption: candidate.caption || dup.track.caption,
        coverUrl: candidate.coverUrl || dup.track.coverUrl,
        artworkUrl: candidate.artworkUrl || dup.track.artworkUrl,
        mediaType: candidate.mediaType || dup.track.mediaType,
        updatedAt: new Date().toISOString(),
      });
      return { status: "updated", songId: dup.track.songId, mediaType: dup.track.mediaType };
    }
    state.duplicateCount += 1;
    return { status: "duplicate_track", reason: dup.reason, songId: dup.track.songId };
  }

  if (!candidate.downloadable && candidate.warning) {
    recordFailedUpload({
      messageId: candidate.messageId,
      reason: candidate.warning,
      fileName: candidate.originalFilename !== UNKNOWN ? candidate.originalFilename : candidate.title,
    });
  }

  state.tracks.unshift(candidate);
  return {
    status: "added",
    songId: candidate.songId,
    mediaType: candidate.mediaType,
    warning: candidate.warning,
  };
}

async function syncChannelPostsByPolling(opts = {}) {
  const botToken = (opts.botToken !== undefined ? opts.botToken : BOT_TOKEN).trim();
  const channelId = opts.channelId !== undefined ? opts.channelId : CHANNEL_ID;
  const channelUsername = opts.channelUsername !== undefined ? opts.channelUsername : CHANNEL_USERNAME;
  const apiFn = opts.telegramApi || telegramApi;
  const targetChannel = channelId || (channelUsername ? `@${channelUsername}` : "");
  if (!botToken || !targetChannel) {
    state.syncStatus = "unconfigured";
    return {
      ok: false,
      indexedCount: 0,
      duplicateCount: 0,
      failedCount: 0,
      message: "Missing TELEGRAM_BOT_TOKEN or TELEGRAM_CHANNEL_ID on backend.",
    };
  }

  state.syncStatus = "syncing";
  const chat = await apiFn("getChat", { chat_id: targetChannel }, 2, botToken);
  if (chat && chat.title) state.channelTitle = cleanText(chat.title, 120);
  if (chat && chat.username) state.channelUsername = cleanText(chat.username, 80);

  let updates;
  try {
    updates = await apiFn("getUpdates", {
      offset: state.lastUpdateId > 0 ? state.lastUpdateId + 1 : undefined,
      limit: 100,
      allowed_updates: JSON.stringify(["channel_post", "edited_channel_post"]),
    }, 3, botToken);
  } catch (err) {
    state.syncStatus = "error";
    const msg = String(err.message || "");
    if (msg.includes("409") || msg.toLowerCase().includes("webhook")) {
      state.syncMode = "webhook";
      state.syncStatus = "healthy";
      state.lastSyncedAt = state.lastSyncedAt || new Date().toISOString();
      saveState();
      return {
        ok: true,
        indexedCount: 0,
        duplicateCount: 0,
        failedCount: 0,
        syncMode: "webhook",
        message: "Webhook mode is active — new channel uploads arrive automatically without polling.",
      };
    }
    throw err;
  }

  let added = 0;
  let dupes = 0;
  let failed = 0;
  for (const update of updates) {
    const outcome = processIncomingUpdate(update);
    if (outcome.status === "added") added += 1;
    else if (outcome.status === "duplicate_track") dupes += 1;
    else if (outcome.status === "failed") failed += 1;
  }

  state.syncMode = "polling";
  state.syncStatus = failed > 0 ? "warning" : "healthy";
  state.lastSyncedAt = new Date().toISOString();
  saveState();

  return {
    ok: true,
    indexedCount: added,
    duplicateCount: dupes,
    failedCount: failed,
    syncMode: "polling",
    message: `Indexed ${added} new media item(s), skipped ${dupes} duplicate(s). Total: ${state.tracks.length}.`,
  };
}

function createApp(options = {}) {
  const opts = {
    botToken: BOT_TOKEN,
    channelId: CHANNEL_ID,
    channelUsername: CHANNEL_USERNAME,
    webhookSecret: WEBHOOK_SECRET,
    clientApiKey: CLIENT_API_KEY,
    allowUnauthenticatedRead: ALLOW_UNAUTHENTICATED_READ,
    ...options,
  };
  const callTelegram = options.telegramApi || telegramApi;
  const verifier = createTelegramVerifier({
    telegramApi: callTelegram,
    getSampleTrack: () => state.tracks.find((t) => t.downloadable !== false && t.fileId) || null,
    cacheMs: options.verifyCacheMs !== undefined ? options.verifyCacheMs : 30_000,
  });

  const app = express();
  app.disable("x-powered-by");
  app.use(express.json({ limit: "2mb" }));

  // Bounded in-memory rate limiter per IP
  const hits = new Map();
  app.use((req, res, next) => {
    const now = Date.now();
    const key = req.ip || "unknown";
    if (hits.size > 5000) {
      for (const [k, v] of hits.entries()) {
        if (now > v.resetAt) hits.delete(k);
      }
    }
    const record = hits.get(key) || { count: 0, resetAt: now + 60_000 };
    if (now > record.resetAt) {
      record.count = 0;
      record.resetAt = now + 60_000;
    }
    record.count += 1;
    hits.set(key, record);
    if (record.count > 180) {
      return res.status(429).json({ ok: false, error: "Too many requests" });
    }
    next();
  });

  function requireClientKey(req, res, next) {
    if (!opts.clientApiKey) {
      if (opts.allowUnauthenticatedRead) return next();
      return res.status(503).json({
        ok: false,
        error: "Server CLIENT_API_KEY is not configured. Set CLIENT_API_KEY to protect your channel catalog.",
      });
    }
    const provided = String(req.header("X-Client-Key") || "");
    if (!timingSafeEquals(opts.clientApiKey, provided)) {
      return res.status(401).json({ ok: false, error: "Unauthorized" });
    }
    next();
  }

  function requireWebhookSecret(req, res, next) {
    if (!opts.webhookSecret) {
      return res.status(503).json({
        ok: false,
        error: "TELEGRAM_WEBHOOK_SECRET is not configured on the server.",
      });
    }
    const provided = String(req.header("X-Telegram-Bot-Api-Secret-Token") || "");
    if (!timingSafeEquals(opts.webhookSecret, provided)) {
      return res.status(401).json({ ok: false, error: "Invalid webhook secret token" });
    }
    next();
  }

  async function proxyTelegramFile(fileId, req, res, isMediaStream) {
    if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
      return res.status(400).json({ ok: false, error: "Invalid file ID" });
    }
    if (!opts.botToken) {
      return res.status(503).json({ ok: false, error: "Backend bot token not configured" });
    }

    try {
      const fileInfo = await callTelegram("getFile", { file_id: fileId }, 3, opts.botToken);
      if (!fileInfo || !fileInfo.file_path) {
        return res.status(404).json({ ok: false, error: "File not available from Telegram" });
      }
      if (fileInfo.file_size && fileInfo.file_size > TELEGRAM_MAX_DOWNLOAD_BYTES) {
        return res.status(413).json({
          ok: false,
          code: "TELEGRAM_FILE_TOO_LARGE",
          error: "File exceeds Telegram Bot API 20 MB download limit. Open the post in Telegram to view/download.",
        });
      }

      const safePath = String(fileInfo.file_path).replace(/^\/+/, "");
      if (!safePath || safePath.includes("..") || safePath.includes("\\") || safePath.includes("://")) {
        return res.status(400).json({ ok: false, error: "Invalid upstream file path" });
      }
      const downloadUrl = `https://${TELEGRAM_API_HOST}/file/bot${opts.botToken}/${safePath}`;

      const upstreamHeaders = {};
      if (isMediaStream && req.headers.range) {
        upstreamHeaders.Range = String(req.headers.range);
      }

      const upstream = await fetch(downloadUrl, { headers: upstreamHeaders });
      if (!upstream.ok && upstream.status !== 206) {
        return res.status(upstream.status).end();
      }

      res.status(upstream.status);
      for (const h of ["content-type", "content-length", "content-range", "accept-ranges"]) {
        const val = upstream.headers.get(h);
        if (val) res.setHeader(h, val);
      }
      if (isMediaStream && !res.getHeader("accept-ranges")) {
        res.setHeader("Accept-Ranges", "bytes");
      }
      if (!isMediaStream) {
        res.setHeader("Cache-Control", "private, max-age=86400");
      }

      Readable.fromWeb(upstream.body).pipe(res);
    } catch (err) {
      const msg = String(err.message || "");
      if (msg.toLowerCase().includes("file is too big")) {
        return res.status(413).json({
          ok: false,
          code: "TELEGRAM_FILE_TOO_LARGE",
          error: "File exceeds Telegram Bot API 20 MB download limit. Open in Telegram to view/download.",
        });
      }
      console.error("Telegram file proxy error:", msg);
      if (!res.headersSent) {
        res.status(502).json({ ok: false, error: "Unable to stream media from Telegram" });
      }
    }
  }

  app.get("/api/health", (_req, res) => {
    res.json({
      ok: true,
      service: "you-musician-telegram-backend",
      version: "2.1.0",
      channelUrl: CHANNEL_URL,
      channelConfigured: Boolean(opts.botToken && (opts.channelId || opts.channelUsername)),
      webhookConfigured: Boolean(opts.webhookSecret),
      authEnforced: Boolean(opts.clientApiKey),
    });
  });

  app.post("/api/telegram/webhook", requireWebhookSecret, (req, res) => {
    try {
      const outcome = processIncomingUpdate(req.body, {
        channelId: opts.channelId,
        channelUsername: opts.channelUsername,
      });
      state.syncMode = "webhook";
      state.lastSyncedAt = new Date().toISOString();
      state.syncStatus = outcome.status === "failed" ? "warning" : "healthy";
      saveState();
      res.json({ ok: true, ...outcome });
    } catch (err) {
      console.error("Webhook processing error:", err.message);
      state.syncStatus = "error";
      res.status(500).json({ ok: false, error: "Failed to process update" });
    }
  });

  async function buildStatusPayload(forceFresh = false) {
    const verification = await verifier.verify({
      botToken: opts.botToken,
      channelId: opts.channelId,
      channelUsername: opts.channelUsername,
      forceFresh,
    });
    if (verification.channelTitle) {
      state.channelTitle = verification.channelTitle;
    }
    if (verification.channelUsername) {
      state.channelUsername = verification.channelUsername;
    }
    const warnings = [...verification.errors];
    if (!opts.webhookSecret && !verification.webhookUrl) {
      warnings.push("Set TELEGRAM_WEBHOOK_SECRET and register your HTTPS webhook for automatic real-time sync.");
    }
    warnings.push("Standard Telegram Bot API streaming is limited to 20 MB per file.");

    return {
      // ONLY true when official Bot API getMe + getChat + getChatMember(admin) all passed.
      connected: verification.verified,
      botUsername: verification.botUsername || BOT_USERNAME,
      channelTitle: verification.channelTitle || state.channelTitle || CHANNEL_TITLE_DEFAULT,
      channelInviteUrl: CHANNEL_URL,
      syncMode: verification.webhookUrl ? "webhook" : state.syncMode,
      syncStatus: verification.verified ? state.syncStatus : "unverified",
      trackCount: state.tracks.length,
      countsByType: countByMediaType(state.tracks),
      duplicateCount: state.duplicateCount,
      failedCount: state.failedUploads.length,
      failedUploads: state.failedUploads.slice(0, 10),
      lastSyncedAt: state.lastSyncedAt,
      fileSizeLimitMb: 20,
      warnings,
      verification,
    };
  }

  app.get("/api/channel/status", requireClientKey, async (req, res) => {
    const forceFresh = String(req.query.verify || "").toLowerCase() === "true";
    const payload = await buildStatusPayload(forceFresh);
    res.json(payload);
  });

  app.post("/api/channel/verify", requireClientKey, async (_req, res) => {
    const payload = await buildStatusPayload(true);
    res.json(payload);
  });

  app.get("/api/tracks", requireClientKey, (req, res) => {
    const mediaType = String(req.query.mediaType || "").trim().toUpperCase();
    const category = String(req.query.category || "").trim().toLowerCase();
    const country = String(req.query.country || "").trim().toLowerCase();
    const language = String(req.query.language || "").trim().toLowerCase();
    const genre = String(req.query.genre || "").trim().toLowerCase();
    const search = String(req.query.search || "").trim().toLowerCase();
    const limit = Math.min(Math.max(Number(req.query.limit || 200), 1), 200);
    const offset = Math.max(Number(req.query.offset || 0), 0);

    let items = state.tracks;
    if (mediaType && Object.values(MEDIA_TYPES).includes(mediaType)) {
      items = items.filter((t) => (t.mediaType || MEDIA_TYPES.AUDIO) === mediaType);
    }
    if (category) items = items.filter((t) => String(t.category || "").toLowerCase() === category);
    if (country) items = items.filter((t) => String(t.country || "").toLowerCase() === country);
    if (language) items = items.filter((t) => String(t.language || "").toLowerCase() === language);
    if (genre) items = items.filter((t) => String(t.genre || "").toLowerCase() === genre);
    if (search) {
      items = items.filter(
        (t) =>
          String(t.title || "").toLowerCase().includes(search) ||
          String(t.artist || "").toLowerCase().includes(search) ||
          String(t.album || "").toLowerCase().includes(search) ||
          String(t.caption || "").toLowerCase().includes(search) ||
          String(t.originalFilename || "").toLowerCase().includes(search) ||
          String(t.country || "").toLowerCase().includes(search) ||
          String(t.language || "").toLowerCase().includes(search) ||
          String(t.genre || "").toLowerCase().includes(search) ||
          String(t.mediaType || "").toLowerCase().includes(search)
      );
    }

    res.json({
      tracks: items.slice(offset, offset + limit),
      total: items.length,
      countsByType: countByMediaType(state.tracks),
      lastSyncedAt: state.lastSyncedAt,
      duplicateCount: state.duplicateCount,
      failedCount: state.failedUploads.length,
    });
  });

  // Workflow A: Authorized Initial Import for historical channel posts (no scraping)
  app.post("/api/tracks/batch-import", requireClientKey, (req, res) => {
    const rawItems = Array.isArray(req.body?.items) ? req.body.items : null;
    if (!rawItems) {
      return res.status(400).json({ ok: false, error: "Expected JSON body { items: [...] }" });
    }
    if (rawItems.length > 500) {
      return res.status(400).json({ ok: false, error: "Maximum 500 items per batch import request." });
    }

    let added = 0;
    let duplicates = 0;
    let failed = 0;
    const errors = [];

    for (const item of rawItems) {
      const normalized = normalizeBatchItem(item, { channelUsername: state.channelUsername || opts.channelUsername });
      if (normalized.error) {
        failed += 1;
        errors.push(normalized.error);
        recordFailedUpload({
          messageId: item?.message_id || 0,
          reason: normalized.error,
          fileName: item?.file_name || item?.title || UNKNOWN,
        });
        continue;
      }
      const dup = findDuplicateTrack(state.tracks, normalized.track);
      if (dup) {
        duplicates += 1;
        state.duplicateCount += 1;
        continue;
      }
      state.tracks.unshift(normalized.track);
      added += 1;
    }

    state.lastSyncedAt = new Date().toISOString();
    state.syncStatus = failed > 0 ? "warning" : "healthy";
    saveState();

    res.json({
      ok: true,
      indexedCount: added,
      duplicateCount: duplicates,
      failedCount: failed,
      countsByType: countByMediaType(state.tracks),
      errors: errors.slice(0, 20),
      total: state.tracks.length,
    });
  });

  // Manual metadata & mediaType correction endpoint
  app.patch("/api/tracks/:songId", requireClientKey, (req, res) => {
    const songId = cleanText(req.params.songId, 64);
    const idx = state.tracks.findIndex((t) => t.songId === songId || t.fileId === songId);
    if (idx < 0) {
      return res.status(404).json({ ok: false, error: "Media item not found" });
    }
    state.tracks[idx] = applyMetadataPatch(state.tracks[idx], req.body || {});
    saveState();
    res.json({ ok: true, track: state.tracks[idx] });
  });

  app.post("/api/sync", requireClientKey, async (_req, res) => {
    try {
      const result = await syncChannelPostsByPolling({
        botToken: opts.botToken,
        channelId: opts.channelId,
        channelUsername: opts.channelUsername,
        telegramApi: callTelegram,
      });
      verifier.clearCache();
      res.json(result);
    } catch (err) {
      console.error("Sync failed:", err.message);
      state.syncStatus = "error";
      verifier.clearCache();
      res.status(502).json({ ok: false, indexedCount: 0, message: err.message });
    }
  });

  app.post("/api/sync/retry", requireClientKey, async (_req, res) => {
    try {
      state.failedUploads = [];
      saveState();
      const result = await syncChannelPostsByPolling({
        botToken: opts.botToken,
        channelId: opts.channelId,
        channelUsername: opts.channelUsername,
        telegramApi: callTelegram,
      });
      verifier.clearCache();
      res.json(result);
    } catch (err) {
      state.syncStatus = "error";
      verifier.clearCache();
      res.status(502).json({ ok: false, indexedCount: 0, message: err.message });
    }
  });

  // Metadata-only check verifying Telegram getFile access before playback
  app.get("/api/tracks/:fileId/check", requireClientKey, async (req, res) => {
    const fileId = String(req.params.fileId || "");
    if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
      return res.status(400).json({ ok: false, playable: false, error: "Invalid file ID" });
    }
    if (!opts.botToken) {
      return res.status(503).json({ ok: false, playable: false, error: "Backend bot token not configured" });
    }
    try {
      const info = await callTelegram("getFile", { file_id: fileId }, 2, opts.botToken);
      const sizeBytes = Number(info?.file_size || 0);
      const tooLarge = sizeBytes > TELEGRAM_MAX_DOWNLOAD_BYTES;
      if (!info?.file_path) {
        return res.status(404).json({ ok: false, playable: false, error: "File not available from Telegram" });
      }
      if (tooLarge) {
        return res.status(413).json({
          ok: false,
          playable: false,
          fileSizeBytes: sizeBytes,
          error: "Exceeds Telegram Bot API 20 MB limit. Open the post in Telegram.",
        });
      }
      return res.json({ ok: true, playable: true, fileSizeBytes: sizeBytes });
    } catch (err) {
      return res.status(502).json({ ok: false, playable: false, error: cleanText(err.message || "Telegram check failed", 180) });
    }
  });

  app.get("/api/tracks/:fileId/stream", requireClientKey, (req, res) => {
    return proxyTelegramFile(String(req.params.fileId || ""), req, res, true);
  });

  app.get("/api/tracks/:fileId/cover", requireClientKey, (req, res) => {
    return proxyTelegramFile(String(req.params.fileId || ""), req, res, false);
  });

  return app;
}

if (require.main === module) {
  loadState();
  const app = createApp();
  app.listen(PORT, () => {
    console.log(`You Musician multimedia Telegram proxy v2.1 listening on port ${PORT}`);
  });
}

module.exports = {
  createApp,
  getState: () => state,
  resetState: () => {
    state = createInitialState();
  },
  processIncomingUpdate,
};
