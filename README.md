# You Musician (Android)

Native Kotlin & Jetpack Compose music player powered by **AndroidX Media3 ExoPlayer**, featuring background playback, notification controls, local audio import with metadata extraction & duplicate detection, playlists, favorites, Dark/Light/System themes, and secure Telegram channel sync.

- **Configured Telegram Channel**: `https://t.me/+Y_GvDWD52Fg1MDk1`
- **Package ID**: `com.aistudio.youmusician.kvrtxm`
- **Minimum Android**: Android 7.0 (API 24) — fully compatible with **Samsung Galaxy A54** (Android 13–16 / One UI).

## Features
- **Media3 ExoPlayer** foreground `MediaSessionService` (`foregroundServiceType="mediaPlayback"`), lock-screen controls, Bluetooth/headset media keys, and automatic pause when headphones disconnect.
- **Zero-Permission Audio Import** via Android Storage Access Framework (`OpenMultipleDocuments`) supporting MP3, M4A, WAV, FLAC, OGG, and AAC with `MediaMetadataRetriever` tag & embedded cover extraction.
- **Duplicate Detection** using SHA-256 head-sample + file-size hashing, Telegram `file_id`, and normalized title/artist/duration fingerprints.
- **Organization**: Search, categories/genres, sorting, custom playlists, smart Favorites playlist, and non-destructive Room database migrations (updates never erase your music).
- **Secure Telegram Backend Proxy (`/backend`)**: Zero bot tokens inside the Android APK. All Telegram Bot API calls and byte-range audio streaming run through your HTTPS backend.
- **Appearance**: Live Dark Mode, Light Mode, and System theme switching.

## Building Locally
```bash
# Run unit and Robolectric tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Release APK Signing
Set the following environment variables (never commit keystores or passwords):
- `KEYSTORE_PATH` — path to your upload `.jks` keystore
- `STORE_PASSWORD`
- `KEY_PASSWORD`

Then run:
```bash
./gradlew :app:assembleRelease
```

## Installing on Samsung Galaxy A54
1. Download `app-debug.apk` from the build output or GitHub Actions artifact (`you-musician-debug-apk`).
2. Transfer it to your Galaxy A54 and tap to install (allow **Install unknown apps** for your browser/Files app if prompted).
3. Launch **You Musician** and allow **Notifications** when prompted so lock-screen and shade playback controls appear.
4. For uninterrupted screen-off playback on One UI:
   - Open **Settings → Apps → You Musician → Battery** → choose **Unrestricted**.
5. Tap **Import Music** to add device audio files, or open **Channel** to connect your deployed HTTPS backend from `/backend`.

## GitHub Actions CI/CD
The workflow at `.github/workflows/android-build.yml` automatically:
1. Scans `app/src/` to ensure no Telegram Bot Tokens are embedded.
2. Runs unit & Robolectric tests (`testDebugUnitTest`).
3. Builds the Debug APK (`assembleDebug`) and verifies its SHA-256 checksum.
4. Uploads `you-musician-debug-apk` as a downloadable artifact (and builds/uploads a Release APK if signing secrets are configured).
