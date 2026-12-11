from fastapi import APIRouter, HTTPException, Response, Request
from typing import List
from app.db import (
    create_playlist, get_all_playlists, get_playlist, delete_playlist,
    add_track_to_playlist, remove_track_from_playlist, get_playlist_tracks,
    get_track_by_id
)
from app.models import PlaylistCreate, PlaylistResponse, AddTrackToPlaylistRequest, TrackResponse
from app.aimp_sync import export_playlist_to_aimp, remove_aimp_playlist

router = APIRouter(prefix="/api/playlists", tags=["playlists"])

@router.get("", response_model=List[PlaylistResponse])
def list_playlists():
    return get_all_playlists()

@router.post("", response_model=PlaylistResponse)
def new_playlist(payload: PlaylistCreate):
    res = create_playlist(payload.name, payload.description, payload.id)
    if res:
        export_playlist_to_aimp(res["id"])
    return res

@router.get("/{playlist_id}", response_model=PlaylistResponse)
def read_playlist(playlist_id: str):
    pl = get_playlist(playlist_id)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    return pl

@router.delete("/{playlist_id}")
def remove_playlist(playlist_id: str):
    pl = get_playlist(playlist_id)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    
    success = delete_playlist(playlist_id)
    if not success:
        raise HTTPException(status_code=404, detail="Playlist not found")
    
    remove_aimp_playlist(playlist_id, pl["name"])
    return {"message": "Playlist deleted successfully"}

@router.get("/{playlist_id}/tracks", response_model=List[TrackResponse])
def read_playlist_tracks(playlist_id: str):
    pl = get_playlist(playlist_id)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    return get_playlist_tracks(playlist_id)

@router.post("/{playlist_id}/tracks")
def attach_track_to_playlist(playlist_id: str, payload: AddTrackToPlaylistRequest):
    pl = get_playlist(playlist_id)
    if not pl:
        raise HTTPException(status_code=404, detail="Playlist not found")
    track = get_track_by_id(payload.track_id)
    if not track:
        raise HTTPException(status_code=404, detail="Track not found")
    
    added = add_track_to_playlist(playlist_id, payload.track_id)
    if added:
        export_playlist_to_aimp(playlist_id)
    return {"message": "Track added to playlist", "added": added}

@router.delete("/{playlist_id}/tracks/{track_id}")
def detach_track_from_playlist(playlist_id: str, track_id: str):
    removed = remove_track_from_playlist(playlist_id, track_id)
    if not removed:
        raise HTTPException(status_code=404, detail="Track not found in playlist")
    export_playlist_to_aimp(playlist_id)
    return {"message": "Track removed from playlist"}

@router.get("/{playlist_id}/export/m3u8")
def export_playlist_m3u8(playlist_id: str, request: Request):
    """
    Export playlist as AIMP / VLC compatible Extended M3U (.m3u8) playlist file.
    """
    playlist = get_playlist(playlist_id)
    if not playlist:
        raise HTTPException(status_code=404, detail="Playlist not found")

    tracks = get_playlist_tracks(playlist_id)
    
    base_url = str(request.base_url).rstrip("/")
    
    m3u8_content = ["#EXTM3U\n"]
    for track in tracks:
        duration = track.get("duration") or 0
        artist = track.get("artist") or "Unknown Artist"
        title = track.get("title") or "Unknown Title"
        track_id = track["id"]
        
        m3u8_content.append(f"#EXTINF:{duration},{artist} - {title}\n")
        m3u8_content.append(f"{base_url}/api/tracks/{track_id}/stream\n")

    full_m3u8 = "".join(m3u8_content)
    filename = f"{playlist['name'].replace(' ', '_')}.m3u8"

    return Response(
        content=full_m3u8,
        media_type="application/vnd.apple.mpegurl",
        headers={"Content-Disposition": f'attachment; filename="{filename}"'}
    )
