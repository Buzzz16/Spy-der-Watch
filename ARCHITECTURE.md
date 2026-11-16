# System Architecture & Maintainer Guide (`ARCHITECTURE.md`)

This document serves as the technical blueprint for human engineers and AI IDEs maintaining **SPIDER-WATCH BANDUNG (`cctv-bandung-ai`)**.

## 1. High-Level Data Flow

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│                        FRONTEND (Vue 3.5 + Vite 5 + TS)                      │
│  ┌──────────────────┐   ┌───────────────────────┐   ┌─────────────────────┐  │
│  │  VideoPlayer.vue │   │      MapView.vue      │   │    CctvList.vue     │  │
│  │  (hls.js v1.5+)  │   │ (Leaflet + Cluster)   │   │ (Search, Chips, /)  │  │
│  └────────┬─────────┘   └───────────┬───────────┘   └──────────┬──────────┘  │
│           └─────────────────────────┼──────────────────────────┘             │
│                                     ▼                                        │
│                        ┌─────────────────────────┐                           │
│                        │  Pinia (cctvStore.ts)   │                           │
│                        │ + LocalStorage Persist  │                           │
│                        └──────┬───────────┬──────┘                           │
└───────────────────────────────┼───────────┼──────────────────────────────────┘
                                │           │
     GET /api/proxy?url=...     │           │  POST /api/analyze-traffic
     (.m3u8 & .ts chunks)       ▼           ▼  ({ "stream_url": "..." })
┌──────────────────────────────────────────────────────────────────────────────┐
│                     BACKEND (FastAPI + Uvicorn + httpx)                      │
│  ┌────────────────────────────────────┐  ┌────────────────────────────────┐  │
│  │            proxy.py                │  │           vision.py            │  │
│  │ • Spoofs Referer/Origin headers    │  │ • 5s timeout 1-frame capture   │  │
│  │ • Disables SSL verify (Port 3443)  │  │ • Releases cv2.VideoCapture    │  │
│  │ • Rewrites .m3u8 relative/abs URLs │  │ • YOLOv8n (yolov8n.pt) COCO    │  │
│  │ • Streams binary .ts (video/mp2t)  │  │   classes [2, 3, 5, 7]         │  │
│  └─────────────────┬──────────────────┘  └───────────────┬────────────────┘  │
└────────────────────┼─────────────────────────────────────┼───────────────────┘
                     │                                     │
                     ▼                                     ▼
        ┌──────────────────────────────────────────────────────────┐
        │   Pelindung Bandung Upstream (pelindung.bandung.go.id)   │
        │   • HLS Streams on Port 3443 (DAHUA / HIKVISION / DISHUB)│
        │   • Official Metadata API on Port 8443 (/api/cek)        │
        └──────────────────────────────────────────────────────────┘
```

## 2. Critical Network & Proxy Mechanics (`backend/proxy.py`)

The upstream streaming servers operated by [Pelindung Bandung](https://pelindung.bandung.go.id/) (`https://pelindung.bandung.go.id:3443/video/...`) enforce three constraints that prevent direct browser playback:
1. **Strict Referer/Origin Validation**: Requests without `Referer: https://pelindung.bandung.go.id/` and `Origin: https://pelindung.bandung.go.id` are rejected.
2. **Self-Signed TLS Certificate on Port 3443**: Standard browser `fetch`/`XHR` calls fail with `ERR_CERT_AUTHORITY_INVALID`.
3. **Missing CORS Headers**: Upstream responses omit `Access-Control-Allow-Origin`.

### How `proxy.py` Solves This:
- **Endpoint**: `GET /api/proxy?url=<encoded_url>`
- **TLS & Header Bypass**: Uses `httpx.AsyncClient(verify=False, follow_redirects=True)` and injects `PELINDUNG_HEADERS`.
- **URL Normalization**: Automatically repairs malformed URLs present in the raw dataset (such as `https:/pelindung.bandung.go.id:3443/...` missing a second slash on IDs 277–281 and 315).
- **Recursive Manifest Rewriting (`rewrite_m3u8_manifest`)**:
  - When an `.m3u8` playlist is fetched, every non-comment line (both relative segment filenames like `seg001.ts` and child `.m3u8` playlists) is resolved against the manifest's base URL using `urllib.parse.urljoin` and rewritten to:
    `http://<backend_host>/api/proxy?url=<url_encoded_full_chunk_url>`
  - Returns `Content-Type: application/vnd.apple.mpegurl` with `Access-Control-Allow-Origin: *`.
- **Binary Segment Forwarding**:
  - When [hls.js](https://github.com/video-dev/hls.js) requests each rewritten `.ts` chunk URL, `/api/proxy` fetches the upstream binary payload and returns it with `Content-Type: video/mp2t`.

## 3. Lightweight YOLOv8 Snapshot Pipeline (`backend/vision.py`)

Continuous video decoding across 436 streams would saturate CPU and RAM on a local machine. Instead, `vision.py` implements an **on-demand, single-frame snapshot architecture**:
1. **Dual-Strategy Frame Grabber (`grab_single_snapshot`)**:
   - **Primary Segment Extractor (`_grab_frame_via_segment`)**: Uses `httpx.Client(verify=False)` with `PELINDUNG_HEADERS` to download the `.m3u8` playlist and fetch the first `.ts` video segment into a temporary file, then reads **one frame** via `cv2.VideoCapture` and immediately deletes the temporary file. This guarantees that self-signed SSL certificates on port 3443 never cause FFmpeg handshake failures.
   - **Direct OpenCV Fallback (`_grab_frame_opencv_direct`)**: Configures `OPENCV_FFMPEG_CAPTURE_OPTIONS` with `tls_verify;0` and custom headers, grabs a single frame, and immediately calls `cap.release()` inside a `finally` block.
   - **Hard 5-Second Timeout**: Enforced via `ThreadPoolExecutor` so a stalled upstream camera never blocks the FastAPI event loop.
2. **YOLOv8n Inference (`analyze_stream_snapshot`)**:
   - Lazy-loads `yolov8n.pt` via [Ultralytics YOLOv8](https://docs.ultralytics.com/) and filters predictions directly to COCO vehicle class IDs:
     - `2`: `car`
     - `3`: `motorcycle`
     - `5`: `bus`
     - `7`: `truck`
   - Computes `total_vehicles` and maps it to congestion status:
     - `0–5`: `"Kosong"` (Emerald Green)
     - `6–15`: `"Normal"` (Amber Yellow)
     - `>15`: `"Macet"` (Crimson Red)

## 4. Frontend Design System & Anti-AI-Slop Rules (`frontend/src/`)

The frontend is built with [Vue 3](https://vuejs.org/) (`<script setup lang="ts">`), [Pinia](https://pinia.vuejs.org/), [Tailwind CSS](https://tailwindcss.com/), [Leaflet.js](https://leafletjs.com/), and [Lucide Vue Next](https://lucide.dev/guide/packages/lucide-vue-next).

### Mandatory Guardrails for Future Contributors:
1. **Strict Zero-Emoji Policy**:
   - Never introduce Unicode emojis in `.vue` templates, TypeScript files, or Leaflet markers.
   - Use `<component>` imports from `lucide-vue-next` for UI elements and inline SVG strings (`SVG_CAMERA`, `SVG_VIDEO_OFF`, `SVG_STAR`, `SVG_PLAY`) inside `MapView.vue` for Leaflet `L.divIcon` markers.
2. **Spider-Man Comic & Tactical Tracker Visual Language**:
   - Surfaces use `#060913` (obsidian halftone), `#0b1120` (dark navy panel), `#111c35` (elevated header), and `#155e95` (retro tracker frame).
   - Borders use `2px solid #000000` or `#1e293b` paired with hard neubrutalist offset shadows (`shadow-comic: 4px 4px 0px #000000`).
   - Typography pairs `Chakra Petch` / `Barlow Condensed` (display headers) with `Plus Jakarta Sans` (body) and `JetBrains Mono` (`tabular-nums` for coordinates, camera indices `#001`, and vehicle counts).
3. **Accessibility & Cleanup**:
   - Every icon-only `<button>` must have an explicit `aria-label`.
   - Every `window.addEventListener` or `Hls` instance must be cleaned up inside `onBeforeUnmount`.
   - All animations respect `@media (prefers-reduced-motion: reduce)` in `frontend/src/style.css`.
