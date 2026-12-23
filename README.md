# MusicBox

An Android music player that imports your audio files and downloads songs and playlists from YouTube for offline listening.

## Features

- Local library with search, sorting, grouping, multiple selection and metadata editing.
- Favorites, local playlists and synchronized YouTube playlists (public or unlisted, no sign-in).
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
- [docs/future_features.md](docs/future_features.md): ideas not built yet.

## License

GPL-3.0, see [COPYING](COPYING).

The previous React/FastAPI version of MusicBox is available in the git history.
