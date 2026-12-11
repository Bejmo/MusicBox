import os

CURRENT_PATH = os.path.dirname(__file__)
OUT_DIR = os.path.dirname(CURRENT_PATH)
PATH_AIMP = os.path.join(OUT_DIR, "AIMP")
PATHS = {
    'download_folder' : PATH_AIMP,
    'original_folder' : PATH_AIMP
}

SEPARATOR = '__'

CONFIG = {
    'save_lrc_file': False,
}

def normalize_youtube_url(url: str) -> str:
    """Convert YouTube Music URLs to standard YouTube URLs to avoid yt-dlp redirect warnings."""
    return url.replace("music.youtube.com", "www.youtube.com")