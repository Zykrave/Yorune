<div align="center">

<img src="app/src/main/res/drawable-nodpi/yorune_logo_color.png" width="84" alt="Yorune app icon" />

# Yorune

**A calm, offline-first music and video player for Android.**

Your local library, beautifully played: no accounts, no ads, no tracking.

[![Latest release](https://img.shields.io/github/v/release/Zykrave/Yorune?style=flat-square&label=release&color=D1243B)](https://github.com/Zykrave/Yorune/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Zykrave/Yorune/total?style=flat-square&color=2B47E8)](https://github.com/Zykrave/Yorune/releases)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)

[**Download**](#-download) · [Features](#-features) · [Build from source](#-build-from-source) · [Report a bug](https://github.com/Zykrave/Yorune/issues)

</div>

---

## 📥 Download

<div align="center">

<a href="https://rookieenough.github.io/Orion-Data/app/?id=yorune">
  <img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" height="50" alt="Get on Orion Store" />
</a>
&nbsp;&nbsp;
<a href="https://github.com/Zykrave/Yorune/releases/latest">
  <img src="https://img.shields.io/badge/Download_APK-GitHub_Releases-181717?style=for-the-badge&logo=github&logoColor=white" height="50" alt="Download APK on GitHub Releases" />
</a>

Check out Yorune on [Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=yorune)!

</div>

| | |
| --- | --- |
| **Requires** | Android 10 (API 29) or newer |
| **Size** | See the release page |
| **Price** | Free |
| **Orion Store** | [Yorune on Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=yorune) |
| **All versions** | [Releases page](https://github.com/Zykrave/Yorune/releases) |

### 📲 How to Install

1. **Download** the `.apk` file from the [latest release](https://github.com/Zykrave/Yorune/releases/latest) (under **Assets**).
   - For releases that include several APKs, pick the one for your device:
     - **`arm64-v8a`** — most phones from recent years
     - **`armeabi-v7a`** — older or 32-bit phones
     - **`universal`** — works on both, larger file (recommended if you're unsure)
2. **Open** the downloaded file from your notifications or your Downloads folder.
3. **Allow installs** if Android asks:
   - Tap **Settings** → turn on **Allow from this source** → go back.
4. **Tap Install.**
5. **Open Yorune** and allow the permissions it asks for (music/video access and notifications).

Done! 🎉

### ⚠️ Seeing a warning? That's normal.

Because Yorune isn't from the Play Store, Android may show warnings like:

- **"Unknown app"** or **"This type of file can harm your device"** → tap **Download anyway** / **Install anyway**.
- **Google Play Protect: "Unsafe app blocked"** or **"App not scanned"** → tap **More details** → **Install anyway**.
  - If it offers to **scan the app**, you can let it scan, then install.

These warnings appear for **any app installed outside the Play Store**, not because Yorune is harmful.  
Yorune is **open source** — you can check every line of code in this repository.

### 🔄 Updating

- Yorune checks for updates automatically.
- To update, just download the new APK and install it over the old one. **Your library and settings stay.**
- Only install APKs from this repository's releases page. Android rejects updates that weren't signed with the same key.

### ❓ Problems?

- **"App not installed"** → uninstall any other copy of Yorune first, then try again.
- **Songs or videos not showing** → go to **Settings → Apps → Yorune → Permissions** and allow **Music and audio** and **Photos and videos**.

Still stuck? [Open an issue](https://github.com/Zykrave/Yorune/issues).

---

### 🆕 What's New (v1.3.5)

- **Mini Player flow styles:** pick from *Liquid Wave*, *Dual-Layer Tide*, *Bottom Rhythm Bars*, or *Glowing Edge*
- **Now Playing progress bar styles:** switch between *Wavy*, *Double Wave* (dual-color ribbon), *Waveform Bars*, and *Glowing Wave* (One UI–inspired tapered wave with hollow ring thumb) from Settings or **Now Playing → `⋮` → Progress & Flow Styles**
- **Balanced Now Playing layouts:** even vertical spacing across all 10 layouts on tall 19.5:9 displays
- **Consistent Previous control:** tapping Previous always jumps straight to the previous track from the app, mini-player, widget, lock screen, and notification
- **Redesigned 10-band equalizer & smoother animations:** live frequency response curve with vertical faders, smoother phase-synced wave rendering, and R8-shrunk release APKs for a smaller download
- **Cleaner video folders:** flat direct-video folder browsing for faster, simpler navigation
- **Send Feedback link:** quick Google Form link added right inside **Settings → About**

---

## ✨ Features

### 🎵 Music

- **Full library:** browse songs, albums, artists, folders and playlists
- **10 Now Playing layouts:** balanced vertical spacing across tall displays, tap the artwork to play or pause, double-tap the sides to skip 10 seconds
- **4 Progress bar styles:** *Wavy*, *Double Wave* (dual-color ribbon), *Waveform Bars*, and *Glowing Wave* (One UI–inspired tapered wave with hollow ring thumb) — switchable from Settings and **Now Playing → `⋮` → Progress & Flow Styles**
- **Gesture mini-player:** swipe to change tracks, swipe up to expand, swipe down to close, with **4 selectable flow styles** (*Liquid Wave*, *Dual-Layer Tide*, *Bottom Rhythm Bars*, *Glowing Edge*)
- **Redesigned 10-band equalizer:** live frequency response curve and vertical faders (5-band fallback on some devices), bass/treble boost, and loudness normalization
- **Always-skip-previous:** tapping Previous jumps straight to the previous track in-app and from lock-screen / notification controls (wraps under Repeat All)
- **Smooth playback:** gapless playback, crossfade, sleep timer and playback profiles
- **Lyrics editor:** synced `.lrc` lyrics
- **Music chapters:** jump between chapters inside long tracks
- **Background playback:** lock-screen and notification controls, and auto-pause when headphones disconnect
- **Zero-volume pause:** playback pauses when you turn the volume to zero and resumes when you turn it back up

### 🎬 Video

- **Wide format support:** MP4, MKV, WEBM, 3GP, MOV and TS
- **Flat folder browsing:** lists only folders that directly contain videos for faster, cleaner navigation, with one tap to resume your last video
- **Chapters:** chapter marks on the progress bar, plus a chapter list you can tap to jump
- **Skip Opening / Ending:** skip anime intros, outros and previews automatically
- **Subtitles and tracks:** embedded audio and subtitle tracks, plus external `.srt`, `.ass` and `.vtt` files
- **Gestures:** brightness on the left, volume on the right, seek, double-tap, hold for 2× speed and pinch to zoom
- **Smart orientation:** landscape for horizontal videos, portrait for vertical ones
- **Extras:** Picture-in-Picture, A-B loop, bookmarks, frame screenshots and audio-only background mode
- **Decoder choice:** HW+ or SW decoding, with automatic fallback

### 🎨 Design

- **Cream Ink theme:** warm Cream Light, Charcoal Dark and pure-black AMOLED modes
- **Accents:** several accent colors, plus optional colors taken from album artwork
- **Floating navigation:** four tabs that hide while you scroll
- **Home screen widgets:** music and video widgets that follow your theme and can be resized
- **Themed icon:** a monochrome launcher icon for Android 13+ themed icons

### 🔒 Privacy and data

- **100% offline:** no accounts, no ads, no analytics and no tracking
- **Backup and restore:** ZIP backups with optional AES-256 encryption
- **Stats:** local listening statistics and achievements that never leave your device
- **Built-in file manager:** copy, move, rename and delete in folders you grant access to

---

## 📸 Screenshots

### Cream Light

| Home | Music | Videos | Appearance |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/home-light.jpg" width="200" alt="Home screen in Cream Light theme" /> | <img src="screenshots/music-empty-light.jpg" width="200" alt="Music tab in Cream Light theme" /> | <img src="screenshots/videos-empty-light.jpg" width="200" alt="Videos tab in Cream Light theme" /> | <img src="screenshots/appearance-light.jpg" width="200" alt="Appearance settings in Cream Light theme" /> |

### AMOLED Black

| Music Library | Video Folders | Video Grid |
| :---: | :---: | :---: |
| <img src="screenshots/music-library-amoled.jpg" width="200" alt="Music library in AMOLED Black theme" /> | <img src="screenshots/video-folders-amoled.jpg" width="200" alt="Video folders in AMOLED Black theme" /> | <img src="screenshots/video-grid-amoled.jpg" width="200" alt="Video grid in AMOLED Black theme" /> |

| Appearance (AMOLED) | Settings | Equalizer |
| :---: | :---: | :---: |
| <img src="screenshots/appearance-amoled.jpg" width="200" alt="Appearance settings in AMOLED Black theme" /> | <img src="screenshots/settings-amoled.jpg" width="200" alt="Settings screen in AMOLED Black theme" /> | <img src="screenshots/equalizer-amoled.jpg" width="200" alt="10-band equalizer in AMOLED Black theme" /> |

---

## 🛠 Build from source

### Requirements

| Tool | Version |
| --- | --- |
| Android Studio | Latest stable (AGP 9.x support) |
| JDK | 17 or 21 |
| Gradle | 9.3.1 |
| Android SDK | compileSdk / targetSdk 36, minSdk 29 |

### Steps

1. Clone the repository:
   ```bash
   git clone https://github.com/Zykrave/Yorune.git
   ```
2. Open the folder in **Android Studio** and let Gradle sync finish.
3. If Android Studio asks, set **Gradle JDK** to 17 or 21 and use Gradle **9.3.1**.
4. Run the app on a device, or use **Build → Build APK(s)**.

### Release signing

1. Copy `keystore.properties.example` to `keystore.properties`.
2. Put your keystore file (for example `release.jks`) in the project root.
3. Fill in your store password, key alias and key password.
4. Build the release variant. The signed APK goes to `app/build/outputs/apk/release/`.

> `keystore.properties` and `*.jks` files are in `.gitignore`. Never commit them.

---

## 🧱 Tech stack

| Area | Built with |
| --- | --- |
| Language & UI | Kotlin, Jetpack Compose, Material 3 |
| Playback | AndroidX Media3 (ExoPlayer, MediaSessionService), libVLC |
| Data | Room, DataStore, MediaStore, Storage Access Framework |
| Images | Coil |
| Networking (updates only) | Retrofit, OkHttp, Moshi |

---

## 📋 Permissions

| Permission | Why |
| --- | --- |
| Media audio / video | Read your local music and videos |
| Notifications | Show playback controls |
| Foreground service | Keep music playing in the background |
| Internet | Optional update check through GitHub Releases |
| Modify audio settings | Equalizer and audio effects |

Yorune never uploads your files or listening data anywhere.

---

## 🍴 Forking & credits

Yorune is open source, and forks are welcome. If you fork Yorune or reuse its code, you must follow these rules:

1. **Credit the original author.** Your app's **About** section must show this credit where users can see it:
   > Based on **Yorune** by **Zykrave** ([github.com/Zykrave/Yorune](https://github.com/Zykrave/Yorune))
2. **Use your own name and logo.** You may not use the **Yorune** name, the **Zykrave** name or the **Yorune logo and icons** as your app's name, branding or icon.
3. **Don't imply endorsement.** Don't present your fork as the official Yorune or as made or approved by Zykrave.
4. **Keep the notices.** Keep the `LICENSE` and `NOTICE` files and the copyright notices in the source code.
5. **Change the app ID.** Use your own `applicationId` instead of `com.zykrave.yorune` so your app doesn't conflict with the original.

The [LICENSE](LICENSE) and [NOTICE](NOTICE) files set the full terms.

### Third-party notices

- **libVLC for Android (`org.videolan.android:libvlc-all`), version 3.7.8**
  - **Copyright:** VideoLAN and the VLC authors
  - **License:** GNU Lesser General Public License, version 2.1 or later (LGPL-2.1+)
  - libVLC is used as a separate shared native library and is not modified by Yorune. You may replace it with your own build of libVLC.
  - **libVLC source:** [code.videolan.org/videolan/vlc-android](https://code.videolan.org/videolan/vlc-android) ([videolan.org/vlc/libvlc.html](https://www.videolan.org/vlc/libvlc.html))
  - **LGPL-2.1 text:** [gnu.org/licenses/old-licenses/lgpl-2.1.html](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html)
  - **Yorune source:** [github.com/Zykrave/Yorune](https://github.com/Zykrave/Yorune)

---

## 🐞 Feedback

Found a bug or have an idea?

- **Send Feedback form:** [Report a bug or suggest a feature](https://forms.gle/Cb4SpjUZ7oD1K1Xg7) (also available directly inside **Settings → About**).
- **GitHub Issues:** [Open an issue](https://github.com/Zykrave/Yorune/issues) — include your device model, Android version, and steps to reproduce.

---

<div align="center">

Made with care by **[Zykrave](https://github.com/Zykrave)**

[YouTube](https://youtube.com/@Zykrave) · [Instagram](https://instagram.com/zykrave) · [GitHub](https://github.com/Zykrave)

If you like Yorune, consider giving it a ⭐

</div>

<div align="center"> This project supports palestine 🇵🇸 </div>
