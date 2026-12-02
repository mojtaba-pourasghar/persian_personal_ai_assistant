#!/usr/bin/env python3
"""
Registers the clips the studio produced with the app (no Avasho needed, runs anywhere):
reads alita_voice_lines.json and writes engines/src/main/assets/voice/index.tsv for every clip that exists.

    python3 tools/avasho/build_phrase_index.py [clips_dir]
"""
import json, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from make_phrase_pack import match_key  # noqa: E402

OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE.parents[1] / "engines/src/main/assets/voice"
doc = json.loads((HERE / "alita_voice_lines.json").read_text(encoding="utf-8"))
rows, missing = [], 0
for l in doc["lines"]:
    f = Path(l["file"]).name
    p = OUT / f
    if p.exists() and p.stat().st_size > 2000:      # a near-empty file is a failed attempt
        rows.append(f"{match_key(l['text'])}\t{f}\n")
    else:
        missing += 1
(OUT / "index.tsv").write_text("".join(sorted(rows)), encoding="utf-8")
print(f"{len(rows)} clips indexed, {missing} still missing → {OUT / 'index.tsv'}")
