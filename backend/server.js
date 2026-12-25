"use strict";

const express = require("express");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");
const { Readable } = require("stream");

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "256kb" }));

const PORT = Number(process.env.PORT || 8080);
const BOT_TOKEN = (process.env.TELEGRAM_BOT_TOKEN || "").trim();
const CHANNEL_ID = (process.env.TELEGRAM_CHANNEL_ID || "").trim();
const CHANNEL_INVITE_URL = (
  process.env.TELEGRAM_CHANNEL_INVITE_URL || "https://t.me/+Y_GvDWD52Fg1MDk1"
).trim();
const CLIENT_API_KEY = (process.env.CLIENT_API_KEY || "").trim();
const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const INDEX_FILE = path.join(DATA_DIR, "tracks-index.json");

const TELEGRAM_API_HOST = "api.telegram.org";
const TELEGRAM_ALLOWED_FILE_ID = /^[A-Za-z0-9_-]{8,200}$/;

let state = {
  lastUpdateId: 0,
  lastSyncedAt: null,
  channelTitle: "You Musician",
  tracks: [],
};

function loadState() {
  try {
    if (fs.existsSync(INDEX_FILE)) {
      const parsed = JSON.parse(fs.readFileSync(INDEX_FILE, "utf8"));
      if (parsed && Array.isArray(parsed.tracks)) {
        state = { ...state, ...parsed };
      }
    }
  } catch (err) {
    console.error("Failed to read track index:", err.message);
  }
}

function saveState() {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  const tempPath = `${INDEX_FILE}.tmp`;
  fs.writeFileSync(tempPath, JSON.stringify(state, null, 2), "utf8");
  fs.renameSync(tempPath, INDEX_FILE);
}

loadState();

// Simple in-memory rate limiter per IP
const hits = new Map();
app.use((req, res, next) => {
  const now = Date.now();
  const key = req.ip || "unknown";
  const record = hits.get(key) || { count: 0, resetAt: now + 60_000 };
  if (now > record.resetAt) {
    record.count = 0;
    record.resetAt = now + 60_000;
  }
  record.count += 1;
  hits.set(key, record);
  if (record.count > 120) {
    return res.status(429).json({ ok: false, error: "Too many requests" });
  }
  next();
});

function requireClientKey(req, res, next) {
  if (!CLIENT_API_KEY) return next();
  const provided = String(req.header("X-Client-Key") || "");
  const expectedBuf = Buffer.from(CLIENT_API_KEY);
  const providedBuf = Buffer.from(provided);
  if (
    expectedBuf.length !== providedBuf.length ||
    !crypto.timingSafeEqual(expectedBuf, providedBuf)
  ) {
    return res.status(401).json({ ok: false, error: "Unauthorized" });
  }
  next();
}

async function telegramApi(method, params = {}) {
  if (!BOT_TOKEN) {
    throw new Error("TELEGRAM_BOT_TOKEN is not configured on the server.");
  }
  const url = new URL(`https://${TELEGRAM_API_HOST}/bot${BOT_TOKEN}/${method}`);
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null) {
      url.searchParams.set(k, String(v));
    }
  }
  const resp = await fetch(url.toString(), { method: "GET" });
  if (!resp.ok) {
    throw new Error(`Telegram API HTTP ${resp.status}`);
  }
  const json = await resp.json();
  if (!json.ok) {
    throw new Error(json.description || "Telegram API returned error");
  }
  return json.result;
}

function inferCategoryFromCaption(caption = "", title = "") {
  const text = `${caption} ${title}`.toLowerCase();
  const tagMatch = caption.match(/#([a-z0-9_-]{2,20})/i);
  if (tagMatch) return tagMatch[1].replace(/[_-]/g, " ");
  if (/worship|gospel|praise|hymn/.test(text)) return "Worship";
  if (/acoustic|unplugged|guitar|piano/.test(text)) return "Acoustic";
  if (/instrumental|backing|beat/.test(text)) return "Instrumental";
  if (/lo-?fi|chillhop/.test(text)) return "Lo-Fi";
  if (/live|concert|session/.test(text)) return "Live Session";
  if (/podcast|sermon|talk/.test(text)) return "Podcast";
  return "";
}

function extractAudioFromPost(post) {
  if (!post) return null;
  const audio = post.audio || (post.document && String(post.document.mime_type || "").startsWith("audio/") ? post.document : null);
  if (!audio || !audio.file_id) return null;

  const caption = String(post.caption || "");
  const fallbackName = String(audio.file_name || "Untitled Track").replace(/\.(mp3|m4a|wav|flac|ogg|aac)$/i, "");
  const title = String(audio.title || fallbackName).trim();
  const artist = String(audio.performer || "Unknown Artist").trim();
  const contentHash = crypto
    .createHash("sha256")
    .update(`tg:${audio.file_unique_id || audio.file_id}`)
    .digest("hex");

  return {
    fileId: String(audio.file_id),
    fileUniqueId: String(audio.file_unique_id || audio.file_id),
    messageId: Number(post.message_id || 0),
    title,
    artist,
    album: state.channelTitle || "You Musician Channel",
    category: inferCategoryFromCaption(caption, title),
    durationSec: Number(audio.duration || 0),
    fileSizeBytes: Number(audio.file_size || 0),
    mimeType: String(audio.mime_type || "audio/mpeg"),
    contentHash,
    postedAt: Number(post.date || 0) * 1000,
    streamUrl: `/api/tracks/${encodeURIComponent(String(audio.file_id))}/stream`,
  };
}

async function syncChannelPosts() {
  if (!BOT_TOKEN || !CHANNEL_ID) {
    return { ok: false, indexedCount: 0, message: "Missing TELEGRAM_BOT_TOKEN or TELEGRAM_CHANNEL_ID." };
  }

  // Try fetching channel title once
  try {
    const chat = await telegramApi("getChat", { chat_id: CHANNEL_ID });
    if (chat && chat.title) state.channelTitle = chat.title;
  } catch (err) {
    console.warn("Could not fetch chat metadata:", err.message);
  }

  const updates = await telegramApi("getUpdates", {
    offset: state.lastUpdateId > 0 ? state.lastUpdateId + 1 : undefined,
    limit: 100,
    allowed_updates: JSON.stringify(["channel_post", "edited_channel_post"]),
  });

  const existingByUnique = new Set(state.tracks.map((t) => t.fileUniqueId || t.fileId));
  let added = 0;

  for (const update of updates) {
    if (update.update_id > state.lastUpdateId) {
      state.lastUpdateId = update.update_id;
    }
    const post = update.channel_post || update.edited_channel_post;
    if (!post || !post.chat) continue;
    if (String(post.chat.id) !== CHANNEL_ID) continue;

    const extracted = extractAudioFromPost(post);
    if (!extracted) continue;
    if (!existingByUnique.has(extracted.fileUniqueId)) {
      state.tracks.unshift(extracted);
      existingByUnique.add(extracted.fileUniqueId);
      added += 1;
    }
  }

  state.lastSyncedAt = new Date().toISOString();
  saveState();

  return {
    ok: true,
    indexedCount: added,
    message: `Indexed ${added} new audio post(s). Total: ${state.tracks.length}.`,
  };
}

app.get("/api/health", (_req, res) => {
  res.json({
    ok: true,
    service: "you-musician-telegram-backend",
    channelConfigured: Boolean(BOT_TOKEN && CHANNEL_ID),
    version: "1.0.0",
  });
});

app.get("/api/channel/status", requireClientKey, (_req, res) => {
  res.json({
    connected: Boolean(BOT_TOKEN && CHANNEL_ID),
    channelTitle: state.channelTitle,
    channelInviteUrl: CHANNEL_INVITE_URL,
    trackCount: state.tracks.length,
    lastSyncedAt: state.lastSyncedAt,
  });
});

app.get("/api/tracks", requireClientKey, (req, res) => {
  const category = String(req.query.category || "").trim().toLowerCase();
  const search = String(req.query.search || "").trim().toLowerCase();
  const limit = Math.min(Math.max(Number(req.query.limit || 100), 1), 200);
  const offset = Math.max(Number(req.query.offset || 0), 0);

  let items = state.tracks;
  if (category) {
    items = items.filter((t) => String(t.category || "").toLowerCase() === category);
  }
  if (search) {
    items = items.filter(
      (t) =>
        String(t.title || "").toLowerCase().includes(search) ||
        String(t.artist || "").toLowerCase().includes(search) ||
        String(t.category || "").toLowerCase().includes(search)
    );
  }

  res.json({
    tracks: items.slice(offset, offset + limit),
    total: items.length,
  });
});

app.post("/api/sync", requireClientKey, async (_req, res) => {
  try {
    const result = await syncChannelPosts();
    res.json(result);
  } catch (err) {
    console.error("Sync failed:", err.message);
    res.status(502).json({ ok: false, indexedCount: 0, message: err.message });
  }
});

// Byte-range audio streaming proxy so the bot token never leaves the server
app.get("/api/tracks/:fileId/stream", requireClientKey, async (req, res) => {
  const fileId = String(req.params.fileId || "");
  if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
    return res.status(400).json({ ok: false, error: "Invalid file ID" });
  }
  if (!BOT_TOKEN) {
    return res.status(503).json({ ok: false, error: "Backend bot token not configured" });
  }

  try {
    const fileInfo = await telegramApi("getFile", { file_id: fileId });
    if (!fileInfo || !fileInfo.file_path) {
      return res.status(404).json({ ok: false, error: "File not available" });
    }
    const safePath = String(fileInfo.file_path).replace(/^\/+/, "");
    if (safePath.includes("..")) {
      return res.status(400).json({ ok: false, error: "Invalid file path" });
    }
    const downloadUrl = `https://${TELEGRAM_API_HOST}/file/bot${BOT_TOKEN}/${safePath}`;

    const upstreamHeaders = {};
    if (req.headers.range) {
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
    if (!res.getHeader("accept-ranges")) {
      res.setHeader("Accept-Ranges", "bytes");
    }

    Readable.fromWeb(upstream.body).pipe(res);
  } catch (err) {
    console.error("Stream proxy error:", err.message);
    if (!res.headersSent) {
      res.status(502).json({ ok: false, error: "Unable to stream audio" });
    }
  }
});

app.listen(PORT, () => {
  console.log(`You Musician secure Telegram proxy listening on port ${PORT}`);
});
