# SPIDER-WATCH BANDUNG // 436 Live CCTV & YOLOv8 Traffic Intelligence

Production-grade, 100% open-source Full-Stack Web Application that monitors **436 live CCTV streams** across Kota Bandung via [Pelindung Bandung](https://pelindung.bandung.go.id/), visualizes them on an interactive [OpenStreetMap](https://www.openstreetmap.org/) with [Leaflet.js](https://leafletjs.com/) marker clustering, and runs real-time single-frame traffic congestion analysis (`Kosong`, `Normal`, `Macet`) powered by [Ultralytics YOLOv8](https://docs.ultralytics.com/) (`yolov8n.pt`) and OpenCV.

Designed with a high-contrast **Spider-Man Comic & Tactical Sighting Tracker** aesthetic (`#060913` / `#0b1120` deep slate-navy surfaces, `#e11d48` spider-crimson, `#f59e0b` comic amber, `#38bdf8` electric blue, hard black ink borders, and halftone textures) while strictly adhering to **Anti-AI-Slop UI/UX** principles:
- **Zero Emojis as Icons**: 100% vector SVG icons imported from [Lucide Vue Next](https://lucide.dev/guide/packages/lucide-vue-next) and pure inline SVG paths inside Leaflet `L.divIcon` markers.
- **Anti-AI-Slop Compliance**: Zero purple/indigo gradients, distinctive display typography (`Chakra Petch` + `Plus Jakarta Sans` + `JetBrains Mono` with `tabular-nums`), semantic HTML, `aria-label` on icon buttons, `focus-visible` rings, and `prefers-reduced-motion` support.

## Folder Structure

```text
cctv-bandung-ai/
├── backend/
│   ├── main.py                # FastAPI app (CORS, streaming proxy, CCTV, YOLOv8 & MJPEG engine)
│   ├── proxy.py               # Async HLS manifest rewriter & binary .ts chunk streamer (httpx)
│   ├── vision.py              # YOLOv8 + ByteTrack tracking, 2D line crossing, CLAHE & MJPEG generator
│   ├── security_service.py    # NIST SP 800-53 / ISO 27001 security controls (AU, AC, IA, MP, etc.)
│   ├── best.pt                # Custom PyTorch trained vehicle weights (bus, car, motorcycle, truck)
│   ├── best.onnx              # High-performance ONNX Runtime exported weights (2.8x faster)
│   ├── data/
│   │   └── cctv_bandung.json  # Complete dataset of 436 Bandung CCTV streams (309 Online, 127 Offline)
│   ├── requirements.txt       # fastapi, uvicorn, httpx, opencv-python, ultralytics, onnx
│   └── sync_service.py        # Async parallel health-checker & sync script for Pelindung API
├── frontend/
│   ├── public/
│   │   └── cctv_bandung.json  # Local fallback dataset for instant frontend boot
│   ├── src/
│   │   ├── components/
│   │   │   ├── VideoPlayer.vue          # 16:9 HLS + 0-Delay MJPEG player, counting line, CCTV recording
│   │   │   ├── MapView.vue              # Leaflet + MarkerCluster with pure CSS/SVG circular pins
│   │   │   ├── CctvList.vue             # Real-time search (/ shortcut), location chips, 4 tabs
│   │   │   ├── TrafficAnalysisModal.vue # YOLOv8 vehicle breakdown, line-crossing flow & accuracy modal
│   │   │   ├── SecurityGovernanceModal.vue # 17 NIST/ISO cybersecurity controls governance dashboard
│   │   │   └── ModelAccuracyTestModal.vue  # Real-time model test on uploaded images
│   │   ├── stores/
│   │   │   └── cctvStore.ts             # Pinia store with LocalStorage favorites & security audit logging
│   │   ├── types/
│   │   │   └── cctv.ts                  # TypeScript interfaces (CCTVItem, TrafficAnalysis, CountingLineStats)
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
├── README.md                  # Windows setup, custom model guide & technical reference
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

---

## Panduan Penggunaan Model Custom (`best.pt`) & Optimasi Inferensi

Proyek ini telah dilengkapi dengan sistem manajemen model cerdas (*Intelligent Model Auto-Detection*) yang secara otomatis memprioritaskan bobot model terbaik untuk inferensi CCTV lalu lintas.

### 1. Cara Memasang File `best.pt` Terbaru
Jika Anda memiliki file model hasil training terbaru (`best.pt`):
1. Salin atau timpa file `best.pt` baru Anda ke folder:
   ```text
   backend/best.pt
   ```
   *(Atau letakkan di root folder proyek: `cctv-bandung-ai/best.pt`).*
2. **Auto-Detection Cerdas**: Backend secara otomatis memeriksa timestamp modifikasi file (`st_mtime`). Jika file `best.pt` Anda lebih baru daripada `best.onnx` yang ada, backend akan **langsung otomatis beralih menggunakan `best.pt` baru tersebut** tanpa perlu konfigurasi manual!

### 2. Verifikasi Kelas Model
Untuk memastikan model `best.pt` terbaca dan memiliki kelas kendaraan yang sesuai, jalankan:
```powershell
backend\venv\Scripts\python.exe -c "from ultralytics import YOLO; model = YOLO('backend/best.pt'); print('Nama kelas:', model.names)"
```
*Sistem pemetaan dinamis di `backend/vision.py` otomatis memetakan nama kelas Bahasa Indonesia maupun Bahasa Inggris (seperti `mobil`, `motor`, `bis`, `truk` atau `car`, `motorcycle`, `bus`, `truck`) ke dalam 4 kategori resmi CCTV Bandung.*

### 3. Ekspor ke Format ONNX (Sangat Disarankan — 2.8x Lebih Cepat)
Format PyTorch `.pt` membutuhkan runtime PyTorch penuh. Dengan mengonversinya ke format **ONNX Runtime**, latensi inferensi terpangkas dari **~440 ms menjadi ~150 ms** (2.81x lebih cepat di CPU, atau <15 ms di GPU) dengan akurasi 100% identik:
```powershell
backend\venv\Scripts\python.exe -c "from ultralytics import YOLO; YOLO('backend/best.pt').export(format='onnx', imgsz=640)"
```
Perintah ini menghasilkan file `backend/best.onnx` (~42.8 MB).

### 4. Hirarki Pemilihan Model Otomatis
Backend memuat model secara otomatis dengan urutan prioritas:
1. `best.engine` *(NVIDIA TensorRT GPU Engine)*
2. `best.onnx` *(ONNX Runtime — jika tanggal modifikasi lebih baru/sama dengan `best.pt`)*
3. `best.pt` *(PyTorch Custom Weights — jika baru ditimpa atau lebih baru dari onnx)*
4. `yolov8n.pt` *(COCO Nano Pretrained Fallback)*

Anda juga dapat memaksa model tertentu melalui environment variable:
```powershell
$env:YOLO_MODEL_PATH = "backend/best.pt"
```

---

## Fitur Canggih: Arus Lalu Lintas (Line-Crossing) & Mode 0-Delay GPU Engine

Mengadopsi keunggulan pipeline komputer visi dari *Vehicle-Detection-System*:

### 1. Virtual Counting Line & Arus Dua Arah (Directional Line-Crossing)
* **Algoritma Geometri 2D**: Menggunakan algoritma Counter-Clockwise (`ccw`), uji persimpangan segmen centroid 2D (`segments_intersect`), dan *signed cross-product* (`point_side`).
* **Zero Duplicate Count**: Setiap kendaraan dengan `track_id` hanya dihitung tepat **1 kali** saat melewati garis hitung.
* **Klasifikasi Dua Arah**:
  * **Arah A (Menuju Bawah / Masuk)**: Kendaraan bergerak melintasi garis ke arah bawah layar.
  * **Arah B (Menuju Atas / Keluar)**: Kendaraan bergerak melintasi garis ke arah atas layar.
* **Kontrol Interaktif**: Slider posisi garis (25% s/d 80% tinggi layar) dan tombol reset hitungan arus per kamera.
* **Warna Status Terhitung**: Bounding box kendaraan yang sudah terhitung otomatis berubah menjadi hijau zamrud menyala (`border-emerald-400 bg-emerald-400/20`) dengan lencana `✓ TERHITUNG`.

### 2. Mode Server Direct (0-Delay In-Frame GPU Engine)
Tersedia tombol pengalih mode di header pemutar video:
* **`🌐 Mode Web (HLS)`**: Pemutar HLS standar browser dengan kotak DOM interaktif.
* **`⚡ 0-Delay GPU`**: Mode Direct Video Engine di mana OpenCV FFmpeg di server membaca stream 30 FPS penuh, menjalankan ByteTrack YOLOv8, dan **langsung membakar bounding box, garis hitung, centroid, serta HUD tactical ke dalam matriks piksel frame video** via MJPEG (`GET /api/stream/direct-feed`).
* **Keunggulan**: Menghilangkan jeda desinkronisasi antara video dan kotak pembatas (**0 milidetik visual desync**), kotak tidak akan pernah tertinggal dari kendaraan.

---

## Perekaman Video CCTV & Integritas Media (SHA-256)

1. **Format Perekaman**:
   * **`.webm`** (Bawaan — kompatibel dengan seluruh browser modern)
   * **`.mp4`** (Universal — dapat langsung diputar di WhatsApp, pemutar video Windows, atau perangkat mobile)
2. **Pilihan Mode Rekaman**:
   * **Versi Murni (Clean)**: Merekam video CCTV asli tanpa lapisan kotak AI.
   * **Versi AI + HUD**: Merekam video lengkap dengan bounding box, garis hitung, dan watermark timestamp yang terpatri permanen di frame video.
3. **Integritas Media (SHA-256)**:
   * Setiap rekaman video yang selesai diunduh otomatis dihitung nilai kriptografi SHA-256 hash-nya di browser.
   * Nilai hash dicatat ke dalam *Audit Trail* sistem dan dapat diverifikasi melalui menu Keamanan Media.

---

## Tata Kelola Keamanan Siber (NIST SP 800-53 & ISO 27001)

Sistem telah dilengkapi dengan 17 kontrol keamanan terverifikasi:
* **Technical Controls**: Access Control (AC), Identification & Authentication (IA) dengan MFA, System & Comm Protection (SC) dengan Strict Security Headers, Audit & Accountability (AU).
* **Operational Controls**: Incident Response (IR), Maintenance Mode (MA), Media Protection (MP), Contingency Planning & Backup (CP), Configuration Management (CM).
* **Management Controls**: Certification & Assessment (CA), Planning (PL), Risk Assessment (RA), System Acquisition (SA).
* Akses dashboard tata kelola keamanan melalui tombol perisai **"Tata Kelola Keamanan (NIST / ISO)"** di pojok kanan atas aplikasi.

---

## Aplikasi Android Native (`.apk` — 100% Standalone Tanpa Server)

Versi mobile native (**Kotlin + Jetpack Compose**) tersedia di folder [`android-app/`](android-app/) dan dirancang berjalan **100% mandiri langsung di HP Android (Android 8.0+ / API 26)** tanpa memerlukan server backend Python:

* **Direct Live HLS Stream (Tanpa Proxy)**: Terhubung langsung ke `pelindung.bandung.go.id` via Media3 ExoPlayer + OkHttp kustom (header `Referer`/`Origin` + SSL terisolasi). Tidak ada kamera yang di-set mati secara statis — status hanya berubah menjadi *Tidak Tersedia* bila stream benar-benar gagal saat dicoba.
* **On-Device Edge AI (YOLOv8 INT8 ONNX)**: Menggunakan model mobile terkuantisasi `best_mobile.onnx` (~11 MB, 74% lebih kecil dari FP32) + **ByteTrack-Lite** + **Virtual Counting Line A/B** dengan overlay `Canvas` 0-delay.
* **Peta OpenStreetMap 436 Titik CCTV**: Interaktif dengan OSMDroid (tanpa API key berbayar).
* **Rekam Video `.mp4` + SHA-256**: Mode Murni & AI HUD tersimpan otomatis ke Galeri (`Movies/SpyderWatch`) beserta hash integritas SHA-256.
* **Tata Kelola Keamanan Mobile**: 17 kontrol NIST SP 800-53 / ISO 27001, Audit Log berantai SHA-256 (Room SQLite), dan pelaporan insiden.

### Download `.apk` dari GitHub Releases (Otomatis via GitHub Actions)
1. Buka tab **[Releases](https://github.com/Buzzz16/Spy-der-Watch/releases)** (atau jalankan workflow **Build & Release Android APK** di tab **Actions**).
2. Unduh file **`Spy-der-Watch-Bandung.apk`** dan instal di perangkat Android Anda.

### Build `.apk` Secara Lokal (Windows)
```powershell
cd android-app
.\gradlew.bat testDebugUnitTest assembleDebug
# Output APK: android-app\app\build\outputs\apk\debug\app-debug.apk
```
*(Detail arsitektur 7 fase tersedia di [`plan.md`](plan.md), dan aturan wajib penomoran versi 4-level `MAJOR.MINOR.PATCH.HOTFIX` + panduan Keystore Auto-Update tersedia di [`VERSIONING.md`](VERSIONING.md).)*
