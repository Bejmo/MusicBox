import os
import time
import asyncio
import urllib.request
from typing import Callable, Optional, Dict, Any, List
import yt_dlp

from app.config import TEMP_DIR, AUDIO_DIR
from app.db import get_track_by_id, add_track_to_playlist
from app.metadata import embed_metadata

# Global in-memory registry for active temporary downloads before client retrieval
# Structure: { task_id: { "mp3_path": str, "cover_path": Optional[str], "created_at": float, "metadata": dict } }
TEMP_DOWNLOAD_STORE: Dict[str, Dict[str, Any]] = {}

def get_temp_download(task_id: str) -> Optional[Dict[str, Any]]:
    """Retrieve temporary download data by task_id."""
    return TEMP_DOWNLOAD_STORE.get(task_id)

def cleanup_temp_download(task_id: str):
    """Clean up and delete temporary MP3 and thumbnail files for a completed task."""
    data = TEMP_DOWNLOAD_STORE.pop(task_id, None)
    if data:
        for key in ["mp3_path", "cover_path"]:
            path = data.get(key)
            if path and os.path.exists(path):
                try:
                    os.remove(path)
                    print(f"Cleaned up temp file: {path}")
                except Exception as e:
                    print(f"Failed to remove temp file {path}: {e}")

def cleanup_stale_temp_files(max_age_seconds: int = 900):
    """Remove temporary files in TEMP_DIR and TEMP_DOWNLOAD_STORE older than 15 minutes."""
    now = time.time()
    expired_tasks = [
        tid for tid, data in TEMP_DOWNLOAD_STORE.items()
        if now - data.get("created_at", 0) > max_age_seconds
    ]
    for tid in expired_tasks:
        cleanup_temp_download(tid)

    # Also clean unindexed old files in TEMP_DIR
    try:
        for fname in os.listdir(TEMP_DIR):
            fpath = os.path.join(TEMP_DIR, fname)
            if os.path.isfile(fpath):
                if now - os.path.getmtime(fpath) > max_age_seconds:
                    try:
                        os.remove(fpath)
                    except Exception:
                        pass
    except Exception as e:
        print(f"Error during stale file cleanup: {e}")

def clean_title_artist_album(info: dict) -> tuple[str, str, str]:
    """Extract clean title, artist, and album from yt-dlp metadata."""
    title = info.get("title") or "Unknown Title"
    artist = info.get("artist") or info.get("uploader") or info.get("channel") or "Unknown Artist"
    
    if " - " in title and artist == "Unknown Artist":
        parts = title.split(" - ", 1)
        artist = parts[0].strip()
        title = parts[1].strip()
        
    album = (
        info.get("album") or
        info.get("meta_album") or
        (info.get("playlist_title") if info.get("playlist_title") and not info.get("playlist_title").startswith("http") else None) or
        (info.get("playlist") if info.get("playlist") and not info.get("playlist").startswith("http") else None) or
        "Single"
    )

    if album and isinstance(album, str):
        import re
        album = re.sub(r'^(Album|Álbum)\s*-\s*', '', album, flags=re.IGNORECASE).strip()

    return title, artist, album

def crop_image_to_square(image_path: str) -> None:
    """Crop a fixed centered square (75% of the shorter image dimension)."""
    if not image_path or not os.path.exists(image_path):
        return
    try:
        from PIL import Image
        with Image.open(image_path) as img:
            if img.mode != "RGB":
                img = img.convert("RGB")

            width, height = img.size
            square_size = int(min(width, height) * 0.75)
            left = (width - square_size) // 2
            top = (height - square_size) // 2
            img = img.crop((left, top, left + square_size, top + square_size))

            img.save(image_path, "JPEG", quality=95)
            print(f"[Cover Crop] Successfully cropped thumbnail {image_path} to square ({img.size[0]}x{img.size[1]}).")
    except Exception as e:
        print(f"[Cover Crop] Error cropping thumbnail image {image_path}: {e}")

def download_thumbnail(thumbnail_url: str, video_id: str, task_id: str) -> Optional[str]:
    """Download thumbnail image (preferring maxresdefault) to temporary buffer directory and crop to 1:1 square."""
    if not thumbnail_url and not video_id:
        return None
    try:
        cover_path = os.path.join(TEMP_DIR, f"{video_id}_{task_id}.jpg")
        maxres_url = f"https://img.youtube.com/vi/{video_id}/maxresdefault.jpg"
        try:
            urllib.request.urlretrieve(maxres_url, cover_path)
        except Exception:
            if not thumbnail_url:
                return None
            urllib.request.urlretrieve(thumbnail_url, cover_path)
        crop_image_to_square(cover_path)
        return cover_path
    except Exception as e:
        print(f"Failed to download thumbnail for {video_id}: {e}")
        return None

def process_single_video(
    info: dict,
    bitrate: int = 128,
    playlist_id: Optional[str] = None,
    progress_callback: Optional[Callable[[Dict[str, Any]], None]] = None,
    task_id: str = "default"
) -> Dict[str, Any]:
    """
    Process single video download into temporary storage buffer without server DB insertion.
    """
    video_id = info.get("id")
    if not video_id:
        raise ValueError("Invalid video metadata (missing video ID)")

    title, artist, album = clean_title_artist_album(info)

    mp3_filename = f"{video_id}_{task_id}.mp3"
    target_mp3_path = os.path.join(TEMP_DIR, mp3_filename)
    
    raw_release_year = info.get("release_year")
    raw_release_date = str(info.get("release_date") or "")
    raw_upload_date = str(info.get("upload_date") or "")
    raw_date = str(info.get("date") or "")

    if raw_release_year:
        year = str(raw_release_year)
    elif raw_release_date and len(raw_release_date) >= 4:
        year = raw_release_date[:4]
    elif raw_upload_date and len(raw_upload_date) >= 4:
        year = raw_upload_date[:4]
    elif raw_date and len(raw_date) >= 4:
        year = raw_date[:4]
    else:
        year = None

    duration = int(info.get("duration") or 0)
    thumbnail_url = info.get("thumbnail")

    def yt_progress_hook(d):
        if progress_callback:
            status = d.get("status")
            if status == "downloading":
                total_bytes = d.get("total_bytes") or d.get("total_bytes_estimate") or 1
                downloaded_bytes = d.get("downloaded_bytes") or 0
                pct = round((downloaded_bytes / total_bytes) * 100, 1)
                speed_bytes = d.get("speed")
                speed_str = f"{round(speed_bytes / 1024 / 1024, 2)} MB/s" if speed_bytes else "N/A"
                eta = d.get("eta")
                eta_str = f"{eta}s" if eta else "N/A"

                progress_callback({
                    "task_id": task_id,
                    "video_id": video_id,
                    "title": title,
                    "artist": artist,
                    "album": album,
                    "year": year,
                    "duration": duration,
                    "status": "downloading",
                    "progress": min(pct, 99.0),
                    "speed": speed_str,
                    "eta": eta_str
                })
            elif status == "finished":
                progress_callback({
                    "task_id": task_id,
                    "video_id": video_id,
                    "title": title,
                    "artist": artist,
                    "album": album,
                    "year": year,
                    "duration": duration,
                    "status": "converting",
                    "progress": 99.0,
                    "speed": "FFmpeg processing",
                    "eta": "Converting..."
                })

    ydl_opts = {
        'format': 'bestaudio/best',
        'postprocessors': [{
            'key': 'FFmpegExtractAudio',
            'preferredcodec': 'mp3',
            'preferredquality': str(bitrate),
        }],
        'outtmpl': os.path.join(TEMP_DIR, f"{video_id}_{task_id}.%(ext)s"),
        'progress_hooks': [yt_progress_hook],
        'quiet': True,
        'no_warnings': True,
        'writethumbnail': False,
    }

    if progress_callback:
        progress_callback({
            "task_id": task_id,
            "video_id": video_id,
            "title": title,
            "artist": artist,
            "album": album,
            "duration": duration,
            "status": "extracting",
            "progress": 0.0,
            "speed": "Initializing",
            "eta": "N/A"
        })

    try:
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            ydl.download([f"https://www.youtube.com/watch?v={video_id}"])
    except Exception as download_err:
        print(f"Error downloading video '{title}' ({video_id}): {download_err}")
        if progress_callback:
            progress_callback({
                "task_id": task_id,
                "video_id": video_id,
                "title": title,
                "status": "warning",
                "progress": 100.0,
                "speed": "Unavailable",
                "eta": "Skipped",
                "message": f"Video unavailable: '{title}'. Skipping..."
            })
        return None

    cover_path = download_thumbnail(thumbnail_url, video_id, task_id)

    if progress_callback:
        progress_callback({
            "task_id": task_id,
            "video_id": video_id,
            "title": title,
            "artist": artist,
            "album": album,
            "year": year,
            "duration": duration,
            "status": "tagging",
            "progress": 99.5,
            "speed": "ID3 Tagging",
            "eta": "Saving metadata..."
        })

    embed_metadata(
        mp3_path=target_mp3_path,
        title=title,
        artist=artist,
        album=album,
        year=year,
        cover_path=cover_path
    )

    track_record = {
        "id": video_id,
        "title": title,
        "artist": artist,
        "album": album,
        "year": year,
        "duration": duration,
        "file_path": target_mp3_path,
        "thumbnail_path": cover_path,
        "bitrate": bitrate,
        "task_id": task_id
    }

    # Insert track into SQLite DB and link to playlist if provided
    try:
        from app.db import insert_track, add_track_to_playlist
        from app.aimp_sync import export_playlist_to_aimp
        insert_track(track_record)
        if playlist_id:
            add_track_to_playlist(playlist_id, video_id)
            export_playlist_to_aimp(playlist_id)
    except Exception as db_err:
        print(f"[Downloader] DB insertion warning: {db_err}")

    # Register temporary download for streaming endpoint
    TEMP_DOWNLOAD_STORE[task_id] = {
        "mp3_path": target_mp3_path,
        "cover_path": cover_path,
        "created_at": time.time(),
        "metadata": track_record
    }

    if progress_callback:
        progress_callback({
            "task_id": task_id,
            "video_id": video_id,
            "title": title,
            "artist": artist,
            "album": album,
            "year": year,
            "duration": duration,
            "playlist_id": playlist_id,
            "status": "completed",
            "progress": 100.0,
            "speed": "Finished",
            "eta": "0s"
        })

    return track_record

def extract_and_download_url(
    url: str,
    bitrate: int = 128,
    playlist_id: Optional[str] = None,
    progress_callback: Optional[Callable[[Dict[str, Any]], None]] = None,
    task_id: str = "default",
    downloaded_track_ids: Optional[List[str]] = None
) -> List[Dict[str, Any]]:
    """
    Extract info from YouTube URL and process download into temporary storage buffer.
    """
    cleanup_stale_temp_files()

    ydl_opts = {
        'extract_flat': True,
        'quiet': True,
        'no_warnings': True,
        'ignoreerrors': True,
    }

    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        meta = ydl.extract_info(url, download=False)

    if not meta:
        try:
            with yt_dlp.YoutubeDL({'extract_flat': True, 'quiet': True, 'no_warnings': True, 'ignoreerrors': False}) as ydl_strict:
                ydl_strict.extract_info(url, download=False)
        except Exception as e:
            err_msg = str(e).lower()
            if "private" in err_msg:
                raise ValueError("La playlist o el vídeo es privado. Cambia su visibilidad a 'Pública' u 'Oculta' (Unlisted) en YouTube para poder descargarlo.")
            if "unavailable" in err_msg or "does not exist" in err_msg or "not available" in err_msg:
                raise ValueError("La playlist o el vídeo no está disponible o no existe en YouTube.")
            raise ValueError(f"No se pudo extraer la información de la URL: {e}")
        raise ValueError("No se pudo extraer la información de la URL. Asegúrate de que sea pública u oculta (Unlisted).")

    tracks_processed = []

    if "entries" in meta:
        entries = list(meta["entries"])
        total_items = len(entries)
        playlist_name = meta.get("title") or meta.get("playlist_title") or "YouTube Playlist"
        if isinstance(playlist_name, str):
            import re
            playlist_name = re.sub(r'^(Album|Álbum)\s*-\s*', '', playlist_name, flags=re.IGNORECASE).strip()

        for idx, entry in enumerate(entries):
            item_task_id = f"{task_id}_item_{idx+1}"
            if not entry:
                continue
            v_id = entry.get("id")
            v_title = entry.get("title") or (f"Vídeo {v_id}" if v_id else f"Vídeo #{idx+1}")

            if not v_id:
                if progress_callback:
                    progress_callback({
                        "task_id": item_task_id,
                        "video_id": f"unavail_{idx}",
                        "title": v_title,
                        "status": "warning",
                        "progress": 100.0,
                        "speed": "No disponible",
                        "eta": "Saltado",
                        "message": f"Vídeo no disponible: '{v_title}'. Omitiendo..."
                    })
                continue

            v_url = f"https://www.youtube.com/watch?v={v_id}"

            # Skip if already downloaded on the server
            existing_track = get_track_by_id(v_id)
            if v_id in (downloaded_track_ids or []):
                if progress_callback:
                    progress_callback({"task_id": item_task_id, "video_id": v_id, "title": v_title, "status": "already_downloaded", "progress": 100.0, "speed": "Omitido", "eta": "Ya descargado", "message": f"Ya está en el móvil: '{v_title}'"})
                continue
            if existing_track or (AUDIO_DIR / f"{v_id}.mp3").exists():
                if playlist_id and existing_track:
                    try:
                        add_track_to_playlist(playlist_id, v_id)
                    except Exception:
                        pass
                if progress_callback:
                    progress_callback({
                        "task_id": item_task_id,
                        "video_id": v_id,
                        "title": existing_track["title"] if existing_track else v_title,
                        "status": "already_downloaded",
                        "progress": 100.0,
                        "speed": "Omitido",
                        "eta": "Ya descargado",
                        "message": f"Ya descargado: '{existing_track['title'] if existing_track else v_title}'",
                        "metadata": existing_track,
                    })
                continue
            
            try:
                with yt_dlp.YoutubeDL({'quiet': True, 'no_warnings': True, 'ignoreerrors': True}) as single_ydl:
                    v_meta = single_ydl.extract_info(v_url, download=False)

                if not v_meta:
                    raise ValueError(f"Vídeo no disponible o privado: '{v_title}'")

                if not v_meta.get("album") and playlist_name:
                    v_meta["playlist_title"] = playlist_name
                
                track = process_single_video(
                    info=v_meta,
                    bitrate=bitrate,
                    playlist_id=playlist_id,
                    progress_callback=progress_callback,
                    task_id=item_task_id
                )
                if track:
                    tracks_processed.append(track)
            except Exception as e:
                print(f"Omitiendo vídeo no disponible '{v_title}' ({v_id}): {e}")
                if progress_callback:
                    progress_callback({
                        "task_id": item_task_id,
                        "video_id": v_id,
                        "title": v_title,
                        "status": "warning",
                        "progress": 100.0,
                        "speed": "No disponible",
                        "eta": "Saltado",
                        "message": f"Vídeo no disponible: '{v_title}'. Omitiendo y continuando..."
                    })
                continue
    else:
        track = process_single_video(
            info=meta,
            bitrate=bitrate,
            playlist_id=playlist_id,
            progress_callback=progress_callback,
            task_id=task_id
        )
        if track:
            tracks_processed.append(track)

    return tracks_processed
