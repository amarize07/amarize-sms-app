package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations WHERE isBlocked = 0 AND isTrashed = 0 ORDER BY isPinned DESC, sortDateMillis DESC")
    fun observeAllNonBlocked(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isBlocked = 1 AND isTrashed = 0 ORDER BY sortDateMillis DESC")
    fun observeBlocked(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isTrashed = 1 ORDER BY trashedAtMillis DESC, sortDateMillis DESC")
    fun observeTrashed(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isTrashed = 1")
    suspend fun getTrashedOnce(): List<ConversationEntity>

    @Query("SELECT COUNT(*) FROM conversations WHERE isTrashed = 0")
    fun observeCountNonTrashed(): Flow<Int>

    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, sortDateMillis DESC")
    suspend fun getAllOnce(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE threadKey = :threadKey LIMIT 1")
    suspend fun getByThreadKey(threadKey: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE threadId = :threadId LIMIT 1")
    suspend fun getByThreadId(threadId: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET categoryId = :newCategoryId, isManualCategory = :isManual, isHiddenInVault = :inVault WHERE id = :conversationId")
    suspend fun updateCategory(
        conversationId: Long,
        newCategoryId: Long?,
        isManual: Boolean,
        inVault: Boolean
    )

    @Query("UPDATE conversations SET categoryId = :fallbackCategoryId, isManualCategory = 0, isHiddenInVault = 0 WHERE categoryId = :deletedCategoryId")
    suspend fun reassignDeletedCategory(deletedCategoryId: Long, fallbackCategoryId: Long?)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE conversations SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE conversations SET isMuted = :muted WHERE id = :id")
    suspend fun setMuted(id: Long, muted: Boolean)

    @Query("UPDATE conversations SET isBlocked = :blocked WHERE normalizedAddress = :normalizedAddress")
    suspend fun setBlockedByAddress(normalizedAddress: String, blocked: Boolean)

    @Query("UPDATE conversations SET isTrashed = :trashed, trashedAtMillis = :trashedAtMillis WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean, trashedAtMillis: Long?)

    @Query("UPDATE conversations SET isTrashed = 0, trashedAtMillis = NULL WHERE isTrashed = 1")
    suspend fun restoreAllTrashed()

    @Query("UPDATE conversations SET categoryId = NULL, isManualCategory = 0, isHiddenInVault = 0 WHERE isHiddenInVault = 1")
    suspend fun unhideAllFromVault()

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :id AND unreadCount > 0")
    suspend fun markConversationRead(id: Long)

    @Query("UPDATE conversations SET draftText = :draftText, draftUpdatedAtMillis = :draftUpdatedAtMillis, sortDateMillis = MAX(lastMessageDate, COALESCE(:draftUpdatedAtMillis, 0)) WHERE id = :id")
    suspend fun updateDraft(id: Long, draftText: String, draftUpdatedAtMillis: Long?)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM conversations WHERE isTrashed = 1 AND id NOT IN (SELECT DISTINCT conversationId FROM messages)")
    suspend fun deleteEmptyTrashedConversations()

    @Query(
        """
        DELETE FROM conversations
        WHERE id NOT IN (SELECT DISTINCT conversationId FROM messages)
          AND (draftText = '' OR draftText IS NULL)
          AND id NOT IN (SELECT DISTINCT conversationId FROM scheduled_messages WHERE status = 'PENDING')
        """
    )
    suspend fun deleteOrphanedEmptyConversations()

    @Query(
        """
        DELETE FROM conversations
        WHERE id = :id
          AND id NOT IN (SELECT DISTINCT conversationId FROM messages WHERE conversationId = :id)
          AND (draftText = '' OR draftText IS NULL)
          AND id NOT IN (SELECT DISTINCT conversationId FROM scheduled_messages WHERE conversationId = :id AND status = 'PENDING')
        """
    )
    suspend fun deleteIfTrulyEmpty(id: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND isHidden = 0 AND isTrashed = 0 ORDER BY dateMillis ASC, id ASC")
    fun observeVisibleMessagesForConversation(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY dateMillis ASC, id ASC")
    suspend fun getAllForConversationOnce(conversationId: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND isTrashed = 0 ORDER BY dateMillis ASC, id ASC")
    suspend fun getNonTrashedForConversationOnce(conversationId: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE isHidden = 1 AND isTrashed = 0 ORDER BY dateMillis DESC")
    fun observeHiddenMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE isFavorite = 1 AND isTrashed = 0 ORDER BY dateMillis DESC")
    fun observeFavoriteMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE isTrashed = 0 ORDER BY dateMillis DESC")
    fun observeAllMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE isTrashed = 1 ORDER BY trashedAtMillis DESC, dateMillis DESC")
    fun observeTrashedMessages(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE isTrashed = 1 ORDER BY trashedAtMillis DESC, dateMillis DESC")
    suspend fun getTrashedMessagesOnce(): List<MessageEntity>

    @Query(
        """
        SELECT m.* FROM messages m
        INNER JOIN conversations c ON m.conversationId = c.id
        WHERE c.isBlocked = 1 AND m.isTrashed = 0
        ORDER BY m.dateMillis DESC
        """
    )
    fun observeBlockedMessages(): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE isTrashed = 0")
    fun observeCountNonTrashed(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE isTrashed = 1")
    fun observeCountTrashed(): Flow<Int>

    @Query("SELECT dateMillis FROM messages WHERE isTrashed = 0")
    suspend fun getAllNonTrashedDates(): List<Long>

    @Query("SELECT * FROM messages WHERE isTrashed = 0 AND dateMillis >= :startMillis AND dateMillis < :endMillis")
    suspend fun getNonTrashedInDateRange(startMillis: Long, endMillis: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE isTrashed = 0 ORDER BY dateMillis DESC, id DESC LIMIT -1 OFFSET :keepCount")
    suspend fun getNonTrashedOlderThanCount(keepCount: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE providerId = :providerId AND isMms = :isMms LIMIT 1")
    suspend fun getByProviderKey(providerId: Long, isMms: Boolean): MessageEntity?

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE needsThreadResolution = 1")
    suspend fun getNeedsThreadResolution(): List<MessageEntity>

    @Query("SELECT providerId FROM messages WHERE isMms = :isMms AND providerId BETWEEN :minId AND :maxId")
    suspend fun getProviderIdsInRange(isMms: Boolean, minId: Long, maxId: Long): List<Long>

    @Query("SELECT * FROM messages WHERE isMms = :isMms AND dateMillis BETWEEN :minDate AND :maxDate")
    suspend fun getMessagesInDateWindow(isMms: Boolean, minDate: Long, maxDate: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(messages: List<MessageEntity>)

    @Update
    suspend fun update(message: MessageEntity)

    @Query("UPDATE messages SET type = :type, errorCode = :errorCode WHERE providerId = :providerId AND isMms = :isMms")
    suspend fun updateTypeByProviderId(providerId: Long, isMms: Boolean, type: Int, errorCode: Int)

    @Query("UPDATE messages SET status = :status, errorCode = :errorCode WHERE providerId = :providerId AND isMms = :isMms")
    suspend fun updateDeliveryStatusByProviderId(providerId: Long, isMms: Boolean, status: Int, errorCode: Int)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE conversationId = :conversationId AND isRead = 0 AND isTrashed = 0 LIMIT 1)")
    suspend fun hasUnreadInConversation(conversationId: Long): Boolean

    @Query("UPDATE messages SET isRead = 1 WHERE conversationId = :conversationId AND isRead = 0 AND isTrashed = 0")
    suspend fun markConversationMessagesRead(conversationId: Long)

    @Query("UPDATE messages SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE messages SET isHidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean)

    @Query("UPDATE messages SET isHidden = 0 WHERE isHidden = 1")
    suspend fun unhideAllMessages()

    @Query("UPDATE messages SET isTrashed = :trashed, trashedAtMillis = :trashedAtMillis WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean, trashedAtMillis: Long?)

    @Query("UPDATE messages SET isTrashed = :trashed, trashedAtMillis = :trashedAtMillis WHERE conversationId = :conversationId AND isTrashed != :trashed")
    suspend fun setTrashedForConversation(conversationId: Long, trashed: Boolean, trashedAtMillis: Long?)

    @Query("UPDATE messages SET isTrashed = 0, trashedAtMillis = NULL WHERE isTrashed = 1")
    suspend fun restoreAllTrashed()

    @Query("UPDATE messages SET reminderAtMillis = :reminderAtMillis WHERE id = :id")
    suspend fun setReminder(id: Long, reminderAtMillis: Long?)

    @Query("DELETE FROM messages WHERE providerId = :providerId AND isMms = :isMms")
    suspend fun deleteByProviderKey(providerId: Long, isMms: Boolean)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE isHiddenVault = 1 LIMIT 1")
    suspend fun getHiddenVaultCategory(): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity): Long

    @Update
    suspend fun updateAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :id AND isHiddenVault = 0")
    suspend fun deleteNonVaultById(id: Long)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM category_rules ORDER BY id ASC")
    fun observeRules(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules WHERE isEnabled = 1 ORDER BY id ASC")
    suspend fun getEnabledRulesOnce(): List<CategoryRuleEntity>

    @Query("SELECT * FROM category_rules ORDER BY id ASC")
    suspend fun getAllRulesOnce(): List<CategoryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: CategoryRuleEntity): Long

    @Query("DELETE FROM category_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("DELETE FROM category_rules WHERE categoryId = :categoryId")
    suspend fun deleteRulesForCategory(categoryId: Long)

    @Query("SELECT * FROM excluded_senders ORDER BY displayAddress ASC")
    fun observeExcludedSenders(): Flow<List<ExcludedSenderEntity>>

    @Query("SELECT * FROM excluded_senders")
    suspend fun getExcludedSendersOnce(): List<ExcludedSenderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedSender(sender: ExcludedSenderEntity)

    @Query("DELETE FROM excluded_senders WHERE normalizedAddress = :normalizedAddress")
    suspend fun deleteExcludedSender(normalizedAddress: String)
}

@Dao
interface SenderNotificationDao {
    @Query("SELECT * FROM sender_notifications ORDER BY displayAddress ASC")
    fun observeAll(): Flow<List<SenderNotificationEntity>>

    @Query("SELECT * FROM sender_notifications ORDER BY displayAddress ASC")
    suspend fun getAllOnce(): List<SenderNotificationEntity>

    @Query("SELECT * FROM sender_notifications WHERE normalizedAddress = :normalizedAddress LIMIT 1")
    suspend fun getByAddress(normalizedAddress: String): SenderNotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SenderNotificationEntity)

    @Query("DELETE FROM sender_notifications WHERE normalizedAddress = :normalizedAddress")
    suspend fun delete(normalizedAddress: String)
}

@Dao
interface BlockedSenderDao {
    @Query("SELECT * FROM blocked_senders ORDER BY blockedAtMillis DESC")
    fun observeAll(): Flow<List<BlockedSenderEntity>>

    @Query("SELECT * FROM blocked_senders")
    suspend fun getAllOnce(): List<BlockedSenderEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_senders WHERE normalizedAddress = :normalizedAddress)")
    suspend fun isBlocked(normalizedAddress: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(entity: BlockedSenderEntity)

    @Query("DELETE FROM blocked_senders WHERE normalizedAddress = :normalizedAddress")
    suspend fun unblock(normalizedAddress: String)
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT * FROM sync_metadata WHERE id = 1")
    fun observeMetadata(): Flow<SyncMetadataEntity?>

    @Query("SELECT * FROM sync_metadata WHERE id = 1")
    suspend fun getMetadata(): SyncMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: SyncMetadataEntity)
}

@Dao
interface AutoReplyLogDao {
    @Query("SELECT * FROM auto_reply_log WHERE normalizedAddress = :normalizedAddress LIMIT 1")
    suspend fun getLastReply(normalizedAddress: String): AutoReplyLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordReply(entity: AutoReplyLogEntity)
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM scheduled_messages WHERE conversationId = :conversationId AND status = 'PENDING' ORDER BY scheduledAtMillis ASC")
    fun observePendingForConversation(conversationId: Long): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE status = 'PENDING' ORDER BY scheduledAtMillis ASC")
    suspend fun getAllPendingOnce(): List<ScheduledMessageEntity>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScheduledMessageEntity): Long

    @Query("UPDATE scheduled_messages SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String? = null)

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AutoForwardDao {
    @Query("SELECT * FROM auto_forward_rules WHERE isActive = 1 ORDER BY createdAtMillis DESC")
    fun observeActiveRules(): Flow<List<AutoForwardRuleEntity>>

    @Query("SELECT * FROM auto_forward_rules ORDER BY createdAtMillis DESC")
    fun observeAllHistory(): Flow<List<AutoForwardRuleEntity>>

    @Query("SELECT * FROM auto_forward_rules WHERE sourceConversationId = :conversationId AND isActive = 1 ORDER BY createdAtMillis DESC LIMIT 1")
    fun observeActiveForConversation(conversationId: Long): Flow<AutoForwardRuleEntity?>

    @Query("SELECT * FROM auto_forward_rules WHERE isActive = 1")
    suspend fun getActiveOnce(): List<AutoForwardRuleEntity>

    @Query("SELECT * FROM auto_forward_rules WHERE isActive = 1 AND (sourceConversationId = :conversationId OR sourceNormalizedAddress = :normalizedAddress)")
    suspend fun getActiveMatching(conversationId: Long, normalizedAddress: String): List<AutoForwardRuleEntity>

    @Query("SELECT * FROM auto_forward_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AutoForwardRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AutoForwardRuleEntity): Long

    @Query("UPDATE auto_forward_rules SET isActive = 0, stoppedAtMillis = :stoppedAtMillis, stopReason = :reason WHERE id = :id AND isActive = 1")
    suspend fun stopRule(id: Long, stoppedAtMillis: Long, reason: String)

    @Query("UPDATE auto_forward_rules SET isActive = 0, stoppedAtMillis = :stoppedAtMillis, stopReason = :reason WHERE sourceConversationId = :conversationId AND isActive = 1")
    suspend fun stopActiveForConversation(conversationId: Long, stoppedAtMillis: Long, reason: String)

    @Query("UPDATE auto_forward_rules SET isActive = 0, stoppedAtMillis = :stoppedAtMillis, stopReason = :reason WHERE isActive = 1")
    suspend fun stopAllActive(stoppedAtMillis: Long, reason: String)

    @Query("UPDATE auto_forward_rules SET forwardedCount = forwardedCount + 1 WHERE id = :id")
    suspend fun incrementForwardedCount(id: Long)

    @Query("DELETE FROM auto_forward_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

