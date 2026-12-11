from pydantic import BaseModel, Field
from typing import Optional, List

class TrackBase(BaseModel):
    id: str
    title: str
    artist: str
    album: Optional[str] = None
    year: Optional[str] = None
    duration: Optional[int] = None
    bitrate: Optional[int] = 128

class TrackUpdate(BaseModel):
    title: Optional[str] = None
    artist: Optional[str] = None
    album: Optional[str] = None
    year: Optional[str] = None

class TrackResponse(TrackBase):
    file_path: str
    thumbnail_path: Optional[str] = None
    downloaded_at: str

class PlaylistCreate(BaseModel):
    id: Optional[str] = None
    name: str
    description: Optional[str] = None

class PlaylistResponse(BaseModel):
    id: str
    name: str
    description: Optional[str] = None
    created_at: str
    track_count: int = 0

class AddTrackToPlaylistRequest(BaseModel):
    track_id: str

class DownloadRequest(BaseModel):
    url: str
    bitrate: int = Field(default=128, description="Target bitrate: 128, 192, or 320 kbps")
    playlist_id: Optional[str] = None
    downloaded_track_ids: List[str] = Field(default_factory=list)

class DownloadProgress(BaseModel):
    task_id: str
    video_id: Optional[str] = None
    title: Optional[str] = None
    status: str # "extracting", "downloading", "converting", "tagging", "completed", "error"
    progress: float = 0.0 # 0-100
    speed: Optional[str] = None
    eta: Optional[str] = None
    error: Optional[str] = None
