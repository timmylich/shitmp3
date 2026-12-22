<p align="center"><img src="docs/img/banner-en.jpg" alt="Shit MP3: a music player with attitude"></p>

# Shit MP3

A free, open-source music player for Android with Slowed × Reverb, downloads from YouTube, SoundCloud and VK, Spotify link import, trimming and karaoke lyrics. No ads, no analytics, no trackers.

[![Release](https://img.shields.io/github/v/release/timmylich/shitmp3?style=flat-square)](https://github.com/timmylich/shitmp3/releases/latest) [![CI](https://github.com/timmylich/shitmp3/actions/workflows/ci.yml/badge.svg)](https://github.com/timmylich/shitmp3/actions/workflows/ci.yml) [![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-blue?style=flat-square)](LICENSE) [![Android 10+](https://img.shields.io/badge/Android-10%2B-3ddc84?style=flat-square)](#build)

**[⬇ Download the APK](https://github.com/timmylich/shitmp3/releases/latest)** · **[Website](https://timmylich.github.io/shitmp3/en/)** · [Русский](README.ru.md)

## Features

- **Library from a folder.** With audio permission, indexed audio in `Music/` (or a folder you pick) shows up by itself, subfolders included. Add other files with "+"; an optional copy goes into the library folder, so the track survives if the original is deleted.
- **Search and sorting** by date added, title, artist, album, duration and play count. Long-press to select several tracks, "Between" fills the range, then play, queue, add to a playlist, set effects or delete them in one go.
- **Playlists** as cards on top of the library, with an "Add" screen of check marks.
- **Player** in the Apple Music spirit: living gradient from the cover, karaoke lyrics (LRC, with an optional `| translation` per line), a loudness outline while scrubbing (find the chorus), swipe-down sheet, queue that grows out of the "Next" card and can be reordered.
- **Slowed / Reverb** per track, for selected tracks or for the whole player: speed ×0.5–×2 (pitch follows, like a record) and reverb, applied live. Files are never rewritten.
- **Trim** a track without touching the file (only the chosen part plays), or save the part as a new file "Name (1)"; set it as the ringtone.
- **Listening**: sleep timer (with fade-out), A-B loop, smooth transitions, loudness levelling, spectrum visualizer, lyrics looked up on [LRCLIB](https://lrclib.net).
- **Browse** by artists and albums; smart lists (on repeat, recently added, not played yet); M3U import and export; JSON backup and restore of library metadata, playlists, lyrics and settings. Keep audio files and custom images separately.
- **Home-screen widget** and **Android Auto**.
- **Online**: search YouTube and SoundCloud with previews and thumbnails; download by link from YouTube, VK, SoundCloud and hundreds of other sites (yt-dlp). Playlist links (SoundCloud sets, YouTube playlists) queue the available tracks and become an app playlist. "Share" a link into the app to download it. Spotify links (track, album, playlist): the app searches YouTube for the titles on the public Spotify embed. Long playlists may be incomplete.
- **Notification** with shuffle / repeat mode, previous, play, next and a button of your choice: "repeat this track N times" or slowed/reverb on-off.
- **Equalizer** with presets, accent palette and custom hue, app backgrounds (gradients with presets or your own colours, blurred cover, blurred picture), six launcher icons, home-screen shortcut with your own picture and name.
- **Languages**: Русский, English, Српски (ћирилица и latinica), Deutsch, Français, Українська, Polski.

## Data and privacy

Automatic lyrics lookup sends the title, artist and duration (when available) to LRCLIB. You can disable it in Settings. Online search, previews, downloads and downloader updates also use the network.

JSON backups are limited to 16,777,216 characters. They reference local audio and images. Restoring replaces the current library, so keep a separate copy before importing. M3U import matches known content URIs or filenames in the Android media index. Duplicate filenames can be ambiguous.

## Build

Kotlin, Jetpack Compose, Media3 (ExoPlayer), [Haze](https://github.com/chrisbanes/haze) for frosted glass, yt-dlp via [youtubedl-android](https://github.com/JunkFood02/youtubedl-android).

Needs JDK 17+ and the Android SDK (compileSdk 36).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew installDebug        # debug build on a connected phone
./gradlew assembleRelease     # release APK, signed if keystore.properties exists
```

`keystore.properties` (never committed) holds `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Without it the release APK is unsigned.

The APK is arm64-only to stay small (yt-dlp ships Python and ffmpeg per ABI). Add ABIs in `app/build.gradle.kts` if you need them.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Bug reports and translations are very welcome.

## Support the project

- ⭐ Star this repository
- 📣 Telegram channel: https://t.me/shitmp3
- 💸 Donate: [Tribute (Telegram)](https://t.me/tribute/app?startapp=dRVs) · [Tribute (web)](https://web.tribute.tg/d/RVs) · crypto addresses in the app: Settings → Support the project

## License

[AGPL-3.0](LICENSE). Only download what you have the rights to.
