import os
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
STORAGE_DIR = BASE_DIR / "storage"
AUDIO_DIR = STORAGE_DIR / "audio"
COVERS_DIR = STORAGE_DIR / "covers"
DB_PATH = STORAGE_DIR / "musicbox.db"

TEMP_DIR = STORAGE_DIR / "temp"
AIMP_PLAYLISTS_DIR = STORAGE_DIR / "aimp_playlists"

# Ensure storage directories exist
AUDIO_DIR.mkdir(parents=True, exist_ok=True)
COVERS_DIR.mkdir(parents=True, exist_ok=True)
TEMP_DIR.mkdir(parents=True, exist_ok=True)
AIMP_PLAYLISTS_DIR.mkdir(parents=True, exist_ok=True)

CONFIG_FILE = STORAGE_DIR / "settings.json"

def get_aimp_config():
    import json
    default_config = {
        "aimp_sync_enabled": True,
        "custom_aimp_dir": "",
        "use_local_paths": True,
        "aimp_webcontrol_port": 38375
    }
    if CONFIG_FILE.exists():
        try:
            with open(CONFIG_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
                default_config.update(data)
        except Exception:
            pass
    return default_config

def save_aimp_config(new_config: dict):
    import json
    cfg = get_aimp_config()
    cfg.update(new_config)
    with open(CONFIG_FILE, "w", encoding="utf-8") as f:
        json.dump(cfg, f, indent=2)
    return cfg

