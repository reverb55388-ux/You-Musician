"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  UNKNOWN,
  MEDIA_TYPES,
  timingSafeEquals,
  extractMediaFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
  countByMediaType,
} = require("./lib/catalog");

test("timingSafeEquals validates exact secrets and rejects blanks or mismatches", () => {
  assert.equal(timingSafeEquals("my-secret", "my-secret"), true);
  assert.equal(timingSafeEquals("my-secret", "other-secret"), false);
  assert.equal(timingSafeEquals("", ""), false);
  assert.equal(timingSafeEquals("my-secret", "my-secre"), false);
});

test("extractMediaFromPost classifies audio, music video, video, voice, image, and attachment", () => {
  const audio = extractMediaFromPost({
    message_id: 1,
    date: 1700000000,
    chat: { username: "YouMusicianLibrary" },
    audio: {
      file_id: "CQACAgIAAxkBAAIB_audio_01",
      file_unique_id: "AgAD_audio_1",
      file_name: "late_night_demo.mp3",
      duration: 215,
      file_size: 4_500_000,
      mime_type: "audio/mpeg",
    },
  }).track;
  assert.equal(audio.mediaType, MEDIA_TYPES.AUDIO);
  assert.equal(audio.artist, UNKNOWN);
  assert.equal(audio.originalFilename, "late_night_demo.mp3");
  assert.equal(audio.telegramPostUrl, "https://t.me/YouMusicianLibrary/1");

  const mv = extractMediaFromPost({
    message_id: 2,
    date: 1700000010,
    caption: "Official Music Video - Sunset Dreams #mv",
    video: {
      file_id: "BAACAgIAAxkBAAIB_mv_01",
      file_unique_id: "AgAD_mv_1",
      file_name: "sunset_dreams.mp4",
      duration: 240,
      width: 1920,
      height: 1080,
      file_size: 12_000_000,
      mime_type: "video/mp4",
    },
  }).track;
  assert.equal(mv.mediaType, MEDIA_TYPES.MUSIC_VIDEO);
  assert.equal(mv.width, 1920);
  assert.equal(mv.height, 1080);

  const video = extractMediaFromPost({
    message_id: 3,
    date: 1700000020,
    video: {
      file_id: "BAACAgIAAxkBAAIB_vid_01",
      file_unique_id: "AgAD_vid_1",
      file_name: "studio_rehearsal.mp4",
      duration: 90,
      file_size: 6_000_000,
    },
  }).track;
  assert.equal(video.mediaType, MEDIA_TYPES.VIDEO);

  const voice = extractMediaFromPost({
    message_id: 4,
    date: 1700000030,
    caption: "Vocal warm-up take",
    voice: {
      file_id: "AwACAgIAAxkBAAIB_voice_01",
      file_unique_id: "AgAD_voice_1",
      duration: 32,
      file_size: 250_000,
      mime_type: "audio/ogg",
    },
  }).track;
  assert.equal(voice.mediaType, MEDIA_TYPES.VOICE);
  assert.equal(voice.title, "Vocal warm-up take");

  const image = extractMediaFromPost({
    message_id: 5,
    date: 1700000040,
    caption: "Album Cover Art",
    photo: [
      { file_id: "AgACAgIAAxkBAAIB_small", file_unique_id: "AgAD_sm", width: 90, height: 90, file_size: 3000 },
      { file_id: "AgACAgIAAxkBAAIB_large", file_unique_id: "AgAD_lg", width: 1080, height: 1080, file_size: 180000 },
    ],
  }).track;
  assert.equal(image.mediaType, MEDIA_TYPES.IMAGE);
  assert.equal(image.width, 1080);
  assert.equal(image.coverUrl, "/api/tracks/AgACAgIAAxkBAAIB_large/cover");

  const other = extractMediaFromPost({
    message_id: 6,
    date: 1700000050,
    document: {
      file_id: "BQACAgIAAxkBAAIB_pdf_01",
      file_unique_id: "AgAD_doc_1",
      file_name: "chord_chart.pdf",
      file_size: 90_000,
      mime_type: "application/pdf",
    },
  }).track;
  assert.equal(other.mediaType, MEDIA_TYPES.OTHER);
  assert.equal(other.originalFilename, "chord_chart.pdf");

  const counts = countByMediaType([audio, mv, video, voice, image, other]);
  assert.deepEqual(counts, {
    AUDIO: 1,
    MUSIC_VIDEO: 1,
    VIDEO: 1,
    VOICE: 1,
    IMAGE: 1,
    OTHER: 1,
  });
});

test("extractMediaFromPost flags files exceeding Telegram 20 MB Bot API limit with Telegram post link", () => {
  const result = extractMediaFromPost({
    message_id: 44,
    date: 1700000200,
    chat: { username: "YouMusicianLibrary" },
    video: {
      file_id: "BAACAgIAAxkBAAIB_large_vid_99",
      file_unique_id: "AgADunique_large",
      file_name: "full_concert.mp4",
      file_size: TELEGRAM_MAX_DOWNLOAD_BYTES + 5 * 1024 * 1024,
      mime_type: "video/mp4",
    },
  });

  assert.equal(result.track.downloadable, false);
  assert.match(result.track.warning, /20 MB/);
  assert.equal(result.track.telegramPostUrl, "https://t.me/YouMusicianLibrary/44");
});

test("findDuplicateTrack prioritizes file_unique_id and never collapses distinct images", () => {
  const existingAudio = extractMediaFromPost({
    message_id: 1,
    audio: {
      file_id: "CQACAgIAAxkBAAIB_dup_check_1",
      file_unique_id: "AgAD_same_unique",
      title: "Morning Light",
      performer: "Acoustic Trio",
      duration: 201,
    },
  }).track;

  const sameUnique = {
    fileId: "CQACAgIAAxkBAAIB_different_fid",
    fileUniqueId: "AgAD_same_unique",
    mediaType: MEDIA_TYPES.AUDIO,
    title: "Renamed Copy",
    artist: "Someone Else",
    durationSec: 201,
  };
  assert.equal(findDuplicateTrack([existingAudio], sameUnique).reason, "file_unique_id");

  const img1 = extractMediaFromPost({
    message_id: 10,
    caption: "Cover Art",
    photo: [{ file_id: "AgACAgIAAxkBAAIB_img_1", file_unique_id: "AgAD_img_1", width: 800, height: 800 }],
  }).track;
  const img2 = extractMediaFromPost({
    message_id: 11,
    caption: "Cover Art",
    photo: [{ file_id: "AgACAgIAAxkBAAIB_img_2", file_unique_id: "AgAD_img_2", width: 800, height: 800 }],
  }).track;
  assert.equal(findDuplicateTrack([img1], img2), null);
});

test("normalizeBatchItem rejects invalid fileId and applyMetadataPatch updates mediaType cleanly", () => {
  assert.ok(normalizeBatchItem({ fileId: "bad" }).error);
  const patched = applyMetadataPatch(
    { songId: "ym_1", title: "Old", artist: "A", mediaType: "VIDEO", durationSec: 120 },
    { artist: "   ", mediaType: "MUSIC_VIDEO" }
  );
  assert.equal(patched.artist, UNKNOWN);
  assert.equal(patched.mediaType, MEDIA_TYPES.MUSIC_VIDEO);
});
