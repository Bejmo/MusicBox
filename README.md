# MusicBox

An Android music player that imports your audio files and downloads songs and playlists from YouTube for offline listening.

## Install

1. Open this link on your Android phone (8.0 or later): [download MusicBox](https://github.com/Bejmo/MusicBox/releases/latest/download/MusicBox.apk).
2. Open the downloaded file and, if Android asks, allow installing apps from your browser.
3. Google Play Protect may not know the app yet and offer to scan it. Accept the scan and the installation goes on if it finds nothing.

MusicBox tells you when there is a new version. You can also look for it in the settings, under "Actualizaciones". Updating keeps your songs.

## Features

- Local library with search, sorting, grouping, multiple selection and metadata editing.
- Local playlists imported from M3U8 or XSPF files, like those of AIMP, and any playlist exported to M3U8.
- Favorites, local playlists and synchronized YouTube playlists (public or unlisted, no sign-in).
- Synchronized Spotify playlists (public, first 100 songs) and albums, with the audio found on YouTube.
- Manual queue, shuffle, repeat and sleep timer.
- Background playback with notification controls.

## Build

Requirements: JDK 21 and the Android SDK. The app runs on Android 8.0 (API 26) or later.

```powershell
.\build_apk.bat
```

```bash
./build_apk.sh
```

Both write `musicbox.apk` to the repository root. See [AGENTS.md](AGENTS.md) for the other Gradle tasks.

## Documentation

- [AGENTS.md](AGENTS.md): package map, where to change things, invariants.
- [docs/architecture.md](docs/architecture.md): how the pieces interact.
- [CHANGELOG.md](CHANGELOG.md): what is new in each version.
- [docs/releasing.md](docs/releasing.md): branches and how to publish a version.

## License

GPL-3.0, see [COPYING](COPYING).

The previous React/FastAPI version of MusicBox is available in the git history.
