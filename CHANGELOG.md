# Changelog

## Unreleased

- The library is saved safely: a full disk or a crash cannot damage it, and an unreadable file is kept for recovery.
- Restoring a backup checks its contents first.
- Cancelling a download really stops it; playlists skip broken entries instead of failing.
- Folder scans no longer undo changes made while they run, and a failed scan does not empty the library.
- Only the system, Android Auto and the app itself can control playback and browse the library.
- Trimming a file with a large embedded cover uses less memory.

## 1.0.0

First public release.

- Library from `Music/` (or a folder you pick), search, sorting, artists and albums, smart lists, playlists, M3U import and export, backup and restore.
- Player with a living cover backdrop, karaoke lyrics (LRC, found on LRCLIB), queue, A-B loop, sleep timer, smooth transitions, loudness levelling, visualizer, equalizer.
- Slowed × Reverb per track, per selection or for the whole player.
- Trimming with a loudness map; save the trim or a new file "Name (1)"; set as ringtone.
- Downloads from YouTube, SoundCloud, VK videos and hundreds of sites via yt-dlp; Spotify tracks, albums and playlists matched on YouTube.
- Notification controls, home-screen widget, Android Auto.
- Accent colours, gradients, backgrounds, 6 app icons; 8 languages.
