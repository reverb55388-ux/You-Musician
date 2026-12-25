"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  UNKNOWN,
  extractAudioFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
} = require("./lib/catalog");
const { createApp, resetState, getState } = require("./server");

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
});

test("webhook auth, duplicate update protection, batch import, and metadata patch", async () => {
  resetState();
  const app = createApp({
    botToken: "",
    channelId: "-1001234567890",
    webhookSecret: "secret_test_token_123",
    clientApiKey: "client_test_key_456",
    allowUnauthenticatedRead: false,
  });

  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // 1. Unauthenticated /api/tracks must return 401 (fail closed)
    const noAuth = await fetch(`${baseUrl}/api/tracks`);
    assert.equal(noAuth.status, 401);

    // 2. Wrong webhook secret must return 401
    const badHook = await fetch(`${baseUrl}/api/telegram/webhook`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Telegram-Bot-Api-Secret-Token": "wrong_secret",
      },
      body: JSON.stringify({ update_id: 100 }),
    });
    assert.equal(badHook.status, 401);

    // 3. Valid webhook ingests audio post once and ignores duplicate update_id
    const updateBody = {
      update_id: 501,
      channel_post: {
        message_id: 77,
        date: 1700001000,
        chat: { id: -1001234567890, title: "You Musician Private" },
        audio: {
          file_id: "CQACAgIAAxkBAAIB_webhook_01",
          file_unique_id: "AgAD_wh_01",
          title: "Sunset Melody",
          performer: "Demo Artist",
          duration: 190,
          file_size: 2_000_000,
          mime_type: "audio/mpeg",
        },
      },
    };

    const okHook = await fetch(`${baseUrl}/api/telegram/webhook`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Telegram-Bot-Api-Secret-Token": "secret_test_token_123",
      },
      body: JSON.stringify(updateBody),
    });
    assert.equal(okHook.status, 200);
    const okJson = await okHook.json();
    assert.equal(okJson.status, "added");

    const dupHook = await fetch(`${baseUrl}/api/telegram/webhook`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Telegram-Bot-Api-Secret-Token": "secret_test_token_123",
      },
      body: JSON.stringify(updateBody),
    });
    const dupJson = await dupHook.json();
    assert.equal(dupJson.status, "duplicate_update");

    // 4. Batch import deduplicates existing track and adds new track
    const batchResp = await fetch(`${baseUrl}/api/tracks/batch-import`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Client-Key": "client_test_key_456",
      },
      body: JSON.stringify({
        items: [
          {
            fileId: "CQACAgIAAxkBAAIB_webhook_01",
            fileUniqueId: "AgAD_wh_01",
            title: "Sunset Melody",
            artist: "Demo Artist",
          },
          {
            fileId: "CQACAgIAAxkBAAIB_batch_02",
            fileUniqueId: "AgAD_batch_02",
            title: "River Breeze",
          },
        ],
      }),
    });
    const batchJson = await batchResp.json();
    assert.equal(batchJson.indexedCount, 1);
    assert.equal(batchJson.duplicateCount, 1);

    // 5. Patch metadata updates song fields cleanly
    const songId = okJson.songId;
    const patchResp = await fetch(`${baseUrl}/api/tracks/${songId}`, {
      method: "PATCH",
      headers: {
        "Content-Type": "application/json",
        "X-Client-Key": "client_test_key_456",
      },
      body: JSON.stringify({ country: "India", language: "Hindi", genre: "Acoustic" }),
    });
    assert.equal(patchResp.status, 200);
    const patchJson = await patchResp.json();
    assert.equal(patchJson.track.country, "India");
    assert.equal(patchJson.track.language, "Hindi");
    assert.equal(patchJson.track.genre, "Acoustic");

    // 6. Verify status endpoint never leaks bot token or webhook secret
    const statusResp = await fetch(`${baseUrl}/api/channel/status`, {
      headers: { "X-Client-Key": "client_test_key_456" },
    });
    const statusText = await statusResp.text();
    assert.ok(!statusText.includes("secret_test_token_123"));
    assert.ok(!statusText.includes("client_test_key_456"));
    assert.equal(getState().tracks.length, 2);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("normalizeBatchItem rejects invalid fileId and applyMetadataPatch defaults blank to Unknown", () => {
  assert.ok(normalizeBatchItem({ fileId: "bad" }).error);
  const patched = applyMetadataPatch(
    { songId: "ym_1", title: "Old", artist: "A", durationSec: 120 },
    { artist: "   " }
  );
  assert.equal(patched.artist, UNKNOWN);
});
