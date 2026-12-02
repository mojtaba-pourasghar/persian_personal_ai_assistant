#!/usr/bin/env python3
"""
Builds a female (Avasho «sara») TTS training dataset in LJSpeech layout for tools/tts-training:

    <out>/wav/<id>.wav   22.05 kHz mono 16-bit
    <out>/metadata.csv   id|text      (text is the vowelled `spoken` form, so Alita's G2P is exact)

Text sources: Alita's own phrases/numbers/times/dates/app names, plus any text files you pass
with --text (one sentence per line, e.g. the Goshyar voice lines). Resumable: finished ids
are skipped. Run it where Avasho is reachable.

⚠ Check Avasho's terms before training a model on its output, and watch your quota: use --limit first.

    python3 tools/avasho/make_dataset.py ~/alita-tts/dataset --limit 200
    python3 tools/avasho/make_dataset.py ~/alita-tts/dataset --text goshyar_lines.txt --count 6000
    # vowelling table (optional, 3500 words): --vowels <goshyar_game>/tools/legacy_android
"""
import argparse, hashlib, itertools, json, random, re, subprocess, sys, tempfile, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import avasho_client as av  # noqa: E402

ONES = ["صفر", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه", "ده", "یازده", "دوازده", "سیزده", "چهارده",
        "پانزده", "شانزده", "هفده", "هجده", "نوزده"]
TENS = ["", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود"]
NAMES = ["علی", "رضا", "سارا", "مریم", "زهرا", "محمد", "فاطمه", "حسین", "نرگس", "امیر", "مامان", "بابا", "دکتر احمدی", "آقای کریمی"]
APPS = ["تلگرام", "واتس‌اپ", "اینستاگرام", "کروم", "یوتیوب", "جیمیل", "نقشه", "دوربین", "گالری", "تنظیمات", "تقویم", "ساعت"]


def words(n: int) -> str:
    if n < 20: return ONES[n]
    t, o = divmod(n, 10)
    return TENS[t] + (" و " + ONES[o] if o else "")


def corpus(rng: random.Random):
    for p in json.loads((HERE / "phrases.json").read_text(encoding="utf-8"))["phrases"]:
        yield p["text"]
    for app in APPS:
        yield f"{app} باز شد."; yield f"{app} را باز کنم؟"; yield f"از {app} خارج شدم."
    for h in range(1, 13):
        for m in (0, 15, 30, 45, rng.randint(1, 59)):
            tail = "" if m == 0 else " و نیم" if m == 30 else f" و {words(m)} دقیقه"
            yield f"ساعت {words(h)}{tail} است."
    for n in range(1, 60):
        yield f"{words(n)} پیام جدید داری."; yield f"شارژ گوشی {words(n)} درصد است."
    for nm in NAMES:
        yield f"منظورت {nm} هست؟"; yield f"به {nm} زنگ بزنم؟"; yield f"پیام {nm} را بخوانم؟"
        yield f"پیام به {nm} فرستاده شد."; yield f"چت {nm} باز شد."
    for day in ["امروز", "فردا", "دیروز"]:
        for h in (8, 9, 10, 15, 17):
            yield f"{day} ساعت {words(h)} جلسه داری."
    for w in ["شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه"]:
        yield f"امروز {w} است."; yield f"{w} ساعت {words(rng.randint(1, 12))} یادم بنداز."


def load_vowels(path):
    if not path: return {}
    sys.path.insert(0, path)
    try:
        import vowels  # noqa: E402
        return dict(vowels.VOWELS)
    except Exception as e:
        print("vowel table not loaded:", e); return {}


def vowel(text, table):
    def sub(m):
        w = m.group(0)
        return table.get(w, w) if not re.search("[ً-ْ]", w) else w
    return re.sub(r"[؀-ۿ‌]+", sub, text)


def to_wav(src: Path, dst: Path):
    flt = ("silenceremove=start_periods=1:start_threshold=-50dB:stop_periods=1:stop_threshold=-50dB:stop_duration=0.4,"
           "adelay=80,apad=pad_dur=0.15,loudnorm=I=-20:TP=-2:LRA=11")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(src), "-ac", "1", "-ar", "22050", "-af", flt,
                    "-c:a", "pcm_s16le", str(dst)], check=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out"); ap.add_argument("--speaker", default="sara", choices=av.FEMALE_VOICES)
    ap.add_argument("--speed", type=float, default=1.0); ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--count", type=int, default=0, help="stop after this many utterances in total")
    ap.add_argument("--text", action="append", default=[]); ap.add_argument("--vowels", default="")
    ap.add_argument("--delay", type=float, default=0.4)
    a = ap.parse_args()
    out = Path(a.out); (out / "wav").mkdir(parents=True, exist_ok=True)
    token = av.load_token(); table = load_vowels(a.vowels); rng = random.Random(7)
    texts = list(corpus(rng))
    for f in a.text:
        texts += [l.strip() for l in Path(f).read_text(encoding="utf-8").splitlines() if 2 < len(l.strip()) < 400]
    texts = list(dict.fromkeys(texts)); rng.shuffle(texts)
    if a.count: texts = texts[: a.count]
    meta = out / "metadata.csv"
    done = {l.split("|", 1)[0] for l in meta.read_text(encoding="utf-8").splitlines()} if meta.exists() else set()
    made = 0
    with meta.open("a", encoding="utf-8") as mf:
        for i, text in enumerate(texts, 1):
            uid = f"sara_{hashlib.sha1(text.encode()).hexdigest()[:10]}"
            if uid in done: continue
            spoken = vowel(text, table)
            for attempt in range(1, 5):
                try:
                    data, ext = av.speak(spoken, a.speaker, a.speed, token); break
                except av.RateLimited:
                    print("rate limited, waiting 30 s"); time.sleep(30)
                except Exception as e:
                    if attempt == 4: print("skip:", text, e); data = None
                    else: time.sleep(2 * attempt)
            if not data: continue
            with tempfile.NamedTemporaryFile(suffix=ext, delete=False) as t:
                t.write(data); tmp = Path(t.name)
            try: to_wav(tmp, out / "wav" / f"{uid}.wav")
            finally: tmp.unlink(missing_ok=True)
            mf.write(f"{uid}|{spoken.replace('|', ' ')}\n"); mf.flush(); made += 1
            print(f"[{i}/{len(texts)}] {text}")
            if a.limit and made >= a.limit: break
            time.sleep(a.delay)
    print(f"{made} new utterances; metadata: {meta}")
    print("Next: tools/tts-training/train.sh <work_dir>   (≥ 3–5 hours of audio recommended; this tool reports nothing about hours — measure with soxi/ffprobe)")


if __name__ == "__main__":
    main()
