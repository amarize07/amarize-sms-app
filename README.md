<div align="center">

# AMARIZE Messages

**Full-featured Android SMS & MMS messaging app inspired by Samsung One UI 6**  
**تطبيق رسائل SMS وMMS متكامل لأندرويد مستوحى من واجهة سامسونج One UI 6**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%E2%80%9336)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20M3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[**English**](#english) • [**العربية**](#العربية)

</div>

---

<a id="english"></a>

## English

### Overview

**AMARIZE Messages** (`AMARIZE SMS Messages`) is a native Android Default SMS App (`ROLE_SMS`) built entirely with Kotlin and Jetpack Compose, inspired by Samsung **One UI 6**. It operates with **zero Firebase or Google Play Services dependencies** and keeps the Android Telephony Provider (`content://sms`, `content://mms`) as the single official source of truth.

### Key Features

- **Samsung One UI 6 Experience** — Clean rounded cards (`24.dp`), edge-to-edge layout synced with Light/Dark status bar icon colors, Light/Dark/System themes, 6 accent color palettes, continuous font-size slider (`85%–145%`), dynamic Archived tab visibility, and instant **English (LTR) / Arabic (RTL)** switching with bundled local fonts (`Plus Jakarta Sans` & `Cairo`).
- **Dual Persistence & Safe Sync** — Messages are written to the Android Telephony Provider first so they remain intact even if the app is uninstalled. A local Room database (`v5`) acts as a fast synchronized projection under Mutex coordination using keyset pagination.
- **Accurate Delivery Tracking** — Strict separation between message box `type` (`Inbox`, `Sent`, `Draft`, `Outbox`, `Failed`, `Queued`) and carrier delivery `status` (`Delivered`, `Pending`, `Delivery failed`). Failed outgoing messages show a red error icon with **Resend / Edit / Delete** actions, and unsent drafts persist per conversation.
- **Smart Messaging Tools** — On-device OTP extraction (with one-tap copy), suspicious link detection, spam heuristics, multi-recipient composing with Arabic/digit-normalized contact search, inline in-chat search, message pinning, starring, archiving, reminders, and scheduled sending (`WorkManager`).
- **Trash & Old-Message Cleanup** — Deleted messages move into the in-app **Trash** first (never removed from the system provider until emptied from Trash), with restore, XML export, and cleanup by year or keeping the newest `1000 / 3000 / 5000` messages (no auto-delete).
- **Samsung-Style Blocking** — Separate **Blocked Contacts** and **Blocked Messages & Conversations** screens supporting restore, delete, and unblock.
- **Categories, Auto-Rules & XML Export** — Optional custom categories with per-category XML export and simplified 2-mode auto-rules (**Message text** or **Sender name/number** with manual entry or multi-select contact picker) without overwriting manual category assignments.
- **Hidden Box (Privacy Vault)** — Optional PIN (salted hash) and `BiometricPrompt` lock with custom notification ringtone, notification preview toggle, automatic unhide-all when disabled, and stealth 3-tap title access.
- **Per-Chat Auto-Forward & History** — Time-bounded and count-limited incoming SMS forwarding (up to 3 months / 500 messages max, default 50) with self-loop protection, unified collapsible Settings card, active rule management, and full forwarding history.
- **Multi-Level Notifications** — Priority cascade (`Per-Sender Override → Category Setting → Global Setting`, honoring Hidden Box ringtone/preview rules) with **Copy OTP**, inline **Reply**, and **Mark as read** actions.
- **Independent Dual Backups** —
  1. **Messages Backup (XML):** Compatible with *SMS Backup & Restore* (`<smses>`), including full, Trash, and per-category export, restored into the Telephony Provider first with duplicate protection.
  2. **App Config Backup (JSON):** Separate settings/categories/rules backup protected with SHA-256 integrity checks and Keystore-backed `HmacSHA256` fingerprints (no message contents or raw phone numbers).

### Tech Stack & Specifications

| Item | Value |
|---|---|
| Application ID | `com.aistudio.amarize.messages` |
| Min / Target / Compile SDK | `24` (Android 7.0) / `36` / `36` |
| Version | `2.0.0` (`versionCode = 2`) |
| Language & UI | Kotlin `2.4.21`, Jetpack Compose (BOM `2024.09.00`), Material 3 |
| Build System | Gradle `9.3.1`, AGP `9.1.1`, KSP `2.3.14` |
| Core Libraries | Room `2.7.0`, DataStore `1.1.7`, WorkManager `2.10.0`, Biometric `1.1.0`, Coil `2.7.0` |
| Testing | JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test |
| APK Output | Single universal APK (`app-debug.apk`) |

### Permissions

All permissions are declared strictly in [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) for Default SMS App functionality:

| Permission | Purpose |
|---|---|
| `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS` | Read, receive, and send SMS messages (`ROLE_SMS`) |
| `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | Receive and process incoming MMS messages |
| `READ_CONTACTS` | Display contact names and support recipient search |
| `READ_PHONE_STATE` | Multi-SIM detection and carrier subscription selection |
| `POST_NOTIFICATIONS`, `VIBRATE` | Incoming message, OTP, reminder, and failure alerts |
| `USE_BIOMETRIC` | Optional biometric unlock for Hidden Box |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE` | Carrier MMS download/send network handling |

### Getting Started & Building

#### Prerequisites
- **JDK 21** (compilation targets Java 11 bytecode)
- **Android SDK** with Platform 36 and Build-Tools installed
- **Android Studio** (optional, recommended for interactive development)

#### 1. Clone the Repository
```bash
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>
```

#### 2. Generate a Local Debug Keystore (First Time Only)
`debug.keystore` is excluded from Git for security. Before building locally, generate one in the project root:
```bash
keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

#### 3. Build Universal Debug APK
```bash
chmod +x gradlew
./gradlew :app:assembleDebug
```
The output APK will be generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

#### 4. Run Unit Tests & Lint
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

#### Release Signing (Optional)
Release builds read signing credentials from environment variables (do **not** commit keystores or passwords):
- `KEYSTORE_PATH` (defaults to `./my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`

### CI / GitHub Actions

This repository includes three workflows under `.github/workflows/`:
- **`android-ci.yml`** — Runs automatically on pushes/PRs to `main`/`master`: runs unit tests, builds APK artifacts, and runs lint.
- **`generate-keystore.yml`** — Manual workflow (`workflow_dispatch`) to generate a permanent upload keystore (`.jks`) artifact for release signing.
- **`ai-context.yml`** — Manual workflow (`workflow_dispatch`) for generating structured repository context artifacts.

### Documentation

- [`CHANGELOG.md`](CHANGELOG.md) — Release history and version notes.
- [`PROJECT_CONTEXT.md`](PROJECT_CONTEXT.md) — Core architecture, module boundaries, invariants, and Mermaid component diagram.
- [`CODE_INDEX.md`](CODE_INDEX.md) — Symbol-level engineering index mapping files, classes, dependencies, features, and change impact.

### Contributing

1. Read `PROJECT_CONTEXT.md` before changing core Telephony, Room sync, or backup modules.
2. Keep `SmsProviderManager` as the sole `ContentResolver` adapter and never merge XML and JSON backup formats.
3. Preserve `ROLE_SMS` intent filters in `AndroidManifest.xml`.
4. Submit a pull request after verifying `./gradlew :app:assembleDebug` and unit tests pass.

### Contact & License

- **Developer:** AMARIZE creative&tech (`amarize07@gmail.com`)
- **License:** Released under the [MIT License](LICENSE).

---

<a id="العربية"></a>

<div dir="rtl">

## العربية

### نظرة عامة

تطبيق **AMARIZE Messages** (`AMARIZE SMS Messages`) هو تطبيق رسائل SMS وMMS افتراضي لأندرويد (`ROLE_SMS`) مبني بالكامل بلغة **Kotlin** وواجهة **Jetpack Compose** ومستوحى من تصميم سامسونج **One UI 6**. يعمل التطبيق **دون أي اعتماد على خدمات Google Play أو Firebase**، ويعتمد على مزود النظام الرسمي (`content://sms` و`content://mms`) كمصدر وحيد وأساسي للحقيقة.

### المميزات الرئيسية

- **تجربة One UI 6 كاملة** — بطاقات دائرية أنيقة (`24.dp`)، عرض من الحافة إلى الحافة مع توافق لون أيقونات شريط الحالة في الوضع الفاتح والداكن، 6 سمات ألوان، شريط سحب متصل لحجم الخط (`85%–145%`)، إخفاء تبويب المؤرشف تلقائياً عند خلوّه، وتبديل فوري بين **العربية (RTL)** و**الإنجليزية (LTR)** مع خطوط مضمنة محلياً (`Cairo` و`Plus Jakarta Sans`).
- **تخزين مزدوج ومزامنة آمنة** — تُحفظ كل رسالة في مزود الرسائل الرسمي للنظام أولاً لضمان بقائها حتى بعد حذف التطبيق، وتعمل قاعدة بيانات **Room** (`v5`) كنسخة محلية سريعة متزامنة باستخدام `Mutex` وترقيم مفتاحي (Keyset Pagination).
- **دقة تتبع حالة الرسالة والتسليم** — فصل صارم بين نوع الرسالة (`وارد`، `مرسل`، `مسودة`، `صادر`، `فشلت`، `بالانتظار`) وحالة التسليم من الشبكة (`وصلت`، `بانتظار التسليم`، `فشل التسليم`). تظهر أيقونة حمراء عند الفشل مع خيارات **إعادة إرسال / تعديل / حذف**، وتُحفظ المسودات تلقائياً لكل محادثة.
- **أدوات رسائل ذكية** — استخراج رموز التحقق (OTP) مع زر نسخ سريع، تنبيهات الروابط المشبوهة والرسائل المزعجة، إنشاء رسالة لعدة جهات اتصال مع بحث ذكي يدعم توحيد الحروف العربية والأرقام، بحث فوري داخل المحادثة، تثبيت، تمييز بنجمة، أرشفة، تذكيرات، وجدولة الإرسال عبر `WorkManager`.
- **سلة المهملات وتنظيف الرسائل القديمة** — تُنقل الرسائل المحذوفة إلى سلة المهملات داخل التطبيق دون حذفها من النظام إلا بعد تفريغ السلة، مع إمكانية الاستعادة وتصدير السلة كملف XML، وحذف الرسائل حسب السنة أو الإبقاء على آخر `1000 / 3000 / 5000` رسالة (دون حذف تلقائي).
- **حظر بأسلوب سامسونج** — شاشات منفصلة لجهات الاتصال المحظورة والرسائل والمحادثات المحظورة مع خيارات الاستعادة والحذف وإلغاء الحظر.
- **تصنيفات وقواعد تلقائية وتصدير XML** — إنشاء تصنيفات مخصصة مع تصدير كل تصنيف كملف XML وقواعد تلقائية مبسّطة (**نص الرسالة** أو **اسم أو رقم المرسل** يدوياً أو باختيار عدة مرسلين) دون استبدال التصنيف اليدوي.
- **الصندوق المخفي (الخزنة)** — قفل اختياري برمز PIN وبصمة `BiometricPrompt` مع تخصيص نغمة الإشعار، خيار إظهار/إخفاء معاينة النص في الإشعار، استعادة كل الرسائل المخفية تلقائياً عند تعطيل الصندوق، وفتحه بالضغط 3 مرات على عنوان التطبيق.
- **تحويل الرسائل التلقائي والسجل** — تحويل الرسائل الواردة لمحادثة معينة بمدة وعدد محددين (بحد أقصى 3 أشهر / 500 رسالة، افتراضياً 50) ضمن بطاقة موحدة قابلة للطي في الإعدادات مع حماية من الحلقات التكرارية وسجل كامل.
- **إشعارات متعددة المستويات** — أولوية متدرجة (`إعداد المرسل ← إعداد التصنيف ← الإعداد العام` مع احترام نغمة ومعاينة الصندوق المخفي) مع أزرار **نسخ رمز التحقق** و**الرد المباشر** و**وضع كمقروء**.
- **نسختان احتياطيتان مستقلتان** —
  1. **نسخة الرسائل (XML):** متوافقة مع *SMS Backup & Restore* (شاملة، أو لسلة المهملات، أو لتصنيف محدد) وتُستعاد عبر مزود النظام أولاً مع منع التكرار.
  2. **نسخة الإعدادات (JSON):** ملف مستقل للإعدادات والتصنيفات والقواعد محمي بتحقق `SHA-256` وبصمات `HmacSHA256` عبر Android Keystore (دون محتوى الرسائل أو الأرقام الخام).

### التقنيات والمواصفات

| العنصر | القيمة |
|---|---|
| معرف التطبيق (`applicationId`) | `com.aistudio.amarize.messages` |
| الحد الأدنى / المستهدف / التجميع | `24` (أندرويد 7.0) / `36` / `36` |
| الإصدار | `2.0.0` (`versionCode = 2`) |
| اللغة والواجهة | Kotlin `2.4.21`، Jetpack Compose (BOM `2024.09.00`)، Material 3 |
| نظام البناء | Gradle `9.3.1`، AGP `9.1.1`، KSP `2.3.14` |
| المكتبات الأساسية | Room `2.7.0`، DataStore `1.1.7`، WorkManager `2.10.0`، Biometric `1.1.0`، Coil `2.7.0` |
| الاختبارات | JUnit `4.13.2`، Robolectric `4.16.1`، Compose UI Test |
| مخرجات البناء | نسخة APK واحدة عالمية (`app-debug.apk`) |

### الصلاحيات المستخدمة

جميع الصلاحيات معلنة في [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) وتقتصر على متطلبات تطبيق الرسائل الافتراضي:

| الصلاحية | الغرض |
|---|---|
| `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS` | قراءة واستقبال وإرسال رسائل SMS (`ROLE_SMS`) |
| `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | استقبال ومعالجة رسائل الوسائط MMS |
| `READ_CONTACTS` | عرض أسماء جهات الاتصال والبحث عن المستلمين |
| `READ_PHONE_STATE` | التعرف على الشرائح المتعددة واختيار شريحة الإرسال |
| `POST_NOTIFICATIONS`, `VIBRATE` | إشعارات الرسائل الواردة ورموز OTP والتذكيرات وفشل الإرسال |
| `USE_BIOMETRIC` | فتح الصندوق المخفي بالبصمة (اختياري) |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE` | التعامل مع شبكة مزود الخدمة لإرسال واستقبال MMS |

### التثبيت والبناء

#### المتطلبات
- **JDK 21** (مع استهداف Java 11 للـ Bytecode)
- **Android SDK** مع Platform 36 وBuild-Tools
- **Android Studio** (اختياري ومُوصى به للتطوير)

#### 1. استنساخ المستودع
```bash
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>
```

#### 2. إنشاء مفتاح Debug محلي (لأول مرة فقط)
تم استبعاد ملف `debug.keystore` من Git لأسباب أمنية. أنشئ مفتاحاً محلياً في المجلد الرئيسي قبل البناء:
```bash
keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

#### 3. بناء نسخة APK عالمية واحدة
```bash
chmod +x gradlew
./gradlew :app:assembleDebug
```
ستجد الملف الناتج في المسار:
```text
app/build/outputs/apk/debug/app-debug.apk
```

#### 4. تشغيل الاختبارات وفحص Lint
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

#### توقيع نسخة الإصدار (اختياري)
تقرأ نسخة `release` بيانات التوقيع من متغيرات البيئة (لا ترفع ملفات المفاتيح أو كلمات المرور إلى Git):
- `KEYSTORE_PATH` (الافتراضي `./my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`

### التكامل المستمر (GitHub Actions)

يحتوي المشروع على ثلاثة ملفات عمل في `.github/workflows/`:
- **`android-ci.yml`** — يعمل تلقائياً عند الدفع أو طلبات الدمج على `main`/`master`: يشغّل الاختبارات، يبني ملفات APK، وينفذ `lintDebug`.
- **`generate-keystore.yml`** — مسار عمل يدوي (`workflow_dispatch`) لتوليد مفتاح توقيع دائم (`.jks`) وتحميله من Artifacts.
- **`ai-context.yml`** — مسار عمل يدوي (`workflow_dispatch`) لتوليد ملفات سياق المشروع للذكاء الاصطناعي.

### التوثيق

- [`CHANGELOG.md`](CHANGELOG.md) — سجل الإصدارات وملاحظات التحديثات.
- [`PROJECT_CONTEXT.md`](PROJECT_CONTEXT.md) — المعمارية الأساسية، حدود الوحدات، القواعد الإلزامية، ومخطط المكونات.
- [`CODE_INDEX.md`](CODE_INDEX.md) — فهرس هندسي تفصيلي يربط الملفات والكلاسات والدوال والاعتماديات وتأثير التعديلات.

### المساهمة

1. راجع `PROJECT_CONTEXT.md` قبل تعديل وحدات Telephony أو مزامنة Room أو النسخ الاحتياطي.
2. حافظ على `SmsProviderManager` كمحول وحيد لـ `ContentResolver` ولا تدمج نسختَي XML وJSON.
3. لا تحذف فلاتر `ROLE_SMS` من `AndroidManifest.xml`.
4. تأكد من نجاح `./gradlew :app:assembleDebug` واختبارات الوحدة قبل فتح Pull Request.

### التواصل والترخيص

- **المطوّر:** AMARIZE creative&tech (`amarize07@gmail.com`)
- **الترخيص:** مرخّص بموجب [رخصة MIT](LICENSE).

</div>
