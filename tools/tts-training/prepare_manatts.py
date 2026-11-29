#!/usr/bin/env python3
"""
Prepares the ManaTTS corpus (single female speaker, CC-0) as an LJSpeech-style dataset:
  <out>/wav/<id>.wav (22.05 kHz mono 16-bit) and <out>/metadata.csv  (id|text)

You must first accept the dataset terms on Hugging Face and log in:
  huggingface-cli login
Requires: pip install datasets soundfile librosa numpy
"""
import argparse
import os

import librosa
import numpy as np
import soundfile as sf
from datasets import load_dataset

TEXT_COLUMNS = ["transcript", "text", "sentence", "normalized_text", "transcription"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--dataset", default="MahtaFetrat/Mana-TTS")
    ap.add_argument("--sr", type=int, default=22050)
    ap.add_argument("--min-sec", type=float, default=0.8)
    ap.add_argument("--max-sec", type=float, default=15.0)
    ap.add_argument("--limit", type=int, default=0, help="for a quick trial run")
    args = ap.parse_args()

    ds = load_dataset(args.dataset, split="train", streaming=True)
    os.makedirs(os.path.join(args.out, "wav"), exist_ok=True)
    meta = open(os.path.join(args.out, "metadata.csv"), "w", encoding="utf-8")
    kept = skipped = 0
    text_col = audio_col = None
    for i, row in enumerate(ds):
        if text_col is None:
            text_col = next(c for c in TEXT_COLUMNS if c in row)
            audio_col = next(c for c, v in row.items() if isinstance(v, dict) and "array" in v)
            print(f"columns: text={text_col} audio={audio_col}")
        text = (row[text_col] or "").strip().replace("|", " ").replace("\n", " ")
        audio = row[audio_col]
        y = np.asarray(audio["array"], dtype=np.float32)
        if audio["sampling_rate"] != args.sr:
            y = librosa.resample(y, orig_sr=audio["sampling_rate"], target_sr=args.sr)
        dur = len(y) / args.sr
        if not text or not (args.min_sec <= dur <= args.max_sec):
            skipped += 1
            continue
        y = y / max(1e-6, np.abs(y).max()) * 0.95
        uid = f"mana_{i:06d}"
        sf.write(os.path.join(args.out, "wav", uid + ".wav"), y, args.sr, subtype="PCM_16")
        meta.write(f"{uid}|{text}\n")
        kept += 1
        if kept % 1000 == 0:
            print(f"{kept} utterances…")
        if args.limit and kept >= args.limit:
            break
    meta.close()
    print(f"done: kept={kept} skipped={skipped}")


if __name__ == "__main__":
    main()
