import re
import os
import urllib.parse
from pathlib import Path
from typing import Optional, List
import urllib.request
import json

from app.config import AIMP_PLAYLISTS_DIR, BASE_DIR, get_aimp_config
from app.db import get_playlist, get_playlist_tracks, get_all_playlists

def sanitize_filename(name: str) -> str:
    """Sanitize string to be safe for filenames across OS."""
    cleaned = re.sub(r'[\\/*?:"<>|]', "", name).strip()
    return cleaned if cleaned else "playlist"

def get_sync_dir() -> Path:
    cfg = get_aimp_config()
    custom_dir = cfg.get("custom_aimp_dir", "").strip()
    if custom_dir:
        p = Path(custom_dir)
        try:
            p.mkdir(parents=True, exist_ok=True)
            return p
        except Exception as e:
            print(f"[AIMP Sync] Error creating custom dir {custom_dir}: {e}. Falling back to default.")
    return AIMP_PLAYLISTS_DIR

def export_playlist_to_aimp(playlist_id: str) -> Optional[Path]:
    """Generates/updates the .m3u8 file for a specific playlist in the sync directory."""
    cfg = get_aimp_config()
    if not cfg.get("aimp_sync_enabled", True):
        return None

    playlist = get_playlist(playlist_id)
    if not playlist:
        return None

    sync_dir = get_sync_dir()
    tracks = get_playlist_tracks(playlist_id)
    
    sanitized_name = sanitize_filename(playlist["name"])
    m3u8_file = sync_dir / f"{sanitized_name}.m3u8"
    
    use_local_paths = cfg.get("use_local_paths", True)

    m3u8_lines = ["#EXTM3U\n"]
    for track in tracks:
        duration = track.get("duration") or 0
        artist = track.get("artist") or "Unknown Artist"
        title = track.get("title") or "Unknown Title"
        file_path_str = track.get("file_path", "")

        m3u8_lines.append(f"#EXTINF:{duration},{artist} - {title}\n")
        
        if use_local_paths and file_path_str:
            abs_path = Path(file_path_str)
            if not abs_path.is_absolute():
                abs_path = (BASE_DIR / file_path_str).resolve()
            m3u8_lines.append(f"{abs_path}\n")
        else:
            # Fallback to backend stream endpoint if no local file path
            m3u8_lines.append(f"http://localhost:8000/api/tracks/{track['id']}/stream\n")

    content = "".join(m3u8_lines)

    try:
        with open(m3u8_file, "w", encoding="utf-8") as f:
            f.write(content)
        print(f"[AIMP Sync] Successfully updated AIMP playlist file: {m3u8_file}")
        
        # Fire-and-forget notify AIMP WebControl API if enabled
        notify_aimp_webcontrol(cfg.get("aimp_webcontrol_port", 38375))
        
        return m3u8_file
    except Exception as e:
        print(f"[AIMP Sync] Error writing playlist file {m3u8_file}: {e}")
        return None

def remove_aimp_playlist(playlist_id: str, playlist_name: str) -> None:
    """Removes the .m3u8 file for a deleted playlist."""
    cfg = get_aimp_config()
    if not cfg.get("aimp_sync_enabled", True):
        return

    sync_dir = get_sync_dir()
    sanitized_name = sanitize_filename(playlist_name)
    m3u8_file = sync_dir / f"{sanitized_name}.m3u8"

    if m3u8_file.exists():
        try:
            m3u8_file.unlink()
            print(f"[AIMP Sync] Removed deleted playlist file: {m3u8_file}")
        except Exception as e:
            print(f"[AIMP Sync] Error deleting playlist file {m3u8_file}: {e}")

def sync_all_playlists_to_aimp() -> List[Path]:
    """Syncs all playlists from DB to AIMP sync folder and cleans up orphaned files."""
    cfg = get_aimp_config()
    if not cfg.get("aimp_sync_enabled", True):
        return []

    playlists = get_all_playlists()
    sync_dir = get_sync_dir()
    
    valid_filenames = set()
    synced_paths = []

    for pl in playlists:
        filepath = export_playlist_to_aimp(pl["id"])
        if filepath:
            valid_filenames.add(filepath.name.lower())
            synced_paths.append(filepath)

    # Clean up old/orphaned .m3u8 files in sync_dir that no longer exist in DB
    try:
        for item in sync_dir.glob("*.m3u8"):
            if item.name.lower() not in valid_filenames:
                try:
                    item.unlink()
                    print(f"[AIMP Sync] Cleaned up orphaned playlist file: {item.name}")
                except Exception as e:
                    print(f"[AIMP Sync] Error deleting orphaned file {item.name}: {e}")
    except Exception as e:
        print(f"[AIMP Sync] Error scanning for orphaned playlists: {e}")

    return synced_paths

def notify_aimp_webcontrol(port: int = 38375) -> None:
    """Sends a notification to AIMP's WebControl API (if active) to reload playlists."""
    url = f"http://localhost:{port}/api/v1/reload"
    try:
        req = urllib.request.Request(url, method="POST")
        with urllib.request.urlopen(req, timeout=0.5) as response:
            pass
    except Exception:
        # AIMP WebControl might not be running or plugin disabled, which is expected
        pass
