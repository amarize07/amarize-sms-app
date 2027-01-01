package com.example.backup

import android.content.Context
import android.net.Uri
import com.example.core.preferences.AppAccentPalette
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppPreferencesRepository
import com.example.core.preferences.FontScalePreset
import com.example.core.preferences.ThemeMode
import com.example.core.security.KeystoreSecurityManager
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.ExcludedSenderEntity
import com.example.data.local.db.SenderNotificationEntity
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class AppConfigBackupPreview(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val payload: JSONObject? = null,
    val categoriesCount: Int = 0,
    val rulesCount: Int = 0,
    val senderNotificationsCount: Int = 0,
    val flaggedConversationsCount: Int = 0,
    val hiddenMessagesCount: Int = 0
)

/**
 * Independent App Configuration Backup & Restore (JSON).
 * - NEVER includes message bodies or raw phone numbers (uses Keystore HMAC-SHA256 fingerprints).
 * - Verifies integrity via SHA-256 checksum envelope before restore.
 * - Strictly separate from XML Messages Backup.
 */
class AppConfigBackupManager(
    private val context: Context,
    private val db: AmarizeDatabase,
    private val preferences: AppPreferencesRepository,
    private val security: KeystoreSecurityManager
) {

    suspend fun exportToUri(outputUri: Uri): Result<Unit> {
        return runCatching {
            val settings = preferences.getSnapshot()
            val categories = db.categoryDao().getAllOnce()
            val rules = db.ruleDao().getAllRulesOnce()
            val excluded = db.ruleDao().getExcludedSendersOnce()
            val senderNotifs = db.senderNotificationDao().getAllOnce()
            val conversations = db.conversationDao().getAllOnce()
            val allConvs = conversations.associateBy { it.id }

            val payload = JSONObject()
            payload.put("schemaVersion", 1)
            payload.put("exportedAt", System.currentTimeMillis())

            // Appearance, privacy & general settings
            payload.put("settings", JSONObject().apply {
                put("themeMode", settings.themeMode.name)
                put("accentPalette", settings.accentPalette.key)
                put("fontScale", settings.fontScale.key)
                put("fontScaleFactor", settings.fontScaleFactor.toDouble())
                put("language", settings.language.name)
                put("showContentInLockscreen", settings.showContentInLockscreen)
                put("suspiciousLinkProtection", settings.suspiciousLinkProtection)
                put("spamDetectionEnabled", settings.spamDetectionEnabled)
                put("otpDetectionEnabled", settings.otpDetectionEnabled)
                put("globalNotificationsEnabled", settings.globalNotificationsEnabled)
                put("globalRingtoneUri", settings.globalRingtoneUri)
                put("globalVibrate", settings.globalVibrate)
                put("globalShowPreview", settings.globalShowPreview)
                put("globalShowUnreadBadge", settings.globalShowUnreadBadge)
                put("hiddenBoxVisible", settings.hiddenBoxVisible)
                put("hiddenBoxName", settings.hiddenBoxName)
                put("showHiddenVaultInHomeBar", settings.showHiddenVaultInHomeBar)
                put("hiddenBoxRingtoneUri", settings.hiddenBoxRingtoneUri)
                put("hiddenBoxShowNotificationContent", settings.hiddenBoxShowNotificationContent)
                put("delaySendingEnabled", settings.delaySendingEnabled)
                put("delaySendingSeconds", settings.delaySendingSeconds)
                put("autoReplyEnabled", settings.autoReplyEnabled)
                put("autoReplyMessage", settings.autoReplyMessage)
                put("autoReplyScheduleEnabled", settings.autoReplyScheduleEnabled)
                put("autoReplyStartHour", settings.autoReplyStartHour)
                put("autoReplyEndHour", settings.autoReplyEndHour)
                put("autoReplyCooldownMinutes", settings.autoReplyCooldownMinutes)
                put("requestDeliveryReports", settings.requestDeliveryReports)
                put("autoForwardMaxMessagesPerChat", settings.autoForwardMaxMessagesPerChat)
                put("autoForwardMaxDurationMonths", settings.autoForwardMaxDurationMonths)
                put("quickReplies", JSONArray(settings.quickReplies))
            })

            // Categories
            val catArray = JSONArray()
            for (c in categories) {
                catArray.put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("colorArgb", c.colorArgb)
                    put("sortOrder", c.sortOrder)
                    put("parentCategoryId", c.parentCategoryId ?: JSONObject.NULL)
                    put("isHiddenVault", c.isHiddenVault)
                    put("notificationsEnabled", c.notificationsEnabled)
                    put("ringtoneUri", c.ringtoneUri)
                    put("showUnreadBadge", c.showUnreadBadge)
                    put("showNotificationContent", c.showNotificationContent)
                })
            }
            payload.put("categories", catArray)

            // Auto-categorization rules
            val ruleArray = JSONArray()
            for (r in rules) {
                val catName = categories.firstOrNull { it.id == r.categoryId }?.name ?: ""
                ruleArray.put(JSONObject().apply {
                    put("categoryName", catName)
                    put("matchType", r.matchType)
                    put("pattern", r.pattern)
                    put("applyToExisting", r.applyToExisting)
                    put("isEnabled", r.isEnabled)
                })
            }
            payload.put("rules", ruleArray)

            // Excluded senders (HMAC fingerprint only—no raw phone numbers)
            val excludedArray = JSONArray()
            for (e in excluded) {
                excludedArray.put(security.hmacFingerprint(e.normalizedAddress))
            }
            payload.put("excludedSenderFingerprints", excludedArray)

            // Per-sender notification settings (HMAC fingerprint + settings)
            val senderNotifArray = JSONArray()
            for (sn in senderNotifs) {
                senderNotifArray.put(JSONObject().apply {
                    put("addressHmac", security.hmacFingerprint(sn.normalizedAddress))
                    put("notificationsEnabled", sn.notificationsEnabled)
                    put("isMuted", sn.isMuted)
                    put("ringtoneUri", sn.ringtoneUri)
                    put("showContent", sn.showContent)
                })
            }
            payload.put("senderNotifications", senderNotifArray)

            // Conversation flags (pin, archive, mute, hidden vault, category name) via HMAC fingerprint
            val convFlagsArray = JSONArray()
            for (conv in conversations) {
                if (conv.isPinned || conv.isArchived || conv.isMuted || conv.isHiddenInVault || conv.categoryId != null) {
                    val catName = categories.firstOrNull { it.id == conv.categoryId }?.name
                    convFlagsArray.put(JSONObject().apply {
                        put("addressHmac", security.hmacFingerprint(conv.normalizedAddress))
                        put("categoryName", catName ?: JSONObject.NULL)
                        put("isManualCategory", conv.isManualCategory)
                        put("isPinned", conv.isPinned)
                        put("isArchived", conv.isArchived)
                        put("isMuted", conv.isMuted)
                        put("isHiddenInVault", conv.isHiddenInVault)
                    })
                }
            }
            payload.put("conversationFlags", convFlagsArray)

            // Hidden/Favorite message fingerprints (no message body or raw phone numbers!)
            val msgFlagsArray = JSONArray()
            for (conv in conversations) {
                val msgs = db.messageDao().getAllForConversationOnce(conv.id)
                for (m in msgs) {
                    if (m.isHidden || m.isFavorite) {
                        val msgFingerprint = security.hmacFingerprint("${m.normalizedAddress}|${m.dateMillis}|${m.type}")
                        msgFlagsArray.put(JSONObject().apply {
                            put("messageHmac", msgFingerprint)
                            put("isHidden", m.isHidden)
                            put("isFavorite", m.isFavorite)
                        })
                    }
                }
            }
            payload.put("messageFlags", msgFlagsArray)

            val payloadString = payload.toString()
            val integrityHash = security.sha256(payloadString)
            val envelope = JSONObject().apply {
                put("app", "AMARIZE_MESSAGES_CONFIG")
                put("integrityAlgorithm", "SHA-256")
                put("integritySha256", integrityHash)
                put("payload", payloadString)
            }

            context.contentResolver.openOutputStream(outputUri)?.use { os ->
                os.write(envelope.toString(2).toByteArray(StandardCharsets.UTF_8))
            } ?: throw IllegalStateException("Unable to open output stream")
        }
    }

    fun inspectBackupUri(inputUri: Uri): AppConfigBackupPreview {
        return try {
            val raw = context.contentResolver.openInputStream(inputUri)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            } ?: return AppConfigBackupPreview(isValid = false, errorMessage = "Unable to read file")

            val envelope = JSONObject(raw)
            if (envelope.optString("app") != "AMARIZE_MESSAGES_CONFIG") {
                return AppConfigBackupPreview(isValid = false, errorMessage = "Not an AMARIZE config backup file")
            }
            val expectedHash = envelope.optString("integritySha256")
            val payloadString = envelope.optString("payload")
            if (expectedHash.isBlank() || payloadString.isBlank()) {
                return AppConfigBackupPreview(isValid = false, errorMessage = "Malformed backup envelope")
            }
            val actualHash = security.sha256(payloadString)
            if (!expectedHash.equals(actualHash, ignoreCase = true)) {
                return AppConfigBackupPreview(isValid = false, errorMessage = "Integrity verification failed (SHA-256 mismatch)")
            }

            val payload = JSONObject(payloadString)
            AppConfigBackupPreview(
                isValid = true,
                payload = payload,
                categoriesCount = payload.optJSONArray("categories")?.length() ?: 0,
                rulesCount = payload.optJSONArray("rules")?.length() ?: 0,
                senderNotificationsCount = payload.optJSONArray("senderNotifications")?.length() ?: 0,
                flaggedConversationsCount = payload.optJSONArray("conversationFlags")?.length() ?: 0,
                hiddenMessagesCount = payload.optJSONArray("messageFlags")?.length() ?: 0
            )
        } catch (e: Exception) {
            AppConfigBackupPreview(isValid = false, errorMessage = "Invalid config JSON: ${e.message}")
        }
    }

    suspend fun restoreFromPreview(
        preview: AppConfigBackupPreview,
        restoreCategoriesAndRules: Boolean,
        restoreNotifications: Boolean,
        restoreAppearanceAndGeneral: Boolean,
        restoreConversationAndMessageFlags: Boolean
    ): Result<Unit> {
        return runCatching {
            val payload = preview.payload ?: throw IllegalStateException("Missing verified payload")

            if (restoreAppearanceAndGeneral) {
                payload.optJSONObject("settings")?.let { s ->
                    val qrList = mutableListOf<String>()
                    s.optJSONArray("quickReplies")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            qrList.add(arr.getString(i))
                        }
                    }
                    preferences.updateSettings { cur ->
                        cur.copy(
                            themeMode = runCatching { ThemeMode.valueOf(s.optString("themeMode")) }.getOrDefault(cur.themeMode),
                            accentPalette = AppAccentPalette.entries.firstOrNull { it.key == s.optString("accentPalette") } ?: cur.accentPalette,
                            fontScale = FontScalePreset.entries.firstOrNull { it.key == s.optString("fontScale") } ?: cur.fontScale,
                            fontScaleFactor = if (s.has("fontScaleFactor")) {
                                s.optDouble("fontScaleFactor", cur.fontScaleFactor.toDouble()).toFloat().coerceIn(0.85f, 1.45f)
                            } else {
                                (FontScalePreset.entries.firstOrNull { it.key == s.optString("fontScale") }?.scale ?: cur.fontScaleFactor)
                            },
                            language = runCatching { AppLanguage.valueOf(s.optString("language")) }.getOrDefault(cur.language),
                            showContentInLockscreen = s.optBoolean("showContentInLockscreen", cur.showContentInLockscreen),
                            suspiciousLinkProtection = s.optBoolean("suspiciousLinkProtection", cur.suspiciousLinkProtection),
                            spamDetectionEnabled = s.optBoolean("spamDetectionEnabled", cur.spamDetectionEnabled),
                            otpDetectionEnabled = s.optBoolean("otpDetectionEnabled", cur.otpDetectionEnabled),
                            hiddenBoxVisible = s.optBoolean("hiddenBoxVisible", cur.hiddenBoxVisible),
                            hiddenBoxName = s.optString("hiddenBoxName", cur.hiddenBoxName),
                            showHiddenVaultInHomeBar = s.optBoolean("showHiddenVaultInHomeBar", cur.showHiddenVaultInHomeBar),
                            hiddenBoxRingtoneUri = s.optString("hiddenBoxRingtoneUri", cur.hiddenBoxRingtoneUri),
                            hiddenBoxShowNotificationContent = s.optBoolean("hiddenBoxShowNotificationContent", cur.hiddenBoxShowNotificationContent),
                            delaySendingEnabled = s.optBoolean("delaySendingEnabled", cur.delaySendingEnabled),
                            delaySendingSeconds = s.optInt("delaySendingSeconds", cur.delaySendingSeconds),
                            autoReplyEnabled = s.optBoolean("autoReplyEnabled", cur.autoReplyEnabled),
                            autoReplyMessage = s.optString("autoReplyMessage", cur.autoReplyMessage),
                            autoReplyScheduleEnabled = s.optBoolean("autoReplyScheduleEnabled", cur.autoReplyScheduleEnabled),
                            autoReplyStartHour = s.optInt("autoReplyStartHour", cur.autoReplyStartHour),
                            autoReplyEndHour = s.optInt("autoReplyEndHour", cur.autoReplyEndHour),
                            autoReplyCooldownMinutes = s.optInt("autoReplyCooldownMinutes", cur.autoReplyCooldownMinutes),
                            requestDeliveryReports = s.optBoolean("requestDeliveryReports", cur.requestDeliveryReports),
                            autoForwardMaxMessagesPerChat = s.optInt("autoForwardMaxMessagesPerChat", cur.autoForwardMaxMessagesPerChat).coerceIn(50, 500),
                            autoForwardMaxDurationMonths = s.optInt("autoForwardMaxDurationMonths", cur.autoForwardMaxDurationMonths).coerceIn(1, 3),
                            quickReplies = if (qrList.isNotEmpty()) qrList else cur.quickReplies
                        )
                    }
                }
            }

            if (restoreNotifications) {
                payload.optJSONObject("settings")?.let { s ->
                    preferences.updateSettings { cur ->
                        cur.copy(
                            globalNotificationsEnabled = s.optBoolean("globalNotificationsEnabled", cur.globalNotificationsEnabled),
                            globalRingtoneUri = s.optString("globalRingtoneUri", cur.globalRingtoneUri),
                            globalVibrate = s.optBoolean("globalVibrate", cur.globalVibrate),
                            globalShowPreview = s.optBoolean("globalShowPreview", cur.globalShowPreview),
                            globalShowUnreadBadge = s.optBoolean("globalShowUnreadBadge", cur.globalShowUnreadBadge)
                        )
                    }
                }
                // Match per-sender notifications by HMAC fingerprint against known local conversations
                val convs = db.conversationDao().getAllOnce()
                val convByHmac = convs.associateBy { security.hmacFingerprint(it.normalizedAddress) }
                payload.optJSONArray("senderNotifications")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val conv = convByHmac[obj.optString("addressHmac")] ?: continue
                        db.senderNotificationDao().upsert(
                            SenderNotificationEntity(
                                normalizedAddress = conv.normalizedAddress,
                                displayAddress = conv.displayName,
                                notificationsEnabled = obj.optBoolean("notificationsEnabled", true),
                                isMuted = obj.optBoolean("isMuted", false),
                                ringtoneUri = obj.optString("ringtoneUri", ""),
                                showContent = obj.optBoolean("showContent", true)
                            )
                        )
                    }
                }
            }

            if (restoreCategoriesAndRules) {
                val existingByName = db.categoryDao().getAllOnce().associateBy { it.name }.toMutableMap()
                payload.optJSONArray("categories")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name")
                        if (name.isBlank()) continue
                        val existing = existingByName[name]
                        val entity = CategoryEntity(
                            id = existing?.id ?: 0L,
                            name = name,
                            colorArgb = obj.optLong("colorArgb", 0xFF1B6EF3),
                            sortOrder = obj.optInt("sortOrder", i),
                            parentCategoryId = null,
                            isHiddenVault = obj.optBoolean("isHiddenVault", false),
                            notificationsEnabled = obj.optBoolean("notificationsEnabled", true),
                            ringtoneUri = obj.optString("ringtoneUri", ""),
                            showUnreadBadge = obj.optBoolean("showUnreadBadge", true),
                            showNotificationContent = obj.optBoolean("showNotificationContent", true)
                        )
                        val id = db.categoryDao().upsert(entity)
                        existingByName[name] = entity.copy(id = id)
                    }
                }
                payload.optJSONArray("rules")?.let { arr ->
                    val existingRules = db.ruleDao().getAllRulesOnce()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val cat = existingByName[obj.optString("categoryName")] ?: continue
                        val matchType = obj.optString("matchType")
                        val pattern = obj.optString("pattern")
                        val alreadyExists = existingRules.any {
                            it.categoryId == cat.id && it.matchType == matchType && it.pattern == pattern
                        }
                        if (!alreadyExists && pattern.isNotBlank()) {
                            db.ruleDao().upsertRule(
                                CategoryRuleEntity(
                                    categoryId = cat.id,
                                    matchType = matchType,
                                    pattern = pattern,
                                    applyToExisting = obj.optBoolean("applyToExisting", false),
                                    isEnabled = obj.optBoolean("isEnabled", true)
                                )
                            )
                        }
                    }
                }
                // Restore excluded senders matched via HMAC
                val convs = db.conversationDao().getAllOnce()
                val convByHmac = convs.associateBy { security.hmacFingerprint(it.normalizedAddress) }
                payload.optJSONArray("excludedSenderFingerprints")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val conv = convByHmac[arr.getString(i)] ?: continue
                        db.ruleDao().upsertExcludedSender(
                            ExcludedSenderEntity(conv.normalizedAddress, conv.displayName)
                        )
                    }
                }
            }

            if (restoreConversationAndMessageFlags) {
                val catsByName = db.categoryDao().getAllOnce().associateBy { it.name }
                val convs = db.conversationDao().getAllOnce()
                val convByHmac = convs.associateBy { security.hmacFingerprint(it.normalizedAddress) }
                payload.optJSONArray("conversationFlags")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val conv = convByHmac[obj.optString("addressHmac")] ?: continue
                        val catName = obj.optString("categoryName", "")
                        val cat = if (catName.isNotBlank() && catName != "null") catsByName[catName] else null
                        db.conversationDao().upsert(
                            conv.copy(
                                categoryId = cat?.id ?: conv.categoryId,
                                isManualCategory = obj.optBoolean("isManualCategory", conv.isManualCategory),
                                isPinned = obj.optBoolean("isPinned", conv.isPinned),
                                isArchived = obj.optBoolean("isArchived", conv.isArchived),
                                isMuted = obj.optBoolean("isMuted", conv.isMuted),
                                isHiddenInVault = obj.optBoolean("isHiddenInVault", conv.isHiddenInVault)
                            )
                        )
                    }
                }
                // Match message hidden/favorite flags by HMAC fingerprint
                val msgFlagsMap = mutableMapOf<String, Pair<Boolean, Boolean>>()
                payload.optJSONArray("messageFlags")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        msgFlagsMap[obj.optString("messageHmac")] =
                            obj.optBoolean("isHidden", false) to obj.optBoolean("isFavorite", false)
                    }
                }
                if (msgFlagsMap.isNotEmpty()) {
                    for (conv in convs) {
                        val msgs = db.messageDao().getAllForConversationOnce(conv.id)
                        for (m in msgs) {
                            val fp = security.hmacFingerprint("${m.normalizedAddress}|${m.dateMillis}|${m.type}")
                            val flags = msgFlagsMap[fp] ?: continue
                            db.messageDao().upsert(m.copy(isHidden = flags.first, isFavorite = flags.second))
                        }
                    }
                }
            }
        }
    }
}
