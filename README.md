# 🎵 MusicBox: YouTube Music Downloader & Offline Player

A full-stack web and mobile application for downloading YouTube tracks/playlists, deduplicating physical storage files, embedding high-res ID3 metadata, playing offline audio, and exporting playlists for **AIMP** and **VLC**.

---

## 🌟 Key Features

1. **Mandatory FFmpeg Audio Engine**:
   - Automatic environment verification on server startup.
   - Extracts highest quality audio streams (Opus/AAC/WebM) and encodes to **MP3** (`libmp3lame`) at **128**, **192**, or **320 kbps**.
   - Embeds high-resolution video thumbnails as album cover art (`ID3v2 APIC` 1:1 square crop).
2. **SQLite Zero-Duplicate Storage Engine**:
   - Deduplication by YouTube Video ID: songs in multiple playlists are downloaded and stored **only once**.
3. **Spotify-Style Dark Mode Interface**:
   - Built with **React 18 + Vite + TypeScript + Tailwind CSS**.
   - Global audio player bar with scrub slider, volume control, shuffle/repeat, and full-screen mode.
   - Mobile-ready layout with **Capacitor** (`@capacitor/filesystem` & `@capacitor-community/sqlite`).
4. **Real-time WebSockets Download Progress**:
   - Live download speed, percentage, ETA, and processing stage.
5. **AIMP & VLC Compatibility**:
   - One-click export of playlists in Extended M3U format (`.m3u8`).

---

## 📚 Technical Documentation

- 🏗️ [**Architecture & Key Decisions**](docs/architecture.md): System overview and design rationale.
- ⚡ **API Reference**: Available interactively at `http://localhost:8000/docs` when the backend is running.

---

## 🚀 Getting Started

### 📋 Prerequisites

1. **Python 3.11+** (or [`uv`](https://docs.astral.sh/uv/))
2. **Node.js 18+** ([nodejs.org](https://nodejs.org/))
3. **FFmpeg** (required for MP3 conversion and ID3 cover art):
   - **Windows (PowerShell)**: `winget install Gyan.FFmpeg` (or `choco install ffmpeg`)
   - **Linux (Ubuntu / Debian)**: `sudo apt update && sudo apt install -y ffmpeg`
   - **macOS (Homebrew)**: `brew install ffmpeg`

---

### Option 1: 1-Click Setup & Launch (Recommended)

- **Windows**: Double-click [`setup.bat`](setup.bat) or run `.\setup.bat`
- **Linux / macOS**:
  ```bash
  chmod +x setup.sh
  ./setup.sh
  ```

This script verifies `uv` (or Python) and FFmpeg, installs backend and frontend dependencies, and starts FastAPI on `http://localhost:8000` and Vite on `http://localhost:3000`.

---

### Option 2: Manual Setup

#### Run Backend & Frontend in Separate Terminals

**Terminal 1 — Backend (FastAPI on `http://localhost:8000`):**
```bash
uv --project backend run uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload --app-dir backend
```

**Terminal 2 — Frontend (Vite on `http://localhost:3000`):**
```bash
cd frontend
npm run dev
```

#### 1. Start FastAPI Backend

```bash
# From project root
uv --project backend run uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload --app-dir backend

# Or from backend/
cd backend
uv run uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```
> Backend: `http://localhost:8000` | Swagger UI: `http://localhost:8000/docs`

#### 2. Start React + Vite Frontend
```bash
cd frontend
npm install   # first time only
npm run dev
```
> Frontend: `http://localhost:3000` (or `http://localhost:5173`)

---

### Option 3: Docker (Backend)

```bash
cd backend
docker build -t musicbox-backend .
docker run -d -p 8000:8000 -v musicbox-storage:/app/storage --name musicbox-backend musicbox-backend
```

---

### Option 4: Build Android APK

- **Windows**: `.\build_apk.bat`
- **Linux / macOS**: `chmod +x build_apk.sh && ./build_apk.sh`

Builds the web bundle with Vite, syncs assets with Capacitor, compiles the Android project with Gradle, and outputs `musicbox.apk` at the project root.

---

## 📂 Directory Structure

```text
MusicBox_web/
├── docs/
│   └── architecture.md          # System overview & key decisions
├── backend/
│   ├── app/
│   │   ├── main.py              # FFmpeg check & FastAPI entrypoint
│   │   ├── config.py            # Storage paths & settings
│   │   ├── db.py                # SQLite schema & CRUD
│   │   ├── downloader.py        # yt-dlp extraction & FFmpeg transcoding
│   │   ├── metadata.py          # Cover art & ID3 tagging
│   │   ├── aimp_sync.py         # .m3u8 playlist exporter for AIMP/VLC
│   │   └── routes/              # Download, track, and playlist endpoints
│   ├── pyproject.toml           # uv / Python project configuration
│   ├── uv.lock
│   └── Dockerfile
├── frontend/                    # React + Vite + Tailwind + Capacitor
├── setup.bat / setup.sh
└── build_apk.bat / build_apk.sh
```
