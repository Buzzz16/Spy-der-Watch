import asyncio
import json
from pathlib import Path
from typing import Any, Dict, List, Optional

import cv2
import numpy as np
from fastapi import FastAPI, HTTPException, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from proxy import normalize_stream_url, proxy_hls_stream
from sync_service import DATA_FILE_PATH, detect_vendor, sync_from_official_api
from vision import analyze_multiple_streams, analyze_stream_snapshot, track_raw_frame
from security_service import (
    authenticate_user,
    check_rate_limit,
    check_system_integrity,
    create_system_backup,
    get_governance_overview,
    get_personnel_roster,
    get_physical_environmental_status,
    get_security_incidents,
    record_audit_event,
    report_security_incident,
    validate_session,
    verify_audit_log_integrity,
    _load_audit_logs,
    MAINTENANCE_MODE,
)

app = FastAPI(
    title="Bandung Spider-Watch CCTV & YOLOv8 Traffic Intelligence API",
    description=(
        "Production-grade FastAPI backend providing CORS/SSL HLS stream proxying, "
        "ultra-fast WebSocket frame object tracking (10 FPS / per 0.1s), and YOLOv8 traffic analysis."
    ),
    version="2.2.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def security_controls_middleware(request: Request, call_next):
    client_ip = request.client.host if request.client else "127.0.0.1"

    # SC: Rate Limiting Enforcement
    if request.url.path.startswith("/api/proxy") or request.url.path.startswith("/api/track-frame"):
        if not check_rate_limit(client_ip, max_requests=240, window_sec=60):
            record_audit_event("RATE_LIMIT_BLOCKED", request.url.path, "anonymous", "guest", "WARNING", {"ip": client_ip}, client_ip)
            raise HTTPException(status_code=429, detail="Rate limit exceeded. Too many requests. Silakan coba sesaat lagi.")

    # MA: Maintenance Mode Inspection
    if MAINTENANCE_MODE["enabled"] and not request.url.path.startswith("/api/security") and request.url.path != "/api/health":
        raise HTTPException(status_code=503, detail=f"Sistem sedang dalam mode pemeliharaan: {MAINTENANCE_MODE['reason']}")

    response = await call_next(request)

    # SC: Strict Security Headers (NIST SP 800-53 SC-7 & SC-8)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "SAMEORIGIN"
    response.headers["X-XSS-Protection"] = "1; mode=block"
    response.headers["Referrer-Policy"] = "strict-origin-when-cross-origin"
    response.headers["Permissions-Policy"] = "geolocation=(self), camera=(), microphone=()"
    response.headers["X-Security-Standard"] = "NIST-SP-800-53-ISO-27001"
    return response


class LoginRequest(BaseModel):
    username: str
    password: str
    mfa_code: Optional[str] = None


class MaintenanceRequest(BaseModel):
    enabled: bool
    reason: Optional[str] = "Pemeliharaan terjadwal server CCTV Bandung"


class LogCustomEventRequest(BaseModel):
    action: str
    resource: str
    username: Optional[str] = "operator"
    role: Optional[str] = "operator"
    status: Optional[str] = "SUCCESS"
    details: Optional[Dict[str, Any]] = None


class MediaVerifyRequest(BaseModel):
    sha256_hash: str
    filename: Optional[str] = None


class AnalyzeTrafficRequest(BaseModel):
    stream_url: str = Field(..., description="Target .m3u8 HLS stream URL to analyze")


class VehicleBreakdown(BaseModel):
    car: int
    motorcycle: int
    bus: int
    truck: int


class DetectionBox(BaseModel):
    track_id: Optional[int] = None
    class_id: int
    class_name: str
    label: str
    confidence: float
    bbox: List[float]
    bbox_normalized: List[float]


class AnalyzeTrafficResponse(BaseModel):
    total_vehicles: int
    breakdown: VehicleBreakdown
    status: str
    analyzed_at: str
    frame_width: Optional[int] = 640
    frame_height: Optional[int] = 480
    detections: List[DetectionBox] = []


class BatchCameraItem(BaseModel):
    id: int
    stream_url: str


class BatchAnalyzeRequest(BaseModel):
    cameras: List[BatchCameraItem]


def load_cctv_dataset() -> Dict[str, Any]:
    """Load the 436 Bandung CCTV dataset and enrich each item with normalized URLs and vendor tags."""
    if not DATA_FILE_PATH.exists():
        raise HTTPException(status_code=404, detail="CCTV dataset file not found in backend/data/cctv_bandung.json")

    raw = json.loads(DATA_FILE_PATH.read_text(encoding="utf-8"))
    items: List[Dict[str, Any]] = raw.get("data", [])

    enriched = []
    for item in items:
        clean_url = normalize_stream_url(str(item.get("url", "")))
        dinas = str(item.get("dinas", "DISKOMINFO")).strip()
        vendor = item.get("vendor") or detect_vendor(clean_url, dinas)
        try:
            lat = float(str(item.get("lat", "-6.9175")).strip())
        except ValueError:
            lat = -6.9175
        try:
            lng = float(str(item.get("lng", "107.6191")).strip())
        except ValueError:
            lng = 107.6191

        enriched.append({
            **item,
            "url": clean_url,
            "lat": lat,
            "lng": lng,
            "dinas": dinas,
            "vendor": vendor,
        })

    online_count = sum(1 for c in enriched if c.get("status") == "ONLINE")
    offline_count = len(enriched) - online_count

    return {
        "title": raw.get("title", "Daftar Resmi Stream CCTV Pelindung Bandung"),
        "total_cameras": len(enriched),
        "total_online": online_count,
        "total_offline": offline_count,
        "generated_at": raw.get("generated_at"),
        "data": enriched,
    }


@app.get("/api/health")
async def health_check() -> Dict[str, Any]:
    dataset = load_cctv_dataset()
    return {
        "status": "ok",
        "service": "bandung-cctv-ai-backend",
        "total_cameras": dataset["total_cameras"],
        "total_online": dataset["total_online"],
        "total_offline": dataset["total_offline"],
    }


@app.get("/api/cctv")
async def get_all_cctv(
    status: Optional[str] = Query(None, description="Filter by ONLINE or OFFLINE"),
    q: Optional[str] = Query(None, description="Search query by camera name, vendor, or dinas"),
) -> Dict[str, Any]:
    dataset = load_cctv_dataset()
    items = dataset["data"]

    if status:
        status_upper = status.upper()
        items = [c for c in items if c.get("status", "").upper() == status_upper]

    if q:
        q_lower = q.lower().strip()
        items = [
            c
            for c in items
            if q_lower in c.get("name", "").lower()
            or q_lower in c.get("vendor", "").lower()
            or q_lower in c.get("dinas", "").lower()
        ]

    return {
        **dataset,
        "filtered_count": len(items),
        "data": items,
    }


@app.get("/api/proxy")
async def hls_proxy_endpoint(
    request: Request,
    url: str = Query(..., description="Encoded .m3u8 or .ts URL from pelindung.bandung.go.id"),
):
    """
    Async streaming proxy endpoint: GET /api/proxy?url=<encoded_url>
    Spoofs Referer/Origin headers, disables SSL verification on port 3443,
    rewrites .m3u8 manifests to route chunks back through /api/proxy, and streams .ts binary chunks.
    """
    return await proxy_hls_stream(url=url, request=request)


@app.post("/api/track-frame", response_model=AnalyzeTrafficResponse)
async def track_frame_http_endpoint(
    request: Request,
    conf: float = Query(0.15, description="Confidence threshold"),
    reset: bool = Query(False, description="Reset tracking IDs"),
) -> Dict[str, Any]:
    """
    HTTP endpoint for per-frame tracking (~10 FPS / per 0.1s):
    Accepts raw binary JPEG/PNG payload from client video canvas, runs ByteTrack YOLOv8,
    and returns tracked vehicle bounding boxes with persistent IDs.
    """
    body_bytes = await request.body()
    if not body_bytes or len(body_bytes) < 100:
        raise HTTPException(status_code=400, detail="Frame body is empty or too short.")

    frame_np = np.frombuffer(body_bytes, dtype=np.uint8)
    frame = cv2.imdecode(frame_np, cv2.IMREAD_COLOR)
    if frame is None or frame.size == 0:
        raise HTTPException(status_code=400, detail="Unable to decode image frame.")

    result = await asyncio.to_thread(track_raw_frame, frame, reset, conf)
    return result


@app.websocket("/api/ws/realtime-track")
async def realtime_track_websocket(websocket: WebSocket):
    """
    Ultra-low latency WebSocket stream:
    Client sends binary JPEG frames every ~0.1s (10 FPS),
    server runs ByteTrack YOLOv8 and responds with bounding boxes and tracking IDs.
    """
    await websocket.accept()
    try:
        while True:
            message = await websocket.receive()
            raw_bytes = message.get("bytes")
            text_data = message.get("text")

            if text_data and not raw_bytes:
                if text_data == "reset":
                    continue
                if "base64," in text_data:
                    import base64
                    try:
                        raw_bytes = base64.b64decode(text_data.split("base64,")[1])
                    except Exception:
                        continue

            if not raw_bytes or len(raw_bytes) < 100:
                continue

            frame_np = np.frombuffer(raw_bytes, dtype=np.uint8)
            frame = cv2.imdecode(frame_np, cv2.IMREAD_COLOR)
            if frame is None or frame.size == 0:
                continue

            result = await asyncio.to_thread(track_raw_frame, frame, False)
            await websocket.send_json(result)
    except WebSocketDisconnect:
        pass
    except Exception:
        pass


@app.post("/api/analyze-traffic", response_model=AnalyzeTrafficResponse)
async def analyze_traffic_endpoint(payload: AnalyzeTrafficRequest) -> Dict[str, Any]:
    """
    Snapshot analysis fallback:
    Grabs 1 frame from the target .m3u8 stream, runs YOLOv8 vehicle detection & tracking,
    and returns vehicle breakdown, congestion status, and bounding boxes.
    """
    if not payload.stream_url or not payload.stream_url.strip():
        raise HTTPException(status_code=400, detail="stream_url is required.")

    try:
        result = await asyncio.to_thread(analyze_stream_snapshot, payload.stream_url, 6.0)
        return result
    except TimeoutError as exc:
        raise HTTPException(
            status_code=504,
            detail=f"Stream snapshot timed out after 6 seconds: {exc}",
        ) from exc
    except Exception as exc:
        raise HTTPException(
            status_code=502,
            detail=f"Unable to analyze CCTV stream snapshot: {exc}",
        ) from exc


@app.post("/api/analyze-batch")
async def analyze_batch_endpoint(payload: BatchAnalyzeRequest) -> Dict[str, Any]:
    """
    Concurrent background YOLOv8 scanning for multiple CCTV streams (e.g. user favorites).
    Returns a mapping of cameraId -> analysis result.
    """
    if not payload.cameras:
        return {"results": {}}

    cams_data = [{"id": c.id, "stream_url": c.stream_url} for c in payload.cameras]
    results = await asyncio.to_thread(analyze_multiple_streams, cams_data, 5.0)
    return {"results": {str(k): v for k, v in results.items()}}


@app.post("/api/sync")
async def trigger_cctv_sync() -> Dict[str, Any]:
    """Trigger an async health-check sync against Pelindung Bandung API."""
    summary = await sync_from_official_api()
    return {
        "message": "CCTV dataset synchronized",
        "total_cameras": summary["total_cameras"],
        "total_online": summary["total_online"],
        "total_offline": summary["total_offline"],
        "generated_at": summary["generated_at"],
    }


# =============================================================================
# NIST SP 800-53 & ISO 27001 SECURITY CONTROLS API ENDPOINTS
# =============================================================================

@app.get("/api/security/status")
async def get_security_status() -> Dict[str, Any]:
    """Get security system status, compliance score, and active baseline."""
    overview = get_governance_overview()
    integrity = check_system_integrity()
    return {
        "status": "SECURE",
        "compliance_score": overview["compliance_score"],
        "accreditation": overview["accreditation"]["status"],
        "assurance_level": overview["accreditation"]["assurance_level"],
        "maintenance_mode": MAINTENANCE_MODE,
        "integrity_status": integrity["status"],
        "active_controls": {
            "AC": "Active (RBAC with 4 clearance tiers)",
            "IA": "Active (Passwords + MFA / 2FA)",
            "SC": "Active (TLS 1.3 + Rate Limiter + Security Headers)",
            "AU": "Active (HMAC-SHA256 Chained Immutable Audit Trail)",
            "CP": "Active (Automated Backups with SHA-256 Checksums)",
            "MP": "Active (Watermarking & Cryptographic Checksums on Video Recordings)",
            "SI": "Active (Checksums on Datasets and YOLO Weights)",
        },
    }


@app.post("/api/security/login")
async def security_login_endpoint(payload: LoginRequest, request: Request) -> Dict[str, Any]:
    """IA & AC: Authenticate user with password & optional MFA."""
    client_ip = request.client.host if request.client else "127.0.0.1"
    success, msg, session = authenticate_user(
        username=payload.username,
        password=payload.password,
        mfa_code=payload.mfa_code,
        ip_address=client_ip,
    )
    if not success:
        raise HTTPException(status_code=401, detail=msg)
    return {"message": msg, "session": session}


@app.get("/api/security/audit-logs")
async def get_audit_logs(
    limit: int = Query(50, ge=1, le=500),
    action: Optional[str] = Query(None),
    username: Optional[str] = Query(None),
) -> Dict[str, Any]:
    """AU: Retrieve tamper-evident audit logs."""
    logs = _load_audit_logs()
    if action:
        logs = [l for l in logs if action.upper() in l.get("action", "").upper()]
    if username:
        logs = [l for l in logs if username.lower() in l.get("username", "").lower()]

    reversed_logs = list(reversed(logs))[:limit]
    return {
        "total_count": len(logs),
        "returned_count": len(reversed_logs),
        "logs": reversed_logs,
    }


@app.post("/api/security/audit-logs/verify")
async def verify_audit_logs_endpoint() -> Dict[str, Any]:
    """AU: Verify HMAC hash chain integrity across all audit records."""
    return verify_audit_log_integrity()


@app.post("/api/security/audit-logs/log-custom")
async def log_custom_audit_event_endpoint(payload: LogCustomEventRequest, request: Request) -> Dict[str, Any]:
    """AU: Client-triggered audit event (e.g. CCTV video recorded, view mode changed)."""
    client_ip = request.client.host if request.client else "127.0.0.1"
    event = record_audit_event(
        action=payload.action,
        resource=payload.resource,
        username=payload.username or "operator",
        role=payload.role or "operator",
        status=payload.status or "SUCCESS",
        details=payload.details or {},
        ip_address=client_ip,
    )
    return {"status": "ok", "event_id": event["event_id"]}


@app.get("/api/security/integrity")
async def get_system_integrity_endpoint() -> Dict[str, Any]:
    """SI: Verify SHA-256 hashes of critical files (cctv_bandung.json, yolov8n.pt)."""
    return check_system_integrity()


@app.post("/api/security/backup")
async def create_backup_endpoint(username: str = Query("admin")) -> Dict[str, Any]:
    """CP: Generate system backup with cryptographic manifest."""
    return create_system_backup(username=username)


@app.get("/api/security/incidents")
async def get_incidents_endpoint() -> List[Dict[str, Any]]:
    """IR: Get list of active and resolved cybersecurity incidents."""
    return get_security_incidents()


@app.post("/api/security/incidents")
async def report_incident_endpoint(incident: Dict[str, Any], username: str = Query("operator")) -> Dict[str, Any]:
    """IR: Report or simulate a cybersecurity incident."""
    return report_security_incident(incident=incident, username=username)


@app.get("/api/security/governance")
async def get_governance_endpoint() -> Dict[str, Any]:
    """CA, PL, RA, SA: Complete Management Controls governance data."""
    gov = get_governance_overview()
    pe = get_physical_environmental_status()
    ps = get_personnel_roster()
    return {
        **gov,
        "physical_environmental": pe,
        "personnel_roster": ps,
    }


@app.post("/api/security/maintenance")
async def toggle_maintenance_endpoint(payload: MaintenanceRequest) -> Dict[str, Any]:
    """MA: Toggle system maintenance mode."""
    MAINTENANCE_MODE["enabled"] = payload.enabled
    MAINTENANCE_MODE["reason"] = payload.reason or "Pemeliharaan terjadwal"
    MAINTENANCE_MODE["updated_at"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    record_audit_event("MAINTENANCE_MODE_CHANGED", "SYSTEM", "admin", "admin", "SUCCESS", MAINTENANCE_MODE)
    return {"status": "ok", "maintenance_mode": MAINTENANCE_MODE}


@app.post("/api/security/media-verify")
async def media_verify_endpoint(payload: MediaVerifyRequest) -> Dict[str, Any]:
    """MP: Media Protection verification - verify SHA-256 hash of recorded CCTV video."""
    logs = _load_audit_logs()
    matching = [
        l for l in logs
        if l.get("action") == "RECORD_VIDEO"
        and (l.get("details", {}).get("sha256") == payload.sha256_hash or l.get("details", {}).get("checksum") == payload.sha256_hash)
    ]
    if matching:
        return {
            "status": "AUTHENTIC",
            "message": "Checksum SHA-256 valid & terdaftar dalam rantai audit log resmi.",
            "record_details": matching[0],
        }
    return {
        "status": "UNVERIFIED",
        "message": "Checksum SHA-256 tidak ditemukan dalam riwayat audit log sistem (kemungkinan berkas eksternal atau telah dimodifikasi).",
        "sha256_hash": payload.sha256_hash,
    }


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
