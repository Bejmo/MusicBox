#!/usr/bin/env bash

set -e

echo "============================================================"
echo "  🎵 MUSICBOX: YOUTUBE DOWNLOADER & OFFLINE PLAYER SETUP"
echo "============================================================"
echo ""

# Check uv
if ! command -v uv &> /dev/null; then
    echo "[ERROR] uv is not installed or not in PATH!"
    echo "Install uv: curl -LsSf https://astral.sh/uv/install.sh | sh"
    exit 1
fi
echo "[OK] uv found in PATH."

# Check FFmpeg
if ! command -v ffmpeg &> /dev/null; then
    echo "[WARNING] FFmpeg is not installed or not in PATH!"
    echo "Install via:"
    echo "  Linux (Debian/Ubuntu): sudo apt update && sudo apt install -y ffmpeg"
    echo "  macOS (Homebrew): brew install ffmpeg"
    echo ""
else
    echo "[OK] FFmpeg binary verified in PATH."
fi

# Setup Virtual Environment
echo "[1/3] Setting up Python backend virtual environment with uv..."
uv sync --project backend

# Setup Frontend
echo "[2/3] Setting up React frontend node modules..."
cd frontend
npm install
cd ..

# Launching
echo "[3/3] Starting backend (port 8000) and frontend (port 3000)..."
uv --project backend run uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload --app-dir backend &
BACKEND_PID=$!

cd frontend && npm run dev &
FRONTEND_PID=$!

echo "============================================================"
echo "  🚀 App is running!"
echo "  Frontend Web Interface: http://localhost:3000"
echo "  Backend API Documentation: http://localhost:8000/docs"
echo "============================================================"

trap "kill $BACKEND_PID $FRONTEND_PID" EXIT
wait
