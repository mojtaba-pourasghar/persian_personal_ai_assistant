# آریا — دستیار صوتی شخصی فارسی (آفلاین، بدون LLM)

دستیار صوتی اندروید که بدون اینترنت، بدون LLM و بدون سرور، صدای صاحب گوشی را تشخیص می‌دهد،
فرمان‌های فارسی محاوره‌ای را می‌فهمد، عملیات واقعی انجام می‌دهد و از کاربر یاد می‌گیرد.

- سند مهندسی: [`docs/ARIA_PROJECT_OVERVIEW.md`](docs/ARIA_PROJECT_OVERVIEW.md)
- پیشنهاد TTS و اعراب‌گذاری: [`docs/TTS_AND_DIACRITIZATION.md`](docs/TTS_AND_DIACRITIZATION.md)
- طرح‌های UI (Canva): [`images/`](images/)

## وضعیت توسعه

| فاز | عنوان | وضعیت |
|---|---|---|
| ۰ | طراحی UI + تأیید معماری | ✅ |
| ۱ | هسته برنامه (ماژول‌ها، DI، پایگاه داده رمزگذاری‌شده، UI، رابط‌ها) | ✅ این نسخه |
| ۲ | سیستم صوتی (Capture، VAD، حذف نویز، Wake Word، Foreground Service) | ⏳ |
| ۳ | ثبت صدا و Speaker Verification (FAR/FRR) | ⏳ |
| ۴ | STT آفلاین + NLP فارسی | ⏳ |
| ۵ | یادگیری شخصی | ⏳ |
| ۶ | کنترل اندروید (Accessibility، Skills، Planner) | ⏳ |
| ۷ | TTS فارسی | ⏳ |
| ۸ | بهینه‌سازی و تست نهایی | ⏳ |

### فاز ۱ دقیقاً چه چیزی دارد
- **۸ ماژول Gradle** با وابستگی یک‌طرفه (هیچ ماژولی به پیاده‌سازی داخلی ماژول دیگر وابسته نیست).
- **پایگاه داده Room + SQLCipher**: کل دیتابیس رمزگذاری شده است. کلید ۲۵۶ بیتی تصادفی است و با کلید AES-GCM در **Android Keystore** wrap می‌شود.
- **بدون مجوز INTERNET**، پشتیبان‌گیری ابری و انتقال دستگاه‌به‌دستگاه غیرفعال است.
- **رابط همه موتورها** (`AudioCapture`، `VoiceActivityDetector`، `WakeWordDetector`، `SpeakerVerifier`، `SpeechRecognizer`، `SpeechSynthesizer`، `NlpEngine`، `Skill`).
- **ماشین حالت دستیار** (خالص و تست‌شده). UI فقط وضعیت واقعی را نشان می‌دهد. چون موتورهای صوتی هنوز نصب نشده‌اند، وضعیت «غیرفعال — موتورهای صوتی هنوز نصب نشده‌اند» نمایش داده می‌شود؛ هیچ انیمیشن نمایشی وجود ندارد.
- **سیاست ریسک** (`RiskPolicy`): صدا به‌تنهایی هرگز عملیات حساس را مجاز نمی‌کند؛ Workflow به اندازه پرخطرترین مرحله‌اش حساس است؛ عملیات ممنوع (پرداخت، خواندن رمز/OTP) هرگز اجرا نمی‌شود.
- **صفحه‌ها طبق طرح Canva** (RTL، فونت وزیرمتن، تم تیره و روشن):
  آنبوردینگ (خوش‌آمد، حریم خصوصی، مجوزها، **بررسی واقعی قابلیت‌های دستگاه**، راهنمای باتری مخصوص هر برند)،
  داشبورد با گوی صوتی، فرمان‌های من، ویرایشگر Workflow، مرکز یادگیری (واژه‌ها، ترجیحات، اصلاحات، تلفظ اسامی، پیشنهادها)،
  تنظیمات دستیار، مهارت‌ها و دسترسی برنامه‌ها، امنیت (با BiometricPrompt)، آمار استفاده، سابقه اجرا، ثبت صدا، آموزش صدا.
- قابلیت‌هایی که موتورشان در فازهای بعدی می‌آید، با پیام صریح «در فاز X اضافه می‌شود» علامت خورده‌اند و دکمه‌شان غیرفعال است.

## ساخت APK

پیش‌نیازها: JDK 17 یا جدیدتر، Android SDK (platform 35، build-tools 35).

```bash
./gradlew assembleDebug
```

خروجی: `app/build/outputs/apk/debug/app-debug.apk`

برای نسخه انتشار (بازار)، ابتدا کلید امضا را بسازید و `signingConfig` را تنظیم کنید:

```bash
./gradlew assembleRelease
```

### تست‌ها

```bash
./gradlew test
```

```bash
./gradlew :core:designsystem:verifyPaparazziDebug
```

- تست واحد: تقویم جلالی (رفت‌وبرگشت ۴۰۰۰ روز)، نرمال‌ساز فارسی، عدد به حروف، ماشین حالت، سیاست ریسک، AssistantManager.
- تست تصویری (Paparazzi): گوی صوتی در همه وضعیت‌ها و اجزای طراحی در تم تیره و روشن، که خارج از دستگاه رندر می‌شوند.

## ساختار ماژول‌ها

```text
:app                  Activity، ناوبری، صفحه‌ها (feature/*)، اتصال Hilt
:assistant            AssistantManager (ارکستراتور) + EngineSet          ← Kotlin خالص
:core:domain          مدل‌ها، رابط موتورها، RiskPolicy، ماشین حالت      ← Kotlin خالص
:core:common          تقویم جلالی، اعداد فارسی، نرمال‌ساز متن            ← Kotlin خالص
:core:data            Room + SQLCipher، DAOها، Repositoryها، DataStore
:core:security        Keystore، کلید دیتابیس، BiometricPrompt
:core:platform        بررسی قابلیت دستگاه، مجوزها، برنامه‌های نصب‌شده، راهنمای باتری
:core:designsystem    تم، فونت وزیرمتن، گوی صوتی، اجزای مشترک
```

## مجوزها
- فونت Vazirmatn: SIL Open Font License 1.1 ([`docs/licenses/Vazirmatn-OFL.txt`](docs/licenses/Vazirmatn-OFL.txt))
- SQLCipher Community: BSD-style
- AndroidX / Hilt / Kotlin: Apache-2.0
