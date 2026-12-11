import os
import re
import requests
from mutagen.mp3 import MP3
from mutagen.id3 import ID3, USLT, error

try:
    from global_variables import CONFIG
except ImportError:
    CONFIG = {"save_lrc_file": False}

LRCLIB_BASE_URL = "https://lrclib.net/api"
REQUEST_HEADERS = {"User-Agent": "MusicBox/1.0"}
REQUEST_TIMEOUT = 8

_NOISE_PATTERN = re.compile(
    r"\s*[\(\[]"
    r"(?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|"
    r"lyrics?|lyric\s*video|audio|hd|4k|mv|remastered(?:\s*\d{4})?|"
    r"(?:feat|ft)\.?\s+[^\)\]]*)"
    r"[\)\]]",
    re.IGNORECASE,
)
_LRC_TIMESTAMP_PATTERN = re.compile(r"\[\d{2}:\d{2}(?:\.\d{2,3})?\]\s*")


def _clean_title(title: str) -> str:
    """Remove common YouTube noise tags from a track title."""
    return _NOISE_PATTERN.sub("", title).strip()


def _extract_track_query(info: dict) -> tuple[str, str, int | None]:
    """Extract cleaned (artist, title, duration) from yt-dlp info dict."""
    raw_title = (info.get("track") or info.get("title") or "").strip()
    raw_artist = (info.get("artist") or info.get("creator") or "").strip()

    if not raw_artist and " - " in raw_title:
        raw_artist, raw_title = raw_title.split(" - ", 1)
    elif not raw_artist:
        uploader = (info.get("uploader") or "").strip()
        raw_artist = re.sub(r"\s*-\s*Topic$", "", uploader, flags=re.IGNORECASE)

    artist = raw_artist.strip()
    title = _clean_title(raw_title)
    duration = info.get("duration")
    return artist, title, int(duration) if isinstance(duration, (int, float)) else None


def _pick_best_match(results: list[dict], duration: int | None) -> dict | None:
    """Pick the best LRCLIB search result that contains lyrics."""
    with_lyrics = [r for r in results if r.get("syncedLyrics") or r.get("plainLyrics")]
    if not with_lyrics:
        return None
    if duration is not None:
        close = [
            r for r in with_lyrics
            if isinstance(r.get("duration"), (int, float)) and abs(r["duration"] - duration) <= 5
        ]
        if close:
            return close[0]
    return with_lyrics[0]


def _artist_candidates(artist: str) -> list[str]:
    """Return full artist and, if comma-separated, primary artist fallback."""
    if not artist:
        return [""]
    primary = artist.split(",", 1)[0].strip()
    return [artist, primary] if primary and primary != artist else [artist]


def _query_lrclib(artist: str, title: str, duration: int | None) -> tuple[str | None, str | None]:
    """Query LRCLIB /get then /search for a single artist/title pair."""
    if artist:
        params: dict[str, str | int] = {"artist_name": artist, "track_name": title}
        if duration is not None:
            params["duration"] = duration
        try:
            resp = requests.get(
                f"{LRCLIB_BASE_URL}/get",
                params=params,
                headers=REQUEST_HEADERS,
                timeout=REQUEST_TIMEOUT,
            )
            if resp.status_code == 200:
                data = resp.json()
                plain = data.get("plainLyrics")
                synced = data.get("syncedLyrics")
                if plain or synced:
                    return plain, synced
        except requests.RequestException:
            pass

    query = f"{artist} {title}".strip()
    try:
        resp = requests.get(
            f"{LRCLIB_BASE_URL}/search",
            params={"q": query},
            headers=REQUEST_HEADERS,
            timeout=REQUEST_TIMEOUT,
        )
        if resp.status_code == 200:
            match = _pick_best_match(resp.json(), duration)
            if match:
                return match.get("plainLyrics"), match.get("syncedLyrics")
    except requests.RequestException:
        pass

    return None, None


def fetch_lyrics_lrclib(artist: str, title: str, duration: int | None = None) -> tuple[str | None, str | None]:
    """Fetch (plain_lyrics, synced_lyrics) from LRCLIB using /get then /search fallback."""
    if not title:
        return None, None

    for candidate_artist in _artist_candidates(artist):
        plain, synced = _query_lrclib(candidate_artist, title, duration)
        if plain or synced:
            return plain, synced

    return None, None


def embed_lyrics_mp3(mp3_path: str, plain_lyrics: str) -> None:
    """Embed unsynchronized lyrics (USLT) into an MP3 file."""
    audio = MP3(mp3_path, ID3=ID3)
    try:
        audio.add_tags()
    except error:
        pass

    audio.tags.delall("USLT")
    audio.tags.add(USLT(encoding=3, lang="und", desc="", text=plain_lyrics))
    audio.save()


def save_lrc_file(mp3_path: str, synced_lyrics: str) -> str:
    """Save synchronized lyrics as a .lrc sidecar file next to the MP3."""
    lrc_path = f"{os.path.splitext(mp3_path)[0]}.lrc"
    with open(lrc_path, "w", encoding="utf-8") as f:
        f.write(synced_lyrics)
    return lrc_path


def download_lyrics(info: dict, mp3_path: str, save_lrc: bool | None = None) -> bool:
    """Fetch lyrics from LRCLIB and save them to the MP3 (USLT) and optionally .lrc sidecar."""
    if save_lrc is None:
        save_lrc = bool(CONFIG.get("save_lrc_file", False))

    artist, title, duration = _extract_track_query(info)
    plain, synced = fetch_lyrics_lrclib(artist, title, duration)

    if not plain and not synced:
        return False

    uslt_text = plain or _LRC_TIMESTAMP_PATTERN.sub("", synced or "").strip()
    if uslt_text:
        try:
            embed_lyrics_mp3(mp3_path, uslt_text)
        except Exception as e:
            print(f"Error al incrustar la letra en {mp3_path}: {e}")

    if save_lrc and synced:
        try:
            save_lrc_file(mp3_path, synced)
        except Exception as e:
            print(f"Error al guardar el archivo .lrc para {mp3_path}: {e}")

    return True
