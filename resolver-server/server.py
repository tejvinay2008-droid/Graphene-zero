import asyncio
import logging
import os
import re
import threading
import time
from collections import OrderedDict
from typing import Any, Dict, Optional
from urllib.parse import parse_qs, urlparse

from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
import yt_dlp

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logger = logging.getLogger("graphene_resolver")

VIDEO_ID_PATTERN = re.compile(r"^[A-Za-z0-9_-]{11}$")
MAX_CACHE_ENTRIES = 256
DEFAULT_TTL_SECONDS = 1800
MIN_EXPIRY_BUFFER_SECONDS = 60
ALLOWED_PLAYBACK_HEADERS = {
    "user-agent",
    "accept",
    "accept-language",
    "referer",
    "origin",
}
HEADER_CANONICAL_NAMES = {
    "user-agent": "User-Agent",
    "accept": "Accept",
    "accept-language": "Accept-Language",
    "referer": "Referer",
    "origin": "Origin",
}

app = FastAPI(title="Graphene Zero Stream Resolver", version="1.0.0")


def _parse_allowed_origins() -> list[str]:
    raw = os.environ.get("ALLOWED_ORIGINS", "*").strip()
    if not raw or raw == "*":
        return ["*"]
    return [origin.strip() for origin in raw.split(",") if origin.strip()]


app.add_middleware(
    CORSMiddleware,
    allow_origins=_parse_allowed_origins(),
    allow_credentials=False,
    allow_methods=["GET", "OPTIONS"],
    allow_headers=["*"],
)

_cache_lock = threading.Lock()
_resolve_cache: "OrderedDict[str, Dict[str, Any]]" = OrderedDict()


class _SilentYtDlpLogger:
    def debug(self, msg: str) -> None:
        pass

    def warning(self, msg: str) -> None:
        pass

    def error(self, msg: str) -> None:
        pass


def _extract_expire_ms(url: str) -> Optional[int]:
    if not url:
        return None
    try:
        parsed = urlparse(url)
        query = parse_qs(parsed.query)
        expire_vals = query.get("expire")
        if expire_vals:
            expire_sec = int(expire_vals[0])
            if expire_sec > 0:
                return expire_sec * 1000
    except Exception:
        return None
    return None


def _is_direct_http_format(fmt: Dict[str, Any]) -> bool:
    url = str(fmt.get("url") or "")
    protocol = str(fmt.get("protocol") or "").lower()
    if not url.startswith(("https://", "http://")):
        return False
    if fmt.get("has_drm"):
        return False
    if "m3u8" in protocol or "dash" in protocol:
        return False
    return True


def _pick_best_audio(formats: list[Dict[str, Any]]) -> Optional[Dict[str, Any]]:
    audio_only = [
        f
        for f in formats
        if _is_direct_http_format(f)
        and str(f.get("acodec") or "none") != "none"
        and str(f.get("vcodec") or "none") == "none"
    ]
    if audio_only:
        def audio_score(f: Dict[str, Any]) -> tuple:
            ext = str(f.get("ext") or "").lower()
            ext_rank = 2 if ext == "m4a" else (1 if ext in ("mp4", "webm") else 0)
            abr = float(f.get("abr") or f.get("tbr") or 0.0)
            return (ext_rank, abr)

        return max(audio_only, key=audio_score)

    muxed = [
        f
        for f in formats
        if _is_direct_http_format(f) and str(f.get("acodec") or "none") != "none"
    ]
    if muxed:
        return max(muxed, key=lambda f: float(f.get("abr") or f.get("tbr") or 0.0))
    return None


def _pick_best_video(formats: list[Dict[str, Any]]) -> tuple[Optional[Dict[str, Any]], bool]:
    muxed = [
        f
        for f in formats
        if _is_direct_http_format(f)
        and str(f.get("vcodec") or "none") != "none"
        and str(f.get("acodec") or "none") != "none"
    ]
    if muxed:
        def muxed_score(f: Dict[str, Any]) -> tuple:
            height = int(f.get("height") or 0)
            capped_pref = 1 if height <= 1080 else 0
            ext_rank = 1 if str(f.get("ext") or "").lower() == "mp4" else 0
            tbr = float(f.get("tbr") or 0.0)
            return (capped_pref, ext_rank, min(height, 1080), tbr)

        return max(muxed, key=muxed_score), True

    video_only = [
        f
        for f in formats
        if _is_direct_http_format(f)
        and str(f.get("vcodec") or "none") != "none"
        and str(f.get("acodec") or "none") == "none"
    ]
    if video_only:
        def video_score(f: Dict[str, Any]) -> tuple:
            height = int(f.get("height") or 0)
            capped_pref = 1 if height <= 1080 else 0
            ext_rank = 1 if str(f.get("ext") or "").lower() == "mp4" else 0
            vbr = float(f.get("vbr") or f.get("tbr") or 0.0)
            return (capped_pref, ext_rank, min(height, 1080), vbr)

        return max(video_only, key=video_score), False

    return None, False


def _sanitize_headers(raw_headers: Optional[Dict[str, Any]]) -> Dict[str, str]:
    sanitized: Dict[str, str] = {}
    if isinstance(raw_headers, dict):
        for key, value in raw_headers.items():
            lower_key = str(key).strip().lower()
            if lower_key in ALLOWED_PLAYBACK_HEADERS and value is not None:
                str_val = str(value).strip()
                if str_val:
                    sanitized[HEADER_CANONICAL_NAMES[lower_key]] = str_val
    return sanitized


def _resolve_with_ytdlp(video_id: str) -> Dict[str, Any]:
    watch_url = f"https://www.youtube.com/watch?v={video_id}"
    ydl_opts = {
        "quiet": True,
        "no_warnings": True,
        "noplaylist": True,
        "skip_download": True,
        "extract_flat": False,
        "socket_timeout": 8,
        "logger": _SilentYtDlpLogger(),
        "extractor_args": {
            "youtube": {
                "player_client": ["android_vr", "web", "tv_embedded"],
            }
        },
    }

    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(watch_url, download=False)

    if not isinstance(info, dict):
        raise RuntimeError("Empty extraction result")

    formats = list(info.get("formats") or [])
    best_audio = _pick_best_audio(formats)
    best_video, is_muxed = _pick_best_video(formats)

    audio_url = str((best_audio or {}).get("url") or "").strip()
    video_url = str((best_video or {}).get("url") or "").strip()
    if not audio_url and not video_url:
        raise RuntimeError("No playable format extracted")

    header_source = (best_video or {}).get("http_headers") or (best_audio or {}).get("http_headers") or {}
    headers = _sanitize_headers(header_source)

    now_ms = int(time.time() * 1000)
    expire_candidates = [
        exp for exp in (_extract_expire_ms(audio_url), _extract_expire_ms(video_url)) if exp
    ]
    if expire_candidates:
        expires_at_ms = min(expire_candidates)
    else:
        expires_at_ms = now_ms + DEFAULT_TTL_SECONDS * 1000

    return {
        "audioUrl": audio_url or video_url,
        "videoUrl": video_url or audio_url,
        "headers": headers,
        "expiresAtMs": expires_at_ms,
        "isMuxed": is_muxed if video_url else True,
    }


def _get_cached(video_id: str) -> Optional[Dict[str, Any]]:
    now_ms = int(time.time() * 1000)
    with _cache_lock:
        entry = _resolve_cache.get(video_id)
        if not entry:
            return None
        expires_at_ms = int(entry.get("expiresAtMs") or 0)
        if expires_at_ms <= now_ms + (MIN_EXPIRY_BUFFER_SECONDS * 1000):
            _resolve_cache.pop(video_id, None)
            return None
        _resolve_cache.move_to_end(video_id)
        return dict(entry)


def _put_cached(video_id: str, payload: Dict[str, Any]) -> None:
    with _cache_lock:
        _resolve_cache[video_id] = dict(payload)
        _resolve_cache.move_to_end(video_id)
        while len(_resolve_cache) > MAX_CACHE_ENTRIES:
            _resolve_cache.popitem(last=False)


@app.get("/health")
async def health() -> Dict[str, str]:
    return {"status": "ok"}


@app.get("/resolve")
async def resolve(
    videoId: str = Query(..., min_length=11, max_length=11),
    video: int = Query(0, ge=0, le=1),
) -> Dict[str, Any]:
    clean_id = videoId.strip()
    if not VIDEO_ID_PATTERN.match(clean_id):
        raise HTTPException(status_code=400, detail="Invalid videoId format")

    cached = _get_cached(clean_id)
    if cached is not None:
        logger.info("cache hit videoId=%s video=%d", clean_id, video)
        return cached

    try:
        resolved = await asyncio.to_thread(_resolve_with_ytdlp, clean_id)
    except Exception:
        logger.warning("resolve failed videoId=%s video=%d", clean_id, video)
        raise HTTPException(status_code=502, detail="Stream resolution failed")

    _put_cached(clean_id, resolved)
    logger.info("resolved fresh videoId=%s video=%d", clean_id, video)
    return resolved
