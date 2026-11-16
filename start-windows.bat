@echo off
title SPIDER-WATCH BANDUNG // Full-Stack Launcher (Windows)
echo ===============================================================================
echo   SPIDER-WATCH BANDUNG - 436 LIVE CCTV ^& YOLOv8 TRAFFIC INTELLIGENCE
echo ===============================================================================
echo.

REM Launch FastAPI Backend on Port 8000
echo [1/2] Starting FastAPI + YOLOv8 Backend on http://localhost:8000 ...
start "Bandung CCTV - FastAPI Backend (Port 8000)" cmd /k "cd /d %~dp0backend && (if not exist venv python -m venv venv) && call venv\Scripts\activate.bat && pip install -r requirements.txt && uvicorn main:app --host 0.0.0.0 --port 8000 --reload"

REM Launch Vue 3 + Vite Frontend on Port 5173
echo [2/2] Starting Vue 3 + Vite Frontend on http://localhost:5173 ...
start "Bandung CCTV - Vite Frontend (Port 5173)" cmd /k "cd /d %~dp0frontend && (if not exist node_modules npm install) && npm run dev"

echo.
echo Both servers are launching in separate terminal windows!
echo Open your browser at: http://localhost:5173
pause
