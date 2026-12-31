# تالیا (Talia) 🎙️

**ضبط صدا و تبدیل گفتار به متن، کاملاً آفلاین، با موتور tinyasr تلگرام**

---

تالیا یک اپ اندروید ضبط صدا و ترنسکریپت آفلاین است که از **tinyasr** تلگرام استفاده می‌کند:
مدل‌های Zipformer کوانتیزه‌شدهٔ INT4 (~۳۵ مگابایت برای هر زبان) که کاملاً روی CPU گوشی اجرا می‌شوند — بدون اینترنت، بدون سرور، بدون اینکه حتی یک بایت صدا از دستگاه خارج شود.

## ویژگی‌ها

- 🖤 **رابط کاربری استودیویی** — صفحهٔ ضبط تمام‌مشکی با رینگ نورانی نئونی که با صدا می‌تپد، فن یادداشت‌های اخیر، متن سفید تمیز، توقف موقت و لغو ضبط
- 🔤 **فونت‌های حرفه‌ای** — Estedad برای فارسی + Inter (شبیه iOS) برای لاتین
- 🎧 **پخش‌کنندهٔ صوتی** — سرعت‌های ۱x/۱٫۵x/۲x/۰٫۵x، اسلایدر جستجو، **نشانک‌های زمان‌دار**
- 🎯 **همگام‌سازی متن و صدا** — روی هر کلمه بزنید تا به همان لحظهٔ فایل صوتی بپرد؛ کلمهٔ در حال پخش پررنگ می‌شود
- ✏️ **ویرایشگر یادداشت** — بولد، ایتالیک، هایلایت، چک‌لیست و بولت (مارک‌داون سبک)
- 🗂 **پوشه و برچسب** — جلسات، ایده‌ها، درس، شخصی، کار + برچسب‌های دلخواه با جستجو
- 🖼 **تصاویر یادداشت** — افزودن چند عکس به هر یادداشت (در PDF روی جلد و در ZIP هم می‌آیند)
- 📤 **خروجی کامل** — TXT، Markdown، Word (DOCX)، **PDF با تاریخ شمسی، شمارهٔ صفحه، واترمارک و عکس جلد**، زیرنویس SRT و بستهٔ ZIP
- 🎤 **ضبط با ترنسکریپت زنده** — متن همزمان با صحبت، در حال جریان (streaming) نمایش داده می‌شود
- ✨ **گذار دوم (second pass)** — بعد از پایان ضبط، متن با decode کامل‌زمینه‌ای و beam search بازنویسی و بهبود می‌یابد
- 🌐 **۷۵ زبان** — بستهٔ پیش‌فرض فارسی (WER ۵.۵٪ روی FLEURS)، انگلیسی، عربی، ترکی، روسی و…
- 🔎 **تشخیص خودکار زبان** با tinylid (فقط با ۴ مگابایت)
- 📑 **پاراگراف‌بندی، نقطه‌گذاری و Timestamp کلمه‌به‌کلمه** به‌صورت خودکار (tinypar + خروجی مدل)
- 📁 **وارد کردن فایل صوتی** — mp3 / m4a / wav / ogg را با MediaCodec دیکد و ترنسکریپت کن
- 📤 **خروجی SRT، کپی و اشتراک‌گذاری متن**، اشتراک فایل صوتی
- 🌙 رابط کاربری فارسی و راست‌به‌چپ با Material 3، تم تیره/روشن
- 🛡️ سرویس Foreground برای ادامهٔ ضبط خارج از اپ

## معماری

```
┌───────────────────── Android (Kotlin + Compose) ─────────────────────┐
│  RecordService (foreground)                                          │
│   ├─ AudioRecorder        ← AudioRecord 16kHz mono PCM               │
│   ├─ StreamingTranscriber ← جلسهٔ زنده tinyasr (متن لحظه‌ای)          │
│   └─ WavWriter → recordings/*.wav                                   │
│  RecognitionEngine                                                   │
│   ├─ مدل .tzf + silero VAD + tinypar (از filesDir/models)           │
│   ├─ tinyasr_file (pass دوم، beam=4) روی فایل‌های ضبط‌شده            │
│   └─ tinylid برای تشخیص زبان گفتار                                   │
│  ModelStore   ← دانلود از HuggingFace + gunzip استریمی               │
│  RecordingStore ← متادیتا و متن ضبط‌ها (JSON)                        │
└──────────────────────────────────────────────────────────────────────┘
                    │ JNI (libtalia.so)
        ┌───────────┴───────────┐
        │  tinyasr (Rust, C API) │  SIMD برای ARM (NEON/dotprod/i8mm)
        │  ~120MB RAM برای مدل   │  ~48x real-time روی Snapdragon
        └───────────────────────┘
```

- **زنده (streaming):** هر ۱۰۰ms صدا به `tinyasr_session_push` می‌رود؛ رویدادهای `commit`/`partial`/`eou` به‌صورت JSON برمی‌گردند و در UI رندر می‌شوند.
- **گذار دوم:** پس از پایان ضبط، فایل WAV با `tinyasr_file_*` (beam=4) باز decode می‌شود — دقیق‌تر، با پاراگراف‌بندی tinypar. پیشرفت در UI نمایش داده می‌شود.
- **تشخیص زبان («خودکار»):** ۳ ثانیهٔ اول باfer می‌شود، `tinylid_detect` روی زبان‌های نصب‌شده تصمیم می‌گیرد و سپس session با همان زبان ساخته می‌شود.

## ساخت

### پیش‌نیازها

- Android Studio (Ladybug یا جدیدتر) با JDK 17 + SDK 35 + NDK
- **Rust 1.85+** (tinyasr از edition 2024 استفاده می‌کند) — سورس‌ها داخل مخزن‌اند، فقط کامپایلر لازم است

### نصب Rust (ویندوز)

```powershell
winget install Rustlang.Rustup      # یا نصب از https://rustup.rs
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
```

سپس **اندروید استودیو را ببندید و دوباره باز کنید** تا PATH جدید دیده شود.
اگر cargo روی PATH نباشد، CMake خودش مسیر پیش‌فرض rustup (`%USERPROFILE%\.cargo\bin`) را هم جستجو می‌کند؛ اگر تارگتی نصب نباشد، پیام خطای دقیق با دستور رفع نمایش داده می‌شود.

### مراحل

```bash
# فقط Build — بدون کلون، بدون دانلود مدل!
./gradlew :app:assembleDebug
# خروجی: app/build/outputs/apk/debug/app-debug.apk
```

- **سورس tinyasr داخل مخزن است** (`native/tinyasr/`) — CMake با cargo برای هر ABI می‌سازد (مسیر جایگزین: قرار دادن `libtinyasr.a` آماده در `native/prebuilt/<abi>/`، که نیاز به Rust را حذف می‌کند).
- **مدل فارسی همراه APK است** (`app/src/main/assets/models/`) — پس از نصب، بدون اینترنت و بدون دانلود کار می‌کند.
- اسکریپت‌های `scripts/setup-native.sh` / `scripts/build-native.sh` اختیاری‌اند.

### عیب‌یابی

- **بعد از نصب Rust هم `cargo was not found` دیدید** → کش قبلی CMake خراب شده: اندروید استودیو را ببندید و پوشه‌های `app\.cxx` و `app\build` را حذف کنید، دوباره باز و Rebuild کنید. Gradle خودش cargo را در `%USERPROFILE%\.cargo\bin` پیدا و مستقیم به CMake می‌دهد — در ابتدای خروجی Build خط `talia: cargo (Rust) found at: ...` را می‌بینید.
- **راه مستقیم (بدون تکیه بر PATH):** فایل `local.properties` (کنار settings.gradle) را باز کنید و اضافه کنید:
  `cargo.path=C:/Users/Hamid/.cargo/bin/cargo.exe`
  (از اسلش معمولی `/` استفاده کنید؛ نیازی به `\\` نیست)
- **`rustup` بعد از `winget install` شناخته نشد** → پنجرهٔ PowerShell را ببندید و **دوباره باز کنید** (PATH فقط در ترمینال جدید اعمال می‌شود). میان‌بر سریع‌تر: همین پوشه را در PowerShell باز کنید و `.\scripts\setup-windows.ps1` را اجرا کنید — rustup را پیدا/نصب می‌کند، تارگت‌ها را اضافه می‌کند و نسخه‌ها را چاپ می‌کند.
- **`Rust target aarch64-linux-android is not installed`** → `rustup target add ...` را طبق پیام خطا اجرا کنید.
- برای اطمینان می‌توانید خارج از Android Studio هم بیلد بگیرید: `.\gradlew :app:assembleDebug` در PowerShell همان پوشه.

## مدل‌ها

**بستهٔ فارسی و اجزای پایه همراه APK باندل شده‌اند** (`app/src/main/assets/models/`) و در اولین اجرا از assets به حافظهٔ اپ کپی می‌شوند — نیاز به دانلود ندارند. سایر زبان‌ها در اولین استفاده از [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) دانلود و در `filesDir/models/` ذخیره می‌شوند:

| فایل | حجم | نقش |
|---|---|---|
| `fa.tzf` | ۳۸.۲ MB | فارسی (FLEURS WER 5.5٪، CV17 11.7٪) — **همراه اپ** |
| `silero_vad.onnx` | ۲.۱ MB | تشخیص گفتار (اجباری) — **همراه اپ** |
| `tinypar.tpar` | ۰.۸ MB | پاراگراف‌بندی خودکار — **همراه اپ** |
| `tinylid.bin` | ۴.۲ MB | تشخیص زبان گفتار (۷۸ زبان) — **همراه اپ** |
| `en-fa.tzf.gz` | ۳۰.۱ MB | انگلیسی + فارسی (دانلودی) |
| `en-ru-uk.tzf.gz` | ۳۳.۴ MB | انگلیسی + روسی + اوکراینی (دانلودی) |
| `ar.tzf.gz` | ۳۱.۳ MB | عربی (استاندارد + ۱۱ گویش) (دانلودی) |
| `tr-az.tzf.gz` | ۳۱.۳ MB | ترکی + آذربایجانی (دانلودی) |
| `en-es-it-pt.tzf.gz` | ۳۲.۲ MB | انگلیسی + اسپانیایی + ایتالیایی + پرتغالی (دانلودی) |
| `fr-de.tzf.gz` | ۳۲.۳ MB | فرانسوی + آلمانی (دانلودی) |
| `hi-mr-ur.tzf.gz` | ۳۱.۸ MB | هندی + مراتی + اردو (دانلودی) |
| `zh.tzf.gz` | ۳۷.۲ MB | چینی (ساده و سنتی) (دانلودی) |

افزودن بستهٔ جدید: به `ModelCatalog.kt` یک `Pack` اضافه کنید (نام فایل دقیقاً مطابق مخزن HF باشد).

## حریم خصوصی

- صدا و متن **هرگز از دستگاه خارج نمی‌شود** — تنها ترافیک شبکه، دانلود یک‌بارهٔ مدل‌ها از HuggingFace است.
- ضبط در سرویس Foreground با نوع `microphone` انجام می‌شود؛ متن‌ها به‌صورت محلی در `recordings.json` ذخیره می‌شوند.

## ساختار پروژه

```
cpp/                 → JNI bridge (C) + CMake
  tinyasr_jni.c      → پل بین Kotlin و C API مربع tinyasr
native/tinyasr/      → کپی vendored سورس Rust کوچک tinyasr (Apache-2.0) — داخل مخزن
app/src/main/assets/models/ → مدل فارسی + VAD/tinypar/tinylid — باندل در APK
app/src/main/java/com/talia/voice/
  native/TaliaNative.kt     → بایندینگ‌های JNI
  engine/                   → AsrEvents (پارس JSON رویدادها)، RecognitionEngine، StreamingTranscriber
  audio/                    → AudioRecorder، WavWriter، AudioImport (MediaCodec)
  data/                     → ModelCatalog، ModelStore (باندل + دانلود)، RecordingStore، Prefs (DataStore)
  service/RecordService.kt  → سرویس Foreground ضبط
  ui/                       → Compose: Record / Library / Models + تم
scripts/                    → اسکریپت‌های اختیاری setup / prebuild
```

## لایسنس

- کد تالیا: **Apache License 2.0** (فایل [LICENSE](LICENSE) و [NOTICE](NOTICE))
- tinyasr و مدل‌ها: Apache License 2.0 (از ۲۹ دسامبر ۲۰۲۶؛ قبلاً GPL-3.0)
- Silero VAD: MIT

---

## English summary

**Talia** is an Android offline voice recorder + transcriber built on Telegram's **tinyasr** (INT4 Zipformer, ~35 MB/language, 75 languages, Apache-2.0). Kotlin + Jetpack Compose UI (Persian-first, RTL), a foreground recording service with live streaming transcription, a full-context beam second pass over finished WAVs, tinylid automatic language ID, tinypar paragraphing, MediaCodec-based audio-file import, SRT export, and on-demand model downloads from Hugging Face. The JNI bridge lives in `cpp/tinyasr_jni.c`; Rust sources are fetched by `scripts/setup-native.sh` and built via CMake/cargo or the prebuilt path in `scripts/build-native.sh`.

Build: `./scripts/setup-native.sh && ./gradlew :app:assembleDebug` (JDK 17, SDK 35, NDK, Rust with Android targets).

Licensed Apache-2.0.
