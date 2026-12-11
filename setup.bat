@echo off
TITLE MusicBox Setup and Startup Script
COLOR 0A

echo ============================================================
echo   MUSICBOX: YOUTUBE DOWNLOADER ^& OFFLINE PLAYER SETUP
echo ============================================================
echo.

:: 1. Check uv
where uv >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] uv is not installed or not in PATH!
    echo Install uv: powershell -ExecutionPolicy ByPass -c "irm https://astral.sh/uv/install.ps1 | iex"
    pause
    exit /b 1
)
echo [OK] uv found in PATH.

:: 2. Check FFmpeg
where ffmpeg >nul 2>nul
if %errorlevel% neq 0 (
    echo [WARNING] FFmpeg is not found in PATH!
    echo FFmpeg is required for MP3 conversion and ID3 album cover embedding.
    echo To install FFmpeg on Windows, run in PowerShell:
    echo     winget install Gyan.FFmpeg
    echo.
) else (
    echo [OK] FFmpeg binary verified in PATH.
)

:: 3. Setup Backend Virtual Environment
echo.
echo [1/3] Setting up Python backend virtual environment with uv...
uv sync --project backend
if %errorlevel% neq 0 (
    echo [ERROR] Failed to sync backend dependencies.
    pause
    exit /b 1
)

:: 4. Setup Frontend npm modules
echo.
echo [2/3] Setting up React frontend node modules...
cd frontend
call npm install
if %errorlevel% neq 0 (
    cd ..
    echo [ERROR] Failed to install frontend dependencies.
    pause
    exit /b 1
)
cd ..

:: 5. Launch Application
echo.
echo [3/3] Launching FastAPI Backend (port 8000) and Vite Frontend (port 3000)...
echo.

start "MusicBox Backend Server" cmd /k "uv --project backend run uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload --app-dir backend"
start "MusicBox Frontend Web App" cmd /k "cd frontend && npm run dev"

echo ============================================================
echo   App is running!
echo   Frontend Web Interface: http://localhost:3000
echo   Backend API Documentation: http://localhost:8000/docs
echo ============================================================
pause
