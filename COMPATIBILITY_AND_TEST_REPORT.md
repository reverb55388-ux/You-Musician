# You Musician — Universal Android Compatibility & Test Report

> **Honest Verification Notice:** This project is compiled and verified inside a cloud Linux build environment without physical Android devices or ADB hardware. **No physical handset testing has been performed in this environment.** Below is the exact build-level compatibility configuration and a recommended manual QA matrix for real-device testing.

## 1. Universal APK Configuration
- **Package ID:** `com.aistudio.youmusician.kvrtxm`
- **Minimum SDK:** Android 8.0 Oreo (`minSdk = 26`)
- **Target / Compile SDK:** `targetSdk = 37`, `compileSdk = 37`
- **APK Mode:** Single **Universal APK** (`splits.abi.isEnable = false`)
- **ABI Filters:** `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`
- **Page-Size Alignment:** `packaging.jniLibs.useLegacyPackaging = false` (Android 15/16 compatibility)
- **Screen Support:** `smallScreens`, `normalScreens`, `largeScreens`, `xlargeScreens`, `anyDensity`, `resizeableActivity="true"`
- **Hardware Restrictions:** None (`android.hardware.bluetooth` and `android.hardware.audio.output` marked `required="false"`)

## 2. Memory, Battery & Background Optimizations
- **Adaptive ExoPlayer Buffering:** `DefaultLoadControl` scales buffer sizes down on low-RAM devices (`ActivityManager.isLowRamDevice`) and raises them smoothly on standard/high-RAM phones.
- **Adaptive Coil Image Caching:** Memory cache uses 12% RAM + RGB_565 bitmaps + 48 MB disk cache on low-RAM phones; 22% RAM + 128 MB disk cache on medium/high-RAM phones.
- **Wake & Audio Focus Handling:** `C.WAKE_MODE_NETWORK`, `handleAudioFocus = true`, and `setHandleAudioBecomingNoisy(true)` prevent stuttering with screen off and auto-pause when headphones/Bluetooth disconnect.
- **Foreground Media Service:** `MediaSessionService` declares `android:foregroundServiceType="mediaPlayback"` for Android 14–16 compliance.
- **Notifications:** Requests `POST_NOTIFICATIONS` at runtime on Android 13+ (API 33+) and degrades gracefully if denied.

## 3. Real Device Testing Matrix (Manual QA Checklist)

| Manufacturer / Device | OS Skin | Key Checks to Run on Physical Hardware | Automated Status | Physical Test Status |
|---|---|---|---|---|
| **Samsung Galaxy A54** | One UI (Android 13–16) | Now Bar / lock-screen controls, Battery → Unrestricted, punch-hole insets, Bluetooth earbuds | Config & JVM verified | Not physically tested |
| **Xiaomi / Redmi** | MIUI / HyperOS | Autostart toggle, Battery saver → No restrictions, screen-off playback >15 min | Config & JVM verified | Not physically tested |
| **Realme** | Realme UI | Allow background activity, SAF multi-file MP3/FLAC import, gesture nav padding | Config & JVM verified | Not physically tested |
| **Oppo** | ColorOS | Background playback stability, Bluetooth disconnect auto-pause, Light/Dark toggle | Config & JVM verified | Not physically tested |
| **Vivo** | Funtouch / OriginOS | High background power usage toggle, notification shade Play/Pause/Next/Seek | Config & JVM verified | Not physically tested |
| **Infinix** | XOS | Low-RAM buffer tuning, Power Marathon exclusion, cold-start speed | Config & JVM verified | Not physically tested |
| **Tecno** | HiOS | Low-RAM buffer tuning, Auto-start permission, screen density scaling | Config & JVM verified | Not physically tested |
| **Google Pixel** | Stock Android (13–16) | Edge-to-edge Predictive Back, `POST_NOTIFICATIONS` flow, 16KB page alignment | Config & JVM verified | Not physically tested |
| **Motorola / OnePlus / Nokia** | MyUX / OxygenOS / Stock | General playback, Telegram HTTPS sync, duplicate detection, rotation/split-screen | Config & JVM verified | Not physically tested |

## 4. Recommended On-Device Smoke Test Steps
1. Install `app/build/outputs/apk/debug/app-debug.apk`.
2. Accept **Notifications** permission prompt on Android 13+.
3. Tap **Import Music**, select 2–3 audio files (including 1 duplicate), and verify the import summary reports the duplicate skipped.
4. Play a track, lock the screen for 5 minutes, and test **Pause / Next / Seek** from the lock screen and Bluetooth headset.
5. Switch **Light / Dark / System** in **Settings** and confirm the app remembers your choice after relaunching.
6. Create a playlist, add songs, delete the playlist, and confirm the songs remain safe in **Library**.
