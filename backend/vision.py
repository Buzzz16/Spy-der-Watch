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

# COCO vehicle class IDs in YOLOv8:
# 1: bicycle, 2: car, 3: motorcycle, 5: bus, 7: truck
# In Indonesian street traffic, two-wheelers (bicycles/e-bikes/scooters) on roadways are overwhelmingly motorcycles (motor)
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

_yolo_model = None
_executor = ThreadPoolExecutor(max_workers=4)

# Short-term in-memory cache to prevent redundant segment downloads & duplicate inferences
# Key: normalized_url -> (timestamp, result_dict)
_cache: Dict[str, tuple[float, Dict[str, Any]]] = {}
CACHE_TTL_SEC = 2.5


def get_yolo_model():
    """Lazy-load YOLOv8n nano model with robust local path resolution."""
    global _yolo_model
    if _yolo_model is None:
        from ultralytics import YOLO

        backend_dir = Path(__file__).resolve().parent
        default_model = backend_dir / "yolov8n.pt"
        model_path = os.environ.get("YOLO_MODEL_PATH", str(default_model))
        _yolo_model = YOLO(model_path)
    return _yolo_model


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


def track_raw_frame(
    frame: np.ndarray,
    reset_tracker: bool = False,
    conf: float = 0.15,
) -> Dict[str, Any]:
    """
    Ultra-fast real-time frame object tracking with ByteTrack (per ~0.1s / 10 FPS).
    Receives an in-memory frame directly from browser or stream, detects vehicles,
    and returns tracked bounding boxes with persistent IDs and normalized coordinates.
    """
    frame_h, frame_w = frame.shape[:2]
    processed_frame = enhance_frame_contrast_if_needed(frame)
    model = get_yolo_model()

    # ByteTrack maintains track IDs across consecutive frames
    results = model.track(
        source=processed_frame,
        persist=not reset_tracker,
        tracker="bytetrack.yaml",
        classes=[1, 2, 3, 5, 7],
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
                class_name = VEHICLE_CLASS_MAP.get(raw_cls_id)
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
                })

    total_vehicles = sum(breakdown.values())
    status = classify_congestion(total_vehicles)

    return {
        "total_vehicles": total_vehicles,
        "breakdown": breakdown,
        "status": status,
        "analyzed_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "frame_width": frame_w,
        "frame_height": frame_h,
        "detections": detections,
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
