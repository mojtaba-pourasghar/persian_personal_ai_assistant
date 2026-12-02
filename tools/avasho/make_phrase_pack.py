#!/usr/bin/env python3
"""
Builds Alita's pre-recorded phrase pack with the Avasho voice «sara» (female).

The assistant plays these clips instantly and offline for its fixed sentences; every other
sentence falls back to the on-device engine. Output (copy into the app):

    engines/src/main/assets/voice/index.tsv     <normalized text> TAB <file>
    engines/src/main/assets/voice/<hash>.mp3

Run it on a machine that can reach Avasho (the service rejects foreign IPs).
Needs: ffmpeg on PATH. Token: AVASHO_TOKEN or tools/avasho/avasho.config.json.

    python3 tools/avasho/make_phrase_pack.py [--speaker sara] [--speed 0.95] [--force]
"""
import argparse, hashlib, json, re, subprocess, sys, tempfile, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import avasho_client as av  # noqa: E402

ROOT = HERE.parents[1]
OUT = ROOT / "engines/src/main/assets/voice"
ZWNJ = "‌"


def match_key(text: str) -> str:
    """Must stay identical to PersianTextNormalizer.matchKey (Kotlin)."""
    t = text
    for a, b in {"ي": "ی", "ى": "ی", "ئ": "ی", "ك": "ک", "ة": "ه", "ۀ": "ه", "أ": "ا", "إ": "ا", "ٱ": "ا", "ؤ": "و", " ": " "}.items():
        t = t.replace(a, b)
    t = t.translate(str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789"))
    t = re.sub("[ً-ٰٟۖ-ۭ]", "", t)
    t = t.replace("ـ", "")
    t = re.sub("[​‍‎‏﻿]", "", t)
    t = re.sub(r"\s*‌+\s*", lambda m: " " if any(c.isspace() for c in m.group()) else ZWNJ, t)
    t = re.sub(r"‌{2,}", ZWNJ, t)
    t = re.sub(r"[ \t\r\n]+", " ", t).strip()
    t = re.sub(r"(^|\s)(ن?می)\s+(?=[آ-ی])", lambda m: m.group(1) + m.group(2) + ZWNJ, t)
    t = t.lower()
    t = re.sub(r"[!?؟،,.؛;:«»\"'()\[\]{}…]", " ", t).replace(ZWNJ, "")
    return re.sub(r"[ \t\r\n]+", " ", t).strip()


def to_mp3(src: Path, dst: Path):
    # mono, trimmed silence, slight padding, loudness-matched (same recipe as the Goshyar studio)
    flt = ("silenceremove=start_periods=1:start_threshold=-50dB:stop_periods=1:stop_threshold=-50dB:stop_duration=0.4,"
           "adelay=60,apad=pad_dur=0.1,loudnorm=I=-16:TP=-1.5:LRA=11")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(src), "-ac", "1", "-ar", "24000", "-af", flt,
                    "-c:a", "libmp3lame", "-b:a", "64k", str(dst)], check=True)


def entries(cfg):
    for p in cfg["phrases"]:
        yield p["text"], p["spoken"]
    for name in cfg["app_names"]:
        for t in cfg["app_templates"]:
            yield t["text"].format(app=name), t["spoken"].format(app=name)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--speaker", default="sara", choices=av.FEMALE_VOICES)
    ap.add_argument("--speed", type=float, default=1.0)
    ap.add_argument("--force", action="store_true", help="regenerate existing clips")
    ap.add_argument("--delay", type=float, default=0.4)
    a = ap.parse_args()
    token = av.load_token()
    OUT.mkdir(parents=True, exist_ok=True)
    cfg = json.loads((HERE / "phrases.json").read_text(encoding="utf-8"))
    index = {}
    items = list(entries(cfg))
    for n, (text, spoken) in enumerate(items, 1):
        key = match_key(text)
        name = hashlib.sha1((a.speaker + key).encode()).hexdigest()[:12] + ".mp3"
        dst = OUT / name
        index[key] = name
        if dst.exists() and not a.force:
            print(f"[{n}/{len(items)}] skip  {text}")
            continue
        for attempt in range(1, 5):
            try:
                data, ext = av.speak(spoken, a.speaker, a.speed, token)
                break
            except av.RateLimited:
                print("rate limited, waiting 20 s"); time.sleep(20)
            except Exception as e:
                if attempt == 4:
                    sys.exit(f"failed: {text}: {e}")
                time.sleep(2 * attempt)
        with tempfile.NamedTemporaryFile(suffix=ext, delete=False) as f:
            f.write(data); tmp = Path(f.name)
        try:
            to_mp3(tmp, dst)
        finally:
            tmp.unlink(missing_ok=True)
        print(f"[{n}/{len(items)}] ok    {text}")
        time.sleep(a.delay)
    (OUT / "index.tsv").write_text("".join(f"{k}\t{v}\n" for k, v in sorted(index.items())), encoding="utf-8")
    print(f"\n{len(index)} phrases → {OUT}\nRebuild the app (./gradlew assembleDebug) to include them.")


if __name__ == "__main__":
    main()
