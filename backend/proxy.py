import re
from urllib.parse import quote, urljoin
import httpx
from fastapi import HTTPException, Request
from fastapi.responses import Response, StreamingResponse

PELINDUNG_HEADERS = {
    "Referer": "https://pelindung.bandung.go.id/",
    "Origin": "https://pelindung.bandung.go.id",
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
}

CORS_HEADERS = {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
    "Access-Control-Allow-Headers": "*",
    "Cache-Control": "no-cache, no-store, must-revalidate",
}


def normalize_stream_url(raw_url: str) -> str:
    """Fix malformed URLs in dataset such as 'https:/pelindung.bandung.go.id:3443/...'."""
    url = raw_url.strip()
    if url.startswith("https:/") and not url.startswith("https://"):
        url = url.replace("https:/", "https://", 1)
    elif url.startswith("http:/") and not url.startswith("http://"):
        url = url.replace("http:/", "http://", 1)
    return url


def rewrite_m3u8_manifest(manifest_text: str, target_url: str, proxy_base_url: str) -> str:
    """
    Rewrite all relative and absolute .ts and .m3u8 chunk/playlist paths
    so that child requests route back through /api/proxy?url=<encoded_full_url>.
    """
    base_url = target_url.rsplit("/", 1)[0] + "/"
    rewritten_lines = []

    for line in manifest_text.splitlines():
        stripped = line.strip()
        if not stripped:
            rewritten_lines.append(line)
            continue

        # Handle URI="..." inside #EXT-X-KEY or #EXT-X-MAP tags if present
        if stripped.startswith("#"):
            if 'URI="' in stripped:
                def _replace_uri(match: re.Match) -> str:
                    inner_uri = match.group(1)
                    full_uri = inner_uri if inner_uri.startswith("http") else urljoin(base_url, inner_uri)
                    proxied = f"{proxy_base_url}?url={quote(full_uri, safe='')}"
                    return f'URI="{proxied}"'

                stripped = re.sub(r'URI="([^"]+)"', _replace_uri, stripped)
            rewritten_lines.append(stripped)
            continue

        # Standard segment or child playlist line (.ts, .m3u8, .aac, .mp4, or query-string stream)
        full_chunk_url = stripped if stripped.startswith("http") else urljoin(base_url, stripped)
        proxied_url = f"{proxy_base_url}?url={quote(full_chunk_url, safe='')}"
        rewritten_lines.append(proxied_url)

    return "\n".join(rewritten_lines) + "\n"


async def proxy_hls_stream(url: str, request: Request) -> Response:
    """
    Async streaming proxy that bypasses Pelindung Bandung's CORS restrictions,
    self-signed SSL on port 3443 (verify=False), and mandatory Referer/Origin headers.
    """
    if not url:
        raise HTTPException(status_code=400, detail="Query parameter 'url' is required.")

    target_url = normalize_stream_url(url)
    proxy_base_url = str(request.base_url).rstrip("/") + "/api/proxy"

    timeout = httpx.Timeout(connect=6.0, read=12.0, write=6.0, pool=6.0)

    try:
        async with httpx.AsyncClient(verify=False, timeout=timeout, follow_redirects=True) as client:
            upstream_res = await client.get(target_url, headers=PELINDUNG_HEADERS)

            if upstream_res.status_code >= 400:
                raise HTTPException(
                    status_code=upstream_res.status_code,
                    detail=f"Upstream CCTV server returned HTTP {upstream_res.status_code}",
                )

            content_type = (upstream_res.headers.get("content-type") or "").lower()
            is_manifest = (
                ".m3u8" in target_url.lower()
                or ".m3u" in target_url.lower()
                or "mpegurl" in content_type
                or upstream_res.text.lstrip().startswith("#EXTM3U")
            )

            if is_manifest:
                rewritten_text = rewrite_m3u8_manifest(
                    manifest_text=upstream_res.text,
                    target_url=target_url,
                    proxy_base_url=proxy_base_url,
                )
                return Response(
                    content=rewritten_text,
                    media_type="application/vnd.apple.mpegurl",
                    headers=CORS_HEADERS,
                )

            # Binary streaming for .ts video chunks
            media_type = "video/mp2t" if ".ts" in target_url.lower() else (content_type or "video/mp2t")
            return Response(
                content=upstream_res.content,
                media_type=media_type,
                headers=CORS_HEADERS,
            )

    except HTTPException:
        raise
    except httpx.TimeoutException as exc:
        raise HTTPException(status_code=504, detail=f"Stream timeout connecting to {target_url}: {exc}") from exc
    except Exception as exc:
        raise HTTPException(status_code=502, detail=f"Failed to fetch stream: {exc}") from exc
