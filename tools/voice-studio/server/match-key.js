// The same key function as PersianTextNormalizer.matchKey (Kotlin) and tools/avasho/make_phrase_pack.py:
// the app looks a spoken sentence up by this key in engines/src/main/assets/voice/index.tsv.
const ZWNJ = "‌";
const MAP = { "ي": "ی", "ى": "ی", "ئ": "ی", "ك": "ک", "ة": "ه", "ۀ": "ه", "أ": "ا", "إ": "ا", "ٱ": "ا", "ؤ": "و", " ": " " };
const DIGITS = "۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩";

export function matchKey(text) {
  let t = [...text].map((c) => MAP[c] ?? c).join("");
  t = [...t].map((c) => { const i = DIGITS.indexOf(c); return i < 0 ? c : String(i % 10); }).join("");
  t = t.replace(/[ً-ٰٟۖ-ۭ]/g, "").replace(/ـ/g, "");
  t = t.replace(/[​‍‎‏﻿]/g, "");
  t = t.replace(/\s*‌+\s*/g, (m) => (/\s/.test(m) ? " " : ZWNJ)).replace(/‌{2,}/g, ZWNJ);
  t = t.replace(/[ \t\r\n]+/g, " ").trim();
  t = t.replace(/(^|\s)(ن?می)\s+(?=[آ-ی])/g, (_m, a, b) => a + b + ZWNJ);
  t = t.toLowerCase();
  t = t.replace(/[!?؟،,.؛;:«»"'()\[\]{}…]/g, " ").split(ZWNJ).join("");
  return t.replace(/[ \t\r\n]+/g, " ").trim();
}
