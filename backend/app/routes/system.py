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

@router.get("/aimp-config")
def read_aimp_config():
    from app.config import get_aimp_config
    from app.aimp_sync import get_sync_dir
    cfg = get_aimp_config()
    cfg["active_sync_dir"] = str(get_sync_dir().resolve())
    return cfg

@router.post("/aimp-config")
def update_aimp_config(payload: dict):
    from app.config import save_aimp_config
    from app.aimp_sync import sync_all_playlists_to_aimp, get_sync_dir
    updated = save_aimp_config(payload)
    sync_all_playlists_to_aimp()
    updated["active_sync_dir"] = str(get_sync_dir().resolve())
    return updated

@router.post("/aimp-sync/now")
def trigger_manual_aimp_sync():
    from app.aimp_sync import sync_all_playlists_to_aimp, get_sync_dir
    synced = sync_all_playlists_to_aimp()
    return {
        "message": f"Successfully synced {len(synced)} playlist(s) to AIMP",
        "synced_count": len(synced),
        "sync_dir": str(get_sync_dir().resolve())
    }

