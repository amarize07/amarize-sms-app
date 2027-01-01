# AMARIZE Messages — Engineering Code Index

> **Scope & Role:** Standalone, symbol-level code index complementing [`PROJECT_CONTEXT.md`](PROJECT_CONTEXT.md). `PROJECT_CONTEXT.md` defines product invariants, forbidden boundaries, and high-level wiring; **this document maps exact file paths, source symbols, line numbers, direct vs. indirect dependencies, data flows, feature ownership, and change-impact blast radii** based strictly on verified repository source code.
>
> **Documented Discrepancies vs. `PROJECT_CONTEXT.md` (Verified in Code):**
> - **Localization Gaps:** While most strings live in `app/src/main/res/values/strings.xml` and `values-ar/strings.xml`, several strings in `NotificationHelper.kt` (`:156,161,211,240`), `SettingsScreen.kt`, `BackupRestoreScreen.kt`, `CategoriesManagerScreen.kt`, and `AdvancedSearchScreen.kt` are hardcoded in English.
> - **Legacy Composer Entry:** `NewMessageScreen.kt` supports multi-recipient chips and normalized contact search, while keeping a direct `AttachFile` button (unlike `ConversationScreen.kt`'s `+` menu with `Schedule sending` and `Contacts`).

---

## 1. File Intelligence

### 1.1 Root, Build, Gradle, Metadata & CI
| Exact Path | Responsibility |
|---|---|
| `PROJECT_CONTEXT.md` | High-level architectural invariants, module boundaries, and Mermaid component diagram (132L). |
| `metadata.json` | AI Studio platform identity (`name`, `description`, `majorCapabilities`) synced with `app_name` (7L). |
| `settings.gradle.kts` | Configures plugin/dependency repositories (`google()`, `mavenCentral()`), `rootProject.name = "AMARIZE Messages"`, and includes `:app` (28L). |
| `build.gradle.kts` | Root Gradle plugin declarations (`android.application`, `kotlin.compose`, `google.devtools.ksp` with `apply false`) (7L). |
| `gradle/libs.versions.toml` | Version catalog pinning AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Compose BOM `2024.09.00`, Room `2.7.0`, WorkManager `2.10.0`, Biometric `1.1.0`, Coil `2.7.0`, DataStore `1.1.7`, Robolectric `4.16.1` (69L). |
| `gradle.properties` | JVM heap (`-Xmx4g`), parallel/caching/configuration-cache flags, `nonTransitiveRClass=true`, in-process Kotlin compiler (29L). |
| `app/build.gradle.kts` | App module configuration (`namespace = "com.example"`, `applicationId = "com.aistudio.amarize.messages"`, `compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`), signing configs (`release`, `debugConfig`), KSP Room compiler, unit test Android resource inclusion (111L). |
| `app/proguard-rules.pro` | Default ProGuard template comments; `isMinifyEnabled = false` in release currently (22L). |
| `.env.example` | Commented placeholder template for `GEMINI_API_KEY` (unused by app; zero AI/Firebase SDKs present) (8L). |
| `.gitignore` / `app/.gitignore` | Excludes `.gradle`, `.kotlin`, `/build`, `local.properties`, `.env`, `debug.keystore`, `.android-preview/`. |
| `gradlew` | Gradle wrapper shell script (generated/managed wrapper). |
| `debug.keystore.base64` | Base64-encoded debug keystore artifact used by environment build tooling. |
| `.github/workflows/android-ci.yml` | GitHub Actions CI on `main`/`master` (`push`, `pull_request`, `workflow_dispatch`): sets up JDK 21, runs `:app:testDebugUnitTest`, builds signed release/debug APK artifacts, and runs `:app:lintDebug`. |
| `.github/workflows/generate-keystore.yml` | Manual (`workflow_dispatch`) GitHub Action to generate a permanent upload keystore (`.jks`) and upload it as a downloadable artifact for secure backup and secret setup. |
| `.github/workflows/ai-context.yml` | Manual (`workflow_dispatch`) GitHub Action running `build-ai-context` and `@dailephd/my-dev-kit` to upload `ai-context-files` artifact (57L). |

### 1.2 Android Manifest & Resources (`app/src/main/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/AndroidManifest.xml` | Declares SMS/MMS/Contacts/PhoneState/Notifications/Biometric/Network permissions, `AmarizeApplication`, `MainActivity` (`singleTop`, `adjustResize`, `SEND`/`SENDTO` `sms`/`smsto`/`mms`/`mmsto`), `SmsDeliverReceiver` (`SMS_DELIVER`), `MmsDeliverReceiver` (`WAP_PUSH_DELIVER`), internal `SmsStatusReceiver` & `NotificationActionReceiver`, `RespondViaMessageService` (`RESPOND_VIA_MESSAGE`), and `FileProvider` (`${applicationId}.fileprovider`) (121L). |
| `app/src/main/res/values/strings.xml` | English (default) string resources (202L). |
| `app/src/main/res/values-ar/strings.xml` | Arabic (`ar`) string translations including RTL plural/status/auto-forward strings (202L). |
| `app/src/main/res/values/colors.xml` | Base color XML resource definitions. |
| `app/src/main/res/values/themes.xml` | Base window theme `Theme.MyApplication` referenced by manifest before Compose renders. |
| `app/src/main/res/xml/file_paths.xml` | `FileProvider` exposed directories: `files/mms_attachments/` (`mms_attachments`), `files/backups/` (`backups`), and `cache/` (`shared_cache`) (7L). |
| `app/src/main/res/xml/backup_rules.xml` | Android Auto Backup rules XML referenced by `android:fullBackupContent`. |
| `app/src/main/res/xml/data_extraction_rules.xml` | Android 12+ data extraction rules XML referenced by `android:dataExtractionRules`. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` | Adaptive icon XML definitions pointing to launcher foreground/background layers. |
| `app/src/main/res/drawable/ic_launcher_background.xml` & `ic_launcher_foreground.xml` | Vector/layer XML assets for adaptive launcher icon. |
| `app/src/main/res/drawable/amz_icon_v2_1796754646247.jpg` | Binary image asset in drawables. |
| `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` & `ic_launcher_round.png` | Rasterized launcher icon PNG densities. |
| `app/src/main/res/font/cairo.ttf` & `plus_jakarta_sans.ttf` | Bundled local TrueType font binaries used by `Type.kt`. |

### 1.3 Kotlin Application Root (`app/src/main/java/com/example/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/AmarizeApplication.kt` | Defines `AppContainer` lazy DI graph and `AmarizeApplication.onCreate()`, which launches startup IO initialization for notification channels, DB seed metadata, Telephony `ContentObserver`s, and `WorkManager` sync tasks (88L). |
| `app/src/main/java/com/example/MainActivity.kt` | `FragmentActivity` host (required by `BiometricPrompt`), wraps locale via `attachBaseContext`, configures explicit `SystemBarStyle` on `enableEdgeToEdge()` from cached appearance settings so Light-mode status bar icons stay visible, handles `ROLE_SMS` & runtime permission launchers, extracts deep links (`conversation_id`, `SEND`/`SENDTO`), triggers language recreate safely, and hosts `AmarizeTheme` + `AmarizeNavGraph`. |

### 1.4 Core (`core/preferences`, `core/security`, `core/smart`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/core/preferences/AppPreferencesRepository.kt` | DataStore `"amarize_settings"` schema, `AppSettings` data class (incl. `fontScaleFactor: 0.85f..1.45f`, `hiddenBoxRingtoneUri`, `hiddenBoxShowNotificationContent`), enums (`ThemeMode`, `AppLanguage`, `AppAccentPalette`, `FontScalePreset`), reactive `settingsFlow`, `getSnapshot()`, and `updateSettings()`. |
| `app/src/main/java/com/example/core/preferences/LanguageManager.kt` | Synchronous `SharedPreferences` (`"amarize_locale_prefs"`) mirror for `MainActivity.attachBaseContext`, cached appearance settings (`themeMode`, `fontScaleFactor`), locale wrapping (`wrapContext`), and RTL/LTR `LayoutDirection` resolution. |
| `app/src/main/java/com/example/core/security/KeystoreSecurityManager.kt` | AndroidKeyStore `HmacSHA256` key management with test fallback, SHA-256 hashing, salted PIN hashing/verification (`MessageDigest.isEqual`), and `BiometricPrompt` authentication helper (129L). |
| `app/src/main/java/com/example/core/smart/SmartMessageAnalyzer.kt` | Pure-Kotlin regex analyzer extracting OTPs, URLs/suspicious links, spam triggers, phone numbers, amounts, dates, plus E.164/last-9-digit address normalization and matching (161L). |
| `app/src/main/java/com/example/core/smart/SamsungDateFormatter.kt` | Locale-aware One UI 6 date/time formatting for conversation list timestamps, thread day dividers (`Today`/`Yesterday`/weekday), message bubbles, and same-minute grouping checks (113L). |

### 1.5 Data Layer (`data/local/db`, `data/repository`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/data/local/db/Entities.kt` | 11 Room `@Entity` table schemas (`conversations`, `messages`, `categories`, `category_rules`, `excluded_senders`, `sender_notifications`, `blocked_senders`, `sync_metadata`, `auto_reply_log`, `scheduled_messages`, `auto_forward_rules`), indices, `RuleMatchType` enum, `ScheduledMessageStatus`, and `AutoForwardStopReason` (217L). |
| `app/src/main/java/com/example/data/local/db/Daos.kt` | 10 Room `@Dao` interfaces (`ConversationDao` incl. `unhideAllFromVault()` & Trash queries, `MessageDao` incl. `unhideAllMessages()` & Trash queries, `CategoryDao`, `RuleDao`, `SenderNotificationDao`, `BlockedSenderDao`, `SyncMetadataDao`, `AutoReplyLogDao`, `ScheduledMessageDao`, `AutoForwardDao`) with reactive `Flow` and transactional write queries. |
| `app/src/main/java/com/example/data/local/db/AmarizeDatabase.kt` | Room database definition (`amarize_messages.db`, `version = 5`), `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4` (`sortDateMillis` index), `MIGRATION_4_5` (Trash columns & indices), singleton `getInstance()`, and initial `SyncMetadataEntity` seeding. |
| `app/src/main/java/com/example/data/repository/MessagingRepository.kt` | Single UI-facing facade aggregating Room `Flow`s, conversation/category/rule/block/hide/star/reminder operations, `unhideAllHiddenContent()`, Trash soft-delete/restore/empty & old-message cleanup, draft persistence, resend/delete failed message, scheduled message CRUD & execution, and auto-forward rule lifecycle & reconciliation. |

### 1.6 Backup & Notifications (`backup/`, `notifications/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/backup/MessagesXmlBackupManager.kt` | Streaming *SMS Backup & Restore*-compatible `<smses>` XML exporter (`exportToUri`, `exportTrashToUri`, `exportCategoryToUri`, shared `mapEntitiesToProviderRecords`), preview parser (`XmlPullParser`), and duplicate-guarded restorer writing via `SmsProviderManager` before triggering `SyncCoordinator`. |
| `app/src/main/java/com/example/backup/AppConfigBackupManager.kt` | JSON settings/categories/rules/flags exporter & restorer (incl. `fontScaleFactor`, `hiddenBoxRingtoneUri`, `hiddenBoxShowNotificationContent`) with SHA-256 envelope integrity validation and Keystore HMAC-fingerprinted sender metadata. |
| `app/src/main/java/com/example/notifications/NotificationHelper.kt` | Creates notification channels (`CHANNEL_DEFAULT`, `CHANNEL_SILENT`, `CHANNEL_REMINDERS`, `CHANNEL_FAILED`, custom URI channels), resolves `Sender -> Category -> Global` priority (with Hidden Box `hiddenBoxRingtoneUri` and `hiddenBoxShowNotificationContent` overrides for vault conversations), builds incoming/OTP/Direct-Reply, reminder, and send-failure notifications. |

### 1.7 Telephony, Sync, Receivers, Services & Workers (`telephony/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/telephony/ProviderModels.kt` | Immutable DTOs & constants shared between Telephony Provider and Sync (`ProviderReadResult`, `SmsBoxType`, `DeliveryStatus`, `ProviderSmsRecord`, `ProviderMmsRecord`, `ProviderMmsPart`, `InsertResult`, `QuickSignature`, `SimInfo`) (88L). |
| `app/src/main/java/com/example/telephony/CategoryRuleEngine.kt` | Pure rule evaluation engine with unified `SENDER_NUMBER` / `SENDER_ID` matching (normalized digits guarded against empty strings, address, and `displayName`) plus `MESSAGE_TEXT` matching, guarding `isManualCategory` overrides. |
| `app/src/main/java/com/example/telephony/AutoForwardManager.kt` | Enforces hard limits (`3` months, `500` messages, default `50`), expires due rules, computes remaining days/hours, and auto-forwards incoming SMS via `SmsSender` with `[Fwd:` self-loop & ping-pong safeguards (142L). |
| `app/src/main/java/com/example/telephony/SmsProviderManager.kt` | Sole `ContentResolver` adapter for `content://sms`, `content://mms`, `content://mms-sms/conversations`, `ContactsContract`, and `SubscriptionManager`; caches downloaded MMS parts under `files/mms_attachments/` (850L). |
| `app/src/main/java/com/example/telephony/MessageSyncManager.kt` | Mutex-serialized Room writer implementing batch-cached keyset pagination (`_id > lastSeenId`), quick-signature change detection, guarded deletion reconciliation, orphan thread resolution, type/delivery status updates, and conversation aggregate recalculation (776L). |
| `app/src/main/java/com/example/telephony/SyncCoordinator.kt` | Central sync scheduler (`syncMutex`, 350ms debounced `ContentObserver` job, priority bypass for live events, and `WorkManager` periodic/initial sync scheduling) (149L). |
| `app/src/main/java/com/example/telephony/SmsSender.kt` | Dispatches single/multipart SMS via `SmsManager` (`createForSubscriptionId`), inserts `OUTBOX` row first into `SmsProviderManager` then Room, handles per-part sent/delivery `PendingIntent`s, and evaluates scheduled auto-replies (207L). |
| `app/src/main/java/com/example/telephony/MmsSender.kt` | Builds minimal RFC-like MMS `M-Send.req` PDU (`cache/mms_pdu/`), wraps via `FileProvider`, inserts MMS into `SmsProviderManager` + Room, and invokes `SmsManager.sendMultimediaMessage()` (208L). |
| `app/src/main/java/com/example/telephony/receiver/SmsDeliverReceiver.kt` | `SMS_DELIVER` receiver: parses multipart PDUs, drops blocked senders, inserts once to Provider + Room, fires notifications, runs `AutoForwardManager`, and runs `SmsSender.evaluateAndSendAutoReply` (117L). |
| `app/src/main/java/com/example/telephony/receiver/MmsDeliverReceiver.kt` | `WAP_PUSH_DELIVER` & `ACTION_MMS_DOWNLOADED` receiver: extracts MMS content location, triggers `SmsManager.downloadMultimediaMessage()`, and requests `LIVE_RECEIVE` sync (105L). |
| `app/src/main/java/com/example/telephony/receiver/SmsStatusReceiver.kt` | Internal `ACTION_SMS_SENT`, `ACTION_SMS_DELIVERED`, and `ACTION_MMS_SENT` receiver: captures `resultCode` before `goAsync()`, aggregates multipart status without losing partial failures, updates `type` or `status` independently, and shows `FAILED` alert (208L). |
| `app/src/main/java/com/example/telephony/receiver/NotificationActionReceiver.kt` | Handles notification inline actions `ACTION_COPY_OTP`, `ACTION_DIRECT_REPLY` (`RemoteInput`), and `ACTION_MARK_READ` (`markConversationRead` + cancel). |
| `app/src/main/java/com/example/telephony/service/RespondViaMessageService.kt` | `RESPOND_VIA_MESSAGE` service sending quick SMS from system incoming-call UI (45L). |
| `app/src/main/java/com/example/telephony/worker/SyncWorkers.kt` | 4 `CoroutineWorker` classes: `InitialImportWorker`, `PeriodicReconciliationWorker`, `MessageReminderWorker`, `ScheduledMessageWorker` (81L). |

### 1.8 UI Theme, Navigation & Screens (`app/src/main/java/com/example/ui/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/main/java/com/example/ui/theme/Color.kt` | One UI 6 Light/Dark palette tokens, semantic status colors, and `AppAccentPalette` color extensions (50L). |
| `app/src/main/java/com/example/ui/theme/Theme.kt` | `OneUiShapes` (`24.dp` cards/sheets), `Context.findActivity()`, and `AmarizeTheme` applying dynamic/light/dark scheme, `fontScaleFactor` typography scaling, RTL/LTR `LocalLayoutDirection`, and `SideEffect` syncing `isAppearanceLightStatusBars` / `isAppearanceLightNavigationBars`. |
| `app/src/main/java/com/example/ui/theme/Type.kt` | `FontFamily` (`plus_jakarta_sans.ttf`, `cairo.ttf`) and `buildAmarizeTypography(scaleFactor: Float)`. |
| `app/src/main/java/com/example/ui/navigation/AmarizeNavGraph.kt` | `DeepLinkTarget`, `AmarizeRoutes` (incl. `TRASH`, `BLOCKED_CONTACTS`, `BLOCKED_MESSAGES`), and `NavHost` routing across all 14 screens. |
| `app/src/main/java/com/example/ui/screens/home/HomeViewModel.kt` | Combines conversations/categories/auto-forward/settings/sync flows into `HomeUiState` (incl. `hasArchivedConversations`, auto-falling back from `Archived` tab when empty) and exposes category selection, Hidden Box 3-tap gate, bulk pin/archive/mute/block/move/delete, and `syncNow()`. |
| `app/src/main/java/com/example/ui/screens/home/HomeScreen.kt` | Conversation list UI, subtle animated `lightSweep` title shimmer, default-SMS/permission banners, category filter pill bar (Archived chip hidden unless `hasArchivedConversations`), multi-select action bar, 3-tap Hidden Box title trigger, overflow menu (`Starred Messages`, `Settings`), Draft/Failed/OTP/Schedule/Auto-Forward badges, and Scroll-to-Top FAB. |
| `app/src/main/java/com/example/ui/screens/conversation/ConversationViewModel.kt` | Manages thread state, contacts/SIMs, 300ms debounced draft saving + empty-thread cleanup, delay-send countdown, MMS/SMS send, resend/edit/delete failed message, multi-select, star/hide/reminder, schedule message, auto-forward save/stop, and per-sender alerts (531L). |
| `app/src/main/java/com/example/ui/screens/conversation/ConversationScreen.kt` | Chat screen: instant-to-latest positioning (`maxScroll` jump on thread load), inline in-chat search bar, multi-select TopAppBar, scheduled & auto-forward status banners, day dividers, `MessageBubbleRow` with red failed badge menu (`Resend`/`Edit`/`Delete`), anchored `MessageContextMenuOverlay` (7 actions), `+` composer menu (`Attachment`/`Schedule`/`Contacts`), and details/notification dialogs (using `AutoMirrored` icons and `IntentCompat.getParcelableExtra`). |
| `app/src/main/java/com/example/ui/screens/conversation/ConversationDialogs.kt` | Extracted modal dialogs for `ConversationScreen`: `ContactPickerDialog`, `ScheduleMessageDialog`, `AutoForwardDialog`, `MaterialDatePickerDialog`, and `MaterialTimePickerDialog` (710L). |
| `app/src/main/java/com/example/ui/screens/compose/NewMessageScreen.kt` | Compose-new-conversation UI with recipient input, contact suggestions, SIM chip selector, attachment picker, and direct SMS/MMS send (233L). |
| `app/src/main/java/com/example/ui/screens/search/SearchViewModel.kt` | In-memory full-text and multi-faceted filter engine over `allMessages` + `conversations` (`SearchFilterState`, direction/read/visibility/type/category/smart/date range) (181L). |
| `app/src/main/java/com/example/ui/screens/search/AdvancedSearchScreen.kt` | Search screen with collapsible filter panel, OTP/Link/Media/Unread quick chips, category chips, and deep-link navigation to matching thread (355L). |
| `app/src/main/java/com/example/ui/screens/categories/CategoriesManagerScreen.kt` | Category CRUD, reordering, per-category **XML export** (`exportCategoryToUri` via SAF), custom color palette & notification toggle (`CategoryEditDialog`), unified 2-mode rule builder (`AddRuleDialog`: Message text OR Sender name/number with `NewMessageScreen`-style multi-select contact/sender picker), and retroactive rule execution. |
| `app/src/main/java/com/example/ui/screens/hidden/HiddenBoxScreen.kt` | Security-gated vault screen (PIN entry + `BiometricPrompt`) with tabs for Hidden Conversations and Hidden Messages (257L). |
| `app/src/main/java/com/example/ui/screens/starred/StarredMessagesScreen.kt` | Lists `favoriteMessages` with unstar action and tap-to-open conversation navigation (183L). |
| `app/src/main/java/com/example/ui/screens/settings/SettingsScreen.kt` | Unified Settings UI with continuous font-size slider (`85%–145%`), collapsible `ExpandableSettingsCard` sections collapsed by default (**Hidden Box** with unhide-all on disable, custom ringtone picker, and preview toggle; unified **Auto-Forward** card; **Delete Options** linking to Trash & old-message cleanup), Privacy & Smart protection, Notifications, Categories link, Sending & Quick Replies & Auto-Reply, SIM & Delivery Reports, Samsung-style Blocking links, Backup link, About dialog & **Usage Guide** dialog. |
| `app/src/main/java/com/example/ui/screens/settings/TrashScreen.kt` | Soft-delete Trash management screen: restore selected/all items, export Trash to XML (`exportTrashToUri`), and permanently delete/empty Trash with export-first warning. |
| `app/src/main/java/com/example/ui/screens/settings/BlockingScreens.kt` | Samsung-style blocking screens: `BlockedContactsScreen` (blocked senders list + unblock) and `BlockedMessagesScreen` (blocked messages/conversations with select, restore, delete, and unblock). |
| `app/src/main/java/com/example/ui/screens/settings/AutoForwardScreens.kt` | Two dedicated sub-screens: `AutoForwardActiveScreen` (active rules with remaining `Xd Yh`, single Stop, Stop All) and `ForwardingHistoryScreen` (all active/historical rules + tap-to-view detail dialog) (414L). |
| `app/src/main/java/com/example/ui/screens/settings/BackupRestoreScreen.kt` | UI showing total messages & conversations overview card, SAF document create/open for independent XML Message Backup/Restore and Encrypted JSON Config Backup/Restore with previews and restore results. |

### 1.9 Automated Tests (`app/src/test/`, `app/src/androidTest/`)
| Exact Path | Responsibility |
|---|---|
| `app/src/test/java/com/example/SmartAndRulesUnitTest.kt` | Pure JVM unit tests for `SmartMessageAnalyzer`, `CategoryRuleEngine`, and `SamsungDateFormatter` (111L). |
| `app/src/test/java/com/example/ConversationMenuRobolectricTest.kt` | Robolectric UI tests verifying single-tap vs long-press context menu (LTR & RTL), 7 menu items, multi-select TopAppBar copy gating, and `HomeScreen` `BackHandler` (297L). |
| `app/src/test/java/com/example/AutoForwardAndComposerTest.kt` | Robolectric tests for Room `MIGRATION_1_2`/`MIGRATION_2_3`, `AutoForwardManager` month/remaining/limit helpers, composer `+` menu, and `AutoForwardDialog` open-from-overflow (295L). |
| `app/src/test/java/com/example/MessagingStatusAndDraftTest.kt` | Robolectric tests for `SmsStatusReceiver` `goAsync`/`resultCode` & multipart aggregation, red failed icon action menu (`Resend`/`Edit`/`Delete`), `HomeScreen` draft & failed snippet priority, `ConversationViewModel.editFailedMessage`, and `MessageSyncManager.refreshConversationAggregate` (568L). |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | Default template instrumented test stub (23L). |

---

## 2. Symbol Index

### 2.1 Application & Activity
- **`app/src/main/java/com/example/AmarizeApplication.kt`**
  - `class AppContainer(context: Context)` (`:24-71`): `applicationScope: CoroutineScope` (`:28`), `database: AmarizeDatabase` (`:29`), `preferencesRepository: AppPreferencesRepository` (`:30`), `securityManager: KeystoreSecurityManager` (`:31`), `notificationHelper: NotificationHelper` (`:32-34`), `smsProviderManager: SmsProviderManager` (`:35`), `messageSyncManager: MessageSyncManager` (`:36-41`), `syncCoordinator: SyncCoordinator` (`:42-45`), `smsSender: SmsSender` (`:46-52`), `mmsSender: MmsSender` (`:53-57`), `autoForwardManager: AutoForwardManager` (`:58-63`), `repository: MessagingRepository` (`:64-68`), `messagesXmlBackupManager: MessagesXmlBackupManager` (`:69`), `appConfigBackupManager: AppConfigBackupManager` (`:70`).
  - `class AmarizeApplication : Application()` (`:73-87`): `lateinit var container: AppContainer` (`:74`), `onCreate()` (`:76-86`).
- **`app/src/main/java/com/example/MainActivity.kt`**
  - `class MainActivity : FragmentActivity()`: `container`, `homeViewModel`, `appliedLanguage`, `pendingDeepLink`, `roleLauncher`, `permissionsLauncher`; `attachBaseContext()`, `onCreate()`, `onNewIntent()`, `onResume()`, `requestDefaultSmsRole()`, `requestRequiredPermissions()`, `Companion.extractDeepLinkTarget()` (routes single-recipient `ACTION_VIEW`/`SEND`/`SENDTO` to `DeepLinkTarget.ContactChat`), `Companion.extractRecipientFromSendIntent()`.

### 2.2 Core Packages (`core/`)
- **`app/src/main/java/com/example/core/preferences/AppPreferencesRepository.kt`**
  - Extension property `Context.dataStore` (`"amarize_settings"`, `:15`).
  - Enums: `ThemeMode` (`SYSTEM`, `LIGHT`, `DARK`, `:17`), `AppLanguage` (`ENGLISH`, `ARABIC`, `:18`), `AppAccentPalette` (`SAMSUNG_BLUE`, `TEAL`, `EMERALD`, `CORAL`, `PURPLE`, `AMBER`, `:19-26`), `FontScalePreset` (`SMALL`, `NORMAL`, `LARGE`, `EXTRA_LARGE`, `:28-33`).
  - `data class AppSettings(...)` (`:35-90`): properties including `themeMode`, `accentPalette`, `fontScale`, `fontScaleFactor` (`0.85f..1.45f`), `language`, `otpDetectionEnabled`, `spamDetectionEnabled`, `suspiciousLinkProtection`, `notificationsEnabled`, `notificationPreviewEnabled`, `notificationSoundUri`, `notificationVibrate`, `hiddenBoxVisible`, `hiddenBoxName`, `showHiddenVaultInHomeBar`, `hiddenBoxPinHash`, `hiddenBoxPinSalt`, `hiddenBoxBiometricEnabled`, `hiddenBoxRingtoneUri`, `hiddenBoxShowNotificationContent`, `delaySendingEnabled`, `delaySendingSeconds`, `autoReplyEnabled`, `autoReplyMessage`, `autoReplyStartHour`, `autoReplyEndHour`, `quickReplies: List<String>`, `requestDeliveryReports`, `defaultSimSlotId`, `autoForwardMaxMessagesPerChat` (default `50`), `autoForwardMaxDurationMonths` (default `3`).
  - `class AppPreferencesRepository(context: Context)`: `private object Keys` (incl. `FONT_SCALE_FACTOR`, `HIDDEN_RINGTONE`, `HIDDEN_SHOW_PREVIEW`), `val settingsFlow: Flow<AppSettings>`, `suspend fun getSnapshot()`, `suspend fun updateSettings(transform: (AppSettings) -> AppSettings)`.
- **`app/src/main/java/com/example/core/preferences/LanguageManager.kt`**
  - `object LanguageManager`: `PREFS_NAME = "amarize_locale_prefs"`, `KEY_LANGUAGE = "app_language"`, `KEY_FONT_SCALE_FACTOR`, `saveLanguageSync(Context, AppLanguage)`, `getLanguageSync(Context): AppLanguage`, `getCachedAppearanceSettingsSync(Context)`, `wrapContext(Context, AppLanguage): Context`, `resolveLayoutDirection(AppLanguage): LayoutDirection`.
- **`app/src/main/java/com/example/core/security/KeystoreSecurityManager.kt`**
  - `data class MessageSmartInsights` is in Smart; here: `class KeystoreSecurityManager(context: Context)` (`:22-128`): `ANDROID_KEYSTORE = "AndroidKeyStore"`, `HMAC_KEY_ALIAS = "amarize_hmac_pepper_v1"`, `getOrCreateHmacKey()` (`:29-49`), `hmacFingerprint(value: String)` (`:51-64`), `sha256(value: String)` (`:66-70`), `hashPin(pin: String, salt: String)` (`:72-77`), `verifyPin(pin, expectedHash, salt)` (`:79-86`), `canUseBiometrics()` (`:88-95`), `authenticateBiometric(FragmentActivity, title, subtitle, onSuccess, onError)` (`:97-127`).
- **`app/src/main/java/com/example/core/smart/SmartMessageAnalyzer.kt`**
  - Data classes: `MessageSmartInsights` (`:5-14`), `LinkInsight` (`:16-20`).
  - `object SmartMessageAnalyzer` (`:29-209`): regex constants (`OTP_REGEX`, `OTP_CONTEXT_REGEX`, `URL_REGEX`, `PHONE_REGEX`, `AMOUNT_REGEX`, `DATE_REGEX`, `SUSPICIOUS_URL_HINTS`, `SPAM_KEYWORDS`, `:31-64`), `analyze()` (`:66-94`), `extractOtp()` (`:96-107`), `extractLinks()` (`:109-124`), `detectSpamReasons()` (`:126-136`), `normalizeAddress()` (`:138-147`), `matchesAddress()` (`:149-159`), `normalizeForSearch()` (`:161-178`), `matchesContactQuery()` (`:180-207`).
- **`app/src/main/java/com/example/core/smart/SamsungDateFormatter.kt`**
  - `object SamsungDateFormatter` (`:15-112`): `isSameDay()` (`:17-23`), `isYesterday()` (`:25-33`), `isSameYear()` (`:35-41`), `formatConversationListTimestamp()` (`:48-75`), `formatDayHeader()` (`:77-96`), `formatMessageTime()` (`:98-104`), `isSameMinuteGroup()` (`:106-111`).

### 2.3 Data & Persistence Layer (`data/`)
- **`app/src/main/java/com/example/data/local/db/Entities.kt`**
  - `@Entity`: `ConversationEntity` (`conversations`, incl. `sortDateMillis` & Trash fields), `MessageEntity` (`messages`, incl. Trash fields), `CategoryEntity` (`categories`), `CategoryRuleEntity` (`category_rules`), `ExcludedSenderEntity` (`excluded_senders`), `SenderNotificationEntity` (`sender_notifications`), `BlockedSenderEntity` (`blocked_senders`), `SyncMetadataEntity` (`sync_metadata`), `AutoReplyLogEntity` (`auto_reply_log`), `ScheduledMessageEntity` (`scheduled_messages`), `AutoForwardRuleEntity` (`auto_forward_rules`).
  - Enums/Objects: `RuleMatchType` (`SENDER_NUMBER`, `SENDER_ID`, `MESSAGE_TEXT`), `ScheduledMessageStatus` (`PENDING`, `SENT`, `FAILED`, `CANCELLED`), `AutoForwardStopReason` (`USER_STOPPED`, `EXPIRED`, `LIMIT_REACHED`, `ALL_STOPPED`).
- **`app/src/main/java/com/example/data/local/db/Daos.kt`**
  - `ConversationDao`: includes `unhideAllFromVault()` and Trash queries alongside `observeAll`, `observeById`, `getById`, `getByThreadId`, `getByNormalizedAddress`, `getAllOnce`, `getAllByCategory`, `insert`, `insertAll`, `update`, `updateCategory`, `clearCategoryAssignments`, `setPinned`, `setArchived`, `setMuted`, `markRead`, `updateDraft`, `updateAggregate`, `deleteById`.
  - `MessageDao`: includes `unhideAllMessages()` and Trash queries alongside `observeVisibleForConversation`, `observeHiddenMessages`, `observeFavorites`, `observeAll`, `getForConversationOnce`, `getById`, `getByProviderKey`, `getAllProviderKeysInRange`, `getNeedsThreadResolution`, `insert`, `insertAll`, `update`, `updateTypeByProviderKey`, `updateDeliveryStatusByProviderKey`, `setFavorite`, `setHidden`, `setReminder`, `deleteById`, `deleteByProviderKey`, `deleteByProviderKeys`, `deleteByConversation`.
  - `CategoryDao`, `RuleDao`, `SenderNotificationDao`, `BlockedSenderDao`, `SyncMetadataDao`, `AutoReplyLogDao`, `ScheduledMessageDao`, `AutoForwardDao`.
- **`app/src/main/java/com/example/data/local/db/AmarizeDatabase.kt`**
  - `abstract class AmarizeDatabase : RoomDatabase()` (`version = 5`): 10 abstract DAO getters, `companion object` with `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`, `getInstance(Context)`, `seedDefaultCategories()`.
- **`app/src/main/java/com/example/data/repository/MessagingRepository.kt`**
  - `class MessagingRepository(db, syncCoordinator, smsSender, mmsSender, preferencesRepository)` (`:28-493`):
    - Reactive Flows (`:54-71`): `conversations`, `categories`, `rules`, `excludedSenders`, `senderNotifications`, `blockedSenders`, `hiddenMessages`, `favoriteMessages`, `allMessages`, `activeAutoForwardRules`, `autoForwardHistory`, `syncMetadata`, `isSyncing`, `observeConversation()`, `observeVisibleMessages()`, `observePendingScheduledForConversation()`, `observeActiveAutoForwardForConversation()`.
    - Messaging/Actions: `sendSms()`, `sendMms()`, `openOrCreateConversationForAddress()`, `sendToRecipients()` + `BatchSendResult`, `markConversationRead()`, `setConversationPinned()`, `setConversationArchived()`, `setConversationMuted()`, `moveConversationToCategory()`, `moveConversationToHiddenVault()`, `unhideAllHiddenContent()`, `saveCategory()`, `reorderCategories()`, `deleteCategorySafely()`, `saveCategoryRule()`, `deleteCategoryRule()`, `applyRulesToExistingConversations()`, `addExcludedSender()`, `removeExcludedSender()`, `saveSenderNotification()`, `deleteSenderNotification()`, `blockSender()`, `unblockSender()`, `setMessageFavorite()`, `setMessageHidden()`, `scheduleMessageReminder()`, `deleteMessage()`, Trash restore/empty & old-message cleanup helpers, `cleanupEmptyConversationIfNeeded()`, `saveDraft()`, `resendFailedMessage()`, `deleteConversation()`, `syncNow()`, `syncOnResume()`.
    - Scheduled & Auto-Forward: `scheduleMessage()`, `cancelScheduledMessage()`, `sendScheduledMessageNow()`, `executeScheduledMessage()`, `persistScheduledAttachment()`, `reconcileExpiredAutoForwardRules()`, `saveAutoForwardRule()`, `stopAutoForwardRule()`, `stopAutoForwardForConversation()`, `stopAllAutoForwardRules()`, `deleteAutoForwardHistoryEntry()`.

### 2.4 Backup & Notifications (`backup/`, `notifications/`)
- **`app/src/main/java/com/example/backup/MessagesXmlBackupManager.kt`**
  - Models: `ParsedSmsBackupItem`, `ParsedMmsPartItem`, `ParsedMmsBackupItem`, `MessagesBackupPreview`, `MessagesRestoreResult`.
  - `class MessagesXmlBackupManager(context, smsProviderManager, syncCoordinator)`: `exportToUri()`, `exportTrashToUri()`, `exportCategoryToUri()`, `mapEntitiesToProviderRecords()`, `writeXml()`, `inspectBackupUri()`, `parseXmlStream()`, `restoreFromPreview()`, `buildMmsPartSignature()`, `readUriBase64()`, `mapSmsTypeToMmsBox()`.
- **`app/src/main/java/com/example/backup/AppConfigBackupManager.kt`**
  - Model: `AppConfigBackupPreview` (`:20-31`).
  - `class AppConfigBackupManager(context, db, preferencesRepository, securityManager)` (`:33-412`): `SCHEMA_VERSION = 1` (`:39`), `APP_IDENTIFIER = "AMARIZE_MESSAGES_CONFIG"` (`:40`), `exportToUri()` (`:44-190`), `inspectBackupUri()` (`:192-225`), `restoreFromPreview()` (`:227-411`).
- **`app/src/main/java/com/example/notifications/NotificationHelper.kt`**
  - Data class: `EffectiveNotificationPolicy` (`:27-33`).
  - `class NotificationHelper(context, db, preferencesRepository)` (`:35-314`): constants `CHANNEL_DEFAULT = "amarize_messages_default"`, `CHANNEL_SILENT = "amarize_messages_silent"`, `CHANNEL_REMINDERS = "amarize_reminders"`, `CHANNEL_FAILED = "amarize_send_failed"`, `KEY_DIRECT_REPLY = "key_direct_reply"` (`:43-48`); `ensureBaseChannels()` (`:50-88`), `resolvePolicy()` (`:90-121`), `showIncomingMessageNotification()` (`:123-218`), `showReminderNotification()` (`:220-248`), `showSendFailedNotification()` (`:250-287`), `resolveOrCreateCustomSoundChannel()` (`:289-312`).

### 2.5 Telephony, Sync, Receivers, Services & Workers (`telephony/`)
- **`app/src/main/java/com/example/telephony/ProviderModels.kt`**
  - `sealed class ProviderReadResult<out T>` (`Success`, `Failure`, `:5-12`), `object SmsBoxType` (`INBOX=1`, `SENT=2`, `DRAFT=3`, `OUTBOX=4`, `FAILED=5`, `QUEUED=6`, `:14-21`), `object DeliveryStatus` (`NONE=-1`, `COMPLETE=0`, `PENDING=64`, `FAILED=128`, `:23-28`), `data class ProviderSmsRecord` (`:30-42`), `data class ProviderMmsPart` (`:44-52`), `data class ProviderMmsRecord` (`:54-65`), `data class InsertResult` (`:67-71`), `data class QuickSignature` (`:73-79`), `data class SimInfo` (`:81-87`).
- **`app/src/main/java/com/example/telephony/CategoryRuleEngine.kt`**
  - `object CategoryRuleEngine` (`:9-52`): `matchCategoryForMessage()` (`:18-47`), `shouldApplyAutoRuleToConversation()` (`:49-51`).
- **`app/src/main/java/com/example/telephony/AutoForwardManager.kt`**
  - `class AutoForwardManager(db, preferencesRepository, smsSender)` (`:19-141`): `HARD_MAX_MONTHS = 3`, `HARD_MAX_MESSAGES = 500`, `DEFAULT_MAX_MESSAGES = 50`, `FORWARD_PREFIX = "[Fwd:"` (`:26-29`); `addMonths()` (`:31-38`), `computeRemainingDaysAndHours()` (`:40-47`), `expireDueRules()` (`:49-66`), `evaluateAndForwardIncomingSms()` (`:68-140`).
- **`app/src/main/java/com/example/telephony/SmsProviderManager.kt`**
  - `class SmsProviderManager(context)` (`:22-849`): role/permission checks (`hasReadSmsPermission`, `hasSendSmsPermission`, `hasContactsPermission`, `hasPhoneStatePermission`, `isDefaultSmsApp`, `:28-47`), `getAvailableSims()` (`:49-67`), `lookupContactName()` (`:69-89`), `queryDeviceContacts()` (`:91-119`), `resolveOrFallbackThreadId()` (`:121-141`), `findExistingThreadIdForAddress()` (`:143-164`), `readQuickSignature()` (`:166-238`), `readSmsBatchAfter()` (`:240-312`), `readMmsBatchAfter()` (`:314-386`), `readAllProviderIds()` (`:388-403`), `readAllSmsForBackup()` (`:405-421`), `readAllMmsForBackup()` (`:423-442`), `insertIncomingSms()` (`:444-464`), `insertOutgoingSms()` (`:466-484`), `insertSmsWithType()` (`:486-505`), `insertSms()` (`:507-546`), `updateSmsType()` (`:548-559`), `updateSmsDeliveryStatus()` (`:561-572`), `markThreadReadInProvider()` (`:574-600`), `deleteMessageFromProvider()` (`:602-610`), `deleteThreadFromProvider()` (`:612-623`), `insertMmsMessage()` (`:625-692`), `updateMmsBox()` (`:694-702`), `readMmsParts()` (`:704-753`), `cacheMmsPartToLocalFile()` (`:755-791`), `readMmsAddress()` (`:793-820`), `mapMmsBoxToSmsType()` (`:822-829`), `queryWithProgressiveColumns()` (`:831-848`).
- **`app/src/main/java/com/example/telephony/MessageSyncManager.kt`**
  - `class MessageSyncManager(db, providerManager, preferencesRepository, securityManager)` (`:19-775`): `writeMutex` (`:25`), `SMS_BATCH_SIZE = 200`, `MMS_BATCH_SIZE = 50` (`:28-29`), `SyncBatchCache` (`:35-58`), `buildBatchCache()` (`:60-68`), `hasQuickSignatureChanged()` (`:70-82`), `invalidateSignatureCache()` (`:84-90`), `recordSingleSms()` (`:92-186`), `recordSingleMms()` (`:188-200`), `runInitialOrIncrementalImport()` (`:202-273`), `runFullReconciliation()` (`:275-353`), `updateOutgoingSmsType()` (`:355-366`), `updateOutgoingMmsType()` (`:368-379`), `updateSmsDeliveryStatus()` (`:381-392`), `resolvePendingThreadIds()` (`:394-429`), `insertSmsRecordInternal()` (`:431-506`), `insertMmsRecordInternal()` (`:508-593`), `ensureConversation()` (`:595-689`), `refreshConversationAggregate()` (`:691-720`), `refreshAllConversationAggregates()` (`:722-751`), `updateSyncCheckpoints()` (`:753-762`), `recordSyncError()` (`:764-774`).
- **`app/src/main/java/com/example/telephony/SyncCoordinator.kt`**
  - `enum class SyncPriority` (`LIVE_RECEIVE`, `USER_SEND`, `RESUME`, `OBSERVER_DEBOUNCED`, `WORK_RECONCILE`, `:31-37`).
  - `class SyncCoordinator(context, providerManager, syncManager, applicationScope)` (`:39-148`): `WORK_INITIAL_SYNC`, `WORK_PERIODIC_RECONCILE` (`:44-45`), `syncMutex` (`:49`), `isSyncing` (`:54`), `contentObserver` (`:56-60`), `registerContentObservers()` (`:62-72`), `unregisterContentObservers()` (`:74-81`), `scheduleWorkManagerSync()` (`:83-104`), `requestDebouncedSync()` (`:106-112`), `runSync()` (`:114-138`), `forceFullSync()` (`:140-143`), `refreshConversationAggregate()` (`:145-147`).
- **`app/src/main/java/com/example/telephony/SmsSender.kt`**
  - `class SmsSender(context, db, providerManager, syncManager, preferencesRepository)` (`:22-206`): `resolveSmsManager()` (`:33-43`), `sendSms()` (`:45-151`), `evaluateAndSendAutoReply()` (`:153-175`), `isWithinSchedule()` (`:177-184`), `buildStatusPendingIntent()` (`:186-205`).
- **`app/src/main/java/com/example/telephony/MmsSender.kt`**
  - `class MmsSender(context, providerManager, syncManager, smsSender)` (`:24-207`): `sendMms()` (`:33-142`), `buildMinimalSendReqPdu()` (`:144-192`), `writeUintVar()` (`:194-205`).
- **`app/src/main/java/com/example/telephony/receiver/SmsDeliverReceiver.kt`**
  - `class SmsDeliverReceiver : BroadcastReceiver()` (`:19-116`): `onReceive()` (`:21-115`).
- **`app/src/main/java/com/example/telephony/receiver/MmsDeliverReceiver.kt`**
  - `class MmsDeliverReceiver : BroadcastReceiver()` (`:22-104`): `ACTION_MMS_DOWNLOADED = "com.example.action.MMS_DOWNLOADED"` (`:27`), `onReceive()` (`:30-88`), `extractContentLocation()` (`:90-103`).
- **`app/src/main/java/com/example/telephony/receiver/SmsStatusReceiver.kt`**
  - `class SmsStatusReceiver : BroadcastReceiver()` (`:21-207`): `MultipartState` (`:23-29`), constants (`ACTION_SMS_SENT`, `ACTION_SMS_DELIVERED`, `ACTION_MMS_SENT`, `EXTRA_PROVIDER_ID`, `EXTRA_PART_INDEX`, `EXTRA_TOTAL_PARTS`, `:32-37`), `multipartStates`, `deliveryMultipartStates`, `resetMultipartTrackingForTest()` (`:40-46`), `onReceive()` (`:48-137`), `handleDeliveryIntent()` (`:139-192`), `showFailureAlert()` (`:194-205`).
- **`app/src/main/java/com/example/telephony/receiver/NotificationActionReceiver.kt`**
  - `class NotificationActionReceiver : BroadcastReceiver()`: `ACTION_COPY_OTP`, `ACTION_DIRECT_REPLY`, `ACTION_MARK_READ`, `EXTRA_OTP`, `EXTRA_ADDRESS`, `EXTRA_CONVERSATION_ID`, `EXTRA_NOTIF_ID`, `onReceive()`.
- **`app/src/main/java/com/example/telephony/service/RespondViaMessageService.kt`**
  - `class RespondViaMessageService : Service()` (`:17-44`): `onBind()` (`:19`), `onStartCommand()` (`:21-43`).
- **`app/src/main/java/com/example/telephony/worker/SyncWorkers.kt`**
  - `class InitialImportWorker` (`:9-19`), `class PeriodicReconciliationWorker` (`:21-36`), `class MessageReminderWorker` (`:38-59`: `KEY_CONVERSATION_ID`, `KEY_SENDER_NAME`, `KEY_MESSAGE_BODY`), `class ScheduledMessageWorker` (`:61-80`: `KEY_SCHEDULED_ID`, `uniqueWorkName(scheduledId)`).

### 2.6 UI Theme, Navigation, Screens, ViewModels & Compose `testTag`s
- **`ui/theme/`**
  - `Color.kt`: `OneUiLightBg/Surface/SurfaceVariant/OnSurface/OnSurfaceVariant` (`:7-11`), `OneUiDarkBg/Surface/SurfaceVariant/OnSurface/OnSurfaceVariant` (`:14-18`), `SemanticDanger`, `SemanticWarning`, `SemanticSuccess` (`:20-22`), `AppAccentPalette.primaryColor()` / `containerLightColor()` / `containerDarkColor()` (`:24-49`).
  - `Theme.kt`: `OneUiShapes` (`:21-26`), `@Composable fun AmarizeTheme()` (`:29-87`).
  - `Type.kt`: `AmarizeDisplayFont`, `AmarizeBodyFont` (`:11-19`), `buildAmarizeTypography()` (`:21-78`).
  - `ui/navigation/AmarizeNavGraph.kt`
  - `sealed interface DeepLinkTarget` (`Conversation`, `ContactChat`, `NewMessage`).
  - `object AmarizeRoutes`: `HOME`, `CONVERSATION`, `NEW_MESSAGE`, `SEARCH`, `CATEGORIES`, `HIDDEN_BOX`, `STARRED_MESSAGES`, `SETTINGS`, `BACKUP_RESTORE`, `AUTO_FORWARD`, `FORWARDING_HISTORY`, `TRASH`, `BLOCKED_CONTACTS`, `BLOCKED_MESSAGES`, `conversationRoute()`, `newMessageRoute()`.
  - `@Composable fun AmarizeNavGraph()`.
- **`ui/screens/home/`**
  - `HomeViewModel.kt`: `HomeCategoryFilter`, `HomeUiState` (incl. `hasArchivedConversations`), `class HomeViewModel`.
  - `HomeScreen.kt`: `@Composable fun HomeScreen()`, `ActionBannerCard()`, `ConversationRow()`; adds dynamic `tab_archived_chip` (only visible when `hasArchivedConversations == true`) and subtle blue `lightSweep` shimmer on the title.
    - `testTag`s: `"sync_button"`, `"search_button"`, `"categories_button"`, `"home_more_button"`, `"menu_starred_messages"`, `"menu_settings"`, `"tab_archived_chip"`, `"compose_fab"`, `"conversation_row_${id}"`, `"conversation_draft_snippet_${id}"`, `"conversation_failed_snippet_${id}"`, `"scroll_to_latest_button"`.
- **`ui/screens/conversation/`**
  - `ConversationViewModel.kt`: `PendingDelayedSend` (`:29-34`), `ConversationUiState` (`:36-52`), `class ConversationViewModel` (`:54-530`).
  - `ConversationScreen.kt`: `@Composable fun ConversationScreen()`, `DaySeparatorHeader()`, `MessageBubbleRow()`, `MessageContextMenuOverlay()`, `MessageContextMenuRow()`, `SenderNotificationDialog()`.
  - `ConversationDialogs.kt`: `ContactPickerDialog()`, `ScheduleMessageDialog()`, `AutoForwardDialog()`, `MaterialDatePickerDialog()`, `MaterialTimePickerDialog()`, `formatDateMillis()`, `formatTimeHourMinute()`, `formatDateTimeMillis()`.
- **`ui/screens/compose/NewMessageScreen.kt`**
  - `private data class RecipientTarget`, `@Composable fun NewMessageScreen()`: unbounded `queryDeviceContacts()` loading, normalized `SmartMessageAnalyzer.matchesContactQuery` filtering, multi-recipient `InputChip` flow + comma/semicolon/Done/manual add, `MessagingRepository.sendToRecipients()` batch dispatch.
- **`ui/screens/search/`**
  - `SearchViewModel.kt`: `DirectionFilter`, `ReadFilter`, `VisibilityFilter`, `SearchFilterState`, `SearchResultItem`, `SearchUiState`, `class SearchViewModel`.
  - `AdvancedSearchScreen.kt`: `@Composable fun AdvancedSearchScreen()`; `testTag`: `"search_query_input"`.
- **`ui/screens/categories/CategoriesManagerScreen.kt`**
  - `CATEGORY_PALETTE`, `@Composable fun CategoriesManagerScreen()` (with per-category XML export `testTag("category_export_xml_${cat.id}")`), `CategoryEditDialog()`, `AddRuleDialog()` (unified Sender name/number picker + Message text mode).
- **`ui/screens/hidden/HiddenBoxScreen.kt`**
  - `@Composable fun HiddenBoxScreen()`.
- **`ui/screens/starred/StarredMessagesScreen.kt`**
  - `@Composable fun StarredMessagesScreen()`; `testTag`s: `"starred_back_button"`, `"starred_item_${id}"`.
- **`ui/screens/settings/`**
  - `SettingsScreen.kt`: `@Composable fun SettingsScreen()`, `ExpandableSettingsCard()` (used collapsed by default for `settings_card_hidden_box`, `settings_card_auto_forward`, `settings_card_delete_options`), `SettingsSectionCard()`, `SettingsNavigationCard()`, `SettingsSwitchRow()`, continuous font slider, Hidden Box custom ringtone / preview / unhide-on-disable dialog, and Usage Guide dialog.
  - `TrashScreen.kt`: `@Composable fun TrashScreen()`.
  - `BlockingScreens.kt`: `@Composable fun BlockedContactsScreen()`, `@Composable fun BlockedMessagesScreen()`.
  - `AutoForwardScreens.kt`: `@Composable fun AutoForwardActiveScreen()`, `@Composable fun ForwardingHistoryScreen()`, `stopReasonLabel()`. `testTag`s: `"auto_forward_stop_all_button"`, `"stop_auto_forward_${id}"`, `"history_item_${id}"`.
  - `BackupRestoreScreen.kt`: `@Composable fun BackupRestoreScreen()` (with total messages & conversations stats card).

### 2.7 Test Suites (`app/src/test/java/com/example/`)
- `SmartAndRulesUnitTest.kt`: `otpExtraction()`, `suspiciousLinkDetection()`, `addressNormalizationAndMatching()`, `categoryRuleMatchingAndManualOverride()`, `dateFormattingTodayAndYesterday()`.
- `ConversationMenuRobolectricTest.kt`: `tappingBubbleDoesNotOpenContextMenu_longPressOpensMenuWithExpectedItems()`, `rtlLayoutAnchorsContextMenuBesideBubbleWithoutOverflow()`, `multiSelectCopyActionAppearsOnlyWhenMoreThanOneSelected()`, `backHandlerClearsSelectionBeforeLeavingHome()`.
- `AutoForwardAndComposerTest.kt`: `roomMigrationFrom1To3_preservesExistingDataAndCreatesNewTablesAndDraftColumns()`, `autoForwardManager_durationAndRemainingHelpersEnforceLimits()`, `composerPlusButtonShowsAttachmentScheduleAndContacts()`, `conversationOverflowOpensAutoForwardDialog()`.
- `MessagingStatusAndDraftTest.kt`: `smsStatusReceiver_resultOkAfterGoAsyncFix_marksMessageSentInRoom()`, `smsStatusReceiver_multipartPartialFailure_staysFailedEvenAfterLaterOkPart()`, `failedMessageRedIcon_opensResendEditDeleteOptions_andTriggersCallbacks()`, `homeScreen_displaysDraftPrefix_andFailedIndicator()`, `conversationViewModel_editFailedMessage_preservesConversationAndDraft()`, `smsStatusReceiver_deliveryMultipartPartialFailure_preservesFailedAndMessageType()`, `messageSyncManager_refreshConversationAggregate_clearsStaleStateWhenEmpty()`, `conversationScreen_messageDetails_displaysDeliveredStatusWhenComplete()`, `newMessageScreen_loadsOver400Contacts_andSupportsMultiRecipientSelection()`.
- `ContactIntentNotificationAndArabicTest.kt`: `mainActivity_singleContactIntent_routesToContactChatInsteadOfNewMessage()`, `repository_openOrCreateConversationForAddress_reusesExistingAndCreatesNew()`, `notificationHelper_postsReplyAndMarkAsRead_andMarkReadReceiverClearsUnread()`, `settingsAndSubScreens_renderFullArabicLocalization()` (expands collapsed Hidden Box card before asserting toggle text), `backupCategoriesAndHiddenScreens_renderArabicLocalization()` (scrolls `LazyColumn` to index 2 to verify JSON export), `categoriesScreen_rendersArabicLocalization()`, `hiddenBoxScreen_rendersArabicLocalization()`.

---

## 3. Dependency Map

### 3.1 Direct Dependencies (Compile-Time Injection & Explicit Method Calls)
1. **DI Root (`AmarizeApplication.AppContainer`):**
   - Instantiates & injects: `AmarizeDatabase`, `AppPreferencesRepository`, `KeystoreSecurityManager`, `NotificationHelper`, `SmsProviderManager`, `MessageSyncManager`, `SyncCoordinator`, `SmsSender`, `MmsSender`, `AutoForwardManager`, `MessagingRepository`, `MessagesXmlBackupManager`, `AppConfigBackupManager`.
   - `MainActivity` reads `application.container`, creates `HomeViewModel`, hosts `AmarizeNavGraph(container, ...)`.
   - `AmarizeNavGraph` directly instantiates ViewModels (`HomeViewModel.Factory`, `ConversationViewModel.Factory`, `SearchViewModel.Factory`) or passes `AppContainer` directly to 8 ViewModel-less screens (`NewMessageScreen`, `CategoriesManagerScreen`, `HiddenBoxScreen`, `StarredMessagesScreen`, `SettingsScreen`, `AutoForwardActiveScreen`, `ForwardingHistoryScreen`, `BackupRestoreScreen`).
2. **UI → Data/Preferences/Security/Backup:**
   - `HomeViewModel` → `MessagingRepository`, `AppPreferencesRepository`, `SmsProviderManager`.
   - `ConversationViewModel` → `MessagingRepository`, `AppPreferencesRepository`, `SmsProviderManager`.
   - `SearchViewModel` → `MessagingRepository`, `SmartMessageAnalyzer`.
   - `HiddenBoxScreen` → `MessagingRepository`, `AppPreferencesRepository`, `KeystoreSecurityManager`.
   - `SettingsScreen` → `MessagingRepository`, `AppPreferencesRepository`, `KeystoreSecurityManager`, `SmsProviderManager`.
   - `BackupRestoreScreen` → `MessagesXmlBackupManager`, `AppConfigBackupManager`.
   - `NewMessageScreen` / `CategoriesManagerScreen` / `StarredMessagesScreen` / `AutoForwardActiveScreen` / `ForwardingHistoryScreen` → `MessagingRepository`, `SmsProviderManager`, `AppPreferencesRepository`, `AutoForwardManager`, `SamsungDateFormatter`, `SmartMessageAnalyzer`.
3. **Repository → DB, Sync & Senders:**
   - `MessagingRepository` → `AmarizeDatabase` (all 10 DAOs), `SyncCoordinator`, `SmsSender`, `MmsSender`, `AppPreferencesRepository`, `SmsProviderManager` (indirectly via `SyncCoordinator` / `SmsSender` / `MmsSender`, and directly via `context` WorkManager enqueue in `scheduleMessageReminder()` & `scheduleMessage()`). Note: `MessagingRepository` also accepts `db.runInTransaction` and `withContext(Dispatchers.IO)` for `persistScheduledAttachment`.
4. **Telephony & Sync Direct Calls:**
   - `SmsSender` → `SmsProviderManager` (`resolveOrFallbackThreadId`, `insertOutgoingSms`), `MessageSyncManager` (`recordSingleSms`), `AppPreferencesRepository`, `AutoReplyLogDao`, `SmsManager`.
   - `MmsSender` → `SmsProviderManager` (`resolveOrFallbackThreadId`, `insertMmsMessage`), `MessageSyncManager` (`recordSingleMms`), `SmsSender` (`buildStatusPendingIntent`), `FileProvider.getUriForFile`, `SmsManager`.
   - `MessageSyncManager` → `AmarizeDatabase` (with `withTransaction` & `writeMutex`), `SmsProviderManager`, `AppPreferencesRepository`, `KeystoreSecurityManager`, `CategoryRuleEngine`, `SmartMessageAnalyzer`.
   - `SyncCoordinator` → `SmsProviderManager` (permission/role checks), `MessageSyncManager` (`runInitialOrIncrementalImport`, `runFullReconciliation`, `refreshConversationAggregate`), `WorkManager`.
   - `AutoForwardManager` → `AutoForwardDao`, `AppPreferencesRepository`, `SmsSender`, `SmartMessageAnalyzer`.
   - `NotificationHelper` → `ConversationDao`, `CategoryDao`, `SenderNotificationDao`, `AppPreferencesRepository`, `KeystoreSecurityManager`, `SmsProviderManager`, `NotificationManagerCompat`.

### 3.2 Indirect Dependencies (Event Buses, IPC, URIs, Reactive Streams, Shared Mirrors)
1. **System Telephony `ContentResolver` + `ContentObserver` Loop:**
   - `SmsProviderManager` writes to `Telephony.Sms.CONTENT_URI` / `Telephony.Mms.CONTENT_URI`.
   - `SyncCoordinator.contentObserver` observes `Telephony.Sms.CONTENT_URI`, `Telephony.Mms.CONTENT_URI`, and `Uri.parse("content://mms-sms/")` (`notifyForDescendants = true`), dispatching 350ms-debounced `OBSERVER_DEBOUNCED` syncs that skip work if `MessageSyncManager.hasQuickSignatureChanged()` is false.
2. **Manifest Broadcast Receivers & Service (System Entry Points outside `AppContainer` DI):**
   - `SmsDeliverReceiver`, `MmsDeliverReceiver`, `SmsStatusReceiver`, `NotificationActionReceiver`, and `RespondViaMessageService` retrieve `(context.applicationContext as AmarizeApplication).container` dynamically on invocation.
3. **`PendingIntent` Action Strings, Extras & Request Code Ranges:**
   - `SmsSender` creates explicit `PendingIntent`s targeting `SmsStatusReceiver` (`ACTION_SMS_SENT = "com.example.action.SMS_SENT"`, `ACTION_SMS_DELIVERED = "com.example.action.SMS_DELIVERED"`, `ACTION_MMS_SENT = "com.example.action.MMS_SENT"`) keyed by `providerId * 100 + partIndex` (and `+ 50` for delivery) carrying `extra_provider_id`, `extra_part_index`, `extra_total_parts`.
   - `NotificationHelper` creates `PendingIntent`s targeting:
     - `MainActivity` with `"conversation_id"` (Long) using `reqCode = conversation.id.toInt()` (incoming), `(messageId + 50_000L).toInt()` (reminder), `(conversationId + 70_000L).toInt()` (send-failed).
     - `NotificationActionReceiver` with `ACTION_COPY_OTP` (`conversation.id.toInt() * 10 + 1`), `ACTION_DIRECT_REPLY` (`conversation.id.toInt() * 10 + 2` + `RemoteInput(KEY_DIRECT_REPLY)`), and `ACTION_MARK_READ` (`conversation.id.toInt() * 10 + 3`).
   - `MmsDeliverReceiver` registers `ACTION_MMS_DOWNLOADED = "com.example.action.MMS_DOWNLOADED"` as `PendingIntent` for `SmsManager.downloadMultimediaMessage`.
4. **`WorkManager` Unique Work Names & `Data` Keys:**
   - `"amarize_initial_import"` → `InitialImportWorker`
   - `"amarize_periodic_reconciliation"` (6-hour interval) → `PeriodicReconciliationWorker`
   - `"reminder_<messageId>"` (`KEY_CONVERSATION_ID`, `KEY_SENDER_NAME`, `KEY_MESSAGE_BODY`) → `MessageReminderWorker`
   - `"scheduled_sms_<scheduledId>"` (`KEY_SCHEDULED_ID`) → `ScheduledMessageWorker`
5. **Room `Flow` Reactive Subscriptions:**
   - Any write in `MessageSyncManager`, `SmsStatusReceiver`, `MessagingRepository`, or `AutoForwardManager` to `conversations`, `messages`, `categories`, `scheduled_messages`, or `auto_forward_rules` automatically pushes updates to UI `StateFlow`s via Room invalidation trackers.
6. **Synchronous Locale `SharedPreferences` Mirror:**
   - `AppPreferencesRepository.updateSettings()` (`:192`) writes `LanguageManager.saveLanguageSync()` into `"amarize_locale_prefs"` whenever settings mutate, because `MainActivity.attachBaseContext()` (`:36`) executes synchronously before `DataStore` or `AppContainer` is ready.
7. **`Navigation Compose` String Route Templates:**
   - Destinations pass primitive arguments via `AmarizeRoutes` (`conversation/{conversationId}`, `new_message?recipient={recipient}&body={body}`) and `MainActivity` drives initial/notification navigation via `DeepLinkTarget`.
8. **`FileProvider` Authority & Internal Paths (`file_paths.xml`):**
   - `${applicationId}.fileprovider` bridges `files/mms_attachments/`, `files/backups/`, and `cache/mms_pdu/` (`MmsSender`) & `cache/` (`Share` intent in `ConversationScreen`) with Android external apps / carrier MMS stack.
9. **Test Reflection Coupling:**
   - `MessagingStatusAndDraftTest.kt:55-68` accesses `BroadcastReceiver::class.java.getDeclaredField("mPendingResult")` reflectively to assert `goAsync()` `resultCode` capture behavior.

---

## 4. Module Map (Runtime Layer & Data Flows)

```
+-----------------------------------------------------------------------+
| UI LAYER (Jetpack Compose / M3 One UI 6)                              |
| Screens + ViewModels (Home, Conversation, Search) + Direct-Container  |
| Screens (NewMessage, Categories, HiddenBox, Starred, Settings,        |
| AutoForwardActive, ForwardingHistory, BackupRestore)                  |
+-----------------------------+-----------------------------------------+
                              | StateFlow / suspend calls
                              v
+-----------------------------------------------------------------------+
| REPOSITORY & DOMAIN SERVICES                                          |
| MessagingRepository | AppPreferencesRepository | NotificationHelper   |
| MessagesXmlBackupManager | AppConfigBackupManager | SmartMessageAnalyzer
+------+------------------------------------------+---------------------+
       |                                          |
       | Dispatch / Sync Triggers                 | DB Queries / Transactions
       v                                          v
+----------------------------------+    +-------------------------------+
| TELEPHONY & WORKERS              |    | ROOM DATABASE (v3)            |
| SmsSender / MmsSender            |<-->| AmarizeDatabase               |
| AutoForwardManager               |    | 11 Entities / 10 DAOs         |
| SyncCoordinator (Mutex+Debounce) |    +-------------------------------+
| MessageSyncManager (Batch Mutex) |              ^
| WorkManager (4 Workers)          |              | Reads/Writes under
+------+---------------------------+              | Mutex (Keyset _id)
       |                                          |
       v                                          |
+----------------------------------+              |
| SmsProviderManager               |--------------+ (only via MessageSyncManager)
| (ContentResolver / Contacts /    |
|  SubscriptionManager / Cache)    |
+------+---------------------------+
       ^
       | System Content URIs & Broadcasts
       v
+-----------------------------------------------------------------------+
| ANDROID SYSTEM (Telephony Provider, SmsManager, ROLE_SMS Broadcasts)  |
+-----------------------------------------------------------------------+
```

### Core Runtime Data Flows
1. **Cold Startup:** `AmarizeApplication.onCreate()` uses lazy `AppContainer` properties (`AppContainer` does zero DB/Binder work on creation) and fires `applicationScope` (`Dispatchers.IO`) for `ensureBaseChannels()`, `seedDefaultCategories()`, `registerContentObservers()`, and `scheduleWorkManagerSync()`. `MainActivity` attaches locale synchronously from `"amarize_locale_prefs"`.
2. **Outgoing SMS/MMS & Delivery Separation:**
   - `ConversationScreen` optionally holds a countdown (`PendingDelayedSend`) in `ConversationViewModel` before calling `MessagingRepository.sendSms`/`sendMms`.
   - `SmsSender.sendSms` inserts into `SmsProviderManager` (`SmsBoxType.OUTBOX`), records in `MessageSyncManager`, creates `ACTION_SMS_SENT` (and optionally `ACTION_SMS_DELIVERED`) `PendingIntent`s, and calls `SmsManager.sendTextMessage`/`sendMultipartTextMessage`.
   - `SmsStatusReceiver` captures `resultCode` before `goAsync()`, tracks multipart completions in `ConcurrentHashMap`, keeps any part failure (`FAILED` never overwritten by another part's `OK`), and updates `type` (`SENT` vs `FAILED`) independently of `status` (`COMPLETE` vs `FAILED`). Failures also call `NotificationHelper.showSendFailedNotification()`.
3. **Draft & Failed Message Lifecycle:**
   - `ConversationViewModel.onInputChanged()` persists non-blank drafts to `conversations.draftText` after 300ms debounce, flushes on lifecycle exit (`DisposableEffect`), and `cleanupEmptyConversationIfNeeded()` deletes empty draft-only threads on `onCleared()`.
   - Tapping the red failed icon (`failed_message_icon_${id}`) opens `Resend` (`resendFailedMessage`), `Edit` (`editFailedMessage` → copies body to draft, deletes failed row), or `Delete` (`deleteMessages`).
   - `HomeScreen` `ConversationRow` displays `[Draft]` if `draftText` is non-blank, otherwise `Failed:` if `lastMessageType == SmsBoxType.FAILED`.
4. **Incoming SMS, Notifications & Auto-Forward:**
   - `SmsDeliverReceiver` blocks blacklisted senders via HMAC fingerprint, inserts incoming SMS to `SmsProviderManager` + `MessageSyncManager` (`LIVE_RECEIVE`), evaluates `NotificationHelper.resolvePolicy()`, posts notification, triggers `AutoForwardManager.evaluateAndForwardIncomingSms()` (enforcing time window, `3`-month / `500`-msg hard caps, user limits, self-loop & `[Fwd:` ping-pong guards), and runs `SmsSender.evaluateAndSendAutoReply()`.
5. **Sync & Guarded Deletion:**
   - All writes to Room go through `MessageSyncManager.writeMutex` in `withTransaction` batches (`200` SMS / `50` MMS) using `_id > lastSeenId` keyset pagination and per-batch contact/thread/conversation caches.
   - `runFullReconciliation()` deletes Room messages **only** when `readAllProviderIds()` returns `ProviderReadResult.Success(isCompleteRead = true)` and both `READ_SMS` + `ROLE_SMS` are held.

---

## 5. Feature-to-File Mapping

| Feature | UI Layer & Key `testTag`s | ViewModel / Repository / Services | Telephony / Receivers / Workers | DB & Preferences / Resources |
|---|---|---|---|---|
| **Conversation List & Category Pills** | `HomeScreen.kt` (`conversation_row_*`, `categories_button`, `sync_button`) | `HomeViewModel.kt`, `MessagingRepository`, `SyncCoordinator` | `MessageSyncManager`, `SmsProviderManager` | `ConversationEntity`, `CategoryEntity`, `strings.xml` (`tab_*`) |
| **Chat Thread & Instant-to-Latest Positioning** | `ConversationScreen.kt` (`message_bubble_*`, `scroll_to_latest_button`) | `ConversationViewModel.kt`, `MessagingRepository` | `MessageSyncManager` | `MessageEntity`, `SamsungDateFormatter` |
| **Send SMS / MMS & Delay Send Undo** | `ConversationScreen.kt`, `NewMessageScreen.kt` (`send_button`, `compose_send_button`) | `ConversationViewModel` (`PendingDelayedSend`), `MessagingRepository.sendSms`/`sendMms` | `SmsSender`, `MmsSender`, `SmsStatusReceiver`, `SmsProviderManager` | `AppSettings` (`delaySending*`, `defaultSimSlotId`, `requestDeliveryReports`), `file_paths.xml` |
| **Draft Persistence & Failed Message Menu** | `ConversationScreen.kt` (`failed_message_icon_*`, `failed_action_*`), `HomeScreen.kt` (`conversation_*_snippet_*`) | `ConversationViewModel` (`onInputChanged`, `editFailedMessage`, `resendFailedMessage`), `MessagingRepository.saveDraft` | `SmsStatusReceiver`, `NotificationHelper.showSendFailedNotification` | `ConversationEntity` (`draftText`, `draftUpdatedAtMillis`), `MessageEntity` (`type`, `status`, `errorCode`) |
| **Long-Press Bubble Menu & Multi-Select** | `ConversationScreen.kt` (`message_context_menu`, `menu_*`, `multi_select_mode_button`, `copy_selected_*`, `hide_selected_*`, `delete_selected_*`) | `ConversationViewModel` (`toggleMessageSelection`, `setMultiSelectMode`, `setFavoriteForMessage`, `setHiddenForMessages`) | `MessageSyncManager`, `SmsProviderManager` | `MessageEntity` (`isFavorite`, `isHidden`), `strings.xml` |
| **In-Chat Search & Advanced Search** | `ConversationScreen.kt` (`in_chat_search_*`, `search_prev_match`, `search_next_match`), `AdvancedSearchScreen.kt` (`search_query_input`) | `SearchViewModel.kt` (`SearchFilterState`), `MessagingRepository` | — | `SmartMessageAnalyzer` (`analyze`, `extractOtp`, `extractLinks`) |
| **Composer `+` Menu (Attachment / Contacts / Schedule)** | `ConversationScreen.kt` (`composer_plus_button`, `plus_menu_*`), `ConversationDialogs.kt` (`ContactPickerDialog`, `ScheduleMessageDialog`) | `ConversationViewModel` (`scheduleCurrentOrCustomMessage`, `cancelScheduledMessage`, `sendScheduledMessageNow`), `MessagingRepository` | `ScheduledMessageWorker`, `SmsProviderManager.queryDeviceContacts`, `SmsSender`, `MmsSender` | `ScheduledMessageEntity` (`scheduled_messages`), `ScheduledMessageDao` |
| **Auto-Forward Rules, Limits & History** | `ConversationScreen.kt` (`menu_auto_forward`), `ConversationDialogs.kt` (`AutoForwardDialog`), `SettingsScreen.kt`, `AutoForwardScreens.kt` (`auto_forward_stop_all_button`, `stop_auto_forward_*`, `history_item_*`) | `ConversationViewModel`, `MessagingRepository` (`saveAutoForwardRule`, `stopAutoForwardRule`, `stopAllAutoForwardRules`, `reconcileExpiredAutoForwardRules`) | `AutoForwardManager`, `SmsDeliverReceiver`, `SmsSender` | `AutoForwardRuleEntity` (`auto_forward_rules`), `AutoForwardDao`, `AppSettings` (`autoForwardMaxMessagesPerChat`, `autoForwardMaxDurationMonths`) |
| **Message Reminders** | `ConversationScreen.kt` (`menu_reminder`) | `ConversationViewModel.scheduleReminderForMessage`, `MessagingRepository.scheduleMessageReminder` | `MessageReminderWorker`, `NotificationHelper.showReminderNotification` | `MessageEntity.reminderTimeMillis`, `CHANNEL_REMINDERS` |
| **Auto-Categorization & Rules** | `CategoriesManagerScreen.kt` | `MessagingRepository` (`saveCategory`, `deleteCategorySafely`, `applyRulesToExistingConversations`) | `CategoryRuleEngine`, `MessageSyncManager` | `CategoryEntity`, `CategoryRuleEntity`, `ExcludedSenderEntity` |
| **Hidden Vault (PIN + Biometrics + 3-Tap)** | `HiddenBoxScreen.kt`, `HomeScreen.kt` (title 3-tap), `SettingsScreen.kt` | `HomeViewModel.onTitleTap`, `MessagingRepository.moveConversationToHiddenVault`, `KeystoreSecurityManager` | `MessageSyncManager` | `AppSettings` (`hiddenBox*`), `ConversationEntity.isHidden`, `MessageEntity.isHidden` |
| **Notifications, OTP Copy, Reply & Mark Read** | `ConversationScreen.kt` (`SenderNotificationDialog`), `SettingsScreen.kt` | `MessagingRepository.saveSenderNotification`, `MessagingRepository.markConversationRead`, `NotificationHelper` | `NotificationActionReceiver`, `SmsDeliverReceiver`, `SmsSender` | `SenderNotificationEntity`, `CategoryEntity`, `AppSettings` (`notifications*`) |
| **Dual Backup & Restore (XML & Config)** | `BackupRestoreScreen.kt` | `MessagesXmlBackupManager`, `AppConfigBackupManager`, `KeystoreSecurityManager` | `SmsProviderManager`, `SyncCoordinator` | `file_paths.xml`, `AmarizeDatabase`, `AppSettings` |
| **Theme, Fonts & Arabic RTL / English LTR** | `SettingsScreen.kt`, `BackupRestoreScreen.kt`, `CategoriesManagerScreen.kt`, `HiddenBoxScreen.kt`, `MainActivity.kt` | `AppPreferencesRepository`, `LanguageManager` | — | `Theme.kt`, `Color.kt`, `Type.kt` (`cairo.ttf`, `plus_jakarta_sans.ttf`), `values/` & `values-ar/` |

---

## 6. Impact Analysis & Undetermined Scope

### 6.1 Change Impact Matrix
| If You Modify… | Files / Components Directly or Indirectly Affected | Verify With |
|---|---|---|
| **`Entities.kt` schema (tables/columns/indices)** | `AmarizeDatabase.kt` (increment `version`, add `Migration`), `Daos.kt`, `MessagingRepository.kt`, `MessageSyncManager.kt`, `AppConfigBackupManager.kt` (if config-exported). | `AutoForwardAndComposerTest` (`roomMigrationFrom1To3_*`) |
| **`SmsBoxType` / `DeliveryStatus` / `MessageSyncManager.refreshConversationAggregate()`** | `SmsStatusReceiver.kt`, `SmsSender.kt`, `MmsSender.kt`, `HomeScreen.kt` (`ConversationRow` failed snippet), `ConversationScreen.kt` (bubble status & failed red icon). | `MessagingStatusAndDraftTest` |
| **`SmsStatusReceiver` / `SmsSender.buildStatusPendingIntent()` extras or actions** | `SmsStatusReceiver.kt` (`ACTION_*`, `EXTRA_*`), `SmsSender.kt`, `MmsSender.kt`, `NotificationHelper.kt` (`showSendFailedNotification`). | `MessagingStatusAndDraftTest` |
| **`ConversationEntity.draftText` or `ConversationViewModel` draft debounce** | `Daos.kt` (`updateDraft`), `MessagingRepository.kt` (`saveDraft`, `cleanupEmptyConversationIfNeeded`), `ConversationScreen.kt` (`DisposableEffect`), `HomeScreen.kt` (`ConversationRow`). | `MessagingStatusAndDraftTest` |
| **`AutoForwardManager` limits / `AutoForwardRuleEntity`** | `AutoForwardDao`, `MessagingRepository.kt`, `SmsDeliverReceiver.kt`, `ConversationDialogs.kt` (`AutoForwardDialog`), `SettingsScreen.kt`, `AutoForwardScreens.kt`, `AppPreferencesRepository.kt`. | `AutoForwardAndComposerTest` |
| **`ScheduledMessageEntity` / `ScheduledMessageWorker`** | `ScheduledMessageDao`, `MessagingRepository.kt` (`scheduleMessage`, `executeScheduledMessage`, `persistScheduledAttachment`), `ConversationDialogs.kt`, `ConversationScreen.kt`. | `AutoForwardAndComposerTest` |
| **`AppSettings` / `AppPreferencesRepository`** | `SettingsScreen.kt`, `AppConfigBackupManager.kt` (`exportToUri` & `restoreFromPreview` serialize 27 keys), `NotificationHelper.kt`, `AutoForwardManager.kt`, `SmsSender.kt`, `Theme.kt`. | Manual check + existing Robolectric tests |
| **`LanguageManager` / locale keys / `strings.xml`** | `MainActivity.kt` (`attachBaseContext`, `LaunchedEffect(targetLang)`), `AppPreferencesRepository.kt` (`updateSettings` calls `saveLanguageSync`), `Theme.kt` (`LocalLayoutDirection`), `values-ar/strings.xml`. | `ConversationMenuRobolectricTest` (LTR/RTL) |
| **`AmarizeRoutes` / `DeepLinkTarget` / `NotificationHelper` `PendingIntent` extras** | `AmarizeNavGraph.kt`, `MainActivity.kt` (`extractDeepLinkTarget`), `NotificationHelper.kt`, `AndroidManifest.xml` (`SEND`/`SENDTO` filters). | Nav argument parsing & notification tap check |
| **`MessagingScreen` composer / bubble `testTag`s** | `HomeScreen.kt`, `ConversationScreen.kt`, `ConversationDialogs.kt` vs assertions in `ConversationMenuRobolectricTest.kt`, `AutoForwardAndComposerTest.kt`, `MessagingStatusAndDraftTest.kt`. | Run all `./gradlew :app:testDebugUnitTest` |
| **`AndroidManifest.xml` permissions / filters or `app/build.gradle.kts` signing** | `ROLE_SMS` eligibility (`SmsDeliverReceiver`, `MmsDeliverReceiver`, `RespondViaMessageService`, `SEND`/`SENDTO`), `FileProvider` authority (`MmsSender`, `BackupRestoreScreen`), `.github/workflows/android-ci.yml`. | `./gradlew :app:assembleDebug` |

### 6.2 Undetermined / Not Extracted Scope
The following items exist in the repository but were **not extracted line-by-line or decompiled** (binary assets, environment-generated artifacts, or non-logic XML stubs), and must not be assumed beyond their paths and manifest references:
- **Binary Assets:** `app/src/main/res/font/cairo.ttf`, `app/src/main/res/font/plus_jakarta_sans.ttf`, `app/src/main/res/drawable/amz_icon_v2_1796754646247.jpg`, `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png`, and `debug.keystore.base64` (exact glyph tables, pixel dimensions, and keystore fingerprints are uninspected).
- **XML Styling & Backup Rule Stubs:** `app/src/main/res/values/colors.xml`, `app/src/main/res/values/themes.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/drawable/ic_launcher_{background,foreground}.xml`, `app/src/main/res/mipmap-anydpi-v26/ic_launcher*.xml`, and `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` (roles inferred from standard Android resource/test locations and `AndroidManifest.xml` references; contents not dumped in this pass).
- **Generated / Build Directories:** `.build-outputs/`, `.gradle/`, `app/build/` (including KSP-generated `AmarizeDatabase_Impl`, DAO `_Impl` classes, `BuildConfig`, and `R` classes), and `gradlew` wrapper internals are build-time artifacts outside hand-authored source.
