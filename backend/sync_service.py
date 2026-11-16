import asyncio
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List

import httpx

from proxy import PELINDUNG_HEADERS, normalize_stream_url

OFFICIAL_API_URL = "https://pelindung.bandung.go.id:8443/api/cek"
DATA_FILE_PATH = Path(__file__).parent / "data" / "cctv_bandung.json"
DEFAULT_LAT = "-6.933625"
DEFAULT_LNG = "107.603500"


def detect_vendor(url: str, dinas: str = "") -> str:
    """Infer camera hardware vendor or agency from the stream URL and dinas field."""
    upper_url = (url or "").upper()
    if "/DAHUA/" in upper_url:
        return "DAHUA"
    if "/HIKSVISION/" in upper_url or "/HIKVISION/" in upper_url:
        return "HIKVISION"
    if "/HUAWEI/" in upper_url:
        return "HUAWEI"
    if "/DISHUB/" in upper_url:
        return "DISHUB"
    if "/DPKP3/" in upper_url:
        return "DPKP3"
    if "/DPU/" in upper_url:
        return "DSDABM"
    return (dinas or "DISKOMINFO").upper()


async def check_stream_health(client: httpx.AsyncClient, url: str) -> str:
    """Check if an .m3u8 stream responds with HTTP 200 within 3.5 seconds."""
    if not url:
        return "OFFLINE"
    normalized = normalize_stream_url(url)
    try:
        res = await client.get(normalized, headers=PELINDUNG_HEADERS, timeout=3.5)
        return "ONLINE" if res.status_code == 200 else "OFFLINE"
    except Exception:
        return "OFFLINE"


async def sync_from_official_api(chunk_size: int = 25) -> Dict[str, Any]:
    """
    Fetch the latest CCTV list from https://pelindung.bandung.go.id:8443/api/cek
    (or fallback to existing local dataset if the remote API is unreachable),
    verify stream health in parallel chunks of 25, and update data/cctv_bandung.json.
    """
    raw_items: List[Dict[str, Any]] = []

    async with httpx.AsyncClient(verify=False, follow_redirects=True) as client:
        try:
            api_res = await client.get(OFFICIAL_API_URL, headers=PELINDUNG_HEADERS, timeout=10.0)
            api_res.raise_for_status()
            payload = api_res.json()
            raw_items = payload.get("data", payload) if isinstance(payload, dict) else payload
        except Exception as exc:
            print(f"[sync_service] Remote API unreachable ({exc}), re-checking local dataset...")
            if DATA_FILE_PATH.exists():
                existing = json.loads(DATA_FILE_PATH.read_text(encoding="utf-8"))
                raw_items = existing.get("data", [])

        results: List[Dict[str, Any]] = []
        for i in range(0, len(raw_items), chunk_size):
            chunk = raw_items[i : i + chunk_size]

            async def _process_item(item: Dict[str, Any], idx: int) -> Dict[str, Any]:
                stream_url = normalize_stream_url(item.get("stream_cctv") or item.get("url") or "")
                status = await check_stream_health(client, stream_url)
                raw_lat = str(item.get("lat", "")).strip()
                raw_lng = str(item.get("lng", "")).strip()
                try:
                    float(raw_lat)
                    lat = raw_lat
                except ValueError:
                    lat = DEFAULT_LAT
                try:
                    float(raw_lng)
                    lng = raw_lng
                except ValueError:
                    lng = DEFAULT_LNG

                dinas = (item.get("dinas") or "DISKOMINFO").strip()
                return {
                    "id": i + idx + 1,
                    "uuid": item.get("uuid") or item.get("id") or f"bdg-{i + idx + 1}",
                    "name": (item.get("cctv_name") or item.get("name") or f"CCTV #{i + idx + 1}").strip(),
                    "url": stream_url,
                    "lat": lat,
                    "lng": lng,
                    "dinas": dinas,
                    "vendor": detect_vendor(stream_url, dinas),
                    "status": status,
                }

            chunk_results = await asyncio.gather(
                *[_process_item(item, idx) for idx, item in enumerate(chunk)]
            )
            results.extend(chunk_results)

    online_count = sum(1 for r in results if r["status"] == "ONLINE")
    offline_count = len(results) - online_count

    final_payload = {
        "title": "Daftar Resmi Stream CCTV Pelindung Bandung",
        "total_cameras": len(results),
        "total_online": online_count,
        "total_offline": offline_count,
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "data": results,
    }

    DATA_FILE_PATH.parent.mkdir(parents=True, exist_ok=True)
    DATA_FILE_PATH.write_text(json.dumps(final_payload, indent=2, ensure_ascii=False), encoding="utf-8")
    return final_payload


if __name__ == "__main__":
    print("Syncing 436 Bandung CCTV streams in parallel chunks...")
    summary = asyncio.run(sync_from_official_api())
    print(
        f"Sync complete! Total: {summary['total_cameras']} | "
        f"Online: {summary['total_online']} | Offline: {summary['total_offline']}"
    )
