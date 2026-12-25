"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  TELEGRAM_MAX_DOWNLOAD_BYTES,
  UNKNOWN,
  MEDIA_TYPES,
  extractMediaFromPost,
  findDuplicateTrack,
  normalizeBatchItem,
  applyMetadataPatch,
} = require("./lib/catalog");
const { createApp, resetState, getState } = require("./server");

test("extractMediaFromPost marks missing metadata as Unknown and preserves original filename", () => {
  const result = extractMediaFromPost({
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
  assert.equal(result.track.mediaType, MEDIA_TYPES.AUDIO);
  assert.equal(result.track.originalFilename, "late_night_demo.mp3");
  assert.equal(result.track.artist, UNKNOWN);
  assert.equal(result.track.album, UNKNOWN);
  assert.equal(result.track.downloadable, true);
});

test("extractMediaFromPost flags files exceeding Telegram 20 MB Bot API limit", () => {
  const result = extractMediaFromPost({
    message_id: 44,
    date: 1700000200,
    chat: { username: "YouMusicianLibrary" },
    video: {
      file_id: "BAACAgIAAxkBAAIB_large_file_99",
      file_unique_id: "AgADunique_large",
      file_name: "lossless_concert.mp4",
      file_size: TELEGRAM_MAX_DOWNLOAD_BYTES + 1024 * 1024,
      mime_type: "video/mp4",
    },
  });

  assert.equal(result.track.downloadable, false);
  assert.match(result.track.warning, /20 MB/);
  assert.equal(result.track.telegramPostUrl, "https://t.me/YouMusicianLibrary/44");
});

test("webhook ingests audio, video, and image with countsByType and enforces secrets", async () => {
  resetState();
  const app = createApp({
    botToken: "",
    channelId: "@YouMusicianLibrary",
    channelUsername: "YouMusicianLibrary",
    webhookSecret: "secret_test_token_123",
    clientApiKey: "client_test_key_456",
    allowUnauthenticatedRead: false,
  });

  const server = app.listen(0);
  await new Promise((resolve) => server.once("listening", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    const noAuth = await fetch(`${baseUrl}/api/tracks`);
    assert.equal(noAuth.status, 401);

    const badHook = await fetch(`${baseUrl}/api/telegram/webhook`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Telegram-Bot-Api-Secret-Token": "wrong_secret",
      },
      body: JSON.stringify({ update_id: 100 }),
    });
    assert.equal(badHook.status, 401);

    const headers = {
      "Content-Type": "application/json",
      "X-Telegram-Bot-Api-Secret-Token": "secret_test_token_123",
    };

    const audioUpdate = {
      update_id: 501,
      channel_post: {
        message_id: 77,
        date: 1700001000,
        chat: { id: -1001234567890, username: "YouMusicianLibrary", title: "YOU MUSICIAN LIBRARY" },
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
    const videoUpdate = {
      update_id: 502,
      channel_post: {
        message_id: 78,
        date: 1700001010,
        chat: { id: -1001234567890, username: "YouMusicianLibrary", title: "YOU MUSICIAN LIBRARY" },
        caption: "Official Music Video #mv",
        video: {
          file_id: "BAACAgIAAxkBAAIB_webhook_vid",
          file_unique_id: "AgAD_wh_vid",
          file_name: "sunset_mv.mp4",
          duration: 210,
          width: 1280,
          height: 720,
          file_size: 8_000_000,
          mime_type: "video/mp4",
        },
      },
    };
    const imageUpdate = {
      update_id: 503,
      channel_post: {
        message_id: 79,
        date: 1700001020,
        chat: { id: -1001234567890, username: "YouMusicianLibrary", title: "YOU MUSICIAN LIBRARY" },
        caption: "Single Cover Artwork",
        photo: [
          { file_id: "AgACAgIAAxkBAAIB_wh_img", file_unique_id: "AgAD_wh_img", width: 1080, height: 1080, file_size: 120000 },
        ],
      },
    };

    const r1 = await (await fetch(`${baseUrl}/api/telegram/webhook`, { method: "POST", headers, body: JSON.stringify(audioUpdate) })).json();
    const r2 = await (await fetch(`${baseUrl}/api/telegram/webhook`, { method: "POST", headers, body: JSON.stringify(videoUpdate) })).json();
    const r3 = await (await fetch(`${baseUrl}/api/telegram/webhook`, { method: "POST", headers, body: JSON.stringify(imageUpdate) })).json();
    assert.equal(r1.mediaType, "AUDIO");
    assert.equal(r2.mediaType, "MUSIC_VIDEO");
    assert.equal(r3.mediaType, "IMAGE");

    const dupHook = await (await fetch(`${baseUrl}/api/telegram/webhook`, { method: "POST", headers, body: JSON.stringify(audioUpdate) })).json();
    assert.equal(dupHook.status, "duplicate_update");

    const mvTracks = await (
      await fetch(`${baseUrl}/api/tracks?mediaType=MUSIC_VIDEO`, { headers: { "X-Client-Key": "client_test_key_456" } })
    ).json();
    assert.equal(mvTracks.tracks.length, 1);
    assert.equal(mvTracks.countsByType.AUDIO, 1);
    assert.equal(mvTracks.countsByType.MUSIC_VIDEO, 1);
    assert.equal(mvTracks.countsByType.IMAGE, 1);

    const statusJson = await (
      await fetch(`${baseUrl}/api/channel/status`, { headers: { "X-Client-Key": "client_test_key_456" } })
    ).json();
    const statusText = JSON.stringify(statusJson);
    assert.equal(statusJson.connected, false);
    assert.equal(statusJson.verification.verified, false);
    assert.ok(!statusText.includes("secret_test_token_123"));
    assert.ok(!statusText.includes("client_test_key_456"));
    assert.equal(getState().tracks.length, 3);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("findDuplicateTrack and applyMetadataPatch preserve integrity", () => {
  const existing = [
    extractMediaFromPost({
      message_id: 1,
      audio: { file_id: "CQACAgIAAxkBAAIB_d1", file_unique_id: "AgAD_d1", title: "Morning Light", performer: "Trio", duration: 201 },
    }).track,
  ];
  assert.equal(findDuplicateTrack(existing, { fileId: "other_1234", fileUniqueId: "AgAD_d1", mediaType: "AUDIO" }).reason, "file_unique_id");
  assert.ok(normalizeBatchItem({ fileId: "bad" }).error);
  const patched = applyMetadataPatch({ songId: "ym_1", title: "Old", artist: "A", durationSec: 120 }, { artist: "  " });
  assert.equal(patched.artist, UNKNOWN);
});
