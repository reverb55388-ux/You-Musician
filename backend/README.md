# You Musician — Secure Telegram Backend Proxy (v2.0)

This lightweight Node.js backend connects your private Telegram channel (`https://t.me/+Y_GvDWD52Fg1MDk1`) and bot (`@YouMusician_bot`) to the **You Musician** Android app while keeping your `TELEGRAM_BOT_TOKEN` strictly off the APK and off GitHub.

## Important Security Step
If a Telegram Bot Token was ever pasted into a chat, screenshot, log, or repo, **revoke it immediately** in `@BotFather` using `/revoke` and generate a fresh token before deploying.

## 1. Grant Bot Access to Your Private Channel
An invite link (`https://t.me/+Y_GvDWD52Fg1MDk1`) does **not** give `@YouMusician_bot` access.
1. Open your private channel in Telegram.
2. Go to **Channel Settings → Administrators → Add Administrator**.
3. Search for `@YouMusician_bot` and add it with permission to read/post messages as required.
4. Retrieve your channel's numeric ID (starts with `-100...`).

## 2. Configure Environment Variables
Copy `.env.example` to `.env` (or add them as secrets in your host dashboard):
- `TELEGRAM_BOT_TOKEN` — fresh token from `@BotFather` (never commit this!)
- `TELEGRAM_CHANNEL_ID` — numeric ID (`-100...`)
- `TELEGRAM_WEBHOOK_SECRET` — random string (`A-Za-z0-9_-`, 32+ chars)
- `CLIENT_API_KEY` — shared key entered into the Android app's **Channel** tab (required to protect private channel tracks; backend fails closed without it)
- `ALLOW_UNAUTHENTICATED_READ` — keep `false` for private channels
- `DATA_DIR` — persistent disk directory (mount a volume on free-tier hosts so the catalog survives restarts)

## 3. Deploy (HTTPS Required) & Register Webhook
```bash
cd backend
npm install
npm test
npm start
```
Host on any HTTPS Node.js platform (e.g., Render, Railway, Fly.io, or your own VPS with Caddy/Nginx). Once live, register your webhook with Telegram (replace placeholders locally — never commit the real token):
```bash
curl -X POST "https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN/setWebhook" \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://YOUR_BACKEND_HOST/api/telegram/webhook",
    "secret_token": "YOUR_TELEGRAM_WEBHOOK_SECRET",
    "allowed_updates": ["channel_post", "edited_channel_post"]
  }'
```
Optional caption tags when uploading tracks in Telegram:
```text
Album: Midnight Sessions
Country: Bangladesh
Language: Bangla
Genre: Acoustic
```
Any omitted field is saved honestly as `Unknown` (never guessed or fabricated).

## 4. Import Existing Historical Songs (No Scraping)
Telegram's Bot API only delivers **new** `channel_post` updates after your bot is added — it does not let a bot read full past channel history. To add older songs:
1. Export or forward your authorized audio metadata JSON array (`fileId`, `fileUniqueId`, `title`, `artist`, `album`, `country`, `language`, `genre`, `durationSec`, `fileSizeBytes`).
2. `POST https://YOUR_BACKEND_HOST/api/tracks/batch-import` with header `X-Client-Key: YOUR_CLIENT_API_KEY` and body `{ "items": [ ... ] }`.
3. Duplicates are automatically skipped using `file_unique_id`, `file_id`, hash, and normalized metadata fingerprint.

## 5. Known Telegram & Free-Tier Hosting Limitations
- **20 MB Bot API limit:** Standard `api.telegram.org` bots can only download/stream files up to **20 MB** each. Larger FLAC/WAV files are flagged with a warning in `/api/channel/status`.
- **History limit:** Bots only receive posts sent after being added as administrator; use `/api/tracks/batch-import` for older tracks.
- **Free-tier hosting:** Free hosts may sleep after inactivity (causing a brief cold-start delay on first play), have ephemeral disks (mount a volume for `DATA_DIR` to preserve catalog metadata), and impose monthly outbound bandwidth caps.

## 6. Connect the Android App
1. Open **You Musician → Channel** tab.
2. Enter your deployed `https://...` Backend URL and `CLIENT_API_KEY`.
3. Tap **Save & Connect**. New Telegram channel uploads will sync automatically when you open/resume the app or tap **Sync Now**.
