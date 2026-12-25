"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  UNKNOWN,
  timingSafeEquals,
  extractAudioFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
} = require("./lib/catalog");

test("timingSafeEquals validates exact secrets and rejects blanks or mismatches", () => {
  assert.equal(timingSafeEquals("my-secret", "my-secret"), true);
  assert.equal(timingSafeEquals("my-secret", "other-secret"), false);
  assert.equal(timingSafeEquals("", ""), false);
  assert.equal(timingSafeEquals("my-secret", "my-secre"), false);
});

test("extractAudioFromPost marks missing metadata as Unknown and never invents values", () => {
  const result = extractAudioFromPost({
    message_id: 42,
    date: 1700000000,
    audio: {
      file_id: "CQACAgIAAxkBAAIB_sample_file_1",
      file_unique_id: "AgADunique_001",
      file_name: "late_night_demo.mp3",
      duration: 215,
      file_size: 4_500_000,
      mime_type: "audio/mpeg",
    },
  });

  assert.ok(result && result.track);
  assert.equal(result.track.title, "late night demo");
  assert.equal(result.track.artist, UNKNOWN);
  assert.equal(result.track.album, UNKNOWN);
  assert.equal(result.track.country, UNKNOWN);
  assert.equal(result.track.language, UNKNOWN);
  assert.equal(result.track.genre, UNKNOWN);
  assert.equal(result.track.downloadable, true);
  assert.ok(result.track.songId.startsWith("ym_"));
});

test("extractAudioFromPost extracts explicit caption tags and thumbnail cover URL", () => {
  const result = extractAudioFromPost({
    message_id: 43,
    date: 1700000100,
    caption: "Album: Midnight Sessions\nCountry: Bangladesh\nLanguage: Bangla\nGenre: Acoustic",
    audio: {
      file_id: "CQACAgIAAxkBAAIB_sample_file_2",
      file_unique_id: "AgADunique_002",
      title: "Rainy Evening",
      performer: "Studio Collective",
      duration: 180,
      file_size: 3_000_000,
      mime_type: "audio/mpeg",
      thumbnail: { file_id: "AAMCAgADGQEAA_thumb_12345" },
    },
  });

  assert.equal(result.track.album, "Midnight Sessions");
  assert.equal(result.track.country, "Bangladesh");
  assert.equal(result.track.language, "Bangla");
  assert.equal(result.track.genre, "Acoustic");
  assert.equal(result.track.coverUrl, "/api/tracks/AAMCAgADGQEAA_thumb_12345/cover");
});

test("extractAudioFromPost flags files exceeding Telegram 20 MB Bot API limit", () => {
  const result = extractAudioFromPost({
    message_id: 44,
    date: 1700000200,
    audio: {
      file_id: "CQACAgIAAxkBAAIB_large_file_99",
      file_unique_id: "AgADunique_large",
      file_name: "lossless_master.flac",
      file_size: TELEGRAM_MAX_DOWNLOAD_BYTES + 1024 * 1024,
      mime_type: "audio/flac",
    },
  });

  assert.equal(result.track.downloadable, false);
  assert.match(result.track.warning, /20 MB/);
});

test("findDuplicateTrack prioritizes file_unique_id then metadata fingerprint", () => {
  const existing = [
    extractAudioFromPost({
      message_id: 1,
      audio: {
        file_id: "CQACAgIAAxkBAAIB_dup_check_1",
        file_unique_id: "AgAD_same_unique",
        title: "Morning Light",
        performer: "Acoustic Trio",
        duration: 201,
      },
    }).track,
  ];

  const sameUnique = {
    fileId: "CQACAgIAAxkBAAIB_different_fid",
    fileUniqueId: "AgAD_same_unique",
    title: "Renamed Copy",
    artist: "Someone Else",
    durationSec: 201,
  };
  assert.equal(findDuplicateTrack(existing, sameUnique).reason, "file_unique_id");

  const sameMeta = {
    fileId: "CQACAgIAAxkBAAIB_other_file_id",
    fileUniqueId: "AgAD_other_unique",
    title: "Morning Light (Official Audio)",
    artist: "Acoustic Trio",
    durationSec: 202,
  };
  assert.equal(findDuplicateTrack(existing, sameMeta).reason, "metadata");

  const diffDuration = {
    fileId: "CQACAgIAAxkBAAIB_other_file_id_2",
    fileUniqueId: "AgAD_other_unique_2",
    title: "Morning Light",
    artist: "Acoustic Trio",
    durationSec: 230,
  };
  assert.equal(findDuplicateTrack(existing, diffDuration), null);
});

test("normalizeBatchItem rejects invalid fileId and applyMetadataPatch defaults blank to Unknown", () => {
  assert.ok(normalizeBatchItem({ fileId: "bad" }).error);
  const patched = applyMetadataPatch(
    { songId: "ym_1", title: "Old", artist: "A", durationSec: 120 },
    { artist: "   " }
  );
  assert.equal(patched.artist, UNKNOWN);
});
