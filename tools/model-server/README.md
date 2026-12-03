# سرور مدل‌های آلیتا

مدل‌ها **خودکار** دریافت می‌شوند: برنامه در اولین اجرا (و هر بار که باز می‌شود) خودش سرور را بررسی می‌کند و مدل‌های ضروری را در پس‌زمینه می‌گیرد؛ کاربر هیچ آدرسی وارد نمی‌کند و هیچ دکمه‌ای نمی‌زند. اگر اینترنت قطع باشد، منتظر می‌ماند و با وصل شدن ادامه می‌دهد؛ دانلود نیمه‌کاره از همان نقطه ادامه پیدا می‌کند. بعد از نصب، همه‌چیز بدون اینترنت کار می‌کند.

آدرس سرور و کلید عمومی امضا داخل خود پروژه (`gradle.properties`) است:

```properties
alita.modelServerUrl=https://brandimo.ir/alita
alita.modelPublicKey=<کلید عمومی>
```

## چه چیزی کجا باشد

فقط همین فایل‌ها را داخل پوشه‌ی `alita` روی هاست بگذار تا این آدرس‌ها کار کنند:

```text
https://brandimo.ir/alita/manifest.json
https://brandimo.ir/alita/manifest.json.sig
https://brandimo.ir/alita/vosk-model-small-fa-0.42.zip     (۵۱ مگابایت)  ضروری
https://brandimo.ir/alita/whisper-base-fa-1.zip             (۶۶ مگابایت)  ضروری
https://brandimo.ir/alita/speaker-embedding.onnx            (۲۵ مگابایت)  ضروری
https://brandimo.ir/alita/silero_vad.onnx                   (۲ مگابایت)   اختیاری
```

در هاست یعنی `public_html/alita/` (مثل پوشه‌ی `public_html/goshyar`). فقط HTTPS پذیرفته می‌شود. بررسی بعد از بارگذاری (پیش از کامپایل). مقدار دوم، همان `alita.modelPublicKey` داخل `gradle.properties` است:

```bash
python3 tools/model-server/alita_models.py check-url https://brandimo.ir/alita "<alita.modelPublicKey>"
```

خروجی باید در پایان `SERVER OK` باشد: امضا با کلید داخل برنامه جور است، اندازه‌ی همه‌ی فایل‌ها درست است و دانلود از وسط (Range) کار می‌کند. (اگر Range هشدار داد، دانلود کار می‌کند ولی دانلود قطع‌شده از صفر شروع می‌شود.)

## امنیت
- فهرست مدل‌ها با کلید خصوصی شما امضا می‌شود. کلید عمومی هنگام build داخل برنامه قرار می‌گیرد.
- هر فایل پس از دانلود با sha256 فهرست مقایسه می‌شود. بنابراین سرور آلوده یا جعلی نمی‌تواند فایل دلخواه روی گوشی نصب کند.
- فقط HTTPS پذیرفته می‌شود.
- نسخه release بدون کلید عمومی، فهرست امضانشده را نمی‌پذیرد. نسخه debug برای آزمایش اجازه می‌دهد و هشدار نمایش می‌دهد.

## مدل‌های پایه (آماده و آزمایش‌شده)

این سه مدل را با یک دستور می‌توانید دریافت کنید. هر فایل با SHA-256 مشخص بررسی می‌شود، پس دقیقاً همان نسخه‌ای است که با آلیتا آزمایش شده:

```bash
tools/model-server/fetch_models.sh ~/alita-models ~/alita-keys/alita-models-signing-key.pem
```

اگر کلید امضا را ندادید، فقط فایل‌ها دریافت می‌شوند. پوشه ساخته‌شده شامل `manifest.json` و `manifest.json.sig` هم هست و کافی است روی سرور HTTPS بارگذاری شود.

| شناسه | حجم | منبع | مجوز | یادداشت |
|---|---|---|---|---|
| `stt-fa` | ۵۱ مگابایت | [Vosk small-fa-0.42](https://alphacephei.com/vosk/models) | Apache-2.0 | نسخه موبایل. خطای واژه حدود ۲۳٫۴٪ روی Common Voice و ۱۴٫۰٪ روی Fleurs (آمار سازنده). نسخه `small-fa-0.5` دقت کمتری دارد. نسخه `fa-0.5` حدود ۱٫۱ گیگابایت است و برای گوشی مناسب نیست |
| `whisper-fa` | ۶۶ مگابایت | [C1Tech/whisper_base_persian](https://huggingface.co/C1Tech/whisper_base_persian)، تبدیل‌شده با `export_whisper.py` | Apache-2.0 | گوش دوم برای محیط شلوغ. روی ۶۰ جمله‌ی Fleurs: در سکوت خطای واژه ۲۱٪ در برابر ۱۴٪ Vosk، با صدای همهمه در ۱۰ دسی‌بل ۳۵٪ در برابر ۵۴٪، در ۵ دسی‌بل ۵۵٪ در برابر ۷۹٪. برای همین در سکوت Vosk و در شلوغی Whisper اول است |
| `speaker` | ۲۵ مگابایت | [WeSpeaker ResNet34](https://huggingface.co/Wespeaker/wespeaker-voxceleb-resnet34) | Apache-2.0 | ورودی `[B, T, 80]` (نام `feats`)، خروجی `[B, 256]`. مدل روی VoxCeleb آموزش دیده؛ برای انتشار تجاری، شرایط آن داده را هم خودتان بررسی کنید |
| `vad` | ۲ مگابایت | [Silero VAD 6.3](https://github.com/snakers4/silero-vad) | MIT | اختیاری؛ بدون آن، VAD انرژی داخلی استفاده می‌شود |
| `tts-fa-female` | — | آموزش با [`tools/tts-training`](../tts-training/README.md) | CC-0 (داده) | هنوز آماده نیست؛ نیاز به GPU دارد |
| `lexicon-fa` | — | واژه‌نامه تلفظ شما | — | اختیاری |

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
