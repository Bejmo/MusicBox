import os
import asyncio
import json
import uuid
from typing import List, Set
from fastapi import APIRouter, WebSocket, WebSocketDisconnect, BackgroundTasks, HTTPException
from fastapi.responses import FileResponse

from app.models import DownloadRequest
from app.downloader import (
    extract_and_download_url,
    get_temp_download,
    cleanup_temp_download,
    cleanup_stale_temp_files
)

router = APIRouter(prefix="/api/download", tags=["download"])

class ConnectionManager:
    def __init__(self):
        self.active_connections: Set[WebSocket] = set()

    async def connect(self, websocket: WebSocket):
        await websocket.accept()
        self.active_connections.add(websocket)

    def disconnect(self, websocket: WebSocket):
        self.active_connections.remove(websocket)

    async def broadcast(self, message: dict):
        for connection in list(self.active_connections):
            try:
                await connection.send_json(message)
            except Exception:
                pass

manager = ConnectionManager()

@router.websocket("/ws")
async def websocket_endpoint(websocket: WebSocket):
    await manager.connect(websocket)
    try:
        while True:
            await websocket.receive_text()
    except WebSocketDisconnect:
        manager.disconnect(websocket)
    except Exception:
        if websocket in manager.active_connections:
            manager.disconnect(websocket)

def run_download_job(request: DownloadRequest, task_id: str, loop: asyncio.AbstractEventLoop):
    def progress_callback(data: dict):
        if request.playlist_id:
            data["playlist_id"] = request.playlist_id
        asyncio.run_coroutine_threadsafe(manager.broadcast(data), loop)

    try:
        extract_and_download_url(
            url=request.url,
            bitrate=request.bitrate,
            playlist_id=request.playlist_id,
            downloaded_track_ids=request.downloaded_track_ids,
            progress_callback=progress_callback,
            task_id=task_id
        )
    except Exception as e:
        asyncio.run_coroutine_threadsafe(
            manager.broadcast({
                "task_id": task_id,
                "status": "error",
                "progress": 0.0,
                "error": str(e)
            }),
            loop
        )
    finally:
        if request.playlist_id:
            asyncio.run_coroutine_threadsafe(
                manager.broadcast({
                    "task_id": task_id,
                    "playlist_id": request.playlist_id,
                    "status": "playlist_completed",
                    "progress": 100.0,
                }),
                loop
            )

@router.post("")
async def trigger_download(request: DownloadRequest, background_tasks: BackgroundTasks):
    if not request.url:
        raise HTTPException(status_code=400, detail="URL is required")

    task_id = f"task_{uuid.uuid4().hex[:8]}"
    loop = asyncio.get_running_loop()

    background_tasks.add_task(run_download_job, request, task_id, loop)

    return {"message": "Download task queued", "task_id": task_id}

@router.get("/temp/{task_id}/stream")
def stream_temp_audio(task_id: str, background_tasks: BackgroundTasks):
    """
    Stream temporary MP3 file to client and auto-delete server file immediately after transmission.
    """
    temp_data = get_temp_download(task_id)
    if not temp_data:
        raise HTTPException(status_code=404, detail="Temporary download expired or not found")

    mp3_path = temp_data.get("mp3_path")
    if not mp3_path or not os.path.exists(mp3_path):
        raise HTTPException(status_code=404, detail="Audio buffer file missing on server")

    metadata = temp_data.get("metadata", {})
    filename = f"{metadata.get('title', 'audio')}.mp3"

    # Schedule auto-cleanup of server file after download completes
    background_tasks.add_task(cleanup_temp_download, task_id)

    return FileResponse(
        mp3_path,
        media_type="audio/mpeg",
        filename=filename
    )

@router.get("/temp/{task_id}/cover")
def stream_temp_cover(task_id: str):
    """
    Stream temporary artwork thumbnail cover image.
    """
    temp_data = get_temp_download(task_id)
    if not temp_data:
        raise HTTPException(status_code=404, detail="Cover artwork missing or expired")

    cover_path = temp_data.get("cover_path")
    if not cover_path or not os.path.exists(cover_path):
        raise HTTPException(status_code=404, detail="Cover artwork file missing on server")

    mime = "image/jpeg"
    if cover_path.endswith(".png"):
        mime = "image/png"
    elif cover_path.endswith(".webp"):
        mime = "image/webp"

    return FileResponse(cover_path, media_type=mime)

@router.delete("/temp/{task_id}")
def purge_temp_download(task_id: str):
    """
    Explicitly purge temporary download files for a task_id.
    """
    cleanup_temp_download(task_id)
    return {"message": f"Temporary files for task {task_id} purged"}
