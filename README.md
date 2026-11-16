# SPIDER-WATCH BANDUNG // 436 Live CCTV & YOLOv8 Traffic Intelligence

Production-grade, 100% open-source Full-Stack Web Application that monitors **436 live CCTV streams** across Kota Bandung via [Pelindung Bandung](https://pelindung.bandung.go.id/), visualizes them on an interactive [OpenStreetMap](https://www.openstreetmap.org/) with [Leaflet.js](https://leafletjs.com/) marker clustering, and runs real-time single-frame traffic congestion analysis (`Kosong`, `Normal`, `Macet`) powered by [Ultralytics YOLOv8](https://docs.ultralytics.com/) (`yolov8n.pt`) and OpenCV.

Designed with a high-contrast **Spider-Man Comic & Tactical Sighting Tracker** aesthetic (`#060913` / `#0b1120` deep slate-navy surfaces, `#e11d48` spider-crimson, `#f59e0b` comic amber, `#38bdf8` electric blue, hard black ink borders, and halftone textures) while strictly adhering to **Anti-AI-Slop UI/UX** principles:
- **Zero Emojis as Icons**: 100% vector SVG icons imported from [Lucide Vue Next](https://lucide.dev/guide/packages/lucide-vue-next) and pure inline SVG paths inside Leaflet `L.divIcon` markers.
- **Anti-AI-Slop Compliance**: Zero purple/indigo gradients, distinctive display typography (`Chakra Petch` + `Plus Jakarta Sans` + `JetBrains Mono` with `tabular-nums`), semantic HTML, `aria-label` on icon buttons, `focus-visible` rings, and `prefers-reduced-motion` support.

## Folder Structure

```text
cctv-bandung-ai/
├── backend/
│   ├── main.py                # FastAPI app (CORS, router, proxy, CCTV & YOLOv8 endpoints)
│   ├── proxy.py               # Async HLS manifest rewriter & binary .ts chunk streamer (httpx)
│   ├── vision.py              # OpenCV 1-frame snapshot grabber (5s timeout) + YOLOv8n inference
│   ├── data/
│   │   └── cctv_bandung.json  # Complete dataset of 436 Bandung CCTV streams (309 Online, 127 Offline)
│   ├── requirements.txt       # fastapi, uvicorn, httpx, opencv-python, ultralytics
│   └── sync_service.py        # Async parallel health-checker & sync script for Pelindung API
├── frontend/
│   ├── public/
│   │   └── cctv_bandung.json  # Local fallback dataset for instant frontend boot
│   ├── src/
│   │   ├── components/
│   │   │   ├── VideoPlayer.vue          # 16:9 HLS player (hls.js), AI trigger, offline overlay
│   │   │   ├── MapView.vue              # Leaflet + MarkerCluster with pure CSS/SVG circular pins
│   │   │   ├── CctvList.vue             # Real-time search (/ shortcut), location chips, 4 tabs
│   │   │   └── TrafficAnalysisModal.vue # YOLOv8n vehicle breakdown & congestion modal
│   │   ├── stores/
│   │   │   └── cctvStore.ts             # Pinia store with LocalStorage favorites persistence
│   │   ├── types/
│   │   │   └── cctv.ts                  # TypeScript interfaces (CCTVItem, TrafficAnalysis)
│   │   ├── App.vue                      # Main layout with Split / Video Focus / Map Focus switcher
│   │   ├── main.ts
│   │   └── style.css
│   ├── index.html
│   ├── package.json
│   ├── postcss.config.js
│   ├── tailwind.config.js
│   ├── tsconfig.json
│   └── vite.config.ts
├── start-windows.bat          # One-click Windows launcher for Backend (8000) + Frontend (5173)
├── README.md                  # Windows setup & execution guide
├── upgradeList.md             # Future scaling & architecture roadmap
└── ARCHITECTURE.md            # Deep-dive technical documentation for maintainers & AI IDEs
```

## Prerequisites (Windows 10 / 11)

1. **Python 3.10+** — Download from [Python.org](https://www.python.org/downloads/windows/) (check **"Add python.exe to PATH"** during installation) or install via PowerShell:
   ```powershell
   winget install Python.Python.3.12
   ```
2. **Node.js 18+ (LTS)** — Download from [Nodejs.org](https://nodejs.org/) or install via PowerShell:
   ```powershell
   winget install OpenJS.NodeJS.LTS
   ```

## Step-by-Step Setup & Run Instructions for Windows

Open **PowerShell** or **Command Prompt (cmd.exe)** and extract `cctv-bandung-ai.zip`. You will run two terminals: **Terminal 1** for the FastAPI Backend (port `8000`) and **Terminal 2** for the Vue 3 + Vite Frontend (port `5173`).

### Step 1 — Start the FastAPI + YOLOv8 Backend (Port 8000)

In **Terminal 1** (PowerShell):

```powershell
# 1. Navigate to the backend folder
cd cctv-bandung-ai\backend

# 2. Create an isolated Python virtual environment
python -m venv venv

# 3. Activate the virtual environment (PowerShell)
.\venv\Scripts\Activate.ps1
# Note: If PowerShell execution policy blocks activation, run:
# Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope CurrentUser
# Or in Command Prompt (cmd.exe), run: venv\Scripts\activate.bat

# 4. Upgrade pip and install backend dependencies
python -m pip install --upgrade pip
pip install -r requirements.txt

# 5. Start the Uvicorn ASGI server on port 8000
uvicorn main:app --host 0.0.0.0 --port 8000 --reload
```

- The FastAPI server is now live at `http://localhost:8000`.
- Interactive Swagger API documentation is available at `http://localhost:8000/docs`.
- On the first click of **"Analyze Traffic (AI)"**, [Ultralytics YOLOv8](https://docs.ultralytics.com/) automatically downloads the lightweight `yolov8n.pt` nano weights (~6.2 MB) and caches them locally.

### Step 2 — Start the Vue 3 + Vite Frontend (Port 5173)

Open a **second terminal window (Terminal 2)** in PowerShell:

```powershell
# 1. Navigate to the frontend folder
cd cctv-bandung-ai\frontend

# 2. Install Node.js packages
npm install

# 3. Start the Vite development server on port 5173
npm run dev
```

- Open your browser and navigate to **`http://localhost:5173`**.
- Vite automatically proxies `/api/*` requests (`GET /api/cctv`, `GET /api/proxy`, `POST /api/analyze-traffic`) to `http://localhost:8000`.

### Optional — Sync & Re-Verify All 436 CCTV Streams

To run a fresh parallel health check against `https://pelindung.bandung.go.id:8443/api/cek` and update `backend/data/cctv_bandung.json`:

```powershell
cd cctv-bandung-ai\backend
.\venv\Scripts\Activate.ps1
python sync_service.py
```

## Key Features & Keyboard Shortcuts

- **View Mode Switcher**: Switch effortlessly between **Split Mode** (Video + Map), **Video Focus** (Maximized 16:9 HLS Stream), and **Map Focus** (100% Full-Height OpenStreetMap).
- **Keyboard Shortcut `/`**: Press `/` anywhere on the dashboard to focus the real-time CCTV search bar; press `Esc` to blur or close the YOLOv8 analysis modal.
- **Quick Location Chips**: Instant one-click filtering for high-traffic Bandung corridors (`Alun-Alun`, `Braga`, `Dago`, `Asia Afrika`, `Borma`, `Laswi`, `Pasteur`).
- **Persistent Favorites**: Click the `Star` button on any camera card, video player bar, or map popup to save favorite cameras to `localStorage`.
- **1-Frame YOLOv8 Traffic Analysis**: Click **"Analyze Traffic (AI)"** to grab a single snapshot frame (5-second timeout) and classify congestion into `Kosong` (0–5 vehicles), `Normal` (6–15 vehicles), or `Macet` (>15 vehicles) across COCO classes `2=car`, `3=motorcycle`, `5=bus`, and `7=truck`.
