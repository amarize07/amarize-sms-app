package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "conversations",
    indices = [
        Index(value = ["threadId"], unique = false),
        Index(value = ["categoryId"], unique = false),
        Index(value = ["lastMessageDate"], unique = false),
        Index(value = ["isPinned", "sortDateMillis"], unique = false),
        Index(value = ["isTrashed"], unique = false)
    ]
)
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadKey: String, // e.g. "t:123" or "orphan:456:0"
    val threadId: Long? = null,
    val address: String,
    val normalizedAddress: String,
    val displayName: String,
    val snippet: String,
    val lastMessageDate: Long,
    val unreadCount: Int = 0,
    val lastMessageType: Int = 1,
    val lastMessageStatus: Int = -1,
    val lastSubscriptionId: Int = -1,
    val categoryId: Long? = null, // Single-category rule: never appears in > 1 category
    val isManualCategory: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isMuted: Boolean = false,
    val isHiddenInVault: Boolean = false,
    val isBlocked: Boolean = false,
    val latestOtp: String? = null,
    val draftText: String = "",
    val draftUpdatedAtMillis: Long? = null,
    val sortDateMillis: Long = lastMessageDate,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long? = null
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["providerId", "isMms"], unique = true),
        Index(value = ["threadId"], unique = false),
        Index(value = ["conversationId"], unique = false),
        Index(value = ["dateMillis"], unique = false),
        Index(value = ["isTrashed"], unique = false)
    ]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val providerId: Long,
    val isMms: Boolean = false,
    val threadId: Long? = null,
    val conversationId: Long = 0,
    val needsThreadResolution: Boolean = false,
    val address: String,
    val normalizedAddress: String,
    val body: String,
    val dateMillis: Long,
    val dateSentMillis: Long = 0L,
    val type: Int,      // Telephony.Sms.TYPE: 1=INBOX, 2=SENT, 3=DRAFT, 4=OUTBOX, 5=FAILED, 6=QUEUED
    val status: Int,    // Telephony.Sms.STATUS: -1=NONE, 0=COMPLETE, 64=PENDING, 128=FAILED
    val errorCode: Int = 0,
    val isRead: Boolean = false,
    val subscriptionId: Int = -1,
    val hasAttachments: Boolean = false,
    val attachmentUri: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentSummary: String? = null, // e.g., "1|image/jpeg|45210"
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val reminderAtMillis: Long? = null,
    val otpCode: String? = null,
    val hasLinks: Boolean = false,
    val hasSuspiciousLink: Boolean = false,
    val isPossibleSpam: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long? = null
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Long,
    val sortOrder: Int = 0,
    val parentCategoryId: Long? = null,
    val isHiddenVault: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val ringtoneUri: String = "",
    val showUnreadBadge: Boolean = true,
    val showNotificationContent: Boolean = true
)

enum class RuleMatchType {
    SENDER_NUMBER,
    SENDER_ID,
    MESSAGE_TEXT
}

@Entity(
    tableName = "category_rules",
    indices = [Index(value = ["categoryId"])]
)
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val matchType: String = RuleMatchType.SENDER_NUMBER.name,
    val pattern: String,
    val applyToExisting: Boolean = false,
    val isEnabled: Boolean = true
)

@Entity(tableName = "excluded_senders")
data class ExcludedSenderEntity(
    @PrimaryKey val normalizedAddress: String,
    val displayAddress: String
)

@Entity(tableName = "sender_notifications")
data class SenderNotificationEntity(
    @PrimaryKey val normalizedAddress: String,
    val displayAddress: String,
    val notificationsEnabled: Boolean = true,
    val isMuted: Boolean = false,
    val ringtoneUri: String = "",
    val showContent: Boolean = true
)

@Entity(tableName = "blocked_senders")
data class BlockedSenderEntity(
    @PrimaryKey val normalizedAddress: String,
    val displayAddress: String,
    val reason: String = "",
    val blockedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val id: Int = 1,
    val lastSeenSmsId: Long = 0L,
    val lastSeenMmsId: Long = 0L,
    val initialSyncCompleted: Boolean = false,
    val lastSyncTimestamp: Long = 0L,
    val lastSyncError: String? = null,
    val lastSyncErrorTimestamp: Long? = null
)

@Entity(tableName = "auto_reply_log")
data class AutoReplyLogEntity(
    @PrimaryKey val normalizedAddress: String,
    val lastRepliedAtMillis: Long
)

object ScheduledMessageStatus {
    const val PENDING = "PENDING"
    const val SENT = "SENT"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

@Entity(
    tableName = "scheduled_messages",
    indices = [
        Index(value = ["conversationId"], unique = false),
        Index(value = ["status"], unique = false),
        Index(value = ["scheduledAtMillis"], unique = false)
    ]
)
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val threadId: Long? = null,
    val address: String,
    val displayName: String,
    val body: String,
    val attachmentUri: String? = null,
    val subscriptionId: Int = -1,
    val scheduledAtMillis: Long,
    val status: String = ScheduledMessageStatus.PENDING,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

object AutoForwardStopReason {
    const val USER_STOPPED = "USER_STOPPED"
    const val EXPIRED = "EXPIRED"
    const val LIMIT_REACHED = "LIMIT_REACHED"
    const val ALL_STOPPED = "ALL_STOPPED"
}

@Entity(
    tableName = "auto_forward_rules",
    indices = [
        Index(value = ["sourceConversationId"], unique = false),
        Index(value = ["sourceNormalizedAddress"], unique = false),
        Index(value = ["isActive"], unique = false)
    ]
)
data class AutoForwardRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceConversationId: Long,
    val sourceAddress: String,
    val sourceNormalizedAddress: String,
    val sourceDisplayName: String,
    val targetAddress: String,
    val targetNormalizedAddress: String,
    val targetDisplayName: String = "",
    val startAtMillis: Long,
    val endAtMillis: Long,
    val maxMessagesLimit: Int = 50,
    val forwardedCount: Int = 0,
    val isActive: Boolean = true,
    val stoppedAtMillis: Long? = null,
    val stopReason: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

