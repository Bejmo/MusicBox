import sqlite3
import uuid
from typing import List, Dict, Any, Optional
from app.config import DB_PATH

def get_db():
    conn = sqlite3.connect(str(DB_PATH))
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON;")
    return conn

def init_db():
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
        CREATE TABLE IF NOT EXISTS tracks (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            artist TEXT NOT NULL,
            album TEXT,
            year TEXT,
            duration INTEGER,
            file_path TEXT NOT NULL,
            thumbnail_path TEXT,
            bitrate INTEGER DEFAULT 128,
            downloaded_at DATETIME DEFAULT CURRENT_TIMESTAMP
        );
        """)

        cursor.execute("""
        CREATE TABLE IF NOT EXISTS playlists (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            description TEXT,
            created_at DATETIME DEFAULT CURRENT_TIMESTAMP
        );
        """)

        cursor.execute("""
        CREATE TABLE IF NOT EXISTS playlist_tracks (
            playlist_id TEXT,
            track_id TEXT,
            position INTEGER NOT NULL,
            added_at DATETIME DEFAULT CURRENT_TIMESTAMP,
            PRIMARY KEY (playlist_id, track_id),
            FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
            FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
        );
        """)
        conn.commit()

# --- Tracks CRUD ---

def get_track_by_id(track_id: str) -> Optional[Dict[str, Any]]:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT * FROM tracks WHERE id = ?", (track_id,))
        row = cursor.fetchone()
        return dict(row) if row else None

def insert_track(track_data: Dict[str, Any]) -> Dict[str, Any]:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
        INSERT INTO tracks (id, title, artist, album, year, duration, file_path, thumbnail_path, bitrate)
        VALUES (:id, :title, :artist, :album, :year, :duration, :file_path, :thumbnail_path, :bitrate)
        ON CONFLICT(id) DO UPDATE SET
            title=excluded.title,
            artist=excluded.artist,
            album=excluded.album,
            year=excluded.year,
            duration=excluded.duration,
            file_path=excluded.file_path,
            thumbnail_path=excluded.thumbnail_path,
            bitrate=excluded.bitrate
        """, track_data)
        conn.commit()
    return get_track_by_id(track_data["id"])

def get_all_tracks(query: Optional[str] = None) -> List[Dict[str, Any]]:
    with get_db() as conn:
        cursor = conn.cursor()
        if query:
            q = f"%{query}%"
            cursor.execute("""
            SELECT * FROM tracks 
            WHERE title LIKE ? OR artist LIKE ? OR album LIKE ?
            ORDER BY downloaded_at DESC
            """, (q, q, q))
        else:
            cursor.execute("SELECT * FROM tracks ORDER BY downloaded_at DESC")
        rows = cursor.fetchall()
        return [dict(r) for r in rows]

def update_track(track_id: str, updates: Dict[str, Any]) -> Optional[Dict[str, Any]]:
    fields = []
    values = []
    for k, v in updates.items():
        if k in ["title", "artist", "album", "year"]:
            fields.append(f"{k} = ?")
            values.append(v)
    if not fields:
        return get_track_by_id(track_id)
    
    values.append(track_id)
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute(f"UPDATE tracks SET {', '.join(fields)} WHERE id = ?", values)
        conn.commit()
    return get_track_by_id(track_id)

def delete_track(track_id: str) -> bool:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM tracks WHERE id = ?", (track_id,))
        conn.commit()
        return cursor.rowcount > 0

def is_track_referenced_elsewhere(track_id: str) -> bool:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT COUNT(*) as count FROM playlist_tracks WHERE track_id = ?", (track_id,))
        row = cursor.fetchone()
        return row["count"] > 0 if row else False

# --- Playlists CRUD ---

def create_playlist(name: str, description: Optional[str] = None, playlist_id: Optional[str] = None) -> Dict[str, Any]:
    pid = playlist_id or str(uuid.uuid4())
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("INSERT OR REPLACE INTO playlists (id, name, description) VALUES (?, ?, ?)", (pid, name, description))
        conn.commit()
    return get_playlist(pid)

def get_all_playlists() -> List[Dict[str, Any]]:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
        SELECT p.*, COUNT(pt.track_id) as track_count
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlist_id
        GROUP BY p.id
        ORDER BY p.created_at DESC
        """)
        rows = cursor.fetchall()
        return [dict(r) for r in rows]

def get_playlist(playlist_id: str) -> Optional[Dict[str, Any]]:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
        SELECT p.*, COUNT(pt.track_id) as track_count
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlist_id
        WHERE p.id = ?
        GROUP BY p.id
        """, (playlist_id,))
        row = cursor.fetchone()
        return dict(row) if row else None

def delete_playlist(playlist_id: str) -> bool:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM playlists WHERE id = ?", (playlist_id,))
        conn.commit()
        return cursor.rowcount > 0

def add_track_to_playlist(playlist_id: str, track_id: str) -> bool:
    if not playlist_id or not track_id:
        return False
    try:
        with get_db() as conn:
            cursor = conn.cursor()
            
            # Ensure playlist exists in backend SQLite DB
            cursor.execute("SELECT id FROM playlists WHERE id = ?", (playlist_id,))
            if not cursor.fetchone():
                cursor.execute(
                    "INSERT OR IGNORE INTO playlists (id, name, description) VALUES (?, ?, ?)",
                    (playlist_id, "Playlist YouTube", "Playlist descargada")
                )
                conn.commit()

            # Ensure track exists in backend SQLite DB
            cursor.execute("SELECT id FROM tracks WHERE id = ?", (track_id,))
            if not cursor.fetchone():
                print(f"Skipping playlist link: Track {track_id} not in backend DB yet.")
                return False

            # Get current max position
            cursor.execute("SELECT MAX(position) as max_pos FROM playlist_tracks WHERE playlist_id = ?", (playlist_id,))
            row = cursor.fetchone()
            next_pos = (row["max_pos"] or 0) + 1 if row and row["max_pos"] is not None else 1
            
            cursor.execute("""
            INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position)
            VALUES (?, ?, ?)
            """, (playlist_id, track_id, next_pos))
            conn.commit()
            return cursor.rowcount > 0
    except Exception as e:
        print(f"Error adding track {track_id} to playlist {playlist_id}: {e}")
        return False

def remove_track_from_playlist(playlist_id: str, track_id: str) -> bool:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM playlist_tracks WHERE playlist_id = ? AND track_id = ?", (playlist_id, track_id))
        conn.commit()
        return cursor.rowcount > 0

def get_playlist_tracks(playlist_id: str) -> List[Dict[str, Any]]:
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
        SELECT t.*, pt.position, pt.added_at
        FROM tracks t
        JOIN playlist_tracks pt ON t.id = pt.track_id
        WHERE pt.playlist_id = ?
        ORDER BY pt.position ASC
        """, (playlist_id,))
        rows = cursor.fetchall()
        return [dict(r) for r in rows]
