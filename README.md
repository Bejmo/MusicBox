# MusicBox: YouTube Music Downloader & Offline Player

A modern full-stack web and mobile application built for downloading YouTube tracks/playlists, deduplicating physical storage files, embedding high-res ID3 metadata, playing offline audio, and exporting playlists for **AIMP** and **VLC**.

---

## 🌟 Key Features

1. **Mandatory FFmpeg Audio Engine**:
   - Automatic environment verification on server startup.
   - Extracts highest quality audio streams (Opus/AAC/WebM) and encodes to **MP3** (`libmp3lame`).
   - Bitrate options: **128 kbps**, **192 kbps**, and **320 kbps**.
   - Direct embedding of high-resolution video thumbnail as album cover art (`ID3v2 APIC` tag).

2. **SQLite Zero-Duplicate Storage Engine**:
   - Smart deduplication by YouTube Video ID.
   - Songs included in multiple playlists are downloaded and stored **only once** on physical storage.

3. **Spotify-Style Dark Mode Interface**:
   - Built with **React 18 + Vite + TypeScript + Tailwind CSS**.
   - Global audio player bar with scrub slider, volume control, shuffle/repeat, and full-screen glassmorphic expanded mode.
   - Mobile-ready layout with **Capacitor** integration (`@capacitor/filesystem` & `@capacitor-community/sqlite`).

4. **Real-time WebSockets Download Progress**:
   - Stream download speed, percentage, ETA, and processing stage live to the user interface.

5. **AIMP & VLC Compatibility**:
   - One-click export of custom playlists in Extended M3U format (`.m3u8`).

---

## 🚀 Quick Start Guide

### Prerequisites
- **Python 3.11+**
- **Node.js 18+**
- **FFmpeg**:
  - **Windows**: `winget install Gyan.FFmpeg` or `choco install ffmpeg`
  - **Linux**: `sudo apt update && sudo apt install -y ffmpeg`
  - **macOS**: `brew install ffmpeg`

### Automated Launch
- **Windows**: Double-click or run `setup.bat` in Command Prompt / PowerShell.
- **Linux / macOS**: Run `chmod +x setup.sh && ./setup.sh` in terminal.

---

## 🐳 Docker Deployment

To build and run the backend using Docker (with FFmpeg pre-installed):

```bash
cd backend
docker build -t musicbox-backend .
docker run -d -p 8000:8000 -v musicbox-storage:/app/storage --name musicbox-backend musicbox-backend
```

---

## 📂 Project Architecture

```
TestMusicBox/
├── backend/
│   ├── app/
│   │   ├── main.py          # FastAPI startup & FFmpeg verification
│   │   ├── config.py        # Storage directory paths
│   │   ├── db.py            # SQLite schema & deduplication logic
│   │   ├── downloader.py    # yt-dlp & FFmpeg audio extraction
│   │   ├── metadata.py      # Mutagen ID3 tag & cover art embedder
│   │   └── routes/          # REST & WebSocket routers
│   ├── requirements.txt
│   └── Dockerfile
├── frontend/
│   ├── src/
│   │   ├── components/      # Navbar, Sidebar, Player, TrackList, DownloadModal, PlaylistView
│   │   ├── store/           # Zustand player & download stores
│   │   ├── services/        # Axios API client & WebSockets
│   │   └── App.tsx
│   ├── capacitor.config.ts  # Mobile Android compilation config
│   └── package.json
├── setup.bat                # Windows 1-click startup
└── setup.sh                 # Linux/macOS 1-click startup
```
