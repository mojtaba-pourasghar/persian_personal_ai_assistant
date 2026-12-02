#!/usr/bin/env python3
"""
Avasho (آواشو / Sahab-Part) text-to-speech client — a Python port of goshyar_game/tools/voice-studio/server/avasho.js.

Flow (the first reply is never the audio):
  1. POST …/request        → receipt (id, sometimes the filename)
  2. GET  …/track/{id}     → until done            (only if still pending)
  3. GET  …/download/{id}  → the audio file
The real status is data.status; meta.status is masked and says "fail" even on success.

The token is read from env AVASHO_TOKEN or from tools/avasho/avasho.config.json
({"token": "..."}; that file is git-ignored). Never put the token in a committed file.
"""
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

HOST = os.environ.get("AVASHO_HOST", "https://partai.gw.isahab.ir/avasho/v2")
FAMILIES = {
    "short": {k: f"{HOST}/avasho/{k}" for k in ("request", "track", "download")},
    "long": {k: f"{HOST}/avasho-large/{k}" for k in ("request", "track", "download")},
}
FEMALE_VOICES = ["sara", "pune", "bahar", "shahrzad", "sheyda", "shirin"]
CONFIG = Path(__file__).with_name("avasho.config.json")


class RateLimited(Exception):
    pass


def load_token():
    t = os.environ.get("AVASHO_TOKEN")
    if t:
        return t.strip()
    if CONFIG.exists():
        return json.loads(CONFIG.read_text(encoding="utf-8")).get("token", "").strip()
    sys.exit("No token: set AVASHO_TOKEN or create tools/avasho/avasho.config.json with {\"token\": \"...\"}")


def _sniff(b: bytes):
    if b[:4] == b"OggS":
        return ".ogg"
    if b[:4] == b"RIFF":
        return ".wav"
    if b[:3] == b"ID3" or (len(b) > 1 and b[0] == 0xFF and (b[1] & 0xE0) == 0xE0):
        return ".mp3"
    return None


def _http(method, url, token, body=None, timeout=60):
    req = urllib.request.Request(url, method=method, data=body, headers={
        "gateway-token": token, "accept": "application/json", "Content-Type": "application/json",
        "User-Agent": "alita-tools/1"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read(), r.headers.get("content-type", "")
    except urllib.error.HTTPError as e:
        if e.code == 429:
            raise RateLimited(e.read().decode("utf8", "replace")[:200])
        return e.code, e.read(), e.headers.get("content-type", "")


def _read_reply(payload):
    outer = payload.get("data") or {}
    inner = outer.get("data") or {}
    result = ((inner.get("aiResponse") or {}).get("result")) or {}
    try:
        est = float(inner.get("estimationTime"))
    except (TypeError, ValueError):
        est = 2.0
    return {"status": str(outer.get("status", "")).lower(), "message": str(outer.get("message", "")),
            "id": str(inner["id"]) if inner.get("id") else None, "filename": result.get("filename"),
            "wait": max(0.7, est)}


def _find_url(v, depth=0):
    if depth > 8:
        return None
    if isinstance(v, str):
        return v if re.match(r"^https?://", v) and re.search(r"\.(mp3|wav|ogg)(\?|$)", v, re.I) else None
    for item in (v if isinstance(v, list) else v.values() if isinstance(v, dict) else []):
        hit = _find_url(item, depth + 1)
        if hit:
            return hit
    return None


def _find_b64(v, depth=0):
    if depth > 6:
        return None
    if isinstance(v, str):
        return v if len(v) > 2000 and re.fullmatch(r"[A-Za-z0-9+/=\s]+", v) else None
    for item in (v.values() if isinstance(v, dict) else []):
        hit = _find_b64(item, depth + 1)
        if hit:
            return hit
    return None


def _download(token, fam, rid, filename):
    handles = [h for h in (rid, filename, re.sub(r"\.[^.]+$", "", filename) if filename else None) if h]
    last = ""
    for h in handles:
        status, body, ctype = _http("GET", f"{fam['download']}/{urllib.request.quote(h, safe='')}", token)
        if status != 200:
            last = f"download {status}"
            continue
        ext = _sniff(body)
        if ext:
            return body, ext
        try:
            payload = json.loads(body)
            link = _find_url(payload)
            if link:
                with urllib.request.urlopen(link, timeout=60) as r:
                    data = r.read()
                return data, _sniff(data) or ".mp3"
            b64 = _find_b64(payload)
            if b64:
                import base64
                data = base64.b64decode(re.sub(r"\s", "", b64))
                return data, _sniff(data) or ".mp3"
            last = f"unknown download reply: {json.dumps(payload)[:160]}"
        except ValueError:
            last = "download body is not audio or JSON"
    raise RuntimeError(last or "download failed")


def speak(text, speaker="sara", speed=1.0, token=None, endpoint="short", timeout=180):
    """Returns (bytes, ext)."""
    token = token or load_token()
    fam = FAMILIES[endpoint]
    status, body, ctype = _http("POST", fam["request"], token,
                                json.dumps({"text": text, "speaker": speaker, "speed": speed, "timestamp": False}).encode(), timeout)
    if status not in (200, 201):
        raise RuntimeError(f"HTTP {status} — {body.decode('utf8', 'replace')[:300]}")
    ext = _sniff(body)
    if ext:
        return body, ext
    info = _read_reply(json.loads(body))
    if not info["id"] and not info["filename"]:
        raise RuntimeError(f"no id/filename in reply: {body[:300]!r}")
    if info["status"] and info["status"] != "success" and not info["filename"]:
        time.sleep(info["wait"])
        for attempt in range(1, 41):
            st, b, _ = _http("GET", f"{fam['track']}/{urllib.request.quote(info['id'], safe='')}", token)
            if st == 200:
                t = _read_reply(json.loads(b))
                if t["status"] == "success" or t["filename"]:
                    info.update(t)
                    break
                if t["status"] and t["status"] not in ("pending", "processing", "inprogress", "queued"):
                    raise RuntimeError(f"service error ({t['status']}): {t['message']}")
            elif st in (404, 405):
                break
            time.sleep(min(5.0, 0.9 + attempt * 0.25))
        else:
            raise RuntimeError("result not ready in time")
    return _download(token, fam, info["id"], info["filename"])


if __name__ == "__main__":
    import argparse
    ap = argparse.ArgumentParser()
    ap.add_argument("text")
    ap.add_argument("out")
    ap.add_argument("--speaker", default="sara")
    ap.add_argument("--speed", type=float, default=1.0)
    a = ap.parse_args()
    data, ext = speak(a.text, a.speaker, a.speed)
    out = Path(a.out).with_suffix(ext)
    out.write_bytes(data)
    print(f"{out} {len(data)} bytes")
