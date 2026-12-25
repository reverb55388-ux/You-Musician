# You Musician — Secure Telegram Multimedia Backend Proxy (v2.1)

Connects your Telegram channel **YOU MUSICIAN LIBRARY** (`https://t.me/YouMusicianLibrary`, `@YouMusicianLibrary`) and bot **`@YouMusician_bot`** directly to the **You Musician** Android app while keeping `TELEGRAM_BOT_TOKEN` strictly off the APK and off GitHub.

Supported Telegram media types:
- **Audio & Songs** (`AUDIO` — `audio` posts and audio documents)
- **Music Videos** (`MUSIC_VIDEO` — videos tagged `#mv`, `#musicvideo`, `Official Video`, `Lyric Video`, or `Type: Music Video`)
- **Videos & Clips** (`VIDEO` — `video`, `video_note`, `animation`, and video documents)
- **Voice Recordings** (`VOICE` — `voice` posts)
- **Album Covers & Images** (`IMAGE` — `photo` posts and image documents)
- **Other Attachments** (`OTHER` — supported document files)

## Important Security Step
If a Telegram Bot Token was ever shared in chat, logs, or code, **revoke it immediately** in `@BotFather` (`/revoke`) and store the new token only in your server environment.

## Why `@YouMusician_bot` Must Be Channel Administrator
Even though `https://t.me/YouMusicianLibrary` is a public channel link, Telegram's **Bot API** does not let a bot stream files or receive guaranteed real-time `channel_post` events from a link alone. Add **`@YouMusician_bot`** as **Administrator** in **Channel Settings → Administrators → Add Administrator**. We do **not** scrape Telegram web previews or bypass access limits.

## Environment Variables
Copy `.env.example` to `.env` (or configure secrets on your HTTPS host):
- `TELEGRAM_BOT_TOKEN` — fresh token from `@BotFather`
- `TELEGRAM_CHANNEL_ID` — `@YouMusicianLibrary` or numeric `-100...` ID
- `TELEGRAM_CHANNEL_USERNAME` — `YouMusicianLibrary`
- `TELEGRAM_CHANNEL_URL` — `https://t.me/YouMusicianLibrary`
- `TELEGRAM_WEBHOOK_SECRET` — random secret (`A-Za-z0-9_-`, 32+ chars)
- `CLIENT_API_KEY` — shared key entered in the Android app's **Channel** tab
- `ALLOW_UNAUTHENTICATED_READ` — keep `false` by default
- `DATA_DIR` — persistent disk directory (mount a volume so the catalog survives restarts)

## Workflow A: Initial Import (Existing Channel Content)
Telegram's Bot API only delivers **new** channel posts after the bot is added — it cannot read your entire historical archive automatically. To import existing posts without scraping:
1. Export/prepare an authorized JSON array of media entries (`fileId`, `fileUniqueId`, `mediaType`, `title`, `originalFilename`, `artist`, `album`, `durationSec`, `fileSizeBytes`, `messageId`).
2. `POST https://YOUR_BACKEND_HOST/api/tracks/batch-import` with header `X-Client-Key: YOUR_CLIENT_API_KEY` and body `{ "items": [ ... ] }`.
3. Duplicates are automatically skipped via `file_unique_id` / `file_id` / hash.

## Workflow B: Automatic New Upload Sync (Webhook)
```bash
cd backend
npm install
npm test
npm start
```
Register the webhook once deployed over HTTPS:
```bash
curl -X POST "https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN/setWebhook" \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://YOUR_BACKEND_HOST/api/telegram/webhook",
    "secret_token": "YOUR_TELEGRAM_WEBHOOK_SECRET",
    "allowed_updates": ["channel_post", "edited_channel_post"]
  }'
```

## Live Connectivity & Playback Verification
Never assume the channel is connected just because env vars are set. `/api/channel/status` and `POST /api/channel/verify` return `connected: true` **only** when Telegram's official Bot API confirms:
1. `getMe` succeeds (valid token),
2. `getChat` succeeds for `@YouMusicianLibrary`, and
3. `getChatMember` confirms the bot is **administrator** or **creator** in the channel.

Run the live self-test on your host with your **fresh** rotated token:
```bash
TELEGRAM_BOT_TOKEN=YOUR_NEW_TOKEN \
TELEGRAM_CHANNEL_USERNAME=YouMusicianLibrary \
BACKEND_URL=https://YOUR_BACKEND_HOST \
CLIENT_API_KEY=YOUR_CLIENT_API_KEY \
npm run verify
```

## Streaming, Storage & Known Limitations
- **On-demand streaming (no cloud duplication):** Audio, video, voice, and images stream directly through `/api/tracks/:fileId/stream` with HTTP `Range` support (`206 Partial Content`). No Firebase Storage, Supabase Storage, or paid cloud bucket is used.
- **20 MB Bot API limit:** Standard `api.telegram.org` bots can only download/stream files up to **20 MB** each. Larger videos/audio files are still indexed with a warning and a direct **Open in Telegram** link (`https://t.me/YouMusicianLibrary/<messageId>`).
- **Free-tier hosting:** Free Node hosts may sleep after inactivity, wipe ephemeral disks if no volume is mounted for `DATA_DIR`, and enforce monthly outbound bandwidth caps.
