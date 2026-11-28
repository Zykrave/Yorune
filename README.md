# Yorune — Local Music & Video Player for Android

**Yorune** is an offline-first, privacy-respecting native Android music and video player built with Kotlin, Jetpack Compose, the **Cream Ink** design system, and **AndroidX Media3 (ExoPlayer + MediaSessionService)** for unified local music and video playback.

- **100% Local & Offline-First**: No user accounts, no cloud sync, no ads, no analytics, and no tracking.
- **Cream Ink Design**: Warm ivory parchment Light mode (`#F2EBDD`), Espresso Dark mode (`#171512`), true AMOLED Black (`#000000`), selectable accents (defaulting to Warm Ink Crimson `#D1243B` alongside Indigo, Teal, Cobalt, Ochre, Sage, and Charcoal), optional artwork-derived dynamic color, Manrope & Plus Jakarta Sans typography, and the signature tapered brush stroke.
- **Brand Identity**: Custom Yorune emblem across the animated splash screen, Home header, About section, widgets, and adaptive launcher icon.

---

## Architecture Overview

| Layer | Components |
| --- | --- |
| **UI & Theme** | Jetpack Compose + Material 3 adapted to Cream Ink (`Color.kt`, `Type.kt`, `Theme.kt`, `CreamInkSignature.kt`), adaptive Compact Bottom Navigation & Expanded Tablet `NavigationRail`, Home, Music Library, Playlists, Video Library, Immersive Video Player, Unified Search, Stats & Achievements, SAF File Manager, Settings. |
| **Playback (Audio)** | AndroidX Media3 (`ExoPlayer` + `MediaSessionService`) with lock-screen/notification controls, headset/Bluetooth disconnect pause, AudioFocus ducking, queue management, crossfade, gapless playback, sleep timer, Playback Profiles, 10-band EQ (`DynamicsProcessing` on API 28+ with graceful 5-band `Equalizer` fallback), bass boost, loudness normalization, real-time audio visualizer, and `ZeroVolumeMonitor`. |
| **Playback (Video)** | AndroidX Media3 (`ExoPlayer` + `SurfaceView` + `SubtitleView`) inside an immersive dark overlay UI supporting MP4/MKV/WEBM/3GP/MOV/TS, `HW+` / `SW` decoder selector with automatic fallback, embedded chapters (MKV/EBML and MP4 QuickTime/Nero) with auto-skip for Opening/Ending/Preview, embedded audio & subtitle tracks, external `.srt`/`.ass`/`.vtt` subtitles with styling, customizable gestures (brightness, volume, seek, double-tap, 2x long-press, pinch-zoom), auto-orientation, A-B loop, frame screenshot, bookmarks, Picture-in-Picture, and audio-only background mode. |
| **Data & Storage** | Room Database (tracks, videos, playlists, ordered cross-refs, lyrics, bookmarks, playback profiles, history, achievements, scan folders, search history) + DataStore Preferences + Scoped Storage (`MediaStore` + Storage Access Framework `OpenDocumentTree`). |
| **Backup & Updater** | ZIP archive export/import with SHA-256 manifest integrity check, optional AES-256-GCM + PBKDF2-HMAC-SHA256 encryption, Merge/Replace modes, and optional GitHub Releases update notifier with 7-day dismiss cooldown. |

---

## Building & Running in Android Studio

### 1. Required Tools & Versions
- **Android Studio**: Ladybug (2024.2.1) or newer (Meerkat / Narwhal recommended for AGP 9.x).
- **JDK**: JDK 17 or JDK 21 (configured under *Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK*).
- **Android SDK**:
  - `compileSdk`: **36** (Android 16)
  - `targetSdk`: **36**
  - `minSdk`: **29** (Android 10+)
- **Gradle**: Uses Kotlin DSL (`build.gradle.kts`) and Version Catalog (`gradle/libs.versions.toml`).

### 2. Dependencies
All libraries resolve from Google Maven (`google()`) and Maven Central (`mavenCentral()`):
- Jetpack Compose BOM, Material 3, Material Icons Extended
- AndroidX Room + KSP, DataStore Preferences, DocumentFile, Palette, Core SplashScreen
- AndroidX Media3 (`media3-exoplayer`, `media3-session`, `media3-ui`, `media3-common`)
- Coil + Coil Video (`io.coil-kt:coil-compose`, `io.coil-kt:coil-video`)
- Retrofit + OkHttp + Moshi (for optional GitHub Releases update checks and backup serialization)

No API keys or backend services are required to build or run Yorune.

### 3. Build Steps
1. Open the project folder in **Android Studio** and allow Gradle Sync to complete.
2. To build a debug APK from the command line:
   ```bash
   gradle :app:assembleDebug
   ```
3. To run all local JVM & Robolectric unit tests:
   ```bash
   gradle :app:testDebugUnitTest
   ```

### 4. Output APK Location
After `assembleDebug` succeeds, the installable APK is located at:
```
app/build/outputs/apk/debug/app-debug.apk
```
For a release build (`gradle :app:assembleRelease`), the APK is output under:
```
app/build/outputs/apk/release/
```
See `keystore.properties.example` in the project root for local release signing configuration (never commit `keystore.properties` or `.jks`/`.keystore` files).

### 5. Installing on a Physical Android Device
1. Enable **Developer Options → USB Debugging** on your Android 10+ device, or transfer `app-debug.apk` directly to the device and install via the system package installer.
2. Grant local audio/video media permissions when prompted on the Home screen, or tap **Add Folder (SAF)** to grant access to specific internal, SD card, or USB OTG folders.

### 6. Troubleshooting
- **Gradle JDK mismatch**: Ensure Gradle JDK is set to JDK 17 or JDK 21 in Android Studio settings.
- **No media shown after launch**: Verify that `READ_MEDIA_AUDIO` / `READ_MEDIA_VIDEO` (Android 13+) or `READ_EXTERNAL_STORAGE` (Android 10–12) was granted, or add folders explicitly via **Add Folder (SAF)** and tap **Rescan**.

---

## Android Platform & Library Notes

1. **Zero-Volume Auto-Pause/Resume**: Implemented via Android's `Settings.System` `ContentObserver` and media volume change broadcast while Yorune's UI or foreground `MediaSessionService` is active. Android does not allow monitoring system volume after the OS kills the process; no AccessibilityService or hidden APIs are used.
2. **10-Band Equalizer Hardware Support**: Uses Android's `DynamicsProcessing` (10 bands) on API 28+ when supported by the device's audio HAL, falling back to Android's standard 5-band `Equalizer` (`android.media.audiofx.Equalizer`) on OEMs that restrict `DynamicsProcessing`.
3. **Scoped Storage & File Operations**: In compliance with Android 10+ Scoped Storage (without `MANAGE_EXTERNAL_STORAGE`), copy/move/rename/delete operations in the built-in File Manager operate on folders explicitly granted by the user via Storage Access Framework (`OpenDocumentTree`). Setting a track as the system ringtone requires enabling **Modify system settings** (`WRITE_SETTINGS`) in Android Settings if restricted by the OS.
4. **Stop Playback on App Close**: Handled via `MediaSessionService.onTaskRemoved()` and the **Exit Yorune** action in Settings. OEM force-stop terminates the process immediately at the OS level.
5. **Audio Visualizer**: Uses `android.media.audiofx.Visualizer` when `RECORD_AUDIO` is granted and supported by the device audio session; otherwise renders a smooth playback-synced visual fallback without requiring microphone permission.
