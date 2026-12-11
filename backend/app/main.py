import shutil
import sys
from contextlib import asynccontextmanager
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.db import init_db
from app.aimp_sync import sync_all_playlists_to_aimp
from app.routes import system, download, tracks, playlists

def verify_ffmpeg():
    """Verify system FFmpeg & FFprobe binary installation on server startup."""
    ffmpeg_bin = shutil.which("ffmpeg")
    ffprobe_bin = shutil.which("ffprobe")
    
    print("\n" + "=" * 60)
    print(" 🎬 FFMPEG ENVIRONMENT VERIFICATION")
    print("=" * 60)
    
    if ffmpeg_bin and ffprobe_bin:
        print(f" [SUCCESS] FFmpeg found:  {ffmpeg_bin}")
        print(f" [SUCCESS] FFprobe found: {ffprobe_bin}")
    else:
        print(" [WARNING] FFmpeg and/or FFprobe are MISSING from system PATH!")
        print(" Audio conversion and metadata embedding require FFmpeg.\n")
        print(" How to install FFmpeg on your operating system:")
        print("   - Windows (PowerShell):")
        print("       winget install Gyan.FFmpeg")
        print("       OR choco install ffmpeg\n")
        print("   - Linux (Ubuntu/Debian):")
        print("       sudo apt update && sudo apt install -y ffmpeg\n")
        print("   - macOS (Homebrew):")
        print("       brew install ffmpeg\n")
        print(" After installing, please restart the server or ensure FFmpeg is in system PATH.")
    print("=" * 60 + "\n")

@asynccontextmanager
async def lifespan(app: FastAPI):
    # Startup actions
    verify_ffmpeg()
    init_db()
    try:
        synced = sync_all_playlists_to_aimp()
        print(f" [SUCCESS] Initialized AIMP auto-sync: {len(synced)} playlist(s) synchronized.")
    except Exception as e:
        print(f" [WARNING] Error during initial AIMP sync: {e}")
    yield
    # Shutdown actions

app = FastAPI(
    title="YouTube Music Downloader & Offline Player API",
    description="High-performance backend for downloading, deduplicating, and streaming music.",
    version="1.0.0",
    lifespan=lifespan
)

# Open CORS configuration for local Wi-Fi / mobile access
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Include API Routers
app.include_router(system.router)
app.include_router(download.router)
app.include_router(tracks.router)
app.include_router(playlists.router)

@app.get("/")
def root():
    return {
        "status": "online",
        "app": "YouTube Music Downloader & Offline Player API",
        "version": "1.0.0",
        "docs": "/docs"
    }

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
