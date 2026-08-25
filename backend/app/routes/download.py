import asyncio
import json
import uuid
from typing import List, Set
from fastapi import APIRouter, WebSocket, WebSocketDisconnect, BackgroundTasks, HTTPException
from app.models import DownloadRequest, DownloadProgress
from app.downloader import extract_and_download_url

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
            # Keep connection alive
            await websocket.receive_text()
    except WebSocketDisconnect:
        manager.disconnect(websocket)
    except Exception:
        if websocket in manager.active_connections:
            manager.disconnect(websocket)

def run_download_job(request: DownloadRequest, task_id: str, loop: asyncio.AbstractEventLoop):
    def progress_callback(data: dict):
        asyncio.run_coroutine_threadsafe(manager.broadcast(data), loop)

    try:
        extract_and_download_url(
            url=request.url,
            bitrate=request.bitrate,
            playlist_id=request.playlist_id,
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

@router.post("")
async def trigger_download(request: DownloadRequest, background_tasks: BackgroundTasks):
    if not request.url:
        raise HTTPException(status_code=400, detail="URL is required")

    task_id = str(uuid.uuid4())[:8]
    loop = asyncio.get_running_loop()

    background_tasks.add_task(run_download_job, request, task_id, loop)

    return {"message": "Download task queued", "task_id": task_id}
