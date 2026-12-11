# MusicBox Architecture & Key Decisions

## Overview

MusicBox is a local-first, full-stack audio downloader and offline player:

```text
React + Vite + Zustand (Frontend / Capacitor Android)
        │  REST + WebSockets (/ws)
        ▼
FastAPI + Uvicorn (Backend)
  ├── yt-dlp        -> Audio & thumbnail extraction
  ├── FFmpeg        -> Mandatory MP3 transcoding (128/192/320 kbps)
  ├── Pillow/Mutagen-> 1:1 cover crop & ID3v2 APIC tagging
  ├── SQLite        -> Track & playlist metadata (YouTube ID deduplication)
  └── AIMP/VLC Sync -> Extended M3U (.m3u8) export
```

## Key Design Decisions

- **SQLite with YouTube Video ID deduplication**: Tracks are keyed by their YouTube Video ID so songs shared across multiple playlists are downloaded and stored only once on disk.
- **Mandatory FFmpeg on startup**: The backend verifies `ffmpeg` availability at boot to guarantee consistent MP3 output (`libmp3lame`) and embedded cover art across platforms.
- **WebSockets for download progress**: Long-running `yt-dlp` + `ffmpeg` jobs stream live speed, percentage, ETA, and stage updates to the UI without polling.
- **FastAPI OpenAPI (`/docs`)**: API endpoints and schemas are documented directly by FastAPI at `http://localhost:8000/docs` rather than duplicated in static markdown.
