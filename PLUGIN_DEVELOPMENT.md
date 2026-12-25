# YOU MUSICIAN — Universal Plugin Ecosystem Developer Guide

YOU MUSICIAN provides a modular, Play-policy-compliant plugin architecture so new features and device integrations can be added **without rewriting the app**.

## Security Model (Zero Dynamic Code Loading)
- **Forbidden:** Loading or executing untrusted `.apk`, `.dex`, `.jar`, or `.so` files, `DexClassLoader`, `PathClassLoader`, or remote scripts.
- **Supported & Verified:**
  1. **First-Party Compiled Modules:** Implement `YouMusicianPlugin` + one or more typed capability APIs inside `com.example.plugins`, sign the manifest via `PluginSecurityVerifier.computeManifestSha256(manifest)`, and register it with `pluginManager.registerModule(myPlugin)`.
  2. **Declarative JSON Extensions:** Import pure JSON metadata manifests inside **Plugins → Add JSON Extension** (validated strictly by `PluginSecurityVerifier.parseAndVerifyDeclarativeJson`, rejecting any executable/binary references or `http://` links).

## Supported Plugin APIs (`com.example.plugins.PluginApis.kt`)
| Capability | Interface | Purpose |
| --- | --- | --- |
| Audio | `AudioPluginApi` | EQ preset recommendations & enhancement descriptors |
| Video | `VideoPluginApi` | Playback speed presets & auto-resume policies |
| Music Library | `MusicLibraryPluginApi` | Custom smart shelves & filters |
| Metadata | `MetadataPluginApi` | Clean tag normalization (keeps missing fields as `Unknown`) |
| Lyrics | `LyricsPluginApi` | Local LRC timestamp & caption parsing |
| Playlists | `PlaylistPluginApi` | Smart playlist generation from existing library items |
| Notifications | `NotificationPluginApi` | Playback notification metadata formatting |
| Bluetooth | `BluetoothPluginApi` | Headset disconnect policy & OEM guidance |
| Media Controls | `MediaControlsPluginApi` | Lock-screen skip intervals & action definitions |

## Adding a New Compiled Plugin (3 Steps)
1. Implement `YouMusicianPlugin` and a capability interface (e.g., `AudioPluginApi`).
2. Compute `signatureSha256 = PluginSecurityVerifier.computeManifestSha256(manifest)`.
3. Call `app.container.pluginManager.registerModule(MyPlugin())`.

## Crash Isolation & Permissions
- Every plugin invocation is guarded by `PluginManager.runPluginSafely(...)`.
- Failures are written to Room `plugin_error_logs` (non-destructive `MIGRATION_3_4`).
- After **2 consecutive failures**, the plugin is automatically **Isolated** (disabled) so the main player, Telegram library, and playlists keep working unaffected.
- Sensitive permissions (e.g., `WRITE_METADATA`, `MANAGE_PLAYLISTS`) require explicit user approval in the Plugin Center before install/enable.

## Declarative JSON Manifest Example
```json
{
  "id": "library.chill_shelf",
  "name": "Chill Shelf Rules",
  "author": "Your Name",
  "description": "Adds a declarative shelf tag for late-night acoustic songs.",
  "version": "1.0.0",
  "minApiLevel": 26,
  "capabilities": ["MUSIC_LIBRARY"],
  "permissions": ["READ_LIBRARY"],
  "supportsPhone": true,
  "supportsTablet": true,
  "supportsLowRam": true
}
```
