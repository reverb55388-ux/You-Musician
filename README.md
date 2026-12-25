# You Musician — Music for Everyone (Universal Android App)

Native Kotlin & Jetpack Compose music player powered by **AndroidX Media3 ExoPlayer**, engineered as **one universal APK** for **Android 8.0 (API 26) through Android 16+ (targetSdk 37)** across **Samsung, Xiaomi, Redmi, Realme, Oppo, Vivo, Infinix, Tecno, Motorola, Google Pixel, OnePlus, and Nokia** smartphones.

- **Package ID:** `com.aistudio.youmusician.kvrtxm`
- **Configured Telegram Channel:** `https://t.me/+Y_GvDWD52Fg1MDk1`
- **Universal ABIs:** `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`

## Key Features
- **Media3 ExoPlayer Background Service** (`foregroundServiceType="mediaPlayback"`), lock-screen controls, Bluetooth/headset media keys, wake lock, audio focus, and automatic pause when headphones disconnect.
- **RAM & Battery Adaptive Tuning:** Smaller ExoPlayer buffers and RGB_565 Coil caches on low-RAM phones; smooth larger buffers on medium/high-RAM phones.
- **Zero-Permission Local Audio Import:** Storage Access Framework (`OpenMultipleDocuments`) with `MediaMetadataRetriever` metadata/cover extraction and SHA-256 + fuzzy metadata duplicate detection.
- **Library & Organization:** Songs / Albums / Artists / Playlists tabs, Bangla / Hindi / English quick category shortcuts, search, sorting, custom vibrant gradient playlists, smart Favorites playlist, and non-destructive Room updates.
- **Secure Telegram Backend Proxy (`/backend`):** Keeps `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHANNEL_ID` strictly on your server. Zero bot tokens exist inside the Android APK.
- **Appearance:** Live Dark Mode, Light Mode, and System theme toggle.

## Build Locally
> **Requirement:** **JDK 21** (Temurin recommended) is required to run Robolectric 4.16.1 tests against Android 16 (API 36), whose instrumented jar targets Java 21 bytecode (`major version 65`).

```bash
# Validate Gradle dependencies
./gradlew :app:dependencies --configuration debugRuntimeClasspath

# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Build Universal Debug APK
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Signed Release APK
Provide signing environment variables (never commit keystores or passwords):
```bash
export KEYSTORE_PATH=/path/to/upload-key.jks
export STORE_PASSWORD=...
export KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

## Installation & OEM Battery Tips
1. Transfer `app/build/outputs/apk/debug/app-debug.apk` (or download from GitHub Actions artifact `YOU-MUSICIAN-UNIVERSAL-DEBUG-APK`) to your Android phone.
2. Tap the APK to install (enable **Install unknown apps** if prompted).
3. Allow **Notifications** on Android 13+ for lock-screen controls.
4. For uninterrupted background playback, open **Settings → Device Compatibility → Open App Battery & Notification Settings** inside the app and follow your brand's guidance:
   - **Samsung (One UI):** Battery → Unrestricted.
   - **Xiaomi / Redmi (MIUI/HyperOS):** No restrictions + enable Autostart.
   - **Realme / Oppo / OnePlus:** Allow background activity.
   - **Vivo (Funtouch/OriginOS):** High background power usage.
   - **Infinix / Tecno (XOS/HiOS):** Exclude from Power Marathon / enable Auto-start.
   - **Google Pixel / Motorola / Nokia:** Battery → Unrestricted.

## Reports & Workflow
- GitHub Actions CI: `.github/workflows/android-build.yml`
- Compatibility & Testing Matrix: `COMPATIBILITY_AND_TEST_REPORT.md`
- Secure Telegram Backend Guide: `backend/README.md`
