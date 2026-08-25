import os
import asyncio
import urllib.request
from typing import Callable, Optional, Dict, Any, List
import yt_dlp

from app.config import AUDIO_DIR, COVERS_DIR
from app.db import get_track_by_id, insert_track, add_track_to_playlist, create_playlist, get_all_playlists
from app.metadata import embed_metadata

def clean_title_artist_album(info: dict) -> tuple[str, str, str]:
    """Extract clean title, artist, and album from yt-dlp metadata."""
    title = info.get("title") or "Unknown Title"
    artist = info.get("artist") or info.get("uploader") or info.get("channel") or "Unknown Artist"
    
    # If title contains "Artist - Song", parse it out
    if " - " in title and artist == "Unknown Artist":
        parts = title.split(" - ", 1)
        artist = parts[0].strip()
        title = parts[1].strip()
        
    # Extract Album from YouTube Music metadata
    album = (
        info.get("album") or
        info.get("meta_album") or
        (info.get("playlist_title") if info.get("playlist_title") and not info.get("playlist_title").startswith("http") else None) or
        (info.get("playlist") if info.get("playlist") and not info.get("playlist").startswith("http") else None) or
        "Single"
    )

    return title, artist, album

def download_thumbnail(thumbnail_url: str, video_id: str) -> Optional[str]:
    """Download thumbnail image to local covers directory."""
    if not thumbnail_url:
        return None
    try:
        cover_path = os.path.join(COVERS_DIR, f"{video_id}.jpg")
        urllib.request.urlretrieve(thumbnail_url, cover_path)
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
    Process single video download with deduplication check and FFmpeg MP3 postprocessing.
    """
    video_id = info.get("id")
    if not video_id:
        raise ValueError("Invalid video metadata (missing video ID)")

    title, artist, album = clean_title_artist_album(info)

    # 1. Zero Duplicates Check: Is track already downloaded?
    existing_track = get_track_by_id(video_id)
    if existing_track:
        if progress_callback:
            progress_callback({
                "task_id": task_id,
                "video_id": video_id,
                "title": existing_track["title"],
                "status": "completed",
                "progress": 100.0,
                "speed": "Cached",
                "eta": "0s",
                "message": f"Track '{existing_track['title']}' already exists. Reusing local file."
            })
        
        # Link to playlist if requested
        if playlist_id:
            add_track_to_playlist(playlist_id, video_id)
            
        return existing_track

    # 2. Setup output paths
    mp3_filename = f"{video_id}.mp3"
    target_mp3_path = os.path.join(AUDIO_DIR, mp3_filename)
    
    upload_date = info.get("upload_date")
    year = upload_date[:4] if upload_date and len(upload_date) >= 4 else None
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
                    "status": "converting",
                    "progress": 99.0,
                    "speed": "FFmpeg processing",
                    "eta": "Converting..."
                })

    # 3. Configure yt-dlp options for FFmpeg audio extraction
    ydl_opts = {
        'format': 'bestaudio/best',
        'postprocessors': [{
            'key': 'FFmpegExtractAudio',
            'preferredcodec': 'mp3',
            'preferredquality': str(bitrate),
        }],
        'outtmpl': os.path.join(AUDIO_DIR, f"{video_id}.%(ext)s"),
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
            "status": "extracting",
            "progress": 0.0,
            "speed": "Initializing",
            "eta": "N/A"
        })

    # Execute yt-dlp download
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        ydl.download([f"https://www.youtube.com/watch?v={video_id}"])

    # 4. Download Thumbnail for album cover
    cover_path = download_thumbnail(thumbnail_url, video_id)

    # 5. Embed ID3 tags and thumbnail into MP3 via mutagen/ffmpeg logic
    if progress_callback:
        progress_callback({
            "task_id": task_id,
            "video_id": video_id,
            "title": title,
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

    # 6. Save to SQLite database
    track_record = {
        "id": video_id,
        "title": title,
        "artist": artist,
        "album": album,
        "year": year,
        "duration": duration,
        "file_path": target_mp3_path,
        "thumbnail_path": cover_path,
        "bitrate": bitrate
    }

    saved_track = insert_track(track_record)

    # 7. Add to playlist if provided
    if playlist_id:
        add_track_to_playlist(playlist_id, video_id)

    if progress_callback:
        progress_callback({
            "task_id": task_id,
            "video_id": video_id,
            "title": title,
            "status": "completed",
            "progress": 100.0,
            "speed": "Finished",
            "eta": "0s"
        })

    return saved_track


def extract_and_download_url(
    url: str,
    bitrate: int = 128,
    playlist_id: Optional[str] = None,
    progress_callback: Optional[Callable[[Dict[str, Any]], None]] = None,
    task_id: str = "default"
) -> List[Dict[str, Any]]:
    """
    Extract info from YouTube URL (single video or playlist) and process all items.
    Auto-creates a playlist if a playlist URL is provided and no target playlist_id was specified.
    """
    ydl_opts = {
        'extract_flat': True,
        'quiet': True,
        'no_warnings': True,
    }

    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        meta = ydl.extract_info(url, download=False)

    if not meta:
        raise ValueError("Could not extract metadata from URL.")

    tracks_processed = []

    # Check if playlist or single video
    if "entries" in meta:
        entries = list(meta["entries"])
        total_items = len(entries)
        
        # Auto-create Playlist if user did not explicitly pick a target playlist
        target_playlist_id = playlist_id
        if not target_playlist_id:
            playlist_name = meta.get("title") or meta.get("playlist_title") or "YouTube Playlist"
            # Check if playlist already exists
            existing_playlists = get_all_playlists()
            matched = next((p for p in existing_playlists if p["name"].lower() == playlist_name.lower()), None)
            if matched:
                target_playlist_id = matched["id"]
            else:
                created = create_playlist(playlist_name, "Auto-created from YouTube Playlist URL")
                target_playlist_id = created["id"]

        for idx, entry in enumerate(entries):
            v_id = entry.get("id")
            v_url = f"https://www.youtube.com/watch?v={v_id}"
            
            # Fetch full video meta
            with yt_dlp.YoutubeDL({'quiet': True, 'no_warnings': True}) as single_ydl:
                v_meta = single_ydl.extract_info(v_url, download=False)
                # Inject playlist title into v_meta if album is missing
                if not v_meta.get("album") and meta.get("title"):
                    v_meta["playlist_title"] = meta.get("title")
                
            track = process_single_video(
                info=v_meta,
                bitrate=bitrate,
                playlist_id=target_playlist_id,
                progress_callback=progress_callback,
                task_id=f"{task_id}_{idx+1}/{total_items}"
            )
            tracks_processed.append(track)
    else:
        # Single video
        track = process_single_video(
            info=meta,
            bitrate=bitrate,
            playlist_id=playlist_id,
            progress_callback=progress_callback,
            task_id=task_id
        )
        tracks_processed.append(track)

    return tracks_processed
