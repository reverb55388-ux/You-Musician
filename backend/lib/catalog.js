"use strict";

const crypto = require("crypto");

const TELEGRAM_MAX_DOWNLOAD_BYTES = 20 * 1024 * 1024; // Standard Telegram Bot API getFile limit (20 MB)
const TELEGRAM_ALLOWED_FILE_ID = /^[A-Za-z0-9_-]{8,200}$/;
const SUPPORTED_AUDIO_EXT_RE = /\.(mp3|m4a|aac|wav|flac|ogg|opus|wma|webm)$/i;
const SUPPORTED_COVER_MIME_RE = /^image\/(jpeg|jpg|png|webp)$/i;
const UNKNOWN = "Unknown";

function timingSafeEquals(expected, provided) {
  const expectedStr = String(expected || "");
  const providedStr = String(provided || "");
  if (!expectedStr || !providedStr) return false;
  const expectedBuf = Buffer.from(expectedStr, "utf8");
  const providedBuf = Buffer.from(providedStr, "utf8");
  if (expectedBuf.length !== providedBuf.length) return false;
  return crypto.timingSafeEqual(expectedBuf, providedBuf);
}

function cleanText(value, maxLen = 200) {
  if (value === undefined || value === null) return "";
  return String(value).replace(/\s+/g, " ").trim().slice(0, maxLen);
}

function cleanOrUnknown(value, maxLen = 200) {
  const cleaned = cleanText(value, maxLen);
  return cleaned.length > 0 ? cleaned : UNKNOWN;
}

function normalizeToken(input) {
  return String(input || "")
    .toLowerCase()
    .replace(/\s*[(\[](?:feat\.?|ft\.?|official|audio|video|hq|hd|remastered|lyrics?)[\s\w.-]*[)\]]\s*/g, " ")
    .replace(/\b(feat\.?|ft\.?|official|audio|hq|hd|remastered)\b/g, " ")
    .replace(/[^a-z0-9\s]/g, "")
    .replace(/\s+/g, " ")
    .trim();
}

function computeMetadataFingerprint(title, artist, durationSec = 0) {
  const normTitle = normalizeToken(title);
  const normArtist = normalizeToken(artist);
  const bucket = durationSec > 0 ? Math.floor(Number(durationSec) / 3) : 0;
  return crypto
    .createHash("sha256")
    .update(`${normTitle}|${normArtist}|${bucket}`)
    .digest("hex");
}

function computeSongId(fileUniqueId, fallbackSeed = "") {
  const basis = cleanText(fileUniqueId) || cleanText(fallbackSeed) || crypto.randomUUID();
  return `ym_${crypto.createHash("sha256").update(`song:${basis}`).digest("hex").slice(0, 20)}`;
}

function parseTaggedMetadata(caption = "") {
  const raw = String(caption || "");
  const result = {
    album: "",
    country: "",
    language: "",
    genre: "",
  };

  // Explicit key:value lines or tags (never invents values that aren't actually present)
  const keyMatchers = [
    ["album", /\balbum\s*[:=-]\s*([^\n#|,]+)/i],
    ["country", /\bcountry\s*[:=-]\s*([^\n#|,]+)/i],
    ["language", /\blanguage\s*[:=-]\s*([^\n#|,]+)/i],
    ["genre", /\b(?:genre|category)\s*[:=-]\s*([^\n#|,]+)/i],
  ];
  for (const [key, regex] of keyMatchers) {
    const match = raw.match(regex);
    if (match && match[1]) {
      result[key] = cleanText(match[1], 80);
    }
  }

  // Optional structured hashtags like #genre_rock or #lang_bangla or #country_india
  const structuredTags = raw.matchAll(/#(country|lang|language|genre|album)[_:-]([a-z0-9_-]{2,40})/gi);
  for (const m of structuredTags) {
    const tagType = m[1].toLowerCase();
    const val = cleanText(m[2].replace(/[_-]+/g, " "), 80);
    if (tagType === "country" && !result.country) result.country = val;
    if ((tagType === "lang" || tagType === "language") && !result.language) result.language = val;
    if (tagType === "genre" && !result.genre) result.genre = val;
    if (tagType === "album" && !result.album) result.album = val;
  }

  return result;
}

function isAudioDocument(doc) {
  if (!doc) return false;
  const mime = String(doc.mime_type || "").toLowerCase();
  const fileName = String(doc.file_name || "");
  if (mime.startsWith("audio/")) return true;
  if (SUPPORTED_AUDIO_EXT_RE.test(fileName)) return true;
  return false;
}

function extractCoverFileId(post, audio) {
  const thumb = audio && (audio.thumbnail || audio.thumb);
  if (thumb && thumb.file_id && TELEGRAM_ALLOWED_FILE_ID.test(String(thumb.file_id))) {
    return String(thumb.file_id);
  }
  if (post && Array.isArray(post.photo) && post.photo.length > 0) {
    const largest = post.photo[post.photo.length - 1];
    if (largest && largest.file_id && TELEGRAM_ALLOWED_FILE_ID.test(String(largest.file_id))) {
      return String(largest.file_id);
    }
  }
  if (post && post.document && SUPPORTED_COVER_MIME_RE.test(String(post.document.mime_type || ""))) {
    const docId = String(post.document.file_id || "");
    if (TELEGRAM_ALLOWED_FILE_ID.test(docId)) return docId;
  }
  return null;
}

function extractAudioFromPost(post) {
  if (!post) return null;
  const audio = post.audio || (isAudioDocument(post.document) ? post.document : null);
  if (!audio || !audio.file_id) return null;

  const fileId = String(audio.file_id).trim();
  if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
    return { error: "Invalid Telegram file_id format", messageId: Number(post.message_id || 0) };
  }

  const fileUniqueId = cleanText(audio.file_unique_id || fileId, 200);
  const originalFilename = cleanText(audio.file_name || "", 240);
  const strippedFilename = originalFilename.replace(SUPPORTED_AUDIO_EXT_RE, "").replace(/_/g, " ").trim();

  // Never invent artist/album/country/language/genre — mark absent values strictly as Unknown.
  const rawTitle = cleanText(audio.title || "", 200);
  const title = rawTitle || strippedFilename || UNKNOWN;
  const artist = cleanOrUnknown(audio.performer, 160);

  const tagged = parseTaggedMetadata(post.caption || "");
  const album = cleanOrUnknown(tagged.album, 160);
  const country = cleanOrUnknown(tagged.country, 80);
  const language = cleanOrUnknown(tagged.language, 80);
  const genre = cleanOrUnknown(tagged.genre, 80);
  const category = genre !== UNKNOWN ? genre : language !== UNKNOWN ? language : UNKNOWN;

  const durationSec = Math.max(0, Number(audio.duration || 0));
  const fileSizeBytes = Math.max(0, Number(audio.file_size || 0));
  const mimeType = cleanText(audio.mime_type || "", 100) || UNKNOWN;
  const postedAt = post.date ? Number(post.date) * 1000 : Date.now();
  const coverFileId = extractCoverFileId(post, audio);
  const downloadable = fileSizeBytes === 0 || fileSizeBytes <= TELEGRAM_MAX_DOWNLOAD_BYTES;
  const warning = downloadable
    ? null
    : `File size ${(fileSizeBytes / (1024 * 1024)).toFixed(1)} MB exceeds standard Telegram Bot API 20 MB download limit.`;

  const contentHash = crypto
    .createHash("sha256")
    .update(`tg:${fileUniqueId}`)
    .digest("hex");

  const metadataFingerprint = computeMetadataFingerprint(title, artist, durationSec);

  return {
    track: {
      songId: computeSongId(fileUniqueId, fileId),
      fileId,
      fileUniqueId,
      messageId: Number(post.message_id || 0),
      originalFilename: originalFilename || UNKNOWN,
      title,
      artist,
      album,
      country,
      language,
      genre,
      category,
      durationSec,
      fileSizeBytes,
      mimeType,
      contentHash,
      metadataFingerprint,
      uploadedAt: postedAt,
      postedAt,
      streamUrl: `/api/tracks/${encodeURIComponent(fileId)}/stream`,
      coverUrl: coverFileId ? `/api/tracks/${encodeURIComponent(coverFileId)}/cover` : null,
      artworkUrl: coverFileId ? `/api/tracks/${encodeURIComponent(coverFileId)}/cover` : null,
      downloadable,
      warning,
    },
  };
}

function findDuplicateTrack(tracks, candidate) {
  if (!Array.isArray(tracks) || !candidate) return null;

  if (candidate.fileUniqueId) {
    const byUnique = tracks.find(
      (t) => t.fileUniqueId && t.fileUniqueId === candidate.fileUniqueId
    );
    if (byUnique) return { reason: "file_unique_id", track: byUnique };
  }
  if (candidate.fileId) {
    const byFileId = tracks.find((t) => t.fileId && t.fileId === candidate.fileId);
    if (byFileId) return { reason: "file_id", track: byFileId };
  }
  if (candidate.contentHash) {
    const byHash = tracks.find((t) => t.contentHash && t.contentHash === candidate.contentHash);
    if (byHash) return { reason: "content_hash", track: byHash };
  }
  const candFp =
    candidate.metadataFingerprint ||
    computeMetadataFingerprint(candidate.title, candidate.artist, candidate.durationSec);
  const normTitle = normalizeToken(candidate.title);
  if (normTitle && normTitle !== "unknown" && candFp) {
    const byMeta = tracks.find((t) => {
      const existingFp =
        t.metadataFingerprint ||
        computeMetadataFingerprint(t.title, t.artist, t.durationSec);
      return existingFp === candFp;
    });
    if (byMeta) return { reason: "metadata", track: byMeta };
  }
  return null;
}

function normalizeBatchItem(item) {
  if (!item || typeof item !== "object") {
    return { error: "Batch entry must be an object" };
  }
  // Support raw Telegram message/channel_post shape OR normalized JSON object
  if (item.audio || item.document) {
    return extractAudioFromPost(item) || { error: "No supported audio or audio document in entry" };
  }

  const fileId = cleanText(item.fileId || item.file_id || "", 200);
  if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
    return { error: "Missing or invalid fileId" };
  }
  const fileUniqueId = cleanText(item.fileUniqueId || item.file_unique_id || fileId, 200);
  const originalFilename = cleanOrUnknown(item.originalFilename || item.file_name, 240);
  const title = cleanOrUnknown(item.title || item.originalFilename || item.file_name, 200);
  const artist = cleanOrUnknown(item.artist || item.performer, 160);
  const album = cleanOrUnknown(item.album, 160);
  const country = cleanOrUnknown(item.country, 80);
  const language = cleanOrUnknown(item.language, 80);
  const genre = cleanOrUnknown(item.genre || item.category, 80);
  const category = genre !== UNKNOWN ? genre : language !== UNKNOWN ? language : UNKNOWN;
  const durationSec = Math.max(0, Number(item.durationSec || item.duration || 0));
  const fileSizeBytes = Math.max(0, Number(item.fileSizeBytes || item.file_size || 0));
  const mimeType = cleanOrUnknown(item.mimeType || item.mime_type, 100);
  const uploadedAtRaw = Number(item.uploadedAt || item.postedAt || 0);
  const uploadedAt = uploadedAtRaw > 0 ? uploadedAtRaw : Date.now();
  const coverFileId = cleanText(item.coverFileId || "", 200);
  const safeCover = TELEGRAM_ALLOWED_FILE_ID.test(coverFileId) ? coverFileId : null;
  const downloadable = fileSizeBytes === 0 || fileSizeBytes <= TELEGRAM_MAX_DOWNLOAD_BYTES;

  return {
    track: {
      songId: computeSongId(fileUniqueId, fileId),
      fileId,
      fileUniqueId,
      messageId: Math.max(0, Number(item.messageId || item.message_id || 0)),
      originalFilename,
      title,
      artist,
      album,
      country,
      language,
      genre,
      category,
      durationSec,
      fileSizeBytes,
      mimeType,
      contentHash: crypto.createHash("sha256").update(`tg:${fileUniqueId}`).digest("hex"),
      metadataFingerprint: computeMetadataFingerprint(title, artist, durationSec),
      uploadedAt,
      postedAt: uploadedAt,
      streamUrl: `/api/tracks/${encodeURIComponent(fileId)}/stream`,
      coverUrl: safeCover ? `/api/tracks/${encodeURIComponent(safeCover)}/cover` : null,
      artworkUrl: safeCover ? `/api/tracks/${encodeURIComponent(safeCover)}/cover` : null,
      downloadable,
      warning: downloadable
        ? null
        : `File size ${(fileSizeBytes / (1024 * 1024)).toFixed(1)} MB exceeds standard Telegram Bot API 20 MB download limit.`,
    },
  };
}

function applyMetadataPatch(existing, patch) {
  const updated = { ...existing };
  if (patch.title !== undefined) updated.title = cleanOrUnknown(patch.title, 200);
  if (patch.artist !== undefined) updated.artist = cleanOrUnknown(patch.artist, 160);
  if (patch.album !== undefined) updated.album = cleanOrUnknown(patch.album, 160);
  if (patch.country !== undefined) updated.country = cleanOrUnknown(patch.country, 80);
  if (patch.language !== undefined) updated.language = cleanOrUnknown(patch.language, 80);
  if (patch.genre !== undefined) updated.genre = cleanOrUnknown(patch.genre, 80);
  if (patch.category !== undefined) {
    updated.category = cleanOrUnknown(patch.category, 80);
  } else if (patch.genre !== undefined) {
    updated.category = updated.genre;
  }
  updated.metadataFingerprint = computeMetadataFingerprint(
    updated.title,
    updated.artist,
    updated.durationSec
  );
  updated.updatedAt = new Date().toISOString();
  return updated;
}

module.exports = {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  TELEGRAM_ALLOWED_FILE_ID,
  UNKNOWN,
  timingSafeEquals,
  cleanText,
  cleanOrUnknown,
  normalizeToken,
  computeMetadataFingerprint,
  computeSongId,
  parseTaggedMetadata,
  extractAudioFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
};
