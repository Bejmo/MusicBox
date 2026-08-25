import shutil
from fastapi import APIRouter

router = APIRouter(prefix="/api/system", tags=["system"])

@router.get("/ffmpeg-status")
def check_ffmpeg_status():
    ffmpeg_path = shutil.which("ffmpeg")
    ffprobe_path = shutil.which("ffprobe")
    
    available = bool(ffmpeg_path and ffprobe_path)
    
    return {
        "ffmpeg_installed": available,
        "ffmpeg_path": ffmpeg_path,
        "ffprobe_path": ffprobe_path,
        "install_instructions": {
            "windows": "winget install Gyan.FFmpeg OR choco install ffmpeg",
            "linux": "sudo apt update && sudo apt install ffmpeg",
            "macos": "brew install ffmpeg"
        }
    }
