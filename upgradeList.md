# Roadmap & Future Upgrades (`upgradeList.md`)

This document outlines actionable engineering upgrades to scale **SPIDER-WATCH BANDUNG (`cctv-bandung-ai`)** from a single-machine local Windows setup into a high-throughput city-wide traffic intelligence platform.

## 1. Containerization & One-Command Deployment (Docker & Docker Compose)
- **Objective**: Eliminate host Python/Node version mismatches across Windows, Linux, and macOS environments.
- **Implementation**:
  - Create `backend/Dockerfile` based on `python:3.11-slim` with `libgl1` and `libglib2.0-0` pre-installed for headless OpenCV (`opencv-python-headless`) and pre-baked `yolov8n.pt` weights.
  - Create `frontend/Dockerfile` using a multi-stage build (`node:20-alpine` build stage into `nginx:stable-alpine` serving static assets and reverse-proxying `/api` to the FastAPI container).
  - Add `docker-compose.yml` at the monorepo root with health checks and volume mounts for `backend/data/cctv_bandung.json`.

## 2. Multi-Camera Tactical Command Wall (2x2 & 3x3 Grid Mode)
- **Objective**: Allow traffic operators (DISHUB / DISKOMINFO) to monitor 4 to 9 corridors simultaneously (e.g., all `Pasteur`, `Dago`, and `Braga` intersections at once).
- **Implementation**:
  - Extend `ViewMode` in `frontend/src/types/cctv.ts` to include `'grid-4'` (2x2) and `'grid-9'` (3x3).
  - Build `MultiGridPlayer.vue` with intersection-observer lazy pausing (`IntersectionObserver`) so off-screen [hls.js](https://github.com/video-dev/hls.js) instances automatically pause buffer fetching to conserve bandwidth and GPU decoding.

## 3. WebSocket Live Traffic Alerts & Automated Background Patrol
- **Objective**: Proactively alert operators when congestion transitions to `Macet` (>15 vehicles) on priority corridors without waiting for manual button clicks.
- **Implementation**:
  - Add a FastAPI WebSocket endpoint (`WS /api/ws/traffic-alerts`) in `backend/main.py`.
  - Create an async background worker using [APScheduler](https://apscheduler.readthedocs.io/) that samples Favorited cameras every 120 seconds (staggered 1 camera every 5 seconds to keep CPU usage under 15%) and broadcasts real-time congestion events to connected Vue clients.

## 4. Annotated Snapshot Preview with Bounding Boxes
- **Objective**: Display the actual captured CCTV frame with YOLOv8 bounding boxes drawn around detected cars, motorcycles, buses, and trucks inside `TrafficAnalysisModal.vue`.
- **Implementation**:
  - In `backend/vision.py`, call `results[0].plot()` to render bounding boxes onto the numpy frame, encode as compressed WebP (`cv2.imencode('.webp', annotated_frame, [cv2.IMWRITE_WEBP_QUALITY, 75])`), and return a Base64 data URI (`snapshot_base64`) alongside the JSON counts.

## 5. Historical Congestion Time-Series & Heatmap Analytics
- **Objective**: Track peak-hour congestion trends across Bandung neighborhoods and render a temporal heatmap overlay on [OpenStreetMap](https://www.openstreetmap.org/).
- **Implementation**:
  - Persist every `/api/analyze-traffic` result into a lightweight local SQLite database (`backend/data/traffic_history.db`) indexed by `camera_id` and `analyzed_at`.
  - Expose `GET /api/analytics/corridors` to aggregate hourly vehicle counts and visualize congestion heatmaps using `Leaflet.heat`.

## 6. Hardware Acceleration (ONNX Runtime / OpenVINO / DirectML on Windows)
- **Objective**: Cut YOLOv8n inference latency from ~120ms on CPU down to <25ms on Windows laptops with integrated Intel/AMD GPUs or NVIDIA CUDA GPUs.
- **Implementation**:
  - Export `yolov8n.pt` to ONNX format (`yolo export model=yolov8n.pt format=onnx`) and run inference with `onnxruntime-directml` on Windows, which supports any DirectX 12 compatible GPU out of the box without heavy CUDA toolkit installations.
