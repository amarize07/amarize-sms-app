# Changelog / سجل التغييرات

All notable changes to **AMARIZE Messages** are documented in this file.  
تُوثَّق في هذا الملف جميع التغييرات المهمة في تطبيق **AMARIZE Messages**.

---

## English

### [2.0.0] - 2027-01-01 (`versionCode = 2`)
#### Added
- **Trash & Old-Message Cleanup (Room v5):** Soft-delete Trash screen with selective/full restore, XML export, export-first empty warning, and year/count (`1000 / 3000 / 5000`) cleanup without auto-delete.
- **Samsung-Style Blocking:** Separate Blocked Contacts and Blocked Messages & Conversations screens with restore, delete, and unblock actions.
- **Category XML Export & Unified Sender Rule Picker:** Export any category's messages to `<smses>` XML and configure auto-rules with two modes (Message text or unified Sender name/number with manual entry and multi-select contact/sender picker).
- **Hidden Box Enhancements:** Automatically unhides all hidden conversations/messages when disabled (with confirmation when items exist), plus custom Hidden Box ringtone and notification preview toggle.
- **Settings UX & Backup Overview:** Continuous font-size slider (`85%–145%`), unified Auto-Forward card, collapsible Settings cards (`Hidden Box`, `Auto-Forward`, `Delete Options` collapsed by default), backup totals card, Usage Guide dialog, and permanent keystore generator workflow (`generate-keystore.yml`).
#### Fixed
- **Light-Mode Status Bar Icons:** Synced `SystemBarStyle` and `WindowInsetsController` status/navigation bar icon appearance with the in-app theme mode (`ThemeMode.LIGHT` / `DARK`).
- **Archived Tab Visibility:** Hidden the Archived filter chip on Home when no archived conversations exist.
- **Category Rule Matching:** Fixed empty digit-pattern matching bug in `CategoryRuleEngine` and added `displayName` matching.
- **Warnings & Tests:** Resolved deprecated `AutoMirrored` icon and `getParcelableExtra` warnings, and aligned `ContactIntentNotificationAndArabicTest` with current Settings/Backup layouts.
- **Title Shimmer:** Softened and slowed the blue `lightSweep` shimmer on `AMARIZE Messages`.

### [1.0.0] - Initial Release (`versionCode = 1`)
#### Added
- Native Android Default SMS App (`ROLE_SMS`) inspired by Samsung One UI 6 with Light/Dark/System themes, 6 accent palettes, 4 font-size scales, and instant Arabic (RTL) / English (LTR) switching.
- Dual persistence: Android Telephony Provider (`content://sms`, `content://mms`) as the official source of truth with synchronized local Room projection (`v3`).
- Strict separation between message box `type` and carrier delivery `status`, failed-message actions (`Resend / Edit / Delete`), and persistent per-thread drafts.
- Multi-recipient compose with Arabic/digit-normalized contact search, inline in-chat search, smart OTP/link/spam analysis, scheduled sending, and per-chat auto-forwarding with history.
- Optional Hidden Box vault (PIN + `BiometricPrompt`), custom categories/rules, multi-level notifications (`Copy OTP`, `Reply`, `Mark as read`), and independent XML/JSON backups.

---

<div dir="rtl">

## العربية

### [2.0.0] - 2027-01-01 (`versionCode = 2`)
#### الإضافات
- **سلة المهملات وتنظيف الرسائل القديمة (Room v5):** شاشة سلة المهملات مع استعادة المحدد أو الكل، تصدير XML، تحذير التفريغ مع اقتراح التصدير أولاً، وحذف حسب السنة أو الأقدم من آخر `1000 / 3000 / 5000` رسالة دون حذف تلقائي.
- **حظر بأسلوب سامسونج:** شاشتان منفصلتان لجهات الاتصال المحظورة والرسائل والمحادثات المحظورة مع خيارات الاستعادة والحذف وإلغاء الحظر.
- **تصدير التصنيفات XML وتبسيط قواعد الفرز:** تصدير أي تصنيف كملف XML، وقواعد تلقائية بنمطين (نص الرسالة أو اسم/رقم المرسل يدوياً أو باختيار عدة مرسلين).
- **تحسينات الصندوق المخفي:** استعادة تلقائية لكل الرسائل والمحادثات المخفية عند تعطيله (مع تأكيد)، تخصيص نغمة إشعار، وخيار إظهار/إخفاء معاينة النص في الإشعار.
- **تحسينات الإعدادات والنسخ الاحتياطي:** شريط سحب متصل لحجم الخط (`85%–145%`)، توحيد بطاقة التوجيه التلقائي، طي بطاقات الصندوق المخفي والتوجيه التلقائي وخيارات الحذف افتراضياً، عرض إجمالي الرسائل والمحادثات في النسخ الاحتياطي، دليل الاستخدام، وسير عمل توليد keystore دائم (`generate-keystore.yml`).
#### الإصلاحات
- **أيقونات شريط الحالة في الوضع الفاتح:** مزامنة لون أيقونات شريط الحالة والتنقل مع سمة التطبيق الداخلية (`LIGHT` / `DARK`).
- **تبويب المؤرشف:** إخفاء تبويب المؤرشف في الشاشة الرئيسية عند عدم وجود محادثات مؤرشفة.
- **قواعد التصنيف التلقائية:** إصلاح مطابقة الأنماط الفارغة في `CategoryRuleEngine` ودعم المطابقة عبر اسم العرض (`displayName`).
- **التحذيرات والاختبارات:** معالجة تحذيرات `AutoMirrored` و`getParcelableExtra`، وتحديث اختبارات العربية في `ContactIntentNotificationAndArabicTest`.
- **وميض العنوان:** إبطاء حركة وميض `AMARIZE Messages` وتخفيف شدته.

### [1.0.0] - الإصدار الأول (`versionCode = 1`)
#### الإضافات
- تطبيق رسائل SMS افتراضي لأندرويد (`ROLE_SMS`) مستوحى من واجهة سامسونج One UI 6 مع الوضع الفاتح/الداكن/النظام، 6 سمات ألوان، 4 أحجام خط، وتبديل فوري بين العربية (RTL) والإنجليزية (LTR).
- تخزين مزدوج: مزود رسائل النظام الرسمي كمصدر أساسي للحقيقة مع قاعدة بيانات Room محلية متزامنة (`v3`).
- فصل صارم بين نوع الرسالة وحالة التسليم، وخيارات الرسائل الفاشلة (`إعادة إرسال / تعديل / حذف`)، وحفظ المسودات تلقائياً لكل محادثة.
- إنشاء رسائل لعدة مستلمين مع بحث ذكي لجهات الاتصال، بحث داخل المحادثة، استخراج رموز التحقق وكشف الروابط المشبوهة، جدولة الإرسال، والتحويل التلقائي مع السجل.
- الصندوق المخفي (PIN وبصمة `BiometricPrompt`)، التصنيفات والقواعد التلقائية، الإشعارات متعددة المستويات (`نسخ رمز التحقق`، `رد`، `وضع كمقروء`)، ونسخ احتياطي مستقل بصيغتَي XML وJSON.

</div>
