# You Musician — Secure Telegram Backend Proxy

This lightweight Node.js proxy keeps your `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHANNEL_ID` strictly inside server-side environment variables so they are **never** bundled into the Android APK.

## 1. Create Your Bot & Connect the Channel
1. Message `@BotFather` on Telegram and create a bot (`/newbot`).
2. Copy the bot token (keep it private!).
3. Add the bot as an **Administrator** to your You Musician channel (`https://t.me/+Y_GvDWD52Fg1MDk1`).
4. Post an audio file or forward one in the channel and retrieve the numeric channel ID (`-100...`).

## 2. Configure Environment Variables
Copy `.env.example` to `.env` (or configure secrets in your hosting provider dashboard):
- `TELEGRAM_BOT_TOKEN` — token from `@BotFather`
- `TELEGRAM_CHANNEL_ID` — numeric channel ID (`-100...`)
- `TELEGRAM_CHANNEL_INVITE_URL` — `https://t.me/+Y_GvDWD52Fg1MDk1`
- `CLIENT_API_KEY` — optional shared secret entered in the Android app's Channel screen

## 3. Run Locally or Deploy (HTTPS Required for Android)
```bash
cd backend
npm install
npm start
```
You can deploy on any free-tier HTTPS Node host (such as Render, Railway, Fly.io, or a VPS behind Caddy/Nginx with TLS). No paid services are required.

## 4. Connect the Android App
1. Open **You Musician** on your Android device.
2. Go to the **Channel** tab.
3. Paste your deployed `https://...` backend URL (and `CLIENT_API_KEY` if enabled).
4. Tap **Save & Connect**, then **Sync Now**.
