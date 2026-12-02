#!/usr/bin/env python3
"""
Avasho (آواشو / Sahab-Part) text-to-speech client — a Python port of goshyar_game/tools/voice-studio/server/avasho.js.

Flow (the first reply is never the audio):
  1. POST …/request        → receipt (id, sometimes the filename)
  2. GET  …/track/{id}     → until done            (only if still pending)
  3. GET  …/download/{id}  → the audio file
The real status is data.status; meta.status is masked and says "fail" even on success.

Lessons carried over from the studio (goshyar_game/tools/voice-studio):
  • only the «short» family is used for sentences (avasho-large answers «pending» even for a line);
  • speed is clamped to 0.5–2.0 with one decimal; the speaker must be a known voice;
  • every HTTP exchange can be recorded (`on_http`) — that is what turns «it failed» into a readable cause;
  • the studio's tuned defaults: speed 0.9, concurrency 2, delay 400 ms, 3 retries.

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
MALE_VOICES = ["kiani", "nourai", "dara", "parviz", "bahman", "farhad", "shahriyar", "ariya"]
ALL_VOICES = FEMALE_VOICES + MALE_VOICES
DEFAULT_SPEAKER = "sara"
DEFAULT_SPEED = 0.9          # the studio's tuned pace: "a shade under 1 lets the words breathe"
DEFAULT_CONCURRENCY, DEFAULT_DELAY, DEFAULT_RETRIES = 2, 0.4, 3
SAMPLE_TEXT = "سَلام! مَن آلیتا هَستَم، دَستیارِ صَوتیِ شُما. بِفَرمایید، چِه کاری بَرایتان اِنجام بِدَهَم؟"

# The same filter chain as the studio / tools/voice/import_recordings.sh, so every clip sounds alike.
NORMALIZE_FILTER = ("silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.02,"
                    "areverse,silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.02,areverse,"
                    "adelay=80,apad=pad_dur=0.15,loudnorm=I=-16:TP=-1.5:LRA=11")


def speed_of(value, fallback=1.0):
    try:
        n = float(value)
    except (TypeError, ValueError):
        return fallback
    return fallback if n <= 0 else round(min(2.0, max(0.5, n)) * 10) / 10


def speaker_of(value):
    v = str(value or "").strip().lower()
    return v if v in ALL_VOICES else DEFAULT_SPEAKER


def to_mp3(src, dst, rate=44100, bitrate="96k"):
    import subprocess
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(src), "-ac", "1", "-ar", str(rate),
                    "-af", NORMALIZE_FILTER, "-c:a", "libmp3lame", "-b:a", bitrate, str(dst)], check=True)


def to_wav(src, dst, rate=22050):
    import subprocess
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(src), "-ac", "1", "-ar", str(rate),
                    "-af", NORMALIZE_FILTER, "-c:a", "pcm_s16le", str(dst)], check=True)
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


def _why(err):
    """Python hides the real reason behind a bare «urlopen error»; the cause is the useful part."""
    parts = [str(err)]
    c = getattr(err, "reason", None) or err.__cause__
    while c:
        t = f"{type(c).__name__} {c}".strip()
        if t not in parts:
            parts.append(t)
        c = getattr(c, "reason", None) if not isinstance(getattr(c, "reason", None), str) else None
    return " — ".join(parts)


def _http(method, url, token, body=None, timeout=60, on_http=None, name=None):
    req = urllib.request.Request(url, method=method, data=body, headers={
        "gateway-token": token, "accept": "application/json", "Content-Type": "application/json",
        "User-Agent": "alita-tools/1"})
    started = time.time()

    def note(status, data, ctype=""):
        if on_http:
            text = data.decode("utf8", "replace")[:1200] if (isinstance(data, bytes) and ("json" in ctype or len(data) < 2000)) \
                else (data if isinstance(data, str) else f"«{len(data)} bytes»")
            on_http({"name": name or method, "method": method, "url": url, "status": status,
                     "ms": round((time.time() - started) * 1000), "type": ctype, "body": text})

    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            data, ctype = r.read(), r.headers.get("content-type", "")
            note(r.status, data, ctype)
            return r.status, data, ctype
    except urllib.error.HTTPError as e:
        data, ctype = e.read(), e.headers.get("content-type", "")
        note(e.code, data, ctype)
        if e.code == 429:
            raise RateLimited(data.decode("utf8", "replace")[:200])
        return e.code, data, ctype
    except Exception as e:  # connection refused/reset, TLS failure, DNS, timeout
        note(0, _why(e))
        raise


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


def _download(token, fam, rid, filename, on_http=None):
    handles = [h for h in (rid, filename, re.sub(r"\.[^.]+$", "", filename) if filename else None) if h]
    last = ""
    for h in handles:
        status, body, ctype = _http("GET", f"{fam['download']}/{urllib.request.quote(h, safe='')}", token, on_http=on_http, name=f"download ({'id' if h == rid else 'filename'})")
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


def speak(text, speaker=DEFAULT_SPEAKER, speed=DEFAULT_SPEED, token=None, endpoint="short", timeout=180, on_http=None):
    """Returns (bytes, ext). `on_http(entry)` receives every exchange (name, method, url, status, ms, body)."""
    token = token or load_token()
    speaker, speed = speaker_of(speaker), speed_of(speed, DEFAULT_SPEED)
    fam = FAMILIES["long" if endpoint == "long" else "short"]
    status, body, ctype = _http("POST", fam["request"], token,
                                json.dumps({"text": text, "speaker": speaker, "speed": speed, "timestamp": False}).encode(),
                                timeout, on_http, "request")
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
            st, b, _ = _http("GET", f"{fam['track']}/{urllib.request.quote(info['id'], safe='')}", token, on_http=on_http, name=f"track #{attempt}")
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
    return _download(token, fam, info["id"], info["filename"], on_http)


def diag(text=SAMPLE_TEXT, speaker=DEFAULT_SPEAKER, speed=DEFAULT_SPEED, out_dir=None):
    """The studio's «تست وب‌سرویس»: one call, every exchange written down. Never prints the token."""
    steps = []

    def step(e):
        steps.append(e)
        print(f"  {e['name']:<22} {e['method']:<4} status={e['status']:<4} {e['ms']:>5} ms  {e['url']}")
        body = str(e.get("body", "")).replace("\n", " ")[:300]
        if body:
            print(f"      ↳ {body}")

    print(f"service: {HOST}\nspeaker={speaker_of(speaker)} speed={speed_of(speed, DEFAULT_SPEED)} endpoint=short")
    t0 = time.time()
    try:
        data, ext = speak(text, speaker, speed, on_http=step)
    except Exception as e:
        print(f"\nFAILED after {time.time() - t0:.1f}s: {e}")
        if steps and steps[0]["status"] == 0:
            print("→ no HTTP reply at all: the connection was refused/reset before the service answered "
                  "(network, proxy, or the service rejecting your IP/region).")
        elif steps and steps[0]["status"] in (401, 403):
            print("→ the service rejected the token (check it, and that it is the avasho service token).")
        return False
    out = Path(out_dir or Path(__file__).with_name("out")) / "diag"
    out.mkdir(parents=True, exist_ok=True)
    f = out / f"_diag-{speaker_of(speaker)}{ext}"
    f.write_bytes(data)
    print(f"\nOK {len(data) / 1024:.0f} KB in {time.time() - t0:.1f}s → {f}")
    return True


def samples(text=SAMPLE_TEXT, voices=None, speeds=(0.9,), out_dir=None):
    """The studio's «نمونه‌ی صداها و سرعت‌ها»: same sentence across voices/speeds, plus a page to listen side by side."""
    out = Path(out_dir or Path(__file__).with_name("out")) / "samples"
    out.mkdir(parents=True, exist_ok=True)
    rows = []
    for v in (voices or FEMALE_VOICES):
        for sp in speeds:
            name = f"_sample-{v}-{round(sp * 100):03d}"
            try:
                data, ext = speak(text, v, sp)
                (out / (name + ext)).write_bytes(data)
                rows.append((v, sp, name + ext, ""))
                print(f"ok   {name}{ext}")
            except Exception as e:
                rows.append((v, sp, "", str(e)))
                print(f"FAIL {name}: {e}")
            time.sleep(DEFAULT_DELAY)
    html = ['<meta charset="utf-8"><body dir="rtl" style="font-family:sans-serif"><h3>نمونه‌ها</h3><p>' + text + "</p><table>"]
    for v, sp, f, err in rows:
        html.append(f"<tr><td>{v}</td><td>{sp}</td><td>" + (f'<audio controls src="{f}"></audio>' if f else err) + "</td></tr>")
    (out / "index.html").write_text("".join(html) + "</table>", encoding="utf-8")
    print(f"\nopen {out / 'index.html'} and listen")


if __name__ == "__main__":
    import argparse
    ap = argparse.ArgumentParser(description="Avasho TTS: speak | diag | samples")
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("speak"); p.add_argument("text"); p.add_argument("out")
    p.add_argument("--speaker", default=DEFAULT_SPEAKER); p.add_argument("--speed", type=float, default=DEFAULT_SPEED)
    p = sub.add_parser("diag", help="one call with every HTTP exchange written down")
    p.add_argument("--speaker", default=DEFAULT_SPEAKER); p.add_argument("--speed", type=float, default=DEFAULT_SPEED)
    p = sub.add_parser("samples", help="same sentence across female voices and speeds")
    p.add_argument("--voices", default=",".join(FEMALE_VOICES)); p.add_argument("--speeds", default="0.9,1.0")
    a = ap.parse_args()
    if a.cmd == "speak":
        data, ext = speak(a.text, a.speaker, a.speed)
        o = Path(a.out).with_suffix(ext); o.write_bytes(data); print(f"{o} {len(data)} bytes")
    elif a.cmd == "diag":
        sys.exit(0 if diag(speaker=a.speaker, speed=a.speed) else 1)
    else:
        samples(voices=[speaker_of(v) for v in a.voices.split(",")], speeds=[speed_of(x) for x in a.speeds.split(",")])
