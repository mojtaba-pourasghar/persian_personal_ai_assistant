# سرور مدل‌های آلیتا

آلیتا مدل‌ها را **یک بار** و از سرور **شما** دریافت می‌کند و بعد از آن کاملاً آفلاین کار می‌کند. هر میزبان استاتیک HTTPS کافی است (Nginx، MinIO/S3، CDN).

```text
https://models.example.com/alita/
├── manifest.json          فهرست مدل‌ها (نسخه، sha256، حجم)
├── manifest.json.sig      امضای ECDSA P-256 فهرست
├── vosk-model-small-fa.zip
├── speaker-embedding.onnx
├── silero_vad.onnx
├── alita-fa-female.zip     (model.onnx + model.onnx.json)
└── fa-lexicon.tsv.gz      (اختیاری)
```

## امنیت
- فهرست مدل‌ها با کلید خصوصی شما امضا می‌شود. کلید عمومی هنگام build داخل برنامه قرار می‌گیرد.
- هر فایل پس از دانلود با sha256 فهرست مقایسه می‌شود. بنابراین سرور آلوده یا جعلی نمی‌تواند فایل دلخواه روی گوشی نصب کند.
- فقط HTTPS پذیرفته می‌شود.
- نسخه release بدون کلید عمومی، فهرست امضانشده را نمی‌پذیرد. نسخه debug برای آزمایش اجازه می‌دهد و هشدار نمایش می‌دهد.

## مدل‌ها و منابع پیشنهادی

مجوز هر مدل را پیش از استفاده تجاری خودتان تأیید کنید.

| شناسه | نوع | منبع | ورودی/خروجی موردانتظار |
|---|---|---|---|
| `stt-fa` | stt | مدل فارسی Vosk از alphacephei.com/vosk/models (نسخه small برای موبایل) | پوشه مدل Kaldi (zip) |
| `speaker` | speaker | یک مدل embedding گوینده با خروجی ONNX (مثلاً WeSpeaker ResNet34 یا 3D-Speaker CAM++) | ورودی `[1, T, 80]` fbank کالدی، خروجی `[1, D]` |
| `vad` | vad | Silero VAD (MIT) نسخه ۴ یا ۵ | `silero_vad.onnx` |
| `tts-fa-female` | tts | خروجی [`tools/tts-training`](../tts-training/README.md) | `model.onnx` + `model.onnx.json` |
| `lexicon-fa` | lexicon | واژه‌نامه تلفظ شما | `واژه<TAB>واج‌ها` |

- اگر نام ورودی مدل گوینده با اولین ورودی مدل فرق دارد، آن را در `options.input` تعیین کنید.
- پس از نصب، کیفیت تشخیص هویت را در «آموزش صدا ← ارزیابی FAR/FRR» روی گوشی واقعی اندازه بگیرید و آستانه را تنظیم کنید.

## مراحل

۱) یک بار، ساخت کلید امضا. کلید خصوصی را هرگز commit نکنید:

```bash
pip install cryptography
```

```bash
python tools/model-server/alita_models.py keygen ~/alita-keys
```

۲) خط `alita.modelPublicKey=...` که چاپ می‌شود، به‌همراه آدرس سرور، در `~/.gradle/gradle.properties` (یا `gradle.properties` پروژه) قرار می‌گیرد:

```properties
alita.modelServerUrl=https://models.example.com/alita
alita.modelPublicKey=MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE...
```

۳) فایل‌های مدل را در یک پوشه بگذارید، `models.example.json` را کپی و ویرایش کنید، سپس:

```bash
python tools/model-server/alita_models.py build models.json ~/alita-models ~/alita-keys/alita-models-signing-key.pem
```

۴) بررسی، مثل کاری که گوشی انجام می‌دهد:

```bash
python tools/model-server/alita_models.py verify ~/alita-models "<public-key-base64>"
```

۵) محتوای پوشه را روی سرور HTTPS بارگذاری کنید. برای نصب بدون اینترنت، یک بسته بسازید و در گوشی از «مدل‌ها ← نصب از فایل» انتخابش کنید:

```bash
python tools/model-server/alita_models.py package ~/alita-models alita-models.zip
```

آدرس سرور در خود برنامه هم قابل تغییر است (تنظیمات ← مدل‌های آفلاین).

## به‌روزرسانی مدل
`version` مدل را در `models.json` تغییر دهید و دوباره `build` کنید. برنامه نسخه جدید را «به‌روزرسانی» نشان می‌دهد و پس از نصب، نسخه قبلی را حذف می‌کند.
