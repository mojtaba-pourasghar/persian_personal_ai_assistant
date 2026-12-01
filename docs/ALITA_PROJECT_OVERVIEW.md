# آلیتا — دستیار صوتی شخصی فارسی، آفلاین و یادگیرنده برای اندروید

> سند مهندسی اولیه (نسخه ۰.۱) — پیش از شروع طراحی و کدنویسی
> وضعیت: **فازهای ۱ تا ۷ پیاده‌سازی شد؛ فاز ۸ (آزمون روی گوشی واقعی) باقی است** — راهنما: [`TESTING.md`](TESTING.md)

---

## فهرست

1. خلاصه اجرایی
2. بررسی امکان‌پذیری با Kotlin
3. انتخاب موتور STT فارسی آفلاین
4. انتخاب موتور TTS فارسی آفلاین
5. انتخاب فناوری Wake Word
6. انتخاب فناوری Speaker Verification
7. انتخاب فناوری Noise Suppression و VAD
8. محدودیت‌های Always Listening در نسخه‌های اندروید
9. تخمین RAM و CPU
10. مصرف باتری
11. مجوزهای موردنیاز
12. مجوز استفاده تجاری کتابخانه‌ها و مدل‌ها
13. جایگزین‌ها برای فناوری‌های کم‌پشتیبان در فارسی
14. معماری نهایی پیشنهادی
15. برنامه فازبندی
16. **پرامپت‌های طراحی Canva (برای هر صفحه)**
17. تصمیم‌هایی که نیاز به تأیید تو دارند

---

## ۱. خلاصه اجرایی

ساخت این دستیار با Kotlin + Jetpack Compose **امکان‌پذیر است**، به شرط اینکه:

- بخش‌های سنگین صوتی (STT، TTS، تشخیص گوینده، VAD) با **کتابخانه‌های بومی (C++) از طریق JNI** اجرا شوند. Kotlin لایه کنترل، منطق، NLP، یادگیری، حافظه و UI را می‌سازد.
- «هوشمندی» از ترکیب **NLP قاعده‌محور + طبقه‌بند سبک + مدیریت دیالوگ + حافظه شخصی** به دست بیاید، نه از LLM.
- محدودیت‌های اندروید درباره میکروفون پس‌زمینه و Accessibility **دور زده نشوند**؛ دستیار با اعلان دائمی و رضایت کامل کاربر کار کند.

**ریسک‌های اصلی پروژه** (صادقانه):

| ریسک | شدت | توضیح |
|---|---|---|
| دقت STT فارسی محاوره‌ای | بالا | مدل‌های آفلاین فارسی کوچک، در گفتار محاوره‌ای و نویز ضعیف‌ترند. با «گرامر محدود» برای فرمان‌ها جبران می‌شود. |
| Wake Word فارسی | بالا | هیچ موتور آماده تجاری/آزاد با پشتیبانی رسمی فارسی پیدا نشد؛ باید مدل اختصاصی آموزش داده شود. |
| انتشار در Google Play | بالا | سیاست Play برای Accessibility Service بسیار سخت‌گیر است. احتمال رد شدن وجود دارد؛ توزیع مستقیم APK یا مارکت‌های ایرانی (بازار/مایکت) گزینه جایگزین است. |
| کیفیت TTS فارسی | متوسط | صداهای آزاد فارسی موجودند ولی کیفیت و مجوز داده‌ها باید بررسی شود. |
| جعل صدا (Replay/Deepfake) | متوسط | تشخیص گوینده جلوی پخش ضبط را نمی‌گیرد → عملیات حساس فقط با BiometricPrompt. |
| قاتل‌های باتری OEM | متوسط | شیائومی، هواوی، سامسونگ سرویس‌ها را می‌کشند؛ راهنمای تنظیم برای کاربر لازم است. |

---

## ۲. بررسی امکان‌پذیری با Kotlin

| بخش | زبان/فناوری | امکان‌پذیری |
|---|---|---|
| UI، ناوبری، وضعیت | Kotlin + Compose | کامل |
| دریافت صدا (AudioRecord، Ring Buffer) | Kotlin | کامل |
| DSP سبک (انرژی، MFCC/Log-Mel) | Kotlin (یا C++ برای سرعت) | کامل |
| VAD، KWS، Speaker Embedding، STT، TTS | C++ بومی + JNI (sherpa-onnx / Vosk / ONNX Runtime) | کامل، با wrapper کاتلین |
| NLP فارسی (Normalizer، Intent، Entity، Context) | Kotlin خالص | کامل |
| یادگیری شخصی، Workflow، Planner | Kotlin خالص | کامل |
| کنترل اندروید (Intent، Accessibility، Notification) | Kotlin | کامل، با محدودیت‌های سیستم |
| پایگاه داده و رمزنگاری | Room + Android Keystore | کامل |

نتیجه: **۱۰۰٪ کد پروژه Kotlin است**؛ فقط کتابخانه‌های آماده بومی (بدون نوشتن C++ اختصاصی در فاز اول) استفاده می‌شوند.

---

## ۳. موتور STT فارسی آفلاین

### گزینه‌ها

| موتور | فارسی | حجم مدل | سرعت روی گوشی | سفارشی‌سازی واژگان | مجوز |
|---|---|---|---|---|---|
| **Vosk (Kaldi)** | دارد (مدل small-fa و مدل بزرگ fa) | small ≈ ده‌ها MB | Real-time روی CPU معمولی | **دارد** — گرامر/فهرست واژه در زمان اجرا (برای مدل‌های small) | کتابخانه Apache-2.0؛ مجوز مدل فارسی باید جدا بررسی شود |
| Whisper (whisper.cpp یا sherpa-onnx) | دارد (چندزبانه) | tiny/base کوچک، small ≈ چندصد MB | tiny/base سریع ولی دقت فارسی ضعیف؛ small کند | ندارد (فقط prompt اولیه) | کد MIT، مدل MIT |
| sherpa-onnx (Zipformer/Paraformer) | مدل فارسی رسمی محدود | متغیر | بسیار خوب (streaming) | hotword boosting | Apache-2.0 |
| Android SpeechRecognizer (on-device) | به دستگاه وابسته، تضمین نیست | — | — | ندارد | — |

### انتخاب: **Vosk small-fa به‌عنوان موتور اصلی + Whisper (از طریق sherpa-onnx) به‌عنوان موتور اختیاری دیکته**

**دلیل فنی:**
- Vosk **streaming** است و با گرامر محدود (فهرست فرمان‌ها، نام اپ‌ها، نام مخاطبین، واژه‌های یادگرفته‌شده) دقت فرمان‌ها را به‌شدت بالا می‌برد. این دقیقاً با «یادگیری واژگان» هم‌خوان است: هر واژه جدید به گرامر اضافه می‌شود.
- برای متن آزاد (مثل متن پیام «بهش بگو فردا تماس می‌گیرم») حالت گرامر آزاد Vosk یا Whisper اختیاری استفاده می‌شود.

**دو حالت تشخیص:**
1. **Command Mode**: گرامر محدود + واژه‌های شخصی → سریع و دقیق.
2. **Dictation Mode**: مدل آزاد → برای متن پیام، جستجو.

**مزایا:** آفلاین واقعی، سبک، streaming، قابل گسترش با واژگان کاربر.
**معایب:** دقت مدل small در محاوره و لهجه‌ها محدود است؛ مدل بزرگ برای موبایل سنگین است.

**بررسی زمان راه‌اندازی:** در onboarding وجود موتور on-device اندروید و پشتیبانی fa-IR با `SpeechRecognizer.isOnDeviceRecognitionAvailable` (API 31+) بررسی و گزارش می‌شود، ولی پروژه به آن وابسته نیست.

---

## ۴. موتور TTS فارسی آفلاین

### گزینه‌ها

| موتور | فارسی آفلاین | کیفیت | مجوز |
|---|---|---|---|
| Android TextToSpeech (موتور نصب‌شده دستگاه) | به موتور و دستگاه وابسته؛ صدای fa-IR ممکن است وجود نداشته باشد یا آنلاین باشد | خوب (در صورت وجود) | — |
| **Piper VITS (اجرا با sherpa-onnx)** | صداهای فارسی آزاد موجود است | قابل قبول تا خوب | کد Piper اصلی MIT؛ **مجوز هر صدا جداگانه** (وابسته به دیتاست) |
| Coqui / VITS اختصاصی | نیاز به آموزش | خوب | بسته به دیتاست |
| eSpeak-NG | دارد | رباتیک | **GPL-3** (مشکل تجاری) |

### انتخاب: **لایه انتزاعی `SpeechSynthesizer` با دو پیاده‌سازی**
1. **SystemTtsSynthesizer**: اگر صدای fa-IR آفلاین روی دستگاه بود (با `Voice.isNetworkConnectionRequired == false`) استفاده شود.
2. **PiperSynthesizer (sherpa-onnx)**: موتور مستقل؛ مدل صدا یک بار دانلود (یا داخل APK/بسته افزودنی) و بعد آفلاین.

**هشدار مهم مجوز:** مدل‌های Piper برای تبدیل متن به واج معمولاً از **espeak-ng (GPL-3)** استفاده می‌کنند. برای محصول تجاری باید یا:
- مدل VITS **کاراکتر-محور فارسی** (بدون espeak) انتخاب/آموزش شود، یا
- یک **واج‌ساز فارسی اختصاصی Kotlin** (قاعده‌محور + واژه‌نامه تلفظ) ساخته شود — که برای «تلفظ صحیح اسامی» لازم است.

**پیش‌پردازش متن فارسی (Kotlin):** تبدیل اعداد به حروف، تاریخ شمسی، ساعت، اختصارات، اعراب‌گذاری حدسی برای اسامی پرتکرار، و واژه‌نامه تلفظ قابل ویرایش توسط کاربر.

**جلوگیری از تداخل با میکروفون:** هنگام صحبت، KWS در حالت «barge-in» با آستانه بالاتر کار می‌کند + AEC فعال؛ امکان قطع با گفتن «بسه» / «آلیتا».

---

## ۵. فناوری Wake Word

### گزینه‌ها

| گزینه | فارسی | مزایا | معایب | مجوز |
|---|---|---|---|---|
| Picovoice Porcupine | پشتیبانی رسمی فارسی یافت نشد | بسیار کم‌مصرف | فارسی ندارد، تجاری پولی، کلید API | تجاری |
| openWakeWord | آموزش اختصاصی ممکن | آزاد، قابل آموزش | خط لوله آموزش انگلیسی‌محور، روی اندروید نیاز به پورت | کد Apache-2.0؛ مدل‌های آماده آن غیرتجاری |
| sherpa-onnx KWS (open-vocabulary) | مدل فارسی آماده ندارد | تعریف کلمه با متن | کیفیت فارسی نامشخص | Apache-2.0 |
| Android AlwaysOnHotwordDetector | — | DSP سخت‌افزاری | عملاً فقط برای اپ‌های سیستمی/پیش‌نصب | — |
| **مدل اختصاصی DS-CNN/CRNN + تأیید دومرحله‌ای** | **بله (اختصاصی)** | کاملاً تحت کنترل، سبک | نیاز به جمع‌آوری داده و آموزش | مالکیت کامل |

### انتخاب: **سیستم سه‌مرحله‌ای (Cascade)**

```text
AudioRecord (16kHz mono)
   │
   ▼
[مرحله ۰] VAD سبک (Silero/WebRTC)      ← اگر گفتار نیست، هیچ کاری نکن
   │
   ▼
[مرحله ۱] KWS کوچک TFLite/ONNX (≈ چند صد KB) روی Log-Mel، پنجره ~۱.۵ ثانیه
   │  امتیاز > آستانه
   ▼
[مرحله ۲] تأیید: Vosk با گرامر فقط {"سلام آلیتا", "[unk]"} روی بافر حلقوی
   │
   ▼
[مرحله ۳] Speaker Verification روی همان بافر
   │
   ▼
«بله، گوش می‌کنم.»
```

**از روز اول:** مرحله ۱ در نسخه اولیه می‌تواند **قالب‌محور شخصی (Few-shot)** باشد: کاربر در Voice Setup عبارت را ۵ تا ۱۰ بار می‌گوید و مقایسه با DTW روی ویژگی‌ها / embedding انجام می‌شود. سپس با داده جمع‌آوری‌شده (با رضایت) مدل عمومی DS-CNN آموزش داده می‌شود.

**مزایا:** موتور سنگین فقط پس از گذر از دو فیلتر سبک بیدار می‌شود؛ هشدار اشتباه با مرحله ۲ و ۳ کم می‌شود.
**معایب:** آموزش مدل عمومی به داده واقعی فارسی (صدها گوینده) نیاز دارد؛ در ابتدا عملکرد به ثبت‌نام کاربر وابسته است.

---

## ۶. فناوری Speaker Verification

### گزینه‌ها

| مدل | حجم تقریبی | کیفیت | اجرا | مجوز |
|---|---|---|---|---|
| **3D-Speaker / WeSpeaker (ResNet/CAM++)** | چند تا چند ده MB | خوب | ONNX از طریق sherpa-onnx (پشتیبانی رسمی از استخراج embedding) | Apache-2.0 (کد)؛ مجوز وزن‌ها و دیتاست آموزش باید بررسی شود |
| SpeechBrain ECAPA-TDNN | ≈ ۲۰ MB | بسیار خوب | تبدیل به ONNX | Apache-2.0؛ آموزش‌دیده روی VoxCeleb |
| i-vector / GMM کلاسیک | بسیار کم | ضعیف‌تر | Kotlin خالص | آزاد |

### انتخاب: **مدل embedding سبک (CAM++ یا ResNet34 کوچک) از طریق sherpa-onnx**

**روش:**
- ثبت‌نام: ۵ تا ۸ جمله مشخص (متن‌محور + آزاد)، هر کدام ۳–۵ ثانیه. بررسی کیفیت هر نمونه (SNR، طول گفتار، clipping). میانگین نرمال‌شده embeddingها = پروفایل.
- تأیید: Cosine similarity با پروفایل + **Score normalization** (مقایسه با cohort صداهای عمومی).
- **آستانه قابل تنظیم** + صفحه ارزیابی FAR/FRR با داده واقعی کاربر و چند فرد دیگر.
- **تطبیق تدریجی:** نمونه‌هایی که با اطمینان بسیار بالا پذیرفته شده‌اند (و کاربر رد نکرده) با وزن کم به پروفایل اضافه می‌شوند (مقابله با تغییر شرایط محیطی).
- ذخیره: embedding با AES-GCM و کلید Android Keystore رمز می‌شود؛ صدای خام ثبت‌نام پس از ساخت پروفایل حذف می‌شود (مگر کاربر برای بازآموزی اجازه دهد).

**محدودیت امنیتی (الزامی در طراحی):** تشخیص گوینده = «راحتی»، نه «احراز هویت قوی». عملیات حساس همیشه با `BiometricPrompt` (اثر انگشت/چهره/قفل صفحه). تشخیص Replay (Anti-spoofing) در فازهای بعدی به‌عنوان لایه اضافه بررسی می‌شود.

---

## ۷. Noise Suppression و VAD

### لایه ۱ — امکانات خود اندروید (اولویت اول، بدون هزینه CPU اضافه)
- منبع صوت `MediaRecorder.AudioSource.VOICE_RECOGNITION` (پردازش کمتر و یکنواخت‌تر، مناسب ASR).
- `NoiseSuppressor`، `AcousticEchoCanceler`، `AutomaticGainControl` → **در دسترس بودن روی هر دستگاه متفاوت است**؛ در زمان اجرا با `isAvailable()` بررسی و گزارش می‌شود.

### لایه ۲ — DSP نرم‌افزاری مستقل
| فناوری | کاربرد | مجوز |
|---|---|---|
| **RNNoise** | حذف نویز سبک بلادرنگ (شبکه کوچک + DSP) | BSD-3 |
| **WebRTC APM** | AEC + NS + AGC کامل | BSD-3 |
| **Silero VAD** | VAD دقیق و سبک (ONNX، داخل sherpa-onnx هم هست) | MIT |
| DeepFilterNet | کیفیت بالاتر ولی سنگین‌تر | MIT/Apache |

### انتخاب
- **VAD:** Silero VAD (و WebRTC VAD به‌عنوان حالت فوق‌کم‌مصرف).
- **NS:** اگر سخت‌افزار داشت → سخت‌افزار؛ در غیر این صورت RNNoise. قابل خاموش/روشن برای مقایسه در تست.
- **AEC:** هنگام پخش TTS، مرجع پخش به WebRTC AEC داده می‌شود (یا AEC سیستم).
- **تخمین نویز پس‌زمینه:** میانگین انرژی فریم‌های غیرگفتار → تنظیم پویای آستانه VAD و KWS.

**چارچوب تست:** مجموعه ضبط استاندارد (اتاق ساکت، خیابان، تلویزیون، موسیقی، چندنفره، صدای دور، حرکت) → اندازه‌گیری **WER، نرخ تشخیص Wake Word، FAR/FRR** با و بدون هر لایه. هدف: بهبود دقت قابل اندازه‌گیری، نه ادعای حذف کامل نویز.

---

## ۸. محدودیت‌های Always Listening در اندروید

| نسخه | محدودیت | راهکار |
|---|---|---|
| 8 (API 26) | محدودیت سرویس پس‌زمینه | Foreground Service با اعلان دائمی |
| 9 (API 28) | اپ در پس‌زمینه دسترسی میکروفون ندارد | فقط داخل Foreground Service |
| 10 (API 29) | `foregroundServiceType="microphone"` لازم | اعلام در Manifest |
| 11 (API 30) | مجوز «حین استفاده»: FGS که **از پس‌زمینه** شروع شود میکروفون نمی‌گیرد | سرویس فقط وقتی اپ قابل‌مشاهده است یا از اعلان/ویجت/Quick Settings شروع شود |
| 12 (API 31) | منع شروع FGS از پس‌زمینه + نشانگر سبز میکروفون | شروع از UI، Quick Settings Tile، اعلان |
| 13 (API 33) | مجوز `POST_NOTIFICATIONS`؛ «Restricted Settings» برای اپ‌های sideload (فعال‌سازی Accessibility/Notification Listener مسدود تا کاربر دستی اجازه دهد) | راهنمای تصویری در onboarding |
| 14 (API 34) | مجوز `FOREGROUND_SERVICE_MICROPHONE` الزامی؛ نوع FGS باید دقیق باشد | اعلام در Manifest |
| 15 (API 35) | **منع شروع FGS میکروفون از `BOOT_COMPLETED`** | پس از ری‌استارت، اعلان «برای فعال‌سازی گوش‌به‌زنگی لمس کنید» |

**موارد دیگر:**
- **تماس تلفنی/ضبط دیگر اپ‌ها:** در Android 10+ وقتی اپ دیگری میکروفون را می‌گیرد، ورودی ما سکوت می‌شود → `AudioManager.AudioRecordingCallback` و `OnModeChangedListener` (API 31+) / `TelephonyCallback` برای توقف و ازسرگیری.
- **تغییر منبع صوت:** هدست بلوتوث/سیمی → `AudioDeviceCallback`.
- **Doze:** FGS اجرا می‌ماند ولی **سازندگان (Xiaomi/MIUI، Huawei، Samsung، Oppo)** آن را می‌کشند → درخواست `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` با توضیح، و راهنمای اختصاصی هر برند.
- **خاموش‌کردن کامل** از تنظیمات + دکمه توقف در اعلان + Quick Settings Tile.
- هیچ ضبط مخفی؛ صدا هرگز روی دیسک ذخیره نمی‌شود مگر با اجازه صریح (مثلاً برای بهبود مدل).

---

## ۹. تخمین RAM و CPU

> ⚠️ این اعداد **تخمین مهندسی بر اساس حجم مدل‌ها** هستند و باید در فاز ۸ روی گوشی واقعی اندازه‌گیری شوند. در گزارش نهایی فقط اعداد اندازه‌گیری‌شده درج می‌شود.

| حالت | اجزای فعال | RAM تخمینی | CPU تخمینی |
|---|---|---|---|
| آماده‌باش | AudioRecord + VAD + (KWS فقط هنگام گفتار) | دهه‌های MB | درصد تک‌رقمی یک هسته |
| بیدارشدن | + تأیید Vosk + Speaker Embedding | + ۱۰۰ تا ۳۰۰ MB (مدل Vosk به‌صورت lazy) | جهش کوتاه |
| شنیدن فرمان | Vosk streaming | مشابه بالا | ۱ هسته در حدود Real-time |
| صحبت | TTS (Piper medium) | + ده‌ها تا ۱۰۰+ MB | جهش کوتاه |

**راهبرد بهینه‌سازی:** بارگذاری تنبل (lazy) مدل‌ها، آزادسازی پس از N ثانیه بی‌کاری، نگه‌داشتن فقط VAD/KWS در حافظه در حالت آماده‌باش، استفاده از نسخه‌های int8 مدل‌ها.

**حداقل سخت‌افزار پیشنهادی (اولیه):** Android 8.0+، ARM64، ۳ GB RAM (هدف نهایی پس از اندازه‌گیری مشخص می‌شود).

---

## ۱۰. مصرف باتری

عامل‌های اصلی: بیدار نگه داشتن CPU برای پردازش جریان صوتی ۱۶kHz + اجرای مدل‌ها.

راهبرد:
1. **Cascade سخت‌گیرانه:** ۹۵٪+ زمان فقط VAD انرژی‌محور اجرا شود.
2. پردازش **دسته‌ای فریم‌ها** (مثلاً هر ۱۰۰ms) به‌جای فریم‌به‌فریم.
3. **حالت‌های گوش‌به‌زنگی:** همیشه / فقط هنگام شارژ / فقط وقتی صفحه روشن است / برنامه زمانی / خاموش.
4. توقف خودکار در باتری کم (قابل تنظیم).
5. اندازه‌گیری با `BatteryManager`، Battery Historian و Android Studio Energy Profiler در فاز ۸.

---

## ۱۱. مجوزها

| مجوز | دلیل | الزامی؟ |
|---|---|---|
| `RECORD_AUDIO` | میکروفون | بله |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | سرویس گوش‌به‌زنگی | بله |
| `POST_NOTIFICATIONS` (13+) | اعلان دائمی | بله |
| `WAKE_LOCK` | پردازش صوت با صفحه خاموش | بله (حالت همیشه) |
| `USE_BIOMETRIC` | تأیید عملیات حساس | بله |
| `QUERY_ALL_PACKAGES` یا `<queries>` | یافتن اپ‌ها — **ترجیحاً `<queries>`** (سیاست Play) | جایگزین |
| `READ_CONTACTS` | تطبیق «علی» با مخاطب | اختیاری (درخواست هنگام نیاز) |
| `READ_CALENDAR` | تقویم | اختیاری |
| `CALL_PHONE` | تماس مستقیم | اختیاری — جایگزین: `ACTION_DIAL` بدون مجوز |
| Accessibility Service (BIND_ACCESSIBILITY_SERVICE) | کنترل اپ‌ها | اختیاری ولی برای بخش زیادی از قابلیت‌ها لازم |
| Notification Listener | خواندن پیام‌های جدید | اختیاری |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | پایداری سرویس | اختیاری |
| `RECEIVE_BOOT_COMPLETED` | فقط نمایش اعلان «فعال‌سازی» پس از ری‌استارت | اختیاری |
| `MODIFY_AUDIO_SETTINGS` | تنظیم صدا | بله (normal) |
| Storage Access Framework | فایل‌ها — بدون مجوز گسترده | — |
| `INTERNET` | **درخواست نمی‌شود** در نسخه اصلی؛ دانلود مدل از بسته افزودنی/مارکت یا ماژول جداگانه | خیر |

> نکته: حذف کامل `INTERNET` از Manifest قوی‌ترین تضمین آفلاین بودن است. برای دانلود یک‌باره مدل‌ها دو راه داریم: (الف) مدل‌ها داخل APK/AAB (Play Asset Delivery) — (ب) یک اپ «بسته مدل» جداگانه یا وارد کردن فایل با SAF. **نیاز به تصمیم تو.**

---

## ۱۲. مجوز استفاده تجاری

| جزء | مجوز | وضعیت تجاری |
|---|---|---|
| Kotlin، Compose، Room، Hilt، Coroutines | Apache-2.0 | ✅ |
| sherpa-onnx | Apache-2.0 | ✅ |
| ONNX Runtime | MIT | ✅ |
| Vosk API | Apache-2.0 | ✅ |
| مدل Vosk فارسی | **باید از صفحه مدل تأیید شود** | ⚠️ بررسی |
| Whisper (کد و وزن) | MIT | ✅ |
| Silero VAD | MIT | ✅ |
| RNNoise / WebRTC APM | BSD-3 | ✅ (ذکر نام لازم) |
| WeSpeaker / 3D-Speaker / SpeechBrain (کد) | Apache-2.0 | ✅ |
| وزن‌های مدل گوینده (VoxCeleb/CN-Celeb) | دیتاست‌ها شرایط خاص دارند | ⚠️ بررسی |
| Piper (نسخه اصلی rhasspy) | MIT | ✅ — نسخه جدید (piper1-gpl) **GPL** است ❌ |
| صداهای فارسی Piper | **مجوز هر صدا جدا** | ⚠️ بررسی |
| espeak-ng | GPL-3 | ❌ برای اپ تجاری بسته |
| Porcupine | تجاری پولی | ❌ (فارسی هم ندارد) |
| مدل‌های آماده openWakeWord | CC BY-NC-SA | ❌ (آموزش اختصاصی ✅) |
| SQLCipher Community | BSD-style | ✅ (ذکر نام) |

**اقدام:** پیش از فاز ۲، یک فایل `THIRD_PARTY_LICENSES.md` با لینک و متن مجوز دقیق هر مدل تهیه و هر مورد ⚠️ تعیین تکلیف می‌شود.

---

## ۱۳. جایگزین‌ها برای کمبود پشتیبانی فارسی

| مشکل | جایگزین |
|---|---|
| Wake Word فارسی آماده نیست | Few-shot شخصی (DTW/embedding) → آموزش DS-CNN اختصاصی با داده فارسی + داده مصنوعی TTS + افزایش داده (نویز، اکو، سرعت) |
| دقت پایین STT در محاوره | گرامر محدود پویا، واژگان شخصی، **Fuzzy matching فارسی‌آگاه** روی خروجی STT، فهرست N-best و انتخاب بر اساس Context |
| TTS فارسی آماده نیست/مجوز ندارد | آموزش VITS کاراکتر-محور روی دیتاست فارسی با مجوز تجاری، یا خرید مجوز دیتاست |
| تلفظ اسامی | واژه‌نامه تلفظ قابل ویرایش در Learning Center |
| ابزار NLP فارسی (Hazm و…) پایتونی است | پیاده‌سازی Kotlin: Normalizer، Tokenizer، Stemmer محاوره‌ای (رو/رُ، می‌خوام، بهش، اون…) |
| تاریخ شمسی | پیاده‌سازی تقویم جلالی در Kotlin (بدون وابستگی) |

---

## ۱۴. معماری نهایی پیشنهادی

### ۱۴.۱ فناوری‌ها

- **زبان:** Kotlin 2.x — **UI:** Jetpack Compose + Material 3 (RTL کامل)
- **DI:** Hilt — **همزمانی:** Coroutines + Flow (هر موتور یک `StateFlow` وضعیت)
- **DB:** Room + رمزنگاری فیلدهای حساس با AES-GCM/Keystore (یا SQLCipher — نیاز به تصمیم)
- **Native:** sherpa-onnx (VAD، Speaker ID، TTS، Whisper اختیاری، KWS)، Vosk (STT اصلی)، RNNoise/WebRTC (اختیاری)
- **minSdk:** 26 — **targetSdk:** آخرین نسخه پایدار
- **تست:** JUnit5، Turbine، Robolectric، مجموعه تست صوتی با فایل‌های WAV

### ۱۴.۲ ماژول‌های Gradle

```text
:app                         ← Composition root، Navigation، Hilt
:core:common                 ← Result، DispatcherProvider، Logger، Jalali calendar
:core:audio                  ← AudioCapture، RingBuffer، AudioFrame، DSP
:core:database               ← Room، DAOها، Entityها، Crypto
:core:security               ← Keystore، BiometricGate، RiskPolicy
:core:permissions            ← وضعیت مجوزها به‌صورت Flow
:engine:vad                  ← interface VoiceActivityDetector + Silero/WebRTC
:engine:noise                ← interface AudioPreprocessor + System/RNNoise
:engine:wakeword             ← interface WakeWordDetector + Cascade
:engine:speaker              ← interface SpeakerVerifier + Embedding impl
:engine:stt                  ← interface SpeechRecognizer + Vosk/Whisper
:engine:tts                  ← interface SpeechSynthesizer + System/Piper
:nlp                         ← Normalizer، Tokenizer، Intent، Entity، Context، Parser
:learning                    ← Vocabulary/Preference/Workflow/Feedback learners
:planner                     ← TaskPlanner، WorkflowEngine، ActionValidator
:controller                  ← AndroidController، Accessibility، Notification listener
:skills:api                  ← interface Skill، SkillRegistry
:skills:system / browser / telegram / whatsapp / calendar / contacts / files / settings
:assistant                   ← AssistantManager (ارکستراتور)، DialogueManager، StateMachine
:feature:dashboard / onboarding / voice / learning / workflows / settings / security / stats
```

قانون وابستگی: `feature → assistant → (nlp, planner, learning) → interfaces of engines`. پیاده‌سازی‌ها فقط در `:app` از طریق Hilt بسته می‌شوند. **هیچ ماژولی به impl ماژول دیگر وابسته نیست.**

### ۱۴.۳ ماشین حالت دستیار

```text
DISABLED ─► IDLE_LISTENING ─► WAKE_DETECTED ─► VERIFYING_SPEAKER
                ▲                                   │ accept      │ reject
                │                                   ▼             ▼
                │                           LISTENING_COMMAND   IDLE (بی‌صدا یا پاسخ کوتاه)
                │                                   │
                │                                   ▼
                │                              PROCESSING (NLP)
                │                                   │
                │                     ┌─────────────┼───────────────┐
                │                     ▼             ▼               ▼
                │             NEEDS_CLARIFY   NEEDS_CONFIRM     EXECUTING
                │                     │       (Biometric)           │
                │                     └──────┬──────┘               ▼
                │                            ▼                 VERIFYING_RESULT
                └──────────────────────── SPEAKING ◄────────────────┘
                                   (فالو-آپ: پنجره ۸ ثانیه‌ای بدون Wake Word)
                         ERROR از هر حالت → SPEAKING → IDLE
```

UI مستقیماً همین `StateFlow<AssistantState>` را نمایش می‌دهد (انیمیشن‌ها فقط بازتاب وضعیت و سطح صدای واقعی‌اند).

### ۱۴.۴ قراردادهای اصلی (نمونه)

```kotlin
interface WakeWordDetector { fun process(frame: AudioFrame): WakeScore; fun reset() }
interface SpeakerVerifier  { suspend fun verify(audio: AudioClip): VerificationResult; suspend fun enroll(samples: List<AudioClip>): EnrollmentReport }
interface SpeechRecognizer { fun start(mode: RecognitionMode, vocabulary: Vocabulary): Flow<RecognitionEvent> }
interface SpeechSynthesizer{ suspend fun speak(text: String, options: SpeechOptions); fun stop() }
interface NlpEngine        { fun parse(utterance: Utterance, context: DialogueContext): ParseResult }
interface TaskPlanner      { fun plan(command: StructuredCommand): Plan }
interface Skill            { val id: String; fun canHandle(action: Action): Boolean; suspend fun execute(step: PlanStep): StepResult; suspend fun observeState(): SkillState }
```

### ۱۴.۵ NLP بدون LLM

1. **Normalizer:** ی/ي، ک/ك، نیم‌فاصله، اعداد، حذف اعراب، تبدیل محاوره (`رو`→`را`، `می‌خوام`→`می‌خواهم`، `اون`→`آن`، `بهش`→`به او`).
2. **Tokenizer** + Stemmer سبک برای افعال پیشوندی (می/نمی/ب).
3. **Intent:** ترکیب (الف) الگوهای قاعده‌محور وزن‌دار، (ب) طبقه‌بند سبک (Naive Bayes / Logistic Regression روی n-gram کاراکتری) که با مثال‌های کاربر **روی دستگاه** آموزش افزایشی می‌بیند.
4. **Entity:** Trie برای نام اپ‌ها/مخاطبین/واژه‌های یادگرفته + Fuzzy (Levenshtein آگاه به حروف هم‌صدا فارسی: ز/ذ/ض/ظ، س/ص/ث، ت/ط، ه/ح، ق/غ) + پارسر زمان/تاریخ شمسی.
5. **Context Resolver:** پشته Dialogue State (اپ فعال، آخرین مخاطب، آخرین شیء) برای ضمایر «بهش»، «اون برنامه»، «پیامش».
6. **Slot Filling + Clarification:** اگر اسلات ناقص یا اطمینان پایین → پرسش («منظورت علی احمدی هست؟»).
7. **Confidence:** هر لایه امتیاز می‌دهد؛ زیر آستانه = سؤال، نه حدس.

### ۱۴.۶ یادگیری شخصی

- همه یادگیری‌ها **رکورد قابل مشاهده، ویرایش و حذف** در Learning Center هستند.
- انواع: Alias واژگان، ترجیحات، Workflow، اصلاح Entity (وزن‌دهی مجدد)، پیشنهاد میانبر از روی تکرار (کاوش توالی در ExecutionHistory).
- **قانون امنیتی:** Workflow شامل عمل حساس، در زمان اجرا هم تأیید Biometric می‌خواهد؛ یادگیری هیچ‌وقت سطح ریسک عمل را پایین نمی‌آورد.

### ۱۴.۷ سطح ریسک عملیات

| سطح | نمونه | نیاز |
|---|---|---|
| LOW | باز کردن اپ، برگشت، تنظیم صدا | تأیید گوینده |
| MEDIUM | خواندن پیام/اعلان، تماس (Dial) | تأیید گوینده + تنظیم کاربر |
| HIGH | ارسال پیام، حذف فایل، تغییر تنظیمات امنیتی | تأیید گفتاری + **BiometricPrompt** |
| FORBIDDEN | پرداخت، خواندن رمز/کد OTP/اطلاعات بانکی | هرگز اجرا نمی‌شود |

---

## ۱۵. برنامه فازبندی (خلاصه)

| فاز | خروجی قابل تحویل | معیار پایان |
|---|---|---|
| ۰ | **طراحی UI (Canva)** + تأیید این سند | طرح‌ها دریافت و تأیید شد |
| ۱ | هسته: پروژه چندماژوله، Hilt، Room، UI همه صفحات (با داده واقعی DB)، Interfaceها | Build موفق + تست واحد |
| ۲ | سیستم صوتی: Capture، Ring Buffer، VAD، NS، Wake Word، FGS | تشخیص «سلام آلیتا» + گزارش نرخ تشخیص/هشدار اشتباه |
| ۳ | ثبت صدا و Speaker Verification | گزارش FAR/FRR واقعی |
| ۴ | STT + NLP فارسی + Context | گزارش دقت روی مجموعه تست محاوره‌ای |
| ۵ | یادگیری شخصی و Workflow | تست ذخیره/بازیابی/حذف |
| ۶ | کنترل اندروید، Skillها، Planner | اجرای چندمرحله‌ای با بررسی نتیجه |
| ۷ | TTS و مکالمه دوطرفه، barge-in، AEC | خروجی آفلاین قابل فهم |
| ۸ | بهینه‌سازی و تست نهایی (Airplane Mode، باتری، RAM، امنیت) | جدول معیارهای پذیرش با اعداد واقعی |

---

## ۱۶. پرامپت‌های طراحی Canva

### روش استفاده
1. ابتدا **پرامپت سیستم طراحی (۱۶.۰)** را بده تا هویت بصری ساخته شود.
2. سپس هر صفحه را جداگانه با پرامپت خودش بساز. **در ابتدای هر پرامپت، بخش «سبک مشترک» را هم کپی کن** تا یکدستی حفظ شود.
3. اندازه پیشنهادی: **Mobile screen — 1080 × 2400 px** (یا 390×844).
4. خروجی را به‌صورت PNG (برای هر صفحه، حالت روشن و تیره) برایم بفرست.

---

### ۱۶.۰ سبک مشترک (این بلوک را به ابتدای همه پرامپت‌ها اضافه کن)

```text
Design a modern, minimal, premium mobile app UI for "Alita" (آلیتا), an offline Persian (Farsi) voice assistant for Android.
- Layout direction: RIGHT-TO-LEFT (RTL). All text in Persian.
- Font: Vazirmatn (headings Bold, body Regular). Persian digits (۰۱۲۳).
- Style: Material Design 3, soft rounded corners (20–28px), generous spacing, subtle glassmorphism only on the central voice orb, no clutter.
- Color palette: deep indigo/night background for dark mode (#0E1020), primary electric violet (#7C5CFF), secondary aqua (#2EE6C5), warning amber (#FFB547), error coral (#FF5C7A), success green (#3DDC97). Light mode: off-white (#F6F7FB) background with the same accents.
- Iconography: outlined, rounded, 24px, consistent stroke.
- Tone: calm, trustworthy, private ("everything stays on your phone"). Show a small lock/offline badge where relevant.
- Android status bar and gesture navigation bar visible. Screen size 1080x2400.
```

---

### ۱۶.۱ هویت بصری (لوگو + آیکن)

```text
[Common style block]
Create a brand sheet for "Alita / آلیتا": an app icon (adaptive Android icon, foreground + background), a minimal logo combining a soft sound-wave with the Persian letter «آ», and a wordmark in Persian and English. Show the icon on dark and light backgrounds, a monochrome notification icon version (white, simple silhouette), and the color palette swatches with names. Clean presentation board layout.
```

### ۱۶.۲ داشبورد (صفحه اصلی) — همه وضعیت‌ها

```text
[Common style block]
Design the main Dashboard screen. Center: a large animated-looking voice orb (soft glowing sphere with fluid waves). Below the orb: the current state label in Persian and a small transcript area showing the last user sentence and the assistant reply in chat-bubble style.
Top bar: app name «آلیتا», a status chip «گوش‌به‌زنگ فعال» with a green dot, an offline badge «آفلاین», and a settings icon.
Bottom: a large microphone button (tap-to-talk), and three quick-action chips: «فرمان‌های من»، «مرکز یادگیری»، «تاریخچه».
Create 8 variations of the orb state on one board, each labeled:
1) آماده‌باش (calm, dim violet, slow breathing)
2) تشخیص عبارت بیدارباش (bright pulse)
3) تشخیص هویت (orb with fingerprint-like voice rings, aqua)
4) در حال شنیدن (waves reacting to voice level)
5) در حال پردازش (rotating subtle particles)
6) در حال اجرای عملیات (progress ring around orb with step text «در حال باز کردن تلگرام…»)
7) در حال صحبت (waves outward, aqua)
8) خطا (coral, with short message and «تلاش دوباره» button)
```

### ۱۶.۳ آنبوردینگ و مجوزها

```text
[Common style block]
Design an onboarding flow of 5 screens shown side by side:
1) Welcome: illustration of orb + phone, title «سلام، من آلیتا هستم», subtitle «دستیار صوتی شخصی تو — کاملاً آفلاین و خصوصی», button «شروع».
2) Privacy promise: three icons with text «بدون اینترنت»، «بدون سرور»، «اطلاعات فقط روی گوشی تو».
3) Permissions checklist: cards for میکروفون، اعلان‌ها، دسترسی‌پذیری (Accessibility)، خواندن اعلان‌ها، مخاطبین، بهینه‌سازی باتری. Each card: icon, one-line reason, status (granted ✓ / grant button). Mark required vs optional.
4) Device capability check: a list with live check results — «تشخیص گفتار آفلاین»، «صدای فارسی»، «حذف نویز سخت‌افزاری»، «حذف اکو» — each with a supported/not supported/using built-in engine status.
5) Battery guide: manufacturer-specific instructions (example for Xiaomi) with step illustrations, button «باز کردن تنظیمات باتری».
```

### ۱۶.۴ ثبت صدا (Voice Setup)

```text
[Common style block]
Design the Voice Setup (voice enrollment) flow, 3 screens:
1) Intro: «بیایید صدای شما را ثبت کنیم» + explanation that the voice profile is encrypted and stored only on device. Tips: quiet room, normal distance.
2) Recording step: progress indicator «جمله ۳ از ۸», a large card with the sentence to read (e.g. «سلام آلیتا، امروز هوا چطوره؟»), a live waveform, a mic button, and a real-time quality meter (نویز محیط: کم / حجم صدا: مناسب). Buttons «تکرار» and «بعدی».
3) Result: profile quality score card (e.g. «کیفیت پروفایل: عالی»), list of samples with check/retry status, buttons «ذخیره پروفایل» and «ثبت مجدد».
```

### ۱۶.۵ آموزش عبارت بیدارباش و تست صدا (Voice Training)

```text
[Common style block]
Design the Voice Training screen with two tabs: «عبارت بیدارباش» and «تست تشخیص هویت».
Tab 1: current wake phrase «سلام آلیتا» in a card, record samples (list of 10 slots filled progressively), sensitivity slider (کم ← → زیاد) with explanation of false alarms vs missed detections, and a «تست زنده» area that lights up when the phrase is detected with a score bar.
Tab 2: verification test: «یک جمله بگویید» → shows similarity score gauge, threshold marker, result ACCEPT (green) or REJECT (coral). Below: an evaluation summary card with FAR and FRR fields shown as «— اندازه‌گیری نشده» placeholder style and a «شروع ارزیابی» button.
```

### ۱۶.۶ تنظیمات دستیار

```text
[Common style block]
Design Assistant Settings as a clean grouped settings list:
Group «گوش‌به‌زنگی»: master switch «گوش‌به‌زنگی همیشه فعال», mode selector (همیشه / فقط هنگام شارژ / فقط صفحه روشن / برنامه زمانی), «توقف در باتری کم» switch.
Group «صدا و گفتار»: TTS voice picker, speech rate slider, volume slider, «پاسخ‌های کوتاه» switch, test button «پخش نمونه».
Group «پردازش صوت»: حذف نویز (switch + engine: سخت‌افزاری/نرم‌افزاری), حذف اکو, تقویت خودکار صدا.
Group «رفتار با صدای ناشناس»: radio — بی‌صدا نادیده بگیر / پاسخ کوتاه «شما را نمی‌شناسم».
Group «زبان»: لهجه, عبارت بیدارباش.
```

### ۱۶.۷ مرکز یادگیری (Learning Center)

```text
[Common style block]
Design the Learning Center screen. Header: «آلیتا چه چیزهایی از تو یاد گرفته» with summary stat cards (واژه‌های یادگرفته، ترجیحات، فرمان‌ها، اصلاحات).
Sections as tabs or segmented control: «واژه‌ها»، «ترجیحات»، «اصلاحات»، «پیشنهادها».
Example items: «تلگ ← تلگرام», «علی ← علی احمدی (مخاطب)», «خانه ← آدرس ذخیره‌شده», «مرورگر پیش‌فرض: Chrome».
Each item: edit and delete icons, date learned, source («یادگیری از اصلاح شما»).
Suggestions tab: card «این کار را ۵ بار تکرار کردی. میانبر صوتی بسازم؟» with «بساز» / «نه» buttons.
Bottom: danger zone button «پاک کردن همه حافظه یادگیری».
Also add a small pronunciation dictionary section «تلفظ اسامی» with play button per name.
```

### ۱۶.۸ فرمان‌های یادگرفته (Learned Commands)

```text
[Common style block]
Design the Learned Commands list screen: search bar «جستجوی فرمان», filter chips (همه / شخصی / پیش‌فرض / حساس).
Each command card: command name «شروع کار», trigger phrases as chips («بریم سر کار», «کار رو شروع کن»), number of steps, risk badge (کم‌خطر green / حساس amber with lock icon), usage count, enable switch.
Floating action button «فرمان جدید». Empty state illustration variant included.
Also design the command detail bottom sheet: trigger phrases editable, linked workflow preview, «تست اجرا», «حذف».
```

### ۱۶.۹ مدیریت Workflow

```text
[Common style block]
Design the Workflow Editor screen for «شروع کار».
A vertical step timeline (RTL): step cards with icon + action name in Persian: ۱) باز کردن تقویم ۲) خواندن یادآوری‌ها ۳) اعلام آب‌وهوای ذخیره‌شده. Each card: drag handle, edit, delete; risk badge if sensitive; condition text «اگر موفق بود ادامه بده».
Bottom: «افزودن مرحله» button opening a bottom sheet with categorized actions (برنامه‌ها، پیام، تنظیمات، فایل، خواندن).
Top: workflow name, trigger phrases chips, a «اجرای آزمایشی» button.
Also design a run-history view: list of past runs with status per step (✓ / ✕ / متوقف‌شده) and timestamps.
```

### ۱۶.۱۰ مجوزهای اپ‌ها (App Permissions / Skills)

```text
[Common style block]
Design the App Skills & Permissions screen. Grid or list of supported apps (Telegram, WhatsApp, Chrome, Firefox, Settings, Calendar, Contacts, Files) with their icons as generic placeholders (do not use official logos; use colored rounded squares with initial letters).
Each item: name, status chip (فعال / نیاز به دسترسی / پشتیبانی محدود), and allowed actions list with per-action toggles (باز کردن، خواندن پیام‌ها، ارسال پیام [حساس]).
Top card: system access status — «سرویس دسترسی‌پذیری: فعال», «خواندن اعلان‌ها: غیرفعال» with buttons to open system settings.
```

### ۱۶.۱۱ امنیت (Security Settings)

```text
[Common style block]
Design the Security Settings screen.
Top: security status card with shield icon «حالت امن: فعال».
Section «تأیید عملیات حساس»: info text «تشخیص صدا به‌تنهایی برای عملیات حساس کافی نیست», a list of risk levels (کم‌خطر / متوسط / حساس / ممنوع) each showing examples and the required confirmation (صدا / صدا + تأیید گفتاری / اثر انگشت یا قفل صفحه / هرگز).
Section «پروفایل صوتی»: آستانه تشخیص slider, «ثبت مجدد صدا», «حذف پروفایل صوتی» (danger).
Section «حریم خصوصی»: «پاک کردن تاریخچه مکالمه», «حذف کامل همه اطلاعات شخصی» (red danger button), and a note «هیچ اطلاعاتی از گوشی خارج نمی‌شود».
Also design the biometric confirmation dialog: «ارسال پیام به علی احمدی: «فردا تماس می‌گیرم»» with the message preview and fingerprint prompt.
```

### ۱۶.۱۲ آمار استفاده (Usage Statistics)

```text
[Common style block]
Design the Usage Statistics screen with clean charts: daily commands bar chart (7 days, Persian weekday names), success vs failed commands donut, most used commands list, wake word stats card (تشخیص‌ها، هشدارهای اشتباه گزارش‌شده), battery usage in standby card, average response time card.
All values shown as sample placeholders, clearly styled as data cards. Date range selector (امروز / هفته / ماه) using Persian (Jalali) calendar labels.
```

### ۱۶.۱۳ اعلان دائمی و ویجت

```text
[Common style block]
Design Android system UI elements for Alita:
1) The persistent foreground notification (collapsed and expanded): title «آلیتا گوش‌به‌زنگ است», subtitle «پردازش فقط روی گوشی انجام می‌شود», actions «توقف»، «صحبت کن»، «تنظیمات».
2) A Quick Settings tile (on/off states) labeled «آلیتا».
3) A home-screen widget 2x2 and 4x1 with the mini orb and a mic button.
4) A compact overlay/bottom sheet that appears over other apps when the assistant is listening (mini orb + live transcript + cancel button).
```

---

## ۱۷. تصمیم‌های تأییدشده

| موضوع | تصمیم |
|---|---|
| نام و عبارت بیدارباش | «آلیتا» / «سلام آلیتا» ✅ |
| کانال انتشار | **بازار** — APK که توسط صاحب پروژه کامپایل و امضا می‌شود ✅ |
| حداقل اندروید | 8.0 (API 26) ✅ |
| رمزنگاری DB | SQLCipher کل دیتابیس + کلید محافظت‌شده در Keystore ✅ (پیاده‌سازی شد) |
| Wake Word | نسخه اول Few-shot شخصی، مدل عمومی بعداً ✅ |
| TTS | صدای زن، VITS روی ManaTTS با G2P اختصاصی، آموزش روی GPU محلی → [`TTS_AND_DIACRITIZATION.md`](TTS_AND_DIACRITIZATION.md) |
| دانلود مدل‌ها | **از سرور خودتان، یک بار پس از اولین اجرا** (HTTPS + فهرست امضاشده + sha256). جایگزین بدون اینترنت: «نصب از فایل». مجوز INTERNET فقط برای همین بخش است. |

نکته انتشار در بازار: محدودیت سیاست Google Play درباره Accessibility در بازار به همان شکل اعمال نمی‌شود، ولی محدودیت «Restricted Settings» اندروید ۱۳ به بعد برای APKهایی که خارج از Play نصب می‌شوند همچنان برقرار است. آنبوردینگ باید راهنمای فعال‌سازی آن را نشان دهد (فاز ۶).
