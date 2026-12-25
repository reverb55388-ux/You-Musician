"use strict";

const crypto = require("crypto");

const TELEGRAM_MAX_DOWNLOAD_BYTES = 20 * 1024 * 1024; // Standard Telegram Bot API getFile limit (20 MB)
const TELEGRAM_ALLOWED_FILE_ID = /^[A-Za-z0-9_-]{8,200}$/;
const SUPPORTED_AUDIO_EXT_RE = /\.(mp3|m4a|aac|wav|flac|ogg|opus|wma|webm)$/i;
const SUPPORTED_VIDEO_EXT_RE = /\.(mp4|mkv|mov|avi|3gp|m4v|webm)$/i;
const SUPPORTED_IMAGE_EXT_RE = /\.(jpg|jpeg|png|webp|gif)$/i;
const SUPPORTED_COVER_MIME_RE = /^image\/(jpeg|jpg|png|webp|gif)$/i;
const MUSIC_VIDEO_HINT_RE = /(?:#\s*mv\b|#\s*music[-_]?video\b|\bmusic\s*video\b|\bofficial\s*video\b|\blyric\s*video\b|\blive\s*video\b|\btype\s*[:=-]\s*music\s*video\b)/i;
const UNKNOWN = "Unknown";

const MEDIA_TYPES = Object.freeze({
  AUDIO: "AUDIO",
  MUSIC_VIDEO: "MUSIC_VIDEO",
  VIDEO: "VIDEO",
  VOICE: "VOICE",
  IMAGE: "IMAGE",
  OTHER: "OTHER",
});

const VALID_MEDIA_TYPES = new Set(Object.values(MEDIA_TYPES));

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
    artist: "",
    title: "",
    mediaType: "",
  };

  const keyMatchers = [
    ["title", /\btitle\s*[:=-]\s*([^\n#|]+)/i],
    ["artist", /\bartist\s*[:=-]\s*([^\n#|]+)/i],
    ["album", /\balbum\s*[:=-]\s*([^\n#|,]+)/i],
    ["country", /\bcountry\s*[:=-]\s*([^\n#|,]+)/i],
    ["language", /\blanguage\s*[:=-]\s*([^\n#|,]+)/i],
    ["genre", /\b(?:genre|category)\s*[:=-]\s*([^\n#|,]+)/i],
    ["mediaType", /\btype\s*[:=-]\s*([^\n#|,]+)/i],
  ];
  for (const [key, regex] of keyMatchers) {
    const match = raw.match(regex);
    if (match && match[1]) {
      result[key] = cleanText(match[1], 120);
    }
  }

  const structuredTags = raw.matchAll(/#(country|lang|language|genre|album|artist)[_:-]([a-z0-9_-]{2,40})/gi);
  for (const m of structuredTags) {
    const tagType = m[1].toLowerCase();
    const val = cleanText(m[2].replace(/[_-]+/g, " "), 80);
    if (tagType === "country" && !result.country) result.country = val;
    if ((tagType === "lang" || tagType === "language") && !result.language) result.language = val;
    if (tagType === "genre" && !result.genre) result.genre = val;
    if (tagType === "album" && !result.album) result.album = val;
    if (tagType === "artist" && !result.artist) result.artist = val;
  }

  return result;
}

function isAudioDocument(doc) {
  if (!doc) return false;
  const mime = String(doc.mime_type || "").toLowerCase();
  const fileName = String(doc.file_name || "");
  return mime.startsWith("audio/") || SUPPORTED_AUDIO_EXT_RE.test(fileName);
}

function isVideoDocument(doc) {
  if (!doc) return false;
  const mime = String(doc.mime_type || "").toLowerCase();
  const fileName = String(doc.file_name || "");
  return mime.startsWith("video/") || SUPPORTED_VIDEO_EXT_RE.test(fileName);
}

function isImageDocument(doc) {
  if (!doc) return false;
  const mime = String(doc.mime_type || "").toLowerCase();
  const fileName = String(doc.file_name || "");
  return SUPPORTED_COVER_MIME_RE.test(mime) || SUPPORTED_IMAGE_EXT_RE.test(fileName);
}

function classifyVideoType(caption, title, originalFilename, explicitType) {
  const normType = cleanText(explicitType, 40).toUpperCase().replace(/\s+/g, "_");
  if (normType === MEDIA_TYPES.MUSIC_VIDEO || normType === "MV") return MEDIA_TYPES.MUSIC_VIDEO;
  if (normType === MEDIA_TYPES.VIDEO || normType === "CLIP") return MEDIA_TYPES.VIDEO;
  const combined = `${caption} ${title} ${originalFilename}`;
  return MUSIC_VIDEO_HINT_RE.test(combined) ? MEDIA_TYPES.MUSIC_VIDEO : MEDIA_TYPES.VIDEO;
}

function buildTelegramPostUrl(post, defaultUsername = "YouMusicianLibrary") {
  const messageId = Number(post?.message_id || 0);
  if (messageId <= 0) return null;
  const username = cleanText(post?.chat?.username || defaultUsername, 80).replace(/^@/, "");
  if (!username || !/^[A-Za-z0-9_]{4,64}$/.test(username)) return null;
  return `https://t.me/${username}/${messageId}`;
}

function extractThumbFileId(mediaObj) {
  const thumb = mediaObj && (mediaObj.thumbnail || mediaObj.thumb);
  if (thumb && thumb.file_id && TELEGRAM_ALLOWED_FILE_ID.test(String(thumb.file_id))) {
    return String(thumb.file_id);
  }
  return null;
}

/**
 * Extracts supported Telegram channel media:
 * - AUDIO (audio posts & audio documents)
 * - VOICE (voice recordings)
 * - MUSIC_VIDEO (videos tagged/captioned as music video, MV, lyric video, etc.)
 * - VIDEO (regular videos, video notes, animations, video documents)
 * - IMAGE (photos & image documents)
 * - OTHER (other document attachments)
 *
 * Preserves originalFilename and never invents unknown metadata.
 */
function extractMediaFromPost(post, options = {}) {
  if (!post) return null;
  const defaultUsername = options.channelUsername || "YouMusicianLibrary";
  const caption = cleanText(post.caption || "", 500);
  const tagged = parseTaggedMetadata(caption);

  let mediaObj = null;
  let mediaType = null;
  let defaultMime = UNKNOWN;
  let coverFileId = null;

  if (post.audio && post.audio.file_id) {
    mediaObj = post.audio;
    mediaType = MEDIA_TYPES.AUDIO;
    defaultMime = "audio/mpeg";
    coverFileId = extractThumbFileId(post.audio);
  } else if (post.voice && post.voice.file_id) {
    mediaObj = post.voice;
    mediaType = MEDIA_TYPES.VOICE;
    defaultMime = "audio/ogg";
  } else if (post.video && post.video.file_id) {
    mediaObj = post.video;
    mediaType = classifyVideoType(caption, "", post.video.file_name || "", tagged.mediaType);
    defaultMime = "video/mp4";
    coverFileId = extractThumbFileId(post.video);
  } else if (post.video_note && post.video_note.file_id) {
    mediaObj = post.video_note;
    mediaType = MEDIA_TYPES.VIDEO;
    defaultMime = "video/mp4";
    coverFileId = extractThumbFileId(post.video_note);
  } else if (post.animation && post.animation.file_id) {
    mediaObj = post.animation;
    mediaType = MEDIA_TYPES.VIDEO;
    defaultMime = "video/mp4";
    coverFileId = extractThumbFileId(post.animation);
  } else if (Array.isArray(post.photo) && post.photo.length > 0) {
    const largest = post.photo[post.photo.length - 1];
    if (largest && largest.file_id) {
      mediaObj = largest;
      mediaType = MEDIA_TYPES.IMAGE;
      defaultMime = "image/jpeg";
      coverFileId = String(largest.file_id);
    }
  } else if (post.document && post.document.file_id) {
    mediaObj = post.document;
    if (isAudioDocument(post.document)) {
      mediaType = MEDIA_TYPES.AUDIO;
      defaultMime = "audio/mpeg";
    } else if (isVideoDocument(post.document)) {
      mediaType = classifyVideoType(caption, "", post.document.file_name || "", tagged.mediaType);
      defaultMime = "video/mp4";
    } else if (isImageDocument(post.document)) {
      mediaType = MEDIA_TYPES.IMAGE;
      defaultMime = "image/jpeg";
      coverFileId = String(post.document.file_id);
    } else {
      mediaType = MEDIA_TYPES.OTHER;
      defaultMime = "application/octet-stream";
    }
    if (!coverFileId) coverFileId = extractThumbFileId(post.document);
  }

  if (!mediaObj || !mediaObj.file_id || !mediaType) return null;

  const fileId = String(mediaObj.file_id).trim();
  if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
    return { error: "Invalid Telegram file_id format", messageId: Number(post.message_id || 0) };
  }

  const fileUniqueId = cleanText(mediaObj.file_unique_id || fileId, 200);
  const originalFilename = cleanText(mediaObj.file_name || "", 240);
  const strippedFilename = originalFilename
    .replace(SUPPORTED_AUDIO_EXT_RE, "")
    .replace(SUPPORTED_VIDEO_EXT_RE, "")
    .replace(SUPPORTED_IMAGE_EXT_RE, "")
    .replace(/_/g, " ")
    .trim();

  const captionHeadline = caption ? cleanText(caption.split(/\n/)[0], 120) : "";
  const rawTitle = cleanText(mediaObj.title || tagged.title || "", 200);
  const title = rawTitle || strippedFilename || captionHeadline || originalFilename || UNKNOWN;
  const artist = cleanOrUnknown(mediaObj.performer || tagged.artist, 160);
  const album = cleanOrUnknown(tagged.album, 160);
  const country = cleanOrUnknown(tagged.country, 80);
  const language = cleanOrUnknown(tagged.language, 80);
  const genre = cleanOrUnknown(tagged.genre, 80);
  const category =
    genre !== UNKNOWN
      ? genre
      : language !== UNKNOWN
        ? language
        : mediaType === MEDIA_TYPES.MUSIC_VIDEO
          ? "Music Video"
          : mediaType === MEDIA_TYPES.VIDEO
            ? "Video"
            : mediaType === MEDIA_TYPES.VOICE
              ? "Voice"
              : mediaType === MEDIA_TYPES.IMAGE
                ? "Image"
                : UNKNOWN;

  const durationSec = Math.max(0, Number(mediaObj.duration || 0));
  const fileSizeBytes = Math.max(0, Number(mediaObj.file_size || 0));
  const width = Math.max(0, Number(mediaObj.width || 0));
  const height = Math.max(0, Number(mediaObj.height || 0));
  const mimeType = cleanText(mediaObj.mime_type || "", 100) || defaultMime;
  const postedAt = post.date ? Number(post.date) * 1000 : Date.now();
  const telegramPostUrl = buildTelegramPostUrl(post, defaultUsername);

  const downloadable = fileSizeBytes === 0 || fileSizeBytes <= TELEGRAM_MAX_DOWNLOAD_BYTES;
  const warning = downloadable
    ? null
    : `File size ${(fileSizeBytes / (1024 * 1024)).toFixed(1)} MB exceeds standard Telegram Bot API 20 MB download limit. Open in Telegram to view or download.`;

  const contentHash = crypto
    .createHash("sha256")
    .update(`tg:${fileUniqueId}`)
    .digest("hex");

  const metadataFingerprint = computeMetadataFingerprint(title, artist, durationSec);
  const safeCoverUrl = coverFileId
    ? `/api/tracks/${encodeURIComponent(coverFileId)}/cover`
    : mediaType === MEDIA_TYPES.IMAGE
      ? `/api/tracks/${encodeURIComponent(fileId)}/stream`
      : null;

  return {
    track: {
      songId: computeSongId(fileUniqueId, fileId),
      fileId,
      fileUniqueId,
      messageId: Number(post.message_id || 0),
      mediaType,
      originalFilename: originalFilename || UNKNOWN,
      title,
      artist,
      album,
      country,
      language,
      genre,
      category,
      caption,
      durationSec,
      fileSizeBytes,
      width,
      height,
      mimeType,
      contentHash,
      metadataFingerprint,
      uploadedAt: postedAt,
      postedAt,
      streamUrl: `/api/tracks/${encodeURIComponent(fileId)}/stream`,
      coverUrl: safeCoverUrl,
      artworkUrl: safeCoverUrl,
      telegramPostUrl,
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
  // Never collapse distinct images/attachments that share generic titles
  if (candidate.mediaType === MEDIA_TYPES.IMAGE || candidate.mediaType === MEDIA_TYPES.OTHER) {
    return null;
  }
  const candFp =
    candidate.metadataFingerprint ||
    computeMetadataFingerprint(candidate.title, candidate.artist, candidate.durationSec);
  const normTitle = normalizeToken(candidate.title);
  if (normTitle && normTitle !== "unknown" && candFp) {
    const byMeta = tracks.find((t) => {
      if ((t.mediaType || MEDIA_TYPES.AUDIO) !== (candidate.mediaType || MEDIA_TYPES.AUDIO)) {
        return false;
      }
      const existingFp =
        t.metadataFingerprint ||
        computeMetadataFingerprint(t.title, t.artist, t.durationSec);
      return existingFp === candFp;
    });
    if (byMeta) return { reason: "metadata", track: byMeta };
  }
  return null;
}

function normalizeMediaType(raw) {
  const upper = cleanText(raw, 40).toUpperCase().replace(/\s+/g, "_");
  if (upper === "MV") return MEDIA_TYPES.MUSIC_VIDEO;
  if (VALID_MEDIA_TYPES.has(upper)) return upper;
  return MEDIA_TYPES.AUDIO;
}

function normalizeBatchItem(item, options = {}) {
  if (!item || typeof item !== "object") {
    return { error: "Batch entry must be an object" };
  }
  if (item.audio || item.voice || item.video || item.video_note || item.animation || item.photo || item.document) {
    return extractMediaFromPost(item, options) || { error: "No supported media attachment in entry" };
  }

  const fileId = cleanText(item.fileId || item.file_id || "", 200);
  if (!TELEGRAM_ALLOWED_FILE_ID.test(fileId)) {
    return { error: "Missing or invalid fileId" };
  }
  const fileUniqueId = cleanText(item.fileUniqueId || item.file_unique_id || fileId, 200);
  const mediaType = normalizeMediaType(item.mediaType || item.media_type || MEDIA_TYPES.AUDIO);
  const originalFilename = cleanOrUnknown(item.originalFilename || item.file_name, 240);
  const title = cleanOrUnknown(item.title || item.originalFilename || item.file_name, 200);
  const artist = cleanOrUnknown(item.artist || item.performer, 160);
  const album = cleanOrUnknown(item.album, 160);
  const country = cleanOrUnknown(item.country, 80);
  const language = cleanOrUnknown(item.language, 80);
  const genre = cleanOrUnknown(item.genre || item.category, 80);
  const category = genre !== UNKNOWN ? genre : language !== UNKNOWN ? language : UNKNOWN;
  const caption = cleanText(item.caption || "", 500);
  const durationSec = Math.max(0, Number(item.durationSec || item.duration || 0));
  const fileSizeBytes = Math.max(0, Number(item.fileSizeBytes || item.file_size || 0));
  const width = Math.max(0, Number(item.width || 0));
  const height = Math.max(0, Number(item.height || 0));
  const mimeType = cleanOrUnknown(item.mimeType || item.mime_type, 100);
  const uploadedAtRaw = Number(item.uploadedAt || item.postedAt || 0);
  const uploadedAt = uploadedAtRaw > 0 ? uploadedAtRaw : Date.now();
  const coverFileId = cleanText(item.coverFileId || "", 200);
  const safeCover = TELEGRAM_ALLOWED_FILE_ID.test(coverFileId) ? coverFileId : null;
  const downloadable = fileSizeBytes === 0 || fileSizeBytes <= TELEGRAM_MAX_DOWNLOAD_BYTES;
  const messageId = Math.max(0, Number(item.messageId || item.message_id || 0));
  const telegramPostUrl = messageId > 0
    ? buildTelegramPostUrl({ message_id: messageId, chat: { username: options.channelUsername || "YouMusicianLibrary" } })
    : null;

  return {
    track: {
      songId: computeSongId(fileUniqueId, fileId),
      fileId,
      fileUniqueId,
      messageId,
      mediaType,
      originalFilename,
      title,
      artist,
      album,
      country,
      language,
      genre,
      category,
      caption,
      durationSec,
      fileSizeBytes,
      width,
      height,
      mimeType,
      contentHash: crypto.createHash("sha256").update(`tg:${fileUniqueId}`).digest("hex"),
      metadataFingerprint: computeMetadataFingerprint(title, artist, durationSec),
      uploadedAt,
      postedAt: uploadedAt,
      streamUrl: `/api/tracks/${encodeURIComponent(fileId)}/stream`,
      coverUrl: safeCover
        ? `/api/tracks/${encodeURIComponent(safeCover)}/cover`
        : mediaType === MEDIA_TYPES.IMAGE
          ? `/api/tracks/${encodeURIComponent(fileId)}/stream`
          : null,
      artworkUrl: safeCover
        ? `/api/tracks/${encodeURIComponent(safeCover)}/cover`
        : mediaType === MEDIA_TYPES.IMAGE
          ? `/api/tracks/${encodeURIComponent(fileId)}/stream`
          : null,
      telegramPostUrl,
      downloadable,
      warning: downloadable
        ? null
        : `File size ${(fileSizeBytes / (1024 * 1024)).toFixed(1)} MB exceeds standard Telegram Bot API 20 MB download limit. Open in Telegram to view or download.`,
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
  if (patch.mediaType !== undefined) updated.mediaType = normalizeMediaType(patch.mediaType);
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

function countByMediaType(tracks) {
  const counts = {
    AUDIO: 0,
    MUSIC_VIDEO: 0,
    VIDEO: 0,
    VOICE: 0,
    IMAGE: 0,
    OTHER: 0,
  };
  for (const t of Array.isArray(tracks) ? tracks : []) {
    const key = VALID_MEDIA_TYPES.has(t.mediaType) ? t.mediaType : MEDIA_TYPES.AUDIO;
    counts[key] += 1;
  }
  return counts;
}

module.exports = {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  TELEGRAM_ALLOWED_FILE_ID,
  UNKNOWN,
  MEDIA_TYPES,
  timingSafeEquals,
  cleanText,
  cleanOrUnknown,
  normalizeToken,
  normalizeMediaType,
  computeMetadataFingerprint,
  computeSongId,
  parseTaggedMetadata,
  extractMediaFromPost,
  extractAudioFromPost: extractMediaFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
  countByMediaType,
};
