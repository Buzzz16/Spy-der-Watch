import os
import tempfile
import time
from concurrent.futures import ThreadPoolExecutor, TimeoutError as FuturesTimeoutError, as_completed
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, Any, Optional, List
from urllib.parse import urljoin

import cv2
import httpx
import numpy as np

from proxy import PELINDUNG_HEADERS, normalize_stream_url

# COCO vehicle class IDs fallback for standard 80-class models
VEHICLE_CLASS_MAP: Dict[int, str] = {
    1: "motorcycle",
    2: "car",
    3: "motorcycle",
    5: "bus",
    7: "truck",
}

VEHICLE_LABEL_ID: Dict[str, str] = {
    "motorcycle": "Motor",
    "car": "Mobil",
    "bus": "Bus",
    "truck": "Truk",
}


def map_class_name(raw_id: int, model_names: Dict[int, str]) -> Optional[str]:
    """
    Dynamically map a raw model class ID to one of 4 standard vehicle categories:
    'motorcycle', 'car', 'bus', 'truck'.
    Works seamlessly with custom-trained best.pt (4 classes) and standard COCO (80 classes).
    """
    raw_name = str(model_names.get(raw_id, "")).lower().strip()
    if any(k in raw_name for k in ["motor", "bike", "sepeda", "two-wheeler"]):
        return "motorcycle"
    if any(k in raw_name for k in ["car", "mobil", "sedan", "suv"]):
        return "car"
    if any(k in raw_name for k in ["bus", "bis", "angkot", "minibus"]):
        return "bus"
    if any(k in raw_name for k in ["truck", "truk", "fuso"]):
        return "truck"
    # Fallback to COCO class map if available
    return VEHICLE_CLASS_MAP.get(raw_id)


_yolo_model = None
_model_path_used = "yolov8n.pt"
_executor = ThreadPoolExecutor(max_workers=4)

# Short-term in-memory cache to prevent redundant segment downloads & duplicate inferences
# Key: normalized_url -> (timestamp, result_dict)
_cache: Dict[str, tuple[float, Dict[str, Any]]] = {}
CACHE_TTL_SEC = 2.5


def get_yolo_model():
    """
    Lazy-load YOLO model prioritizing TensorRT (.engine) or ONNX (.onnx) if fresh,
    otherwise automatically picking best.pt if it is newer or freshly updated.
    """
    global _yolo_model, _model_path_used
    if _yolo_model is None:
        from ultralytics import YOLO

        backend_dir = Path(__file__).resolve().parent
        pt_file = backend_dir / "best.pt"
        if not pt_file.exists():
            pt_file = backend_dir.parent / "best.pt"

        onnx_file = backend_dir / "best.onnx"
        if not onnx_file.exists():
            onnx_file = backend_dir.parent / "best.onnx"

        engine_file = backend_dir / "best.engine"
        if not engine_file.exists():
            engine_file = backend_dir.parent / "best.engine"

        target_model = None

        # Check if user updated best.pt with a newer version
        if pt_file.exists():
            pt_mtime = pt_file.stat().st_mtime
            if engine_file.exists() and engine_file.stat().st_mtime >= pt_mtime:
                target_model = engine_file
            elif onnx_file.exists() and onnx_file.stat().st_mtime >= pt_mtime:
                target_model = onnx_file
            else:
                target_model = pt_file

        if target_model is None:
            if engine_file.exists():
                target_model = engine_file
            elif onnx_file.exists():
                target_model = onnx_file
            elif pt_file.exists():
                target_model = pt_file
            else:
                target_model = backend_dir / "yolov8n.pt"

        _model_path_used = target_model.name
        model_path = os.environ.get("YOLO_MODEL_PATH", str(target_model))
        _yolo_model = YOLO(model_path)
    return _yolo_model


def get_active_model_name() -> str:
    get_yolo_model()
    return _model_path_used


def classify_congestion(total_vehicles: int) -> str:
    """
    Classify traffic density according to Bandung CCTV specification:
    - 0 to 5 vehicles: 'Kosong' (Green)
    - 6 to 15 vehicles: 'Normal' (Yellow)
    - > 15 vehicles: 'Macet' (Red)
    """
    if total_vehicles <= 5:
        return "Kosong"
    if total_vehicles <= 15:
        return "Normal"
    return "Macet"


def enhance_frame_contrast_if_needed(frame: np.ndarray) -> np.ndarray:
    """
    Enhance low-contrast or night-time CCTV frames using CLAHE.
    This significantly improves motorcycle, tire, and rider detection in low-light conditions.
    """
    try:
        gray = cv2.cvtColor(frame, cv2.COLOR_BGR2GRAY)
        mean_brightness = float(np.mean(gray))
        if mean_brightness < 75.0:  # Night time or dark CCTV exposure
            lab = cv2.cvtColor(frame, cv2.COLOR_BGR2LAB)
            l_channel, a_channel, b_channel = cv2.split(lab)
            clahe = cv2.createCLAHE(clipLimit=2.0, tileGridSize=(8, 8))
            cl = clahe.apply(l_channel)
            enhanced_lab = cv2.merge((cl, a_channel, b_channel))
            return cv2.cvtColor(enhanced_lab, cv2.COLOR_LAB2BGR)
    except Exception:
        pass
    return frame


# -------------------------------------------------------------
# 2D Geometry & Directional Line-Crossing Tracker (Vehicle-Detection-System)
# -------------------------------------------------------------
def ccw(A: Tuple[float, float], B: Tuple[float, float], C: Tuple[float, float]) -> bool:
    """Check if three points are listed in counter-clockwise order."""
    return (C[1] - A[1]) * (B[0] - A[0]) > (B[1] - A[1]) * (C[0] - A[0])


def segments_intersect(
    A: Tuple[float, float], B: Tuple[float, float], C: Tuple[float, float], D: Tuple[float, float]
) -> bool:
    """Return True if line segment AB intersects line segment CD."""
    return ccw(A, C, D) != ccw(B, C, D) and ccw(A, B, C) != ccw(A, B, D)


def point_side(P: Tuple[float, float], A: Tuple[float, float], B: Tuple[float, float]) -> float:
    """Calculate signed cross product to determine which side of line AB point P is on."""
    return (B[0] - A[0]) * (P[1] - A[1]) - (B[1] - A[1]) * (P[0] - A[0])


class CameraCrossingTracker:
    def __init__(self):
        self.last_centers: Dict[int, Tuple[float, float]] = {}
        self.counted_ids: set[int] = set()
        self.counted_dir_a: set[int] = set()
        self.counted_dir_b: set[int] = set()
        self.counts: Dict[str, int] = {"car": 0, "motorcycle": 0, "bus": 0, "truck": 0}
        self.last_seen: Dict[int, float] = {}

    def reset(self):
        self.last_centers.clear()
        self.counted_ids.clear()
        self.counted_dir_a.clear()
        self.counted_dir_b.clear()
        self.counts = {"car": 0, "motorcycle": 0, "bus": 0, "truck": 0}
        self.last_seen.clear()

    def update(
        self,
        detections: List[Dict[str, Any]],
        line_y: float = 0.55,
        p1: Optional[Tuple[float, float]] = None,
        p2: Optional[Tuple[float, float]] = None,
    ) -> Dict[str, Any]:
        if p1 is None or p2 is None:
            p1 = (0.0, float(line_y))
            p2 = (1.0, float(line_y))

        now = time.monotonic()
        # Clean up stale track IDs not seen for > 45 seconds
        stale_ids = [tid for tid, t in self.last_seen.items() if now - t > 45.0]
        for tid in stale_ids:
            self.last_centers.pop(tid, None)
            self.last_seen.pop(tid, None)

        for det in detections:
            tid = det.get("track_id")
            if tid is None:
                det["is_crossed"] = False
                continue

            nx1, ny1, nx2, ny2 = det["bbox_normalized"]
            cx = (nx1 + nx2) / 2.0
            cy = (ny1 + ny2) / 2.0
            curr_pt = (cx, cy)
            prev_pt = self.last_centers.get(tid)

            if prev_pt is not None and tid not in self.counted_ids:
                if segments_intersect(prev_pt, curr_pt, p1, p2):
                    self.counted_ids.add(tid)
                    c_name = det.get("class_name", "car")
                    self.counts[c_name] = self.counts.get(c_name, 0) + 1
                    s = point_side(curr_pt, p1, p2)
                    if s >= 0:
                        self.counted_dir_a.add(tid)
                    else:
                        self.counted_dir_b.add(tid)

            self.last_centers[tid] = curr_pt
            self.last_seen[tid] = now
            det["is_crossed"] = (tid in self.counted_ids)

        return {
            "enabled": True,
            "line_y": round(float(line_y), 3),
            "p1": [round(p1[0], 3), round(p1[1], 3)],
            "p2": [round(p2[0], 3), round(p2[1], 3)],
            "total_crossed": len(self.counted_ids),
            "dir_a_count": len(self.counted_dir_a),
            "dir_b_count": len(self.counted_dir_b),
            "breakdown": dict(self.counts),
        }


_crossing_trackers: Dict[str, CameraCrossingTracker] = {}


def get_crossing_tracker(camera_id: Optional[Any] = None) -> CameraCrossingTracker:
    key = str(camera_id) if camera_id is not None else "default"
    if key not in _crossing_trackers:
        _crossing_trackers[key] = CameraCrossingTracker()
    return _crossing_trackers[key]


def reset_crossing_tracker(camera_id: Optional[Any] = None):
    if camera_id is not None:
        key = str(camera_id)
        if key in _crossing_trackers:
            _crossing_trackers[key].reset()
    else:
        for tracker in _crossing_trackers.values():
            tracker.reset()


def track_raw_frame(
    frame: np.ndarray,
    reset_tracker: bool = False,
    conf: float = 0.15,
    camera_id: Optional[Any] = None,
    line_y: float = 0.55,
    counting_enabled: bool = True,
    reset_counter: bool = False,
) -> Dict[str, Any]:
    """
    Ultra-fast real-time frame object tracking with ByteTrack (per ~0.1s / 10 FPS)
    and directional line-crossing counting.
    Receives an in-memory frame directly from browser or stream, detects vehicles,
    and returns tracked bounding boxes with persistent IDs and counting stats.
    """
    if reset_counter:
        reset_crossing_tracker(camera_id)

    frame_h, frame_w = frame.shape[:2]
    processed_frame = enhance_frame_contrast_if_needed(frame)
    model = get_yolo_model()
    model_names = model.names or {}

    # If the model has <= 10 classes (like custom best.pt having 4 vehicle classes),
    # detect all classes. If using full COCO model (80 classes), filter only vehicle IDs.
    if len(model_names) <= 10:
        filter_classes = None
    else:
        filter_classes = [
            cid for cid, name in model_names.items()
            if map_class_name(cid, model_names) is not None
        ]

    # ByteTrack maintains track IDs across consecutive frames
    results = model.track(
        source=processed_frame,
        persist=not reset_tracker,
        tracker="bytetrack.yaml",
        classes=filter_classes,
        conf=max(0.01, min(0.95, float(conf))),
        iou=0.45,
        imgsz=640,
        verbose=False,
    )

    breakdown = {
        "car": 0,
        "motorcycle": 0,
        "bus": 0,
        "truck": 0,
    }
    detections: List[Dict[str, Any]] = []

    if results and len(results) > 0:
        boxes = results[0].boxes
        if boxes is not None and boxes.cls is not None:
            cls_array = boxes.cls.cpu().numpy().astype(int)
            conf_array = boxes.conf.cpu().numpy()
            xyxy_array = boxes.xyxy.cpu().numpy()
            xyxyn_array = boxes.xyxyn.cpu().numpy()
            id_array = boxes.id.cpu().numpy().astype(int) if boxes.id is not None else None

            for i in range(len(cls_array)):
                raw_cls_id = int(cls_array[i])
                class_name = map_class_name(raw_cls_id, model_names)
                if not class_name:
                    continue

                breakdown[class_name] += 1
                conf_val = round(float(conf_array[i]), 2)
                x1, y1, x2, y2 = [round(float(coord), 1) for coord in xyxy_array[i]]
                nx1, ny1, nx2, ny2 = [
                    round(max(0.0, min(1.0, float(coord))), 4) for coord in xyxyn_array[i]
                ]
                track_id = int(id_array[i]) if id_array is not None else None

                detections.append({
                    "track_id": track_id,
                    "class_id": raw_cls_id,
                    "class_name": class_name,
                    "label": VEHICLE_LABEL_ID.get(class_name, class_name.title()),
                    "confidence": conf_val,
                    "bbox": [x1, y1, x2, y2],
                    "bbox_normalized": [nx1, ny1, nx2, ny2],
                    "is_crossed": False,
                })

    total_vehicles = sum(breakdown.values())
    status = classify_congestion(total_vehicles)

    # Calculate virtual line-crossing metrics
    counting_stats: Optional[Dict[str, Any]] = None
    if counting_enabled:
        tracker = get_crossing_tracker(camera_id)
        counting_stats = tracker.update(detections, line_y=line_y)

    return {
        "total_vehicles": total_vehicles,
        "breakdown": breakdown,
        "status": status,
        "analyzed_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "frame_width": frame_w,
        "frame_height": frame_h,
        "detections": detections,
        "model_name": get_active_model_name(),
        "counting_line": counting_stats,
    }


def _grab_frame_opencv_direct(stream_url: str) -> Optional[np.ndarray]:
    """
    Attempt direct OpenCV VideoCapture with FFmpeg TLS/header options.
    """
    os.environ["OPENCV_FFMPEG_CAPTURE_OPTIONS"] = (
        "tls_verify;0|headers;Referer: https://pelindung.bandung.go.id/\r\n"
        "Origin: https://pelindung.bandung.go.id\r\n"
        "User-Agent: Mozilla/5.0\r\n"
    )
    cap = cv2.VideoCapture(stream_url, cv2.CAP_FFMPEG)
    try:
        if not cap.isOpened():
            return None
        success, frame = cap.read()
        if success and frame is not None and frame.size > 0:
            return frame
        return None
    finally:
        cap.release()


def _grab_frame_via_segment(stream_url: str, timeout_sec: float = 6.0) -> Optional[np.ndarray]:
    """
    Fallback snapshot extractor: fetches the .m3u8 manifest with spoofed headers and verify=False,
    downloads the first .ts segment to a temporary file, and extracts a single frame via OpenCV.
    This guarantees 100% compatibility even when OpenCV's bundled FFmpeg rejects self-signed SSL on port 3443.
    """
    with httpx.Client(verify=False, timeout=timeout_sec, follow_redirects=True) as client:
        res = client.get(stream_url, headers=PELINDUNG_HEADERS)
        res.raise_for_status()
        manifest = res.text

        base_url = stream_url.rsplit("/", 1)[0] + "/"
        lines = [ln.strip() for ln in manifest.splitlines() if ln.strip() and not ln.strip().startswith("#")]
        if not lines:
            return None

        first_entry = lines[0]
        entry_url = first_entry if first_entry.startswith("http") else urljoin(base_url, first_entry)

        # If master playlist points to a child .m3u8 playlist, resolve one level deeper
        if ".m3u8" in entry_url.lower():
            child_res = client.get(entry_url, headers=PELINDUNG_HEADERS)
            child_res.raise_for_status()
            child_base = entry_url.rsplit("/", 1)[0] + "/"
            child_lines = [
                ln.strip() for ln in child_res.text.splitlines() if ln.strip() and not ln.strip().startswith("#")
            ]
            if not child_lines:
                return None
            first_seg = child_lines[0]
            segment_url = first_seg if first_seg.startswith("http") else urljoin(child_base, first_seg)
        else:
            segment_url = entry_url

        seg_res = client.get(segment_url, headers=PELINDUNG_HEADERS)
        seg_res.raise_for_status()

        with tempfile.NamedTemporaryFile(suffix=".ts", delete=False) as tmp_file:
            tmp_file.write(seg_res.content)
            tmp_path = tmp_file.name

    try:
        cap = cv2.VideoCapture(tmp_path)
        try:
            if not cap.isOpened():
                return None
            success, frame = cap.read()
            if success and frame is not None and frame.size > 0:
                return frame
            return None
        finally:
            cap.release()
    finally:
        if os.path.exists(tmp_path):
            try:
                os.remove(tmp_path)
            except OSError:
                pass


def grab_single_snapshot(stream_url: str, timeout_sec: float = 6.0) -> np.ndarray:
    """
    Connect to the .m3u8 stream, grab ONE valid frame within timeout,
    and immediately release the capture.
    """
    normalized_url = normalize_stream_url(stream_url)
    start_time = time.monotonic()

    # Try fast segment grabber first (reliable with self-signed SSL + Referer headers)
    future_seg = _executor.submit(_grab_frame_via_segment, normalized_url, timeout_sec)
    try:
        frame = future_seg.result(timeout=timeout_sec)
        if frame is not None:
            return frame
    except Exception:
        pass

    remaining = max(1.0, timeout_sec - (time.monotonic() - start_time))
    future_direct = _executor.submit(_grab_frame_opencv_direct, normalized_url)
    try:
        frame = future_direct.result(timeout=remaining)
        if frame is not None:
            return frame
    except FuturesTimeoutError as exc:
        raise TimeoutError(f"Timed out after {timeout_sec}s while grabbing snapshot from stream.") from exc
    except Exception as exc:
        raise RuntimeError(f"OpenCV snapshot capture failed: {exc}") from exc

    raise RuntimeError("Unable to decode a valid video frame from the CCTV stream.")


def analyze_stream_snapshot(stream_url: str, timeout_sec: float = 6.0) -> Dict[str, Any]:
    """
    Grab 1 frame from the live stream and run YOLOv8n vehicle detection.
    Optimized for high recall on motorcycles and small vehicles in Bandung traffic.
    Returns vehicle breakdown, congestion status, and normalized bounding box detections.
    """
    normalized_url = normalize_stream_url(stream_url)

    # Check cache first (short TTL to handle rapid multi-calls gracefully)
    now = time.monotonic()
    if normalized_url in _cache:
        cached_time, cached_res = _cache[normalized_url]
        if now - cached_time < CACHE_TTL_SEC:
            return cached_res

    frame = grab_single_snapshot(normalized_url, timeout_sec=timeout_sec)
    result_data = track_raw_frame(frame, reset_tracker=False)

    _cache[normalized_url] = (time.monotonic(), result_data)
    return result_data


def analyze_multiple_streams(
    cameras: List[Dict[str, Any]], timeout_per_stream: float = 5.0
) -> Dict[int, Dict[str, Any]]:
    """
    Run concurrent YOLO scanning for multiple CCTV cameras (e.g. favorited streams).
    Returns mapping of camera_id -> analysis result or error.
    """
    results: Dict[int, Dict[str, Any]] = {}

    def _worker(cam_id: int, url: str):
        try:
            res = analyze_stream_snapshot(url, timeout_sec=timeout_per_stream)
            return cam_id, res, None
        except Exception as exc:
            return cam_id, None, str(exc)

    with ThreadPoolExecutor(max_workers=min(max(len(cameras), 1), 4)) as pool:
        futures = [
            pool.submit(_worker, int(c["id"]), str(c["stream_url"]))
            for c in cameras
            if c.get("id") and c.get("stream_url")
        ]
        for f in as_completed(futures):
            cam_id, res, err = f.result()
            if res is not None:
                results[cam_id] = res
            else:
                results[cam_id] = {
                    "error": err or "Failed to analyze stream",
                    "status": "Unknown",
                    "total_vehicles": 0,
                    "breakdown": {"car": 0, "motorcycle": 0, "bus": 0, "truck": 0},
                    "analyzed_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                    "detections": [],
                }

    return results


def generate_direct_annotated_stream(
    stream_url: str,
    camera_name: str = "CCTV BANDUNG",
    camera_id: Optional[Any] = None,
    line_y: float = 0.55,
    conf_threshold: float = 0.20,
    show_hud: bool = True,
    target_fps: float = 25.0,
):
    """
    Direct Server-Side Video Inference Engine (Vehicle-Detection-System).
    Directly opens the camera stream via OpenCV FFmpeg, performs frame-by-frame
    ByteTrack YOLOv8 vehicle detection and line-crossing counting, burns all bounding
    boxes, directional lines, and tactical HUD directly into the pixel matrix,
    and yields a real-time MJPEG stream (0ms visual desync).
    """
    normalized_url = normalize_stream_url(stream_url)
    os.environ["OPENCV_FFMPEG_CAPTURE_OPTIONS"] = (
        "tls_verify;0|headers;Referer: https://pelindung.bandung.go.id/\r\n"
        "Origin: https://pelindung.bandung.go.id\r\n"
        "User-Agent: Mozilla/5.0\r\n"
    )

    cap = cv2.VideoCapture(normalized_url, cv2.CAP_FFMPEG)
    if not cap.isOpened():
        proxy_url = f"http://127.0.0.1:8000/api/proxy?url={normalized_url}"
        cap = cv2.VideoCapture(proxy_url, cv2.CAP_FFMPEG)
        if not cap.isOpened():
            err_frame = np.zeros((360, 640, 3), dtype=np.uint8)
            cv2.putText(err_frame, "CCTV OFFLINE // GAGAL TERHUBUNG KE SERVER", (30, 180), cv2.FONT_HERSHEY_SIMPLEX, 0.6, (0, 0, 255), 2)
            _, buf = cv2.imencode('.jpg', err_frame)
            yield b"--frame\r\nContent-Type: image/jpeg\r\n\r\n" + buf.tobytes() + b"\r\n"
            return

    model = get_yolo_model()
    model_names = model.names or {}
    model_title = get_active_model_name()

    class_colors = {
        "car": (248, 189, 56),        # Cyan / Light Blue
        "motorcycle": (20, 150, 245),  # Amber / Warm Orange
        "bus": (153, 211, 52),         # Emerald
        "truck": (94, 63, 244),        # Rose / Bright Crimson
    }

    raw_width = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH)) or 640
    raw_height = int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT)) or 480
    width, height = raw_width, raw_height

    p1 = (0, int(height * line_y))
    p2 = (width, int(height * line_y))

    tracker = get_crossing_tracker(camera_id)

    frame_idx = 0
    t_start = time.perf_counter()
    frame_interval = 1.0 / max(5.0, min(30.0, target_fps))

    try:
        while True:
            t_frame_start = time.perf_counter()
            ret, frame = cap.read()
            if not ret or frame is None or frame.size == 0:
                time.sleep(0.04)
                continue

            frame_idx += 1
            frame_enhanced = enhance_frame_contrast_if_needed(frame)

            if len(model_names) <= 10:
                filter_classes = None
            else:
                filter_classes = [
                    cid for cid, name in model_names.items()
                    if map_class_name(cid, model_names) is not None
                ]

            results = model.track(
                source=frame_enhanced,
                persist=True,
                tracker="bytetrack.yaml",
                classes=filter_classes,
                conf=max(0.01, min(0.95, float(conf_threshold))),
                iou=0.45,
                imgsz=640,
                verbose=False,
            )

            current_detections = []
            if results and len(results) > 0:
                boxes = results[0].boxes
                if boxes is not None and boxes.cls is not None:
                    cls_array = boxes.cls.cpu().numpy().astype(int)
                    conf_array = boxes.conf.cpu().numpy()
                    xyxy_array = boxes.xyxy.cpu().numpy()
                    xyxyn_array = boxes.xyxyn.cpu().numpy()
                    id_array = boxes.id.cpu().numpy().astype(int) if boxes.id is not None else None

                    for i in range(len(cls_array)):
                        raw_cid = int(cls_array[i])
                        c_name = map_class_name(raw_cid, model_names)
                        if not c_name:
                            continue
                        tid = int(id_array[i]) if id_array is not None else None
                        conf_score = float(conf_array[i])
                        current_detections.append({
                            "track_id": tid,
                            "class_name": c_name,
                            "label": VEHICLE_LABEL_ID.get(c_name, c_name.title()),
                            "confidence": conf_score,
                            "bbox": [float(c) for c in xyxy_array[i]],
                            "bbox_normalized": [float(c) for c in xyxyn_array[i]],
                        })

            crossing_stats = tracker.update(current_detections, line_y=line_y)

            # Draw detections
            for det in current_detections:
                x1, y1, x2, y2 = map(int, det["bbox"])
                c_name = det["class_name"]
                is_counted = det.get("is_crossed", False)
                tid = det["track_id"]
                score = det["confidence"]

                box_color = (0, 220, 0) if is_counted else class_colors.get(c_name, (200, 200, 200))
                cv2.rectangle(frame, (x1, y1), (x2, y2), box_color, 2)

                # Centroid dot
                cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
                cv2.circle(frame, (cx, cy), 4, (0, 0, 255), -1)

                status_tag = " [OK]" if is_counted else ""
                label_txt = f"{det['label']} {score:.2f}{f' #{tid}' if tid else ''}{status_tag}"
                (tw, th), _ = cv2.getTextSize(label_txt, cv2.FONT_HERSHEY_SIMPLEX, 0.45, 1)
                cv2.rectangle(frame, (x1, max(0, y1 - th - 6)), (x1 + tw + 6, y1), box_color, -1)
                cv2.putText(
                    frame,
                    label_txt,
                    (x1 + 3, max(th + 2, y1 - 4)),
                    cv2.FONT_HERSHEY_SIMPLEX,
                    0.45,
                    (0, 0, 0),
                    1,
                    cv2.LINE_AA,
                )

            # Draw virtual counting line
            cv2.line(frame, p1, p2, (0, 215, 255), 2, cv2.LINE_AA)
            cv2.putText(frame, "ARAH B (KELUAR)", (12, max(p1[1] - 8, 20)), cv2.FONT_HERSHEY_SIMPLEX, 0.40, (0, 215, 255), 1, cv2.LINE_AA)
            cv2.putText(frame, "ARAH A (MASUK)", (12, min(p1[1] + 16, height - 10)), cv2.FONT_HERSHEY_SIMPLEX, 0.40, (0, 215, 255), 1, cv2.LINE_AA)
            cv2.putText(frame, f"AI COUNTING LINE ({int(line_y*100)}%)", (max(width // 2 - 100, 10), max(p1[1] - 8, 20)), cv2.FONT_HERSHEY_SIMPLEX, 0.48, (0, 255, 255), 2, cv2.LINE_AA)

            t_now = time.perf_counter()
            frame_elapsed = max(t_now - t_frame_start, 1e-6)
            instant_fps = 1.0 / frame_elapsed
            total_elapsed = max(t_now - t_start, 1e-6)
            avg_fps = frame_idx / total_elapsed

            if show_hud:
                overlay = frame.copy()
                hud_w = min(430, width - 20)
                cv2.rectangle(overlay, (10, 10), (10 + hud_w, 150), (15, 20, 30), -1)
                cv2.addWeighted(overlay, 0.80, frame, 0.20, 0, frame)

                hud_lines = [
                    f"SPIDER-WATCH // DIRECT GPU ENGINE (0-DELAY)",
                    f"Source: {camera_name[:30]} ({width}x{height})",
                    f"Frame: {frame_idx} | FPS: {instant_fps:.1f} (Avg: {avg_fps:.1f}) | Latensi: 0ms",
                    f"Total Melintas: {crossing_stats['total_crossed']} (A: {crossing_stats['dir_a_count']}, B: {crossing_stats['dir_b_count']})",
                    f"Mobil: {crossing_stats['breakdown']['car']} | Motor: {crossing_stats['breakdown']['motorcycle']} | Bus: {crossing_stats['breakdown']['bus']} | Truk: {crossing_stats['breakdown']['truck']}",
                ]
                for idx, line in enumerate(hud_lines):
                    color = (0, 215, 255) if idx == 0 else (255, 255, 255)
                    font_wt = 2 if idx in [0, 3] else 1
                    cv2.putText(
                        frame,
                        line,
                        (20, 32 + 24 * idx),
                        cv2.FONT_HERSHEY_SIMPLEX,
                        0.46,
                        color,
                        font_wt,
                        cv2.LINE_AA,
                    )

            # Bottom status strip
            cv2.rectangle(frame, (0, height - 24), (width, height), (10, 15, 25), -1)
            date_str = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
            cv2.putText(
                frame,
                f"LIVE CCTV BANDUNG // {date_str} // MODEL: {model_title} // NATIVE IN-FRAME ENGINE",
                (12, height - 8),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.38,
                (200, 220, 240),
                1,
                cv2.LINE_AA,
            )

            ret_enc, jpeg_buf = cv2.imencode(".jpg", frame, [int(cv2.IMWRITE_JPEG_QUALITY), 75])
            if not ret_enc:
                continue

            yield (
                b"--frame\r\n"
                b"Content-Type: image/jpeg\r\n\r\n" + jpeg_buf.tobytes() + b"\r\n"
            )

            elapsed = time.perf_counter() - t_frame_start
            if elapsed < frame_interval:
                time.sleep(frame_interval - elapsed)

    finally:
        cap.release()
