"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createTelegramVerifier } = require("./lib/telegramVerifier");
const { TELEGRAM_MAX_DOWNLOAD_BYTES } = require("./lib/catalog");

test("verifier returns verified=false when bot token or channel is missing", async () => {
  const verifier = createTelegramVerifier({ telegramApi: async () => { throw new Error("Should not call"); } });
  const r1 = await verifier.verify({ botToken: "", channelUsername: "YouMusicianLibrary" });
  assert.equal(r1.verified, false);
  assert.match(r1.errors[0], /TELEGRAM_BOT_TOKEN/);

  verifier.clearCache();
  const r2 = await verifier.verify({ botToken: "dummy_token", channelUsername: "", channelId: "" });
  assert.equal(r2.verified, false);
  assert.match(r2.errors[0], /TELEGRAM_CHANNEL_ID/);
});

test("verifier returns verified=false when getMe fails with Unauthorized", async () => {
  const verifier = createTelegramVerifier({
    telegramApi: async (method) => {
      assert.equal(method, "getMe");
      throw new Error("Unauthorized");
    },
  });
  const res = await verifier.verify({ botToken: "invalid", channelUsername: "YouMusicianLibrary" });
  assert.equal(res.verified, false);
  assert.equal(res.botOk, false);
  assert.match(res.errors[0], /getMe/);
});

test("verifier returns verified=false when bot is NOT administrator in channel", async () => {
  const verifier = createTelegramVerifier({
    telegramApi: async (method) => {
      if (method === "getMe") return { id: 99, username: "YouMusician_bot" };
      if (method === "getChat") return { id: -100123, title: "YOU MUSICIAN LIBRARY", username: "YouMusicianLibrary" };
      if (method === "getChatMember") return { status: "left" };
      if (method === "getWebhookInfo") return { url: "", pending_update_count: 0 };
      throw new Error(`Unexpected ${method}`);
    },
  });
  const res = await verifier.verify({ botToken: "tok", channelUsername: "YouMusicianLibrary" });
  assert.equal(res.verified, false);
  assert.equal(res.botOk, true);
  assert.equal(res.channelOk, true);
  assert.equal(res.botIsAdmin, false);
  assert.equal(res.botMemberStatus, "left");
  assert.match(res.errors[0], /Administrator/);
});

test("verifier returns verified=true only when getMe, getChat, getChatMember(admin) succeed and checks sample getFile", async () => {
  const verifier = createTelegramVerifier({
    telegramApi: async (method, params) => {
      if (method === "getMe") return { id: 99, username: "YouMusician_bot" };
      if (method === "getChat") return { id: -100123, title: "YOU MUSICIAN LIBRARY", username: "YouMusicianLibrary" };
      if (method === "getChatMember") return { status: "administrator" };
      if (method === "getWebhookInfo") return { url: "https://host.example/api/telegram/webhook", pending_update_count: 0 };
      if (method === "getFile") {
        assert.equal(params.file_id, "CQACAgIAAxkBAAIB_sample");
        return { file_path: "music/sample.mp3", file_size: 4_000_000 };
      }
      throw new Error(`Unexpected ${method}`);
    },
    getSampleTrack: () => ({
      fileId: "CQACAgIAAxkBAAIB_sample",
      title: "Sample Track",
      mediaType: "AUDIO",
      fileSizeBytes: 4_000_000,
    }),
  });
  const res = await verifier.verify({ botToken: "tok", channelUsername: "YouMusicianLibrary" });
  assert.equal(res.verified, true);
  assert.equal(res.botIsAdmin, true);
  assert.equal(res.webhookOk, true);
  assert.equal(res.sampleStreamOk, true);
  assert.equal(res.errors.length, 0);
});

test("verifier flags sample item exceeding 20 MB without downloading", async () => {
  const verifier = createTelegramVerifier({
    telegramApi: async (method) => {
      if (method === "getMe") return { id: 99, username: "YouMusician_bot" };
      if (method === "getChat") return { id: -100123, title: "YOU MUSICIAN LIBRARY", username: "YouMusicianLibrary" };
      if (method === "getChatMember") return { status: "creator" };
      if (method === "getWebhookInfo") return { url: "", pending_update_count: 0 };
      throw new Error("Should not call getFile on >20 MB item");
    },
    getSampleTrack: () => ({
      fileId: "BAACAgIAAxkBAAIB_big",
      title: "Full Concert Video",
      mediaType: "VIDEO",
      fileSizeBytes: TELEGRAM_MAX_DOWNLOAD_BYTES + 1024,
    }),
  });
  const res = await verifier.verify({ botToken: "tok", channelUsername: "YouMusicianLibrary" });
  assert.equal(res.verified, true);
  assert.equal(res.sampleStreamOk, false);
  assert.match(res.sampleStreamMessage, /20 MB/);
});
