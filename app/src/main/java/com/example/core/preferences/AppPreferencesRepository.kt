package com.example.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "amarize_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppLanguage { SYSTEM, ARABIC, ENGLISH }
enum class AppAccentPalette(val key: String) {
    ONE_UI_BLUE("blue"),
    EMERALD("emerald"),
    VIOLET("violet"),
    CORAL("coral"),
    AMBER("amber"),
    CRIMSON("crimson")
}

enum class FontScalePreset(val scale: Float, val key: String) {
    SMALL(0.88f, "small"),
    NORMAL(1.0f, "normal"),
    LARGE(1.15f, "large"),
    EXTRA_LARGE(1.30f, "xlarge")
}

data class AppSettings(
    // 1. Appearance & Customization
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AppAccentPalette = AppAccentPalette.ONE_UI_BLUE,
    val fontScale: FontScalePreset = FontScalePreset.NORMAL,
    val fontScaleFactor: Float = 1.0f,
    val language: AppLanguage = AppLanguage.SYSTEM,

    // 2. Privacy & Security & Smart Features (non-essential features off by default)
    val showContentInLockscreen: Boolean = true,
    val suspiciousLinkProtection: Boolean = false,
    val spamDetectionEnabled: Boolean = false,
    val otpDetectionEnabled: Boolean = false,

    // 3. Global Notifications
    val globalNotificationsEnabled: Boolean = true,
    val globalRingtoneUri: String = "",
    val globalVibrate: Boolean = true,
    val globalShowPreview: Boolean = true,
    val globalShowUnreadBadge: Boolean = true,

    // 4. Hidden Box (off by default)
    val hiddenBoxVisible: Boolean = false,
    val hiddenBoxName: String = "Hidden Box",
    val showHiddenVaultInHomeBar: Boolean = false,
    val hiddenBoxPinEnabled: Boolean = false,
    val hiddenBoxPinHash: String = "",
    val hiddenBoxPinSalt: String = "",
    val hiddenBoxBiometricEnabled: Boolean = false,
    val hiddenBoxRingtoneUri: String = "",
    val hiddenBoxShowNotificationContent: Boolean = false,

    // 6. Messages & Sending
    val delaySendingEnabled: Boolean = false,
    val delaySendingSeconds: Int = 5,
    val autoReplyEnabled: Boolean = false,
    val autoReplyMessage: String = "I am currently unavailable and will reply shortly.",
    val autoReplyScheduleEnabled: Boolean = false,
    val autoReplyStartHour: Int = 22,
    val autoReplyEndHour: Int = 7,
    val autoReplyCooldownMinutes: Int = 30,
    val quickReplies: List<String> = listOf(
        "On my way!",
        "I'll call you right back.",
        "Can't talk right now, text me.",
        "في الطريق الآن",
        "سأتصل بك لاحقاً"
    ),

    // 7. Delivery Reports
    val requestDeliveryReports: Boolean = false,

    // 8. SIM Cards
    val defaultSimSlotId: Int = -1, // -1 = Always Ask / System Default

    // 9. Auto-Forward Limits
    val autoForwardMaxMessagesPerChat: Int = 50, // Options: 50, 100, 200, 300, 400, 500 (hard max 500)
    val autoForwardMaxDurationMonths: Int = 3    // Options: 1, 2, 3 months (hard max 3)
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent_palette")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val FONT_SCALE_FACTOR = floatPreferencesKey("font_scale_factor")
        val LANGUAGE = stringPreferencesKey("language")

        val LOCKSCREEN_PREVIEW = booleanPreferencesKey("lockscreen_preview")
        val LINK_PROTECTION = booleanPreferencesKey("link_protection")
        val SPAM_DETECTION = booleanPreferencesKey("spam_detection")
        val OTP_DETECTION = booleanPreferencesKey("otp_detection")

        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_RINGTONE = stringPreferencesKey("notif_ringtone")
        val NOTIF_VIBRATE = booleanPreferencesKey("notif_vibrate")
        val NOTIF_PREVIEW = booleanPreferencesKey("notif_preview")
        val NOTIF_BADGE = booleanPreferencesKey("notif_badge")

        val HIDDEN_VISIBLE = booleanPreferencesKey("hidden_visible")
        val HIDDEN_NAME = stringPreferencesKey("hidden_name")
        val SHOW_HIDDEN_HOME_BAR = booleanPreferencesKey("show_hidden_home_bar")
        val HIDDEN_PIN_ENABLED = booleanPreferencesKey("hidden_pin_enabled")
        val HIDDEN_PIN_HASH = stringPreferencesKey("hidden_pin_hash")
        val HIDDEN_PIN_SALT = stringPreferencesKey("hidden_pin_salt")
        val HIDDEN_BIOMETRIC = booleanPreferencesKey("hidden_biometric")
        val HIDDEN_RINGTONE = stringPreferencesKey("hidden_ringtone")
        val HIDDEN_SHOW_PREVIEW = booleanPreferencesKey("hidden_show_preview")

        val DELAY_SEND_ENABLED = booleanPreferencesKey("delay_send_enabled")
        val DELAY_SEND_SECONDS = intPreferencesKey("delay_send_seconds")
        val AUTO_REPLY_ENABLED = booleanPreferencesKey("auto_reply_enabled")
        val AUTO_REPLY_MSG = stringPreferencesKey("auto_reply_msg")
        val AUTO_REPLY_SCHEDULE = booleanPreferencesKey("auto_reply_schedule")
        val AUTO_REPLY_START_HR = intPreferencesKey("auto_reply_start_hr")
        val AUTO_REPLY_END_HR = intPreferencesKey("auto_reply_end_hr")
        val AUTO_REPLY_COOLDOWN = intPreferencesKey("auto_reply_cooldown")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies_joined")

        val DELIVERY_REPORTS = booleanPreferencesKey("delivery_reports")
        val DEFAULT_SIM = intPreferencesKey("default_sim_id")
        val AUTO_FORWARD_MAX_MESSAGES = intPreferencesKey("auto_forward_max_messages")
        val AUTO_FORWARD_MAX_MONTHS = intPreferencesKey("auto_forward_max_months")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val default = AppSettings()
        val quickRaw = prefs[Keys.QUICK_REPLIES]
        val quickList = if (quickRaw.isNullOrBlank()) {
            default.quickReplies
        } else {
            quickRaw.split("\n||\n").filter { it.isNotBlank() }
        }

        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: default.themeMode,
            accentPalette = prefs[Keys.ACCENT]?.let { key ->
                AppAccentPalette.entries.firstOrNull { it.key == key }
            } ?: default.accentPalette,
            fontScale = prefs[Keys.FONT_SCALE]?.let { key ->
                FontScalePreset.entries.firstOrNull { it.key == key }
            } ?: default.fontScale,
            fontScaleFactor = (prefs[Keys.FONT_SCALE_FACTOR]
                ?: (prefs[Keys.FONT_SCALE]?.let { key ->
                    FontScalePreset.entries.firstOrNull { it.key == key }?.scale
                } ?: default.fontScaleFactor)).coerceIn(0.85f, 1.45f),
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: default.language,
            showContentInLockscreen = prefs[Keys.LOCKSCREEN_PREVIEW] ?: default.showContentInLockscreen,
            suspiciousLinkProtection = prefs[Keys.LINK_PROTECTION] ?: default.suspiciousLinkProtection,
            spamDetectionEnabled = prefs[Keys.SPAM_DETECTION] ?: default.spamDetectionEnabled,
            otpDetectionEnabled = prefs[Keys.OTP_DETECTION] ?: default.otpDetectionEnabled,
            globalNotificationsEnabled = prefs[Keys.NOTIF_ENABLED] ?: default.globalNotificationsEnabled,
            globalRingtoneUri = prefs[Keys.NOTIF_RINGTONE] ?: default.globalRingtoneUri,
            globalVibrate = prefs[Keys.NOTIF_VIBRATE] ?: default.globalVibrate,
            globalShowPreview = prefs[Keys.NOTIF_PREVIEW] ?: default.globalShowPreview,
            globalShowUnreadBadge = prefs[Keys.NOTIF_BADGE] ?: default.globalShowUnreadBadge,
            hiddenBoxVisible = prefs[Keys.HIDDEN_VISIBLE] ?: default.hiddenBoxVisible,
            hiddenBoxName = prefs[Keys.HIDDEN_NAME] ?: default.hiddenBoxName,
            showHiddenVaultInHomeBar = prefs[Keys.SHOW_HIDDEN_HOME_BAR] ?: default.showHiddenVaultInHomeBar,
            hiddenBoxPinEnabled = prefs[Keys.HIDDEN_PIN_ENABLED] ?: default.hiddenBoxPinEnabled,
            hiddenBoxPinHash = prefs[Keys.HIDDEN_PIN_HASH] ?: default.hiddenBoxPinHash,
            hiddenBoxPinSalt = prefs[Keys.HIDDEN_PIN_SALT] ?: default.hiddenBoxPinSalt,
            hiddenBoxBiometricEnabled = prefs[Keys.HIDDEN_BIOMETRIC] ?: default.hiddenBoxBiometricEnabled,
            hiddenBoxRingtoneUri = prefs[Keys.HIDDEN_RINGTONE] ?: default.hiddenBoxRingtoneUri,
            hiddenBoxShowNotificationContent = prefs[Keys.HIDDEN_SHOW_PREVIEW] ?: default.hiddenBoxShowNotificationContent,
            delaySendingEnabled = prefs[Keys.DELAY_SEND_ENABLED] ?: default.delaySendingEnabled,
            delaySendingSeconds = prefs[Keys.DELAY_SEND_SECONDS] ?: default.delaySendingSeconds,
            autoReplyEnabled = prefs[Keys.AUTO_REPLY_ENABLED] ?: default.autoReplyEnabled,
            autoReplyMessage = prefs[Keys.AUTO_REPLY_MSG] ?: default.autoReplyMessage,
            autoReplyScheduleEnabled = prefs[Keys.AUTO_REPLY_SCHEDULE] ?: default.autoReplyScheduleEnabled,
            autoReplyStartHour = prefs[Keys.AUTO_REPLY_START_HR] ?: default.autoReplyStartHour,
            autoReplyEndHour = prefs[Keys.AUTO_REPLY_END_HR] ?: default.autoReplyEndHour,
            autoReplyCooldownMinutes = prefs[Keys.AUTO_REPLY_COOLDOWN] ?: default.autoReplyCooldownMinutes,
            quickReplies = quickList,
            requestDeliveryReports = prefs[Keys.DELIVERY_REPORTS] ?: default.requestDeliveryReports,
            defaultSimSlotId = prefs[Keys.DEFAULT_SIM] ?: default.defaultSimSlotId,
            autoForwardMaxMessagesPerChat = (prefs[Keys.AUTO_FORWARD_MAX_MESSAGES] ?: default.autoForwardMaxMessagesPerChat).coerceIn(50, 500),
            autoForwardMaxDurationMonths = (prefs[Keys.AUTO_FORWARD_MAX_MONTHS] ?: default.autoForwardMaxDurationMonths).coerceIn(1, 3)
        )
    }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = getSnapshot()
        val updated = transform(current)
        LanguageManager.saveLanguageSync(context, updated.language)
        LanguageManager.saveAppearanceSync(context, updated)
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ACCENT] = updated.accentPalette.key
            prefs[Keys.FONT_SCALE] = updated.fontScale.key
            prefs[Keys.FONT_SCALE_FACTOR] = updated.fontScaleFactor.coerceIn(0.85f, 1.45f)
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.LOCKSCREEN_PREVIEW] = updated.showContentInLockscreen
            prefs[Keys.LINK_PROTECTION] = updated.suspiciousLinkProtection
            prefs[Keys.SPAM_DETECTION] = updated.spamDetectionEnabled
            prefs[Keys.OTP_DETECTION] = updated.otpDetectionEnabled
            prefs[Keys.NOTIF_ENABLED] = updated.globalNotificationsEnabled
            prefs[Keys.NOTIF_RINGTONE] = updated.globalRingtoneUri
            prefs[Keys.NOTIF_VIBRATE] = updated.globalVibrate
            prefs[Keys.NOTIF_PREVIEW] = updated.globalShowPreview
            prefs[Keys.NOTIF_BADGE] = updated.globalShowUnreadBadge
            prefs[Keys.HIDDEN_VISIBLE] = updated.hiddenBoxVisible
            prefs[Keys.HIDDEN_NAME] = updated.hiddenBoxName
            prefs[Keys.SHOW_HIDDEN_HOME_BAR] = updated.showHiddenVaultInHomeBar
            prefs[Keys.HIDDEN_PIN_ENABLED] = updated.hiddenBoxPinEnabled
            prefs[Keys.HIDDEN_PIN_HASH] = updated.hiddenBoxPinHash
            prefs[Keys.HIDDEN_PIN_SALT] = updated.hiddenBoxPinSalt
            prefs[Keys.HIDDEN_BIOMETRIC] = updated.hiddenBoxBiometricEnabled
            prefs[Keys.HIDDEN_RINGTONE] = updated.hiddenBoxRingtoneUri
            prefs[Keys.HIDDEN_SHOW_PREVIEW] = updated.hiddenBoxShowNotificationContent
            prefs[Keys.DELAY_SEND_ENABLED] = updated.delaySendingEnabled
            prefs[Keys.DELAY_SEND_SECONDS] = updated.delaySendingSeconds
            prefs[Keys.AUTO_REPLY_ENABLED] = updated.autoReplyEnabled
            prefs[Keys.AUTO_REPLY_MSG] = updated.autoReplyMessage
            prefs[Keys.AUTO_REPLY_SCHEDULE] = updated.autoReplyScheduleEnabled
            prefs[Keys.AUTO_REPLY_START_HR] = updated.autoReplyStartHour
            prefs[Keys.AUTO_REPLY_END_HR] = updated.autoReplyEndHour
            prefs[Keys.AUTO_REPLY_COOLDOWN] = updated.autoReplyCooldownMinutes
            prefs[Keys.QUICK_REPLIES] = updated.quickReplies.joinToString("\n||\n")
            prefs[Keys.DELIVERY_REPORTS] = updated.requestDeliveryReports
            prefs[Keys.DEFAULT_SIM] = updated.defaultSimSlotId
            prefs[Keys.AUTO_FORWARD_MAX_MESSAGES] = updated.autoForwardMaxMessagesPerChat.coerceIn(50, 500)
            prefs[Keys.AUTO_FORWARD_MAX_MONTHS] = updated.autoForwardMaxDurationMonths.coerceIn(1, 3)
        }
    }
}
