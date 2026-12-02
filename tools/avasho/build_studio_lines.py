#!/usr/bin/env python3
"""
Writes alita_voice_lines.json in the exact format of the Goshyar voice studio
(goshyar_game/tools/voice-studio): the studio then makes every clip with Avasho on YOUR machine.

    python3 tools/avasho/build_studio_lines.py
"""
import hashlib, json, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from make_phrase_pack import entries, match_key  # noqa: E402

cfg = json.loads((HERE / "phrases.json").read_text(encoding="utf-8"))
lines, seen = [], set()
fixed = len(cfg["phrases"])          # entries() yields the fixed phrases first, then the app-name templates
for n, (text, spoken) in enumerate(entries(cfg), 1):
    key = match_key(text)
    if key in seen:
        continue
    seen.add(key)
    name = "p_" + hashlib.sha1(key.encode()).hexdigest()[:12]
    lines.append({
        "id": (f"alita.phrase.{n:03d}" if n <= fixed else f"alita.app.{n:03d}"), "text": text, "spoken": spoken,
        "event": "assistant.reply", "screen": "assistant", "file": f"voice/{name}.mp3",
        "group": "alita.phrase" if n <= fixed else "alita.app",
    })
doc = {
    "version": 1, "language": "fa-IR",
    "speaker": "آلیتا — صدای زنانه (سارا)",
    "format": {"container": "mp3", "sampleRate": 44100, "channels": 1, "bitrateKbps": 96, "loudnessLufs": -16,
               "silenceMs": {"head": 80, "tail": 150}},
    "lines": lines,
}
out = HERE / "alita_voice_lines.json"
out.write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"{len(lines)} lines → {out}")
