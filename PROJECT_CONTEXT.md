# AMARIZE Messages (`AMARIZE SMS Messages`) — Project Context

> **Purpose:** Self-contained architectural guide for developers and AI coding assistants. Reading this document provides complete context on module responsibilities, strict invariants, component wiring, and safe extension points without needing to scan the entire repository.

---

## 1. Product Summary & Design System
- **App Name:** `AMARIZE Messages` (Full: `AMARIZE SMS Messages`, Developer: `AMARIZE creative&tech`, Contact: `amarize07@gmail.com`)
- **UI Reference:** Samsung Messages (**One UI 6**) — clean rounded cards (`24.dp`), generous spacing, pill-shaped category filter bar (with dynamic Archived tab visibility), edge-to-edge layout (`enableEdgeToEdge()` synced with in-app Light/Dark status bar icon appearance), Light/Dark/System themes, 6 customizable accent palettes, continuous font-size slider (`85%–145%`), subtle animated `lightSweep` title shimmer, and instant Arabic (**RTL**) / English (**LTR**) switching.
- **Typography:** Bundled local Google Fonts (`res/font/cairo.ttf`, `res/font/plus_jakarta_sans.ttf`) — no downloadable font providers.
- **Zero Google/Firebase Dependencies:** Strictly pure AndroidX + Kotlin + Room + DataStore + WorkManager + Biometric + Coil.

---

## 2. Core Architecture & Mandatory Invariants

### A. Dual Persistence (Official Source of Truth vs Projection)
1. **Android Telephony Provider (`content://sms`, `content://mms`, `content://mms-sms`)** is the **sole official source of truth**. Every sent, received, or restored message is written to the system provider FIRST so messages survive uninstallation and remain visible to other SMS apps.
2. **Local Room Database (`amarize_messages.db`, schema v5 with `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, and `MIGRATION_4_5`)** is a fast synchronized projection + app-exclusive metadata store (categories, rules, pins, archives, favorites, hidden messages, Trash soft-deletes, reminders, per-thread drafts, scheduled outgoing messages, auto-forward rules/history, blocked senders, and per-sender notification overrides). It NEVER replaces Telephony Provider.
3. **Default SMS App Role (`ROLE_SMS`)**: Required in `AndroidManifest.xml` (`SMS_DELIVER`, `WAP_PUSH_DELIVER`, `SEND`/`SENDTO` `smsto:`, `RespondViaMessageService`).

### B. Strict Separation of `TYPE` vs `STATUS` vs `ERROR_CODE`
- **`MessageEntity.type`** (`SmsBoxType`): `INBOX (1)`, `SENT (2)`, `DRAFT (3)`, `OUTBOX (4)`, `FAILED (5)`, `QUEUED (6)`.
- **`MessageEntity.status`** (`DeliveryStatus`): `NONE (-1)`, `COMPLETE (0)`, `PENDING (64)`, `FAILED (128)`.
- **`MessageEntity.errorCode`**: Network/SmsManager failure code.
- **Rules:**
  - `ACTION_SMS_SENT` updates **`type`** (`SENT` or `FAILED`), NEVER `status`.
  - `ACTION_SMS_DELIVERED` updates **`status`** (`COMPLETE` or `FAILED`), NEVER `type`.
  - Absence of a delivery report NEVER leaves a sent message stuck as "Sending".

### C. Strict Separation of Concerns (Who Talks to Whom)
| Component | Allowed Responsibility | Strictly Forbidden |
|---|---|---|
| `SmsProviderManager` | Reads/writes `ContentResolver` (`Telephony`, `ContactsContract`, `SubscriptionManager`) | NEVER touches Room DB |
| `MessageSyncManager` | All Room writes under a single `Mutex`; keyset pagination (`_id > lastSeenId`) | NEVER writes directly to Telephony Provider |
| `SyncCoordinator` | Central Mutex + 350ms debounce coalescing + priority routing + `ContentObserver` + `WorkManager` | NEVER touches Provider or Room directly |
| `SmsDeliverReceiver` / `MmsDeliverReceiver` / `SmsSender` / `MmsSender` | Insert-Once into Provider, then trigger `MessageSyncManager` / `SyncCoordinator` | NEVER double-insert the same message |

### D. Sync & Safety Rules
- **Keyset Pagination & Batched IO Sync:** Always `WHERE _id > :lastSeenId ORDER BY _id ASC` in batches (200 SMS / 50 MMS) stopping cursor iteration at `batchSize` — **NEVER put `LIMIT` in `ContentResolver.query(sortOrder)`** (throws `SQLiteException` on OEMs). All sync, quick-signature (`O(1)` count/max queries), and provider lookups run strictly on `Dispatchers.IO` inside Room `withTransaction` batches with per-sync contact/thread/conversation caches, while `AppContainer` uses lazy initialization so cold startup stays non-blocking.
- **Invalid `threadId` Handling:** Reject `providerId <= 0` only. If `providerId > 0` and `threadId <= 0`, NEVER drop the message; attempt fallback lookup via `findExistingThreadIdForAddress`, otherwise store with `threadId = null`, `needsThreadResolution = true`, and show under an orphan thread until resolved.
- **Guarded Deletion Reconciliation:** Never delete local Room messages unless `readAllProviderIds` returns `ProviderReadResult.Success(isCompleteRead = true)` AND `READ_SMS` + `ROLE_SMS` are held, scoped strictly to `[minId, maxId]` read.

### E. Category, Hidden Box & Notification Rules
- **No Pre-Created Categories:** Fresh installs start with zero user categories; the Hidden Vault category is created lazily only if/when a user moves a conversation into the Hidden Box.
- **Single-Category Rule:** `ConversationEntity.categoryId` holds at most ONE category ID. Manual assignments set `isManualCategory = true` so `CategoryRuleEngine` never overwrites them.
- **Safe Category Deletion & XML Export:** Deleting a category reassigns its conversations to `parentCategoryId` (or `null` = Main/All) and deletes its rules—never deletes messages or conversations. Each category can also export its non-trashed messages as `<smses>` XML via `MessagesXmlBackupManager.exportCategoryToUri()`.
- **Auto-Categorization Rules:** Rules offer two UI modes in `AddRuleDialog`: **Message text** (`MESSAGE_TEXT`) and unified **Sender name or number** (manual entry or `NewMessageScreen`-style multi-select contact/sender picker; `CategoryRuleEngine.matchCategoryForMessage()` checks normalized digits, exact/substring address, and `displayName`, guarding against empty digit patterns).
- **Hidden Box & Non-Essential Defaults:** Non-essential toggles (`otpDetectionEnabled`, `spamDetectionEnabled`, `suspiciousLinkProtection`, `hiddenBoxVisible`, `showHiddenVaultInHomeBar`, `hiddenBoxShowNotificationContent`, `delaySendingEnabled`, `autoReplyEnabled`, `requestDeliveryReports`) default to `false`. Hidden Box supports optional salted PIN + `BiometricPrompt`, custom notification ringtone (`hiddenBoxRingtoneUri`), notification preview toggle (`hiddenBoxShowNotificationContent`), and **automatically restores all hidden conversations and messages when disabled** (`unhideAllHiddenContent()`). When enabled with `showHiddenVaultInHomeBar == false`, tapping the app title **3 times** in the Home TopAppBar opens `HiddenBoxScreen`.
- **Trash Soft-Delete & Old-Message Cleanup (No Auto-Delete):** Deleting messages or conversations moves them into the in-app **Trash** (`TrashScreen`) without removing them from Android Telephony Provider until permanently deleted/emptied from Trash. Trash supports restoring selected/all items, exporting Trash to XML (`exportTrashToUri()`), and permanent deletion with export-first warning. Cleanup by year or keeping the newest `1000 / 3000 / 5000` messages also copies removed items to Trash; automatic deletion is intentionally never offered.
- **Samsung-Style Blocking:** Settings splits blocking into **Blocked Contacts** (`BlockedContactsScreen`) and **Blocked Messages & Conversations** (`BlockedMessagesScreen`), allowing restore, delete, or unblock actions.
- **Multi-Level Notification Priority:** `Per-Sender Override -> Category Setting -> Global Setting` (with Hidden Box `hiddenBoxRingtoneUri` / `hiddenBoxShowNotificationContent` taking priority for vault threads). Muted sender/category suppresses sound and vibration via silent channel. Incoming message alerts include **Copy OTP** (when present), inline **Reply** (`RemoteInput`), and **Mark as read** (`ACTION_MARK_READ` via `NotificationActionReceiver`).
- **Conversation & Home Navigation UX (One UI 6):**
  - External SMS/MMS intents from Phone or Contacts apps (`ACTION_VIEW` / `ACTION_SENDTO` / `ACTION_SEND` with a single recipient URI) route via `DeepLinkTarget.ContactChat` and `MessagingRepository.openOrCreateConversationForAddress()` directly into `ConversationScreen` (reusing the matching conversation or creating one cleaned up if left empty). Multiple recipients or body-only shares route to `NewMessageScreen`.
  - Home screen uses the TopAppBar search icon (`AdvancedSearchScreen` with collapsed filter panel by default) and a 3-dot overflow menu (`Starred Messages` + `Settings`), with no inline search bar pill. System Back clears active conversation selection (or overflow menu) before exiting the app.
  - Inside `ConversationScreen`, a search icon next to the sender notification bell toggles Samsung/WhatsApp-style inline in-chat search (`query`, `match counter`, up/down navigation, highlighted matches), and opening a chat positions immediately at the latest message without visible scroll animation.
  - **Long-Press Message Menu, Details & Selection:** Single tap does not trigger the popup menu; **long-pressing** a message activates the selection TopAppBar (`count`, `multi-select mode toggle`, `hide (eye)`, `delete`, plus `copy` only when `> 1` message is selected) and displays an anchored root-level `MessageContextMenuOverlay` beside the bubble (`Copy text`, `Select text`, `Forward`, `Share`, `Star/Unstar message`, `Reminder`, `View details`) using physical `absoluteOffset` coordinates so LTR/RTL layout and `TopAppBar` interaction stay unobstructed. `View details` displays both message box `type` and delivery `status` (`Delivered` / `Pending` / `Delivery failed`). Failed outgoing messages display a red error icon with `Resend` / `Edit` / `Delete` actions, and unsent composer text persists per conversation in `ConversationEntity.draftText`.
  - **New Message & Multi-Recipient Compose (`NewMessageScreen`):** Queries all device phone contacts without truncation (`SmsProviderManager.queryDeviceContacts`), filters with Arabic/digit-normalized matching (`SmartMessageAnalyzer.matchesContactQuery`), and supports selecting multiple contacts or comma/semicolon-separated numbers via removable chips, dispatching individual SMS/MMS messages per recipient via `MessagingRepository.sendToRecipients()`.
  - **Composer `+` Menu (Attachment / Schedule / Contacts):** The `+` button in the conversation composer opens `Attachment` (Android Photo Picker), `Schedule sending` (Date & Time picker persisted in `scheduled_messages` and dispatched via `ScheduledMessageWorker`), and `Contacts` (inserts device contact details into the composer).
  - **Per-Chat Auto-Forward & History:** Configurable from the conversation 3-dot menu (`AutoForwardDialog` with Start Date/Time, Stop Date/Time, Recipient number/contact picker, and live Stop action). Evaluated on live incoming SMS in `SmsDeliverReceiver` via `AutoForwardManager` with self-loop & ping-pong protection. Hard caps: max **3 months** duration (user-configurable 1–3 months) and max **500 messages** per chat (default **50**, user-configurable 50–500 in Settings). Settings provides dedicated management screens for active forwarding rules (`Stop` / `Stop all` with remaining days & hours) and complete **Forwarding History** details.

- **Settings UX & About Guide:** In `SettingsScreen`, the **Hidden Box**, **Auto-Forward** (unified single card), and **Delete Options** cards use `ExpandableSettingsCard` collapsed by default. Backup & Restore displays total message and conversation counts. The About card includes an updated Message Handling explanation and a **Usage Guide** dialog.
- **Status Bar Appearance Sync:** `MainActivity.onCreate()` sets initial transparent `SystemBarStyle` from `LanguageManager.getCachedAppearanceSettingsSync()` and `AmarizeTheme` updates `WindowCompat.getInsetsController(...).isAppearanceLightStatusBars` / `isAppearanceLightNavigationBars` via `SideEffect` so Light-mode icons remain clearly visible even when the OS is in Dark mode.

### F. Dual Independent Backup Systems (Never Merged)
1. **Messages Backup (`MessagesXmlBackupManager`):** `<smses>` XML compatible with *SMS Backup & Restore* (full backup, Trash export via `exportTrashToUri()`, and per-category export via `exportCategoryToUri()`). Restores through `SmsProviderManager` first, then syncs Room. Duplicate detection uses normalized address + type + body + 1-minute date window (`±60_000L`) + MMS part count/types/sizes.
2. **App Configuration Backup (`AppConfigBackupManager`):** Separate JSON with SHA-256 `integritySha256` envelope verification and Keystore-backed `HmacSHA256` fingerprints for phone numbers/hidden flags (no raw numbers, no message content), including `fontScaleFactor`, `hiddenBoxRingtoneUri`, and `hiddenBoxShowNotificationContent`.

---

## 3. Component Wiring

```mermaid
flowchart TD
    UI[Compose Screens & ViewModels] --> Repo[MessagingRepository]
    UI --> Prefs[AppPreferencesRepository]
    
    Repo --> SmsSend[SmsSender & AutoReply]
    Repo --> MmsSend[MmsSender]
    Repo --> Db[(AmarizeDatabase / Room)]
    Repo --> SyncCoord[SyncCoordinator]

    SmsRecv[SmsDeliverReceiver] -->|Insert Once| Prov[SmsProviderManager]
    MmsRecv[MmsDeliverReceiver] -->|Download & Insert| Prov
    StatusRecv[SmsStatusReceiver] -->|Update TYPE / STATUS| Prov
    StatusRecv -->|Update TYPE / STATUS| SyncMgr[MessageSyncManager]
    
    SmsSend -->|Insert Outbox| Prov
    SmsSend -->|Record| SyncMgr
    MmsSend -->|Insert Outbox| Prov
    MmsSend -->|Record| SyncMgr

    Prov <-->|ContentResolver| SysTel[(Android Telephony Provider)]
    SyncCoord -->|Mutex + 350ms Debounce| SyncMgr
    SyncMgr -->|Mutex Writes| Db
    SyncMgr -->|Keyset Read| Prov

    SmsRecv --> Notif[NotificationHelper]
    Notif -->|Sender -> Category -> Global| Db
    Notif --> Prefs

    XmlBak[MessagesXmlBackupManager] -->|Restore First| Prov
    XmlBak --> SyncCoord
    JsonBak[AppConfigBackupManager] --> Db
    JsonBak --> Prefs
    JsonBak --> Sec[KeystoreSecurityManager]
```

---

## 4. File Map (Key Modules)
- `app/src/main/java/com/example/AmarizeApplication.kt` — `AppContainer` dependency graph, channels, observers, WorkManager startup.
- `app/src/main/java/com/example/MainActivity.kt` — `FragmentActivity` host, `enableEdgeToEdge()` synced with in-app Light/Dark status bar icon appearance, `ROLE_SMS` & runtime permissions, deep-link routing.
- `app/src/main/java/com/example/core/preferences/AppPreferencesRepository.kt` — DataStore Preferences (`ThemeMode`, `AppAccentPalette`, `FontScalePreset`, `fontScaleFactor` `0.85f..1.45f`, `AppLanguage`, Hidden Box incl. `hiddenBoxRingtoneUri` & `hiddenBoxShowNotificationContent`, Delay Send, Auto Reply, Delivery Reports, SIM).
- `app/src/main/java/com/example/core/preferences/LanguageManager.kt` — Activity-level `attachBaseContext` locale wrapper + synchronous appearance/language cache mirror for crash-free Arabic RTL / English LTR switching and frame-1 theme/status bar styling.
- `app/src/main/java/com/example/core/security/KeystoreSecurityManager.kt` — Keystore `HmacSHA256`, SHA-256 integrity, salted PIN hashing, `BiometricPrompt`.
- `app/src/main/java/com/example/core/smart/SmartMessageAnalyzer.kt` — OTP, URL/phishing, spam, phone/amount/date extraction, address normalization, and Arabic/digit-normalized contact query matching.
- `app/src/main/java/com/example/core/smart/SamsungDateFormatter.kt` — One UI 6 conversation list dates, thread day separators (`Today`/`Yesterday`/weekday date), and same-minute timestamp grouping.
- `app/src/main/java/com/example/data/local/db/` — `Entities.kt`, `Daos.kt`, `AmarizeDatabase.kt` (v5).
- `app/src/main/java/com/example/data/repository/MessagingRepository.kt` — Unified repository for UI & ViewModels (including multi-recipient batch dispatch, Trash soft-delete/restore/cleanup, Blocking management, and `unhideAllHiddenContent()`).
- `app/src/main/java/com/example/telephony/` — `ProviderModels.kt`, `SmsProviderManager.kt`, `MessageSyncManager.kt`, `SyncCoordinator.kt`, `CategoryRuleEngine.kt` (unified sender/displayName matching + message text), `SmsSender.kt`, `MmsSender.kt`, `AutoForwardManager.kt`, `receiver/*`, `service/*`, `worker/*` (`InitialImportWorker`, `PeriodicReconciliationWorker`, `MessageReminderWorker`, `ScheduledMessageWorker`).
- `app/src/main/java/com/example/notifications/NotificationHelper.kt` — Multi-level alert resolution (including Hidden Box custom ringtone & preview toggle), OTP copy, Direct Reply, Mark as read (`ACTION_MARK_READ`), Send-Failed alerts, Reminders.
- `app/src/main/java/com/example/backup/` — `MessagesXmlBackupManager.kt` (full, Trash, and per-category XML export), `AppConfigBackupManager.kt`.
- `app/src/main/java/com/example/ui/` — `theme/*`, `navigation/AmarizeNavGraph.kt`, `screens/{home,conversation,compose,search,categories,hidden,starred,settings}/*` (including `NewMessageScreen`, `ConversationDialogs.kt`, `AutoForwardScreens.kt`, `TrashScreen.kt`, and `BlockingScreens.kt`).

---

## 5. What MUST NOT Be Touched
1. **`app/build.gradle.kts` `signingConfigs` (`release`, `debugConfig`) and `buildTypes` signing assignments** — Required by CI & deployment tooling.
2. **`namespace = "com.example"`** — Keeps `R` class and package paths intact.
3. **`AndroidManifest.xml` `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `RESPOND_VIA_MESSAGE`, `SENDTO` filters** — Removing any breaks `ROLE_SMS` Default SMS App eligibility.
4. **Module Boundaries:** Never call `ContentResolver` on `content://sms` from UI/Repositories (use `SmsProviderManager`); never write Room from `SmsProviderManager`; never merge XML and JSON backup formats.

---

## 6. Extension Points for Future Features
- **Additional Smart Extractors:** Extend `MessageSmartInsights` and `SmartMessageAnalyzer.analyze()` in `core/smart/SmartMessageAnalyzer.kt`.
- **Scheduled Messages / Rich MMS Parts:** Extend `SyncWorkers.kt` (`OneTimeWorkRequestBuilder`) and `MmsSender.kt`.
- **New Filter Criteria in Search:** Add fields to `SearchFilterState` and filter predicates in `SearchViewModel.kt`.
