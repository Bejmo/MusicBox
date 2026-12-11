import os
from typing import Optional
from fastapi import APIRouter, HTTPException, Query, Header, Response, status
from fastapi.responses import FileResponse, StreamingResponse
from app.db import (
    get_all_tracks, get_track_by_id, delete_track, update_track, is_track_referenced_elsewhere
)
from app.models import TrackResponse, TrackUpdate
from app.metadata import embed_metadata
from app.aimp_sync import sync_all_playlists_to_aimp
from app.config import AUDIO_DIR

router = APIRouter(prefix="/api/tracks", tags=["tracks"])

@router.get("", response_model=list[TrackResponse])
def list_tracks(q: Optional[str] = Query(None, description="Search filter for title, artist, or album")):
    return get_all_tracks(query=q)

@router.get("/{track_id}", response_model=TrackResponse)
def get_track(track_id: str):
    track = get_track_by_id(track_id)
    if not track:
        raise HTTPException(status_code=404, detail="Track not found")
    return track

@router.get("/{track_id}/cover")
def get_track_cover(track_id: str):
    track = get_track_by_id(track_id)
    if not track or not track.get("thumbnail_path"):
        raise HTTPException(status_code=404, detail="Cover artwork not found")
    
    path = track["thumbnail_path"]
    if not os.path.exists(path):
        raise HTTPException(status_code=404, detail="Cover artwork file missing on disk")
        
    mime = "image/jpeg"
    if path.endswith(".png"):
        mime = "image/png"
    elif path.endswith(".webp"):
        mime = "image/webp"

    return FileResponse(path, media_type=mime)

@router.get("/{track_id}/stream")
def stream_track(track_id: str, range_header: Optional[str] = Header(None, alias="Range")):
    """
    Stream track MP3 file with HTTP 206 Partial Content Range support for seeking in HTML5 audio player.
    """
    track = get_track_by_id(track_id)
    if not track:
        raise HTTPException(status_code=404, detail="Track not found")

    file_path = track["file_path"]
    if not os.path.exists(file_path):
        raise HTTPException(status_code=404, detail="Audio file missing on disk")

    file_size = os.path.getsize(file_path)

    if range_header:
        # Range header format: "bytes=start-end"
        try:
            bytes_str = range_header.replace("bytes=", "").split("-")
            start = int(bytes_str[0]) if bytes_str[0] else 0
            end = int(bytes_str[1]) if len(bytes_str) > 1 and bytes_str[1] else file_size - 1
        except ValueError:
            start = 0
            end = file_size - 1

        if start >= file_size:
            raise HTTPException(status_code=416, detail="Requested range not satisfiable")

        end = min(end, file_size - 1)
        chunk_size = (end - start) + 1

        def iter_file():
            with open(file_path, "rb") as f:
                f.seek(start)
                bytes_left = chunk_size
                while bytes_left > 0:
                    read_bytes = min(bytes_left, 64 * 1024)
                    data = f.read(read_bytes)
                    if not data:
                        break
                    bytes_left -= len(data)
                    yield data

        headers = {
            "Content-Range": f"bytes {start}-{end}/{file_size}",
            "Accept-Ranges": "bytes",
            "Content-Length": str(chunk_size),
            "Content-Type": "audio/mpeg",
        }
        return StreamingResponse(iter_file(), status_code=206, headers=headers)
    else:
        return FileResponse(file_path, media_type="audio/mpeg", filename=f"{track['title']}.mp3")

@router.get("/{track_id}/download")
def download_track(track_id: str):
    """Return the complete stored audio file for syncing it to a device."""
    track = get_track_by_id(track_id)
    file_path = track["file_path"] if track else AUDIO_DIR / f"{track_id}.mp3"
    if not os.path.exists(file_path):
        detail = "Audio file missing on disk" if track else "Track not found"
        raise HTTPException(status_code=404, detail=detail)
    filename = f"{track['title']}.mp3" if track else f"{track_id}.mp3"
    return FileResponse(file_path, media_type="audio/mpeg", filename=filename)

@router.patch("/{track_id}", response_model=TrackResponse)
def modify_track_metadata(track_id: str, updates: TrackUpdate):
    track = get_track_by_id(track_id)
    if not track:
        raise HTTPException(status_code=404, detail="Track not found")

    update_dict = updates.dict(exclude_unset=True)
    if not update_dict:
        return track

    updated_track = update_track(track_id, update_dict)
    
    # Re-embed tags into MP3
    if os.path.exists(track["file_path"]):
        embed_metadata(
            mp3_path=track["file_path"],
            title=updated_track["title"],
            artist=updated_track["artist"],
            album=updated_track.get("album"),
            year=updated_track.get("year"),
            cover_path=updated_track.get("thumbnail_path")
        )

    sync_all_playlists_to_aimp()
    return updated_track

@router.delete("/{track_id}")
def remove_track(track_id: str):
    track = get_track_by_id(track_id)
    if not track:
        raise HTTPException(status_code=404, detail="Track not found")

    # Delete record from database
    deleted = delete_track(track_id)

    # Check if files should be deleted from disk (only if not referenced elsewhere)
    if deleted and not is_track_referenced_elsewhere(track_id):
        if os.path.exists(track["file_path"]):
            try:
                os.remove(track["file_path"])
            except Exception as e:
                print(f"Failed to remove audio file: {e}")
        if track.get("thumbnail_path") and os.path.exists(track["thumbnail_path"]):
            try:
                os.remove(track["thumbnail_path"])
            except Exception as e:
                print(f"Failed to remove cover image: {e}")

    sync_all_playlists_to_aimp()
    return {"message": "Track deleted successfully"}
