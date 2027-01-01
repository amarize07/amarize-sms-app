package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.core.preferences.AppPreferencesRepository
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.AutoForwardRuleEntity
import com.example.data.local.db.AutoForwardStopReason
import com.example.data.local.db.BlockedSenderEntity
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.ExcludedSenderEntity
import com.example.data.local.db.MessageEntity
import com.example.data.local.db.ScheduledMessageEntity
import com.example.data.local.db.ScheduledMessageStatus
import com.example.data.local.db.SenderNotificationEntity
import com.example.telephony.AutoForwardManager
import com.example.telephony.CategoryRuleEngine
import com.example.telephony.DeliveryStatus
import com.example.telephony.MmsSender
import com.example.telephony.ProviderReadResult
import com.example.telephony.SmsBoxType
import com.example.telephony.SmsProviderManager
import com.example.telephony.SmsSender
import com.example.telephony.SyncCoordinator
import com.example.telephony.SyncPriority
import com.example.telephony.worker.MessageReminderWorker
import com.example.telephony.worker.ScheduledMessageWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Unified repository facade connecting ViewModels to Room Flows, Telephony operations,
 * Categories/Rules, Notifications, Reminders, Scheduled Messages, Auto-Forward, and Blocking.
 */
class MessagingRepository(
    private val context: Context,
    private val db: AmarizeDatabase,
    private val provider: SmsProviderManager,
    private val syncCoordinator: SyncCoordinator,
    private val smsSender: SmsSender,
    private val mmsSender: MmsSender,
    private val preferences: AppPreferencesRepository,
    private val autoForwardManager: AutoForwardManager
) {
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().observeAllNonBlocked()
    val categories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val rules: Flow<List<CategoryRuleEntity>> = db.ruleDao().observeRules()
    val excludedSenders: Flow<List<ExcludedSenderEntity>> = db.ruleDao().observeExcludedSenders()
    val senderNotifications: Flow<List<SenderNotificationEntity>> = db.senderNotificationDao().observeAll()
    val blockedSenders: Flow<List<BlockedSenderEntity>> = db.blockedSenderDao().observeAll()
    val blockedConversations: Flow<List<ConversationEntity>> = db.conversationDao().observeBlocked()
    val blockedMessages: Flow<List<MessageEntity>> = db.messageDao().observeBlockedMessages()
    val hiddenMessages: Flow<List<MessageEntity>> = db.messageDao().observeHiddenMessages()
    val favoriteMessages: Flow<List<MessageEntity>> = db.messageDao().observeFavoriteMessages()
    val allMessages: Flow<List<MessageEntity>> = db.messageDao().observeAllMessages()
    val trashedMessages: Flow<List<MessageEntity>> = db.messageDao().observeTrashedMessages()
    val trashedConversations: Flow<List<ConversationEntity>> = db.conversationDao().observeTrashed()
    val totalMessagesCount: Flow<Int> = db.messageDao().observeCountNonTrashed()
    val totalConversationsCount: Flow<Int> = db.conversationDao().observeCountNonTrashed()
    val trashedMessagesCount: Flow<Int> = db.messageDao().observeCountTrashed()
    val activeAutoForwardRules: Flow<List<AutoForwardRuleEntity>> = db.autoForwardDao().observeActiveRules()
    val autoForwardHistory: Flow<List<AutoForwardRuleEntity>> = db.autoForwardDao().observeAllHistory()
    val syncMetadata = db.syncMetadataDao().observeMetadata()
    val isSyncing = syncCoordinator.isSyncing

    fun observeConversation(id: Long): Flow<ConversationEntity?> = db.conversationDao().observeById(id)

    suspend fun getConversationById(id: Long): ConversationEntity? = withContext(Dispatchers.IO) {
        db.conversationDao().getById(id)
    }

    fun observeVisibleMessages(conversationId: Long): Flow<List<MessageEntity>> =
        db.messageDao().observeVisibleMessagesForConversation(conversationId)

    suspend fun sendSms(address: String, body: String, subscriptionId: Int = -1, threadId: Long? = null) =
        smsSender.sendSms(address, body, subscriptionId, threadId)

    suspend fun sendMms(address: String, body: String, attachmentUri: Uri?, subscriptionId: Int = -1) =
        mmsSender.sendMms(address, body, attachmentUri, subscriptionId)

    suspend fun openOrCreateConversationForAddress(
        address: String,
        prefillBody: String = ""
    ): Long? = withContext(Dispatchers.IO) {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return@withContext null

        val convDao = db.conversationDao()
        val norm = SmartMessageAnalyzer.normalizeAddress(trimmed)
        val existingByMatch = convDao.getAllOnce().firstOrNull { conv ->
            SmartMessageAnalyzer.matchesAddress(conv.address, trimmed)
        }
        val threadId = existingByMatch?.threadId ?: provider.findExistingThreadIdForAddress(trimmed)
        val existing = existingByMatch
            ?: threadId?.let { convDao.getByThreadId(it) }

        if (existing != null) {
            if (prefillBody.isNotBlank() && existing.draftText.isBlank()) {
                saveDraft(existing.id, prefillBody)
            }
            return@withContext existing.id
        }

        val resolvedThreadId = threadId ?: provider.resolveOrFallbackThreadId(trimmed)
        val threadKey = if (resolvedThreadId != null && resolvedThreadId > 0L) {
            "t:$resolvedThreadId"
        } else {
            "a:$norm"
        }
        convDao.getByThreadKey(threadKey)?.let { found ->
            if (prefillBody.isNotBlank() && found.draftText.isBlank()) {
                saveDraft(found.id, prefillBody)
            }
            return@withContext found.id
        }

        val displayName = provider.lookupContactName(trimmed) ?: trimmed
        val now = System.currentTimeMillis()
        val cleanDraft = prefillBody.trimEnd()
        val created = ConversationEntity(
            threadKey = threadKey,
            threadId = resolvedThreadId,
            address = trimmed,
            normalizedAddress = norm,
            displayName = displayName,
            snippet = "",
            lastMessageDate = now,
            unreadCount = 0,
            lastMessageType = SmsBoxType.INBOX,
            lastMessageStatus = DeliveryStatus.NONE,
            draftText = cleanDraft,
            draftUpdatedAtMillis = if (cleanDraft.isNotBlank()) now else null
        )
        return@withContext convDao.upsert(created)
    }

    suspend fun sendToRecipients(
        addresses: List<String>,
        body: String,
        attachmentUri: Uri?,
        subscriptionId: Int = -1
    ): BatchSendResult = withContext(Dispatchers.IO) {
        val uniqueTargets = addresses
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { SmartMessageAnalyzer.normalizeAddress(it) }

        var successCount = 0
        var failureCount = 0
        var firstConversationId: Long? = null

        for (target in uniqueTargets) {
            val res = if (attachmentUri != null) {
                sendMms(target, body, attachmentUri, subscriptionId)
            } else {
                sendSms(target, body, subscriptionId)
            }
            if (res is ProviderReadResult.Success) {
                successCount++
                if (firstConversationId == null) {
                    firstConversationId = db.messageDao()
                        .getByProviderKey(res.data.providerId, isMms = attachmentUri != null)
                        ?.conversationId
                }
            } else {
                failureCount++
            }
        }

        BatchSendResult(
            totalCount = uniqueTargets.size,
            successCount = successCount,
            failureCount = failureCount,
            firstConversationId = firstConversationId
        )
    }

    data class BatchSendResult(
        val totalCount: Int,
        val successCount: Int,
        val failureCount: Int,
        val firstConversationId: Long?
    )

    suspend fun markConversationRead(conversationId: Long) = withContext(Dispatchers.IO) {
        val conv = db.conversationDao().getById(conversationId) ?: return@withContext
        val hasUnread = conv.unreadCount > 0 || db.messageDao().hasUnreadInConversation(conversationId)
        if (!hasUnread) return@withContext
        conv.threadId?.let { provider.markThreadReadInProvider(it) }
        db.messageDao().markConversationMessagesRead(conversationId)
        db.conversationDao().markConversationRead(conversationId)
    }

    suspend fun setConversationPinned(id: Long, pinned: Boolean) = db.conversationDao().setPinned(id, pinned)
    suspend fun setConversationArchived(id: Long, archived: Boolean) = db.conversationDao().setArchived(id, archived)
    suspend fun setConversationMuted(id: Long, muted: Boolean) = db.conversationDao().setMuted(id, muted)

    /**
     * Moves a conversation manually to a single category (or null for Main/All).
     * Enforces Single-Category Rule and marks isManualCategory=true so auto-rules won't override.
     */
    suspend fun moveConversationToCategory(conversationId: Long, categoryId: Long?) {
        val cat = categoryId?.let { db.categoryDao().getById(it) }
        db.conversationDao().updateCategory(
            conversationId = conversationId,
            newCategoryId = cat?.id,
            isManual = categoryId != null,
            inVault = cat?.isHiddenVault == true
        )
    }

    suspend fun moveConversationToHiddenVault(conversationId: Long, hide: Boolean) {
        if (hide) {
            val existingVault = db.categoryDao().getHiddenVaultCategory()
            val vaultId = existingVault?.id ?: db.categoryDao().upsert(
                CategoryEntity(
                    name = "Hidden Box",
                    colorArgb = 0xFF5C4B99,
                    sortOrder = 999,
                    isHiddenVault = true,
                    showNotificationContent = false
                )
            )
            db.conversationDao().updateCategory(
                conversationId = conversationId,
                newCategoryId = vaultId,
                isManual = true,
                inVault = true
            )
        } else {
            db.conversationDao().updateCategory(
                conversationId = conversationId,
                newCategoryId = null,
                isManual = false,
                inVault = false
            )
        }
    }

    /**
     * Restores all hidden vault conversations and individually hidden messages back to normal visibility.
     * Used when the user disables Hidden Box in Settings.
     */
    suspend fun unhideAllHiddenContent(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val allConvs = db.conversationDao().getAllOnce()
        val hiddenConvs = allConvs.filter { it.isHiddenInVault }
        val hiddenMsgsCount = allConvs.sumOf { conv ->
            db.messageDao().getAllForConversationOnce(conv.id).count { it.isHidden }
        }
        db.conversationDao().unhideAllFromVault()
        db.messageDao().unhideAllMessages()
        hiddenConvs.forEach { syncCoordinator.refreshConversationAggregate(it.id) }
        hiddenConvs.size to hiddenMsgsCount
    }

    suspend fun saveCategory(category: CategoryEntity): Long = db.categoryDao().upsert(category)

    suspend fun reorderCategories(ordered: List<CategoryEntity>) {
        val updated = ordered.mapIndexed { idx, cat ->
            cat.copy(sortOrder = if (cat.isHiddenVault) 999 else idx)
        }
        db.categoryDao().updateAll(updated)
    }

    /**
     * Safe Category Deletion:
     * - NEVER deletes any messages or conversations!
     * - Conversations return to parentCategoryId (or Main/All = null).
     */
    suspend fun deleteCategorySafely(categoryId: Long) {
        val target = db.categoryDao().getById(categoryId) ?: return
        if (target.isHiddenVault) return
        db.conversationDao().reassignDeletedCategory(
            deletedCategoryId = categoryId,
            fallbackCategoryId = target.parentCategoryId
        )
        db.ruleDao().deleteRulesForCategory(categoryId)
        db.categoryDao().deleteNonVaultById(categoryId)
    }

    suspend fun saveCategoryRule(rule: CategoryRuleEntity) {
        db.ruleDao().upsertRule(rule)
        if (rule.applyToExisting && rule.isEnabled) {
            applyRulesToExistingConversations()
        }
    }

    suspend fun deleteCategoryRule(ruleId: Long) = db.ruleDao().deleteRule(ruleId)

    suspend fun applyRulesToExistingConversations() = withContext(Dispatchers.IO) {
        val categoriesById = db.categoryDao().getAllOnce().associateBy { it.id }
        val rules = db.ruleDao().getEnabledRulesOnce()
        val excluded = db.ruleDao().getExcludedSendersOnce()
        val convs = db.conversationDao().getAllOnce()
        for (conv in convs) {
            if (!CategoryRuleEngine.shouldApplyAutoRuleToConversation(conv)) continue
            val matched = CategoryRuleEngine.matchCategoryForMessage(
                address = conv.address,
                body = conv.snippet,
                rules = rules,
                excludedSenders = excluded,
                categoriesById = categoriesById,
                displayName = conv.displayName
            )
            if (matched != null && conv.categoryId != matched.id) {
                db.conversationDao().updateCategory(
                    conversationId = conv.id,
                    newCategoryId = matched.id,
                    isManual = false,
                    inVault = matched.isHiddenVault
                )
            }
        }
    }

    suspend fun addExcludedSender(address: String) {
        val norm = SmartMessageAnalyzer.normalizeAddress(address)
        db.ruleDao().upsertExcludedSender(ExcludedSenderEntity(norm, address))
    }

    suspend fun removeExcludedSender(normalizedAddress: String) =
        db.ruleDao().deleteExcludedSender(normalizedAddress)

    suspend fun saveSenderNotification(entity: SenderNotificationEntity) =
        db.senderNotificationDao().upsert(entity)

    suspend fun deleteSenderNotification(normalizedAddress: String) =
        db.senderNotificationDao().delete(normalizedAddress)

    suspend fun blockSender(address: String, reason: String = "User blocked") {
        val norm = SmartMessageAnalyzer.normalizeAddress(address)
        db.blockedSenderDao().block(BlockedSenderEntity(norm, address, reason))
        db.conversationDao().setBlockedByAddress(norm, true)
    }

    suspend fun unblockSender(normalizedAddress: String) {
        db.blockedSenderDao().unblock(normalizedAddress)
        db.conversationDao().setBlockedByAddress(normalizedAddress, false)
    }

    suspend fun setMessageFavorite(messageId: Long, favorite: Boolean) =
        db.messageDao().setFavorite(messageId, favorite)

    /**
     * Hides/Unhides specific messages in Room ONLY—never deletes from Android Telephony Provider!
     */
    suspend fun setMessageHidden(messageId: Long, hidden: Boolean) =
        db.messageDao().setHidden(messageId, hidden)

    suspend fun scheduleMessageReminder(
        messageId: Long,
        conversationId: Long,
        senderName: String,
        body: String,
        delayMinutes: Long
    ) {
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        db.messageDao().setReminder(messageId, triggerAt)
        val input = Data.Builder()
            .putLong(MessageReminderWorker.KEY_CONVERSATION_ID, conversationId)
            .putString(MessageReminderWorker.KEY_SENDER_NAME, senderName)
            .putString(MessageReminderWorker.KEY_MESSAGE_BODY, body)
            .build()
        val req = OneTimeWorkRequestBuilder<MessageReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    /**
     * Soft-deletes a message by moving it to Trash.
     * NEVER deletes from Android Telephony Provider until permanently deleted from Trash.
     */
    suspend fun deleteMessage(
        messageId: Long,
        deleteConversationIfEmpty: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val msg = db.messageDao().getById(messageId) ?: return@withContext
        val now = System.currentTimeMillis()
        db.messageDao().setTrashed(messageId, trashed = true, trashedAtMillis = now)
        if (deleteConversationIfEmpty) {
            val remaining = db.messageDao().getNonTrashedForConversationOnce(msg.conversationId)
            if (remaining.isEmpty()) {
                db.conversationDao().setTrashed(msg.conversationId, trashed = true, trashedAtMillis = now)
            }
        }
        syncCoordinator.refreshConversationAggregate(msg.conversationId)
    }

    suspend fun moveMessagesToTrash(messageIds: List<Long>) = withContext(Dispatchers.IO) {
        if (messageIds.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val affectedConvs = mutableSetOf<Long>()
        for (id in messageIds) {
            val msg = db.messageDao().getById(id) ?: continue
            db.messageDao().setTrashed(id, trashed = true, trashedAtMillis = now)
            affectedConvs.add(msg.conversationId)
        }
        for (convId in affectedConvs) {
            val remaining = db.messageDao().getNonTrashedForConversationOnce(convId)
            if (remaining.isEmpty()) {
                db.conversationDao().setTrashed(convId, trashed = true, trashedAtMillis = now)
            }
            syncCoordinator.refreshConversationAggregate(convId)
        }
    }

    suspend fun cleanupEmptyConversationIfNeeded(conversationId: Long) = withContext(Dispatchers.IO) {
        db.conversationDao().deleteIfTrulyEmpty(conversationId)
    }

    suspend fun saveDraft(conversationId: Long, draftText: String) = withContext(Dispatchers.IO) {
        val cleaned = draftText.trimEnd()
        val timestamp = if (cleaned.isBlank()) null else System.currentTimeMillis()
        db.conversationDao().updateDraft(
            id = conversationId,
            draftText = if (cleaned.isBlank()) "" else draftText,
            draftUpdatedAtMillis = timestamp
        )
    }

    suspend fun resendFailedMessage(messageId: Long) = withContext(Dispatchers.IO) {
        val msg = db.messageDao().getById(messageId) ?: return@withContext
        val conv = db.conversationDao().getById(msg.conversationId)
        val targetAddress = conv?.address?.ifBlank { msg.address } ?: msg.address
        val threadId = conv?.threadId ?: msg.threadId
        val attachUri = if (msg.hasAttachments && !msg.attachmentUri.isNullOrBlank()) {
            runCatching { Uri.parse(msg.attachmentUri) }.getOrNull()
        } else null

        provider.deleteMessageFromProvider(msg.providerId, msg.isMms)
        db.messageDao().deleteById(msg.id)

        if (attachUri != null) {
            mmsSender.sendMms(targetAddress, msg.body, attachUri, msg.subscriptionId)
        } else {
            smsSender.sendSms(targetAddress, msg.body, msg.subscriptionId, threadId)
        }
    }

    /**
     * Soft-deletes a conversation by moving all its active messages and the thread to Trash.
     * NEVER deletes from Android Telephony Provider until permanently deleted from Trash.
     */
    suspend fun deleteConversation(conversationId: Long) = withContext(Dispatchers.IO) {
        db.conversationDao().getById(conversationId) ?: return@withContext
        val now = System.currentTimeMillis()
        db.messageDao().setTrashedForConversation(conversationId, trashed = true, trashedAtMillis = now)
        db.conversationDao().setTrashed(conversationId, trashed = true, trashedAtMillis = now)
        syncCoordinator.refreshConversationAggregate(conversationId)
    }

    // ---- Trash / Recycle Bin ----

    suspend fun restoreMessagesFromTrash(messageIds: List<Long>): Int = withContext(Dispatchers.IO) {
        if (messageIds.isEmpty()) return@withContext 0
        val affectedConvs = mutableSetOf<Long>()
        var restored = 0
        for (id in messageIds) {
            val msg = db.messageDao().getById(id) ?: continue
            if (!msg.isTrashed) continue
            db.messageDao().setTrashed(id, trashed = false, trashedAtMillis = null)
            db.conversationDao().setTrashed(msg.conversationId, trashed = false, trashedAtMillis = null)
            affectedConvs.add(msg.conversationId)
            restored++
        }
        affectedConvs.forEach { syncCoordinator.refreshConversationAggregate(it) }
        restored
    }

    suspend fun restoreAllFromTrash(): Int = withContext(Dispatchers.IO) {
        val trashed = db.messageDao().getTrashedMessagesOnce()
        val affectedConvs = trashed.map { it.conversationId }.toSet()
        db.messageDao().restoreAllTrashed()
        db.conversationDao().restoreAllTrashed()
        affectedConvs.forEach { syncCoordinator.refreshConversationAggregate(it) }
        trashed.size
    }

    suspend fun permanentlyDeleteTrashedMessages(messageIds: List<Long>): Int = withContext(Dispatchers.IO) {
        if (messageIds.isEmpty()) return@withContext 0
        val affectedConvs = mutableSetOf<Long>()
        var deleted = 0
        for (id in messageIds) {
            val msg = db.messageDao().getById(id) ?: continue
            if (!msg.isTrashed) continue
            provider.deleteMessageFromProvider(msg.providerId, msg.isMms)
            db.messageDao().deleteById(msg.id)
            affectedConvs.add(msg.conversationId)
            deleted++
        }
        db.conversationDao().deleteEmptyTrashedConversations()
        db.conversationDao().deleteOrphanedEmptyConversations()
        affectedConvs.forEach { syncCoordinator.refreshConversationAggregate(it) }
        deleted
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val trashedMsgs = db.messageDao().getTrashedMessagesOnce()
        val deleted = permanentlyDeleteTrashedMessages(trashedMsgs.map { it.id })
        val remainingEmptyTrashed = db.conversationDao().getTrashedOnce()
        for (conv in remainingEmptyTrashed) {
            db.conversationDao().deleteById(conv.id)
        }
        deleted
    }

    // ---- Old Messages Cleanup (moves to Trash — NEVER auto-deletes) ----

    suspend fun getAvailableMessageYears(): List<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val dates = db.messageDao().getAllNonTrashedDates()
        val cal = Calendar.getInstance()
        val counts = HashMap<Int, Int>()
        for (millis in dates) {
            cal.timeInMillis = millis
            val year = cal.get(Calendar.YEAR)
            counts[year] = (counts[year] ?: 0) + 1
        }
        counts.entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }
    }

    suspend fun countMessagesOlderThanLatest(keepCount: Int): Int = withContext(Dispatchers.IO) {
        db.messageDao().getNonTrashedOlderThanCount(keepCount).size
    }

    suspend fun trashMessagesByYear(year: Int): Int = withContext(Dispatchers.IO) {
        val startCal = Calendar.getInstance().apply {
            clear()
            set(year, Calendar.JANUARY, 1, 0, 0, 0)
        }
        val endCal = Calendar.getInstance().apply {
            clear()
            set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
        }
        val targets = db.messageDao().getNonTrashedInDateRange(startCal.timeInMillis, endCal.timeInMillis)
        if (targets.isEmpty()) return@withContext 0
        moveMessagesToTrash(targets.map { it.id })
        targets.size
    }

    suspend fun trashMessagesOlderThanLatest(keepCount: Int): Int = withContext(Dispatchers.IO) {
        val targets = db.messageDao().getNonTrashedOlderThanCount(keepCount)
        if (targets.isEmpty()) return@withContext 0
        moveMessagesToTrash(targets.map { it.id })
        targets.size
    }

    // ---- Blocked Conversations & Messages Actions ----

    suspend fun unblockAndRestoreConversations(conversationIds: List<Long>) = withContext(Dispatchers.IO) {
        for (id in conversationIds) {
            val conv = db.conversationDao().getById(id) ?: continue
            db.blockedSenderDao().unblock(conv.normalizedAddress)
            db.conversationDao().setBlockedByAddress(conv.normalizedAddress, false)
            db.conversationDao().setTrashed(conv.id, trashed = false, trashedAtMillis = null)
        }
    }

    suspend fun unblockSendersForMessages(messageIds: List<Long>) = withContext(Dispatchers.IO) {
        val addresses = messageIds.mapNotNull { id ->
            db.messageDao().getById(id)?.normalizedAddress
        }.toSet()
        for (addr in addresses) {
            db.blockedSenderDao().unblock(addr)
            db.conversationDao().setBlockedByAddress(addr, false)
        }
    }

    suspend fun unblockAndRestoreMessages(messageIds: List<Long>) = withContext(Dispatchers.IO) {
        val affectedConvs = mutableSetOf<Long>()
        val addresses = mutableSetOf<String>()
        for (id in messageIds) {
            val msg = db.messageDao().getById(id) ?: continue
            addresses.add(msg.normalizedAddress)
            affectedConvs.add(msg.conversationId)
            db.messageDao().setTrashed(id, trashed = false, trashedAtMillis = null)
        }
        addresses.forEach { addr ->
            db.blockedSenderDao().unblock(addr)
            db.conversationDao().setBlockedByAddress(addr, false)
        }
        affectedConvs.forEach { convId ->
            db.conversationDao().setTrashed(convId, trashed = false, trashedAtMillis = null)
            syncCoordinator.refreshConversationAggregate(convId)
        }
    }

    suspend fun syncNow(): Boolean = withContext(Dispatchers.IO) {
        syncCoordinator.forceFullSync()
    }

    suspend fun syncOnResume() = withContext(Dispatchers.IO) {
        syncCoordinator.runSync(SyncPriority.LAUNCH_OR_RESUME)
    }

    // ---- Scheduled Messages ----

    fun observePendingScheduledForConversation(conversationId: Long): Flow<List<ScheduledMessageEntity>> =
        db.scheduledMessageDao().observePendingForConversation(conversationId)

    suspend fun scheduleMessage(
        conversation: ConversationEntity,
        body: String,
        attachmentUri: Uri?,
        subscriptionId: Int,
        scheduledAtMillis: Long
    ): Long = withContext(Dispatchers.IO) {
        val persistedAttach = attachmentUri?.let { persistScheduledAttachment(it) }
        val entity = ScheduledMessageEntity(
            conversationId = conversation.id,
            threadId = conversation.threadId,
            address = conversation.address,
            displayName = conversation.displayName,
            body = body,
            attachmentUri = persistedAttach,
            subscriptionId = subscriptionId,
            scheduledAtMillis = scheduledAtMillis,
            status = ScheduledMessageStatus.PENDING
        )
        val id = db.scheduledMessageDao().upsert(entity)
        val delayMillis = (scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val input = Data.Builder()
            .putLong(ScheduledMessageWorker.KEY_SCHEDULED_ID, id)
            .build()
        val request = OneTimeWorkRequestBuilder<ScheduledMessageWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ScheduledMessageWorker.uniqueWorkName(id),
            ExistingWorkPolicy.REPLACE,
            request
        )
        id
    }

    suspend fun cancelScheduledMessage(scheduledId: Long) = withContext(Dispatchers.IO) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(ScheduledMessageWorker.uniqueWorkName(scheduledId))
        }
        db.scheduledMessageDao().updateStatus(scheduledId, ScheduledMessageStatus.CANCELLED)
    }

    suspend fun sendScheduledMessageNow(scheduledId: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(ScheduledMessageWorker.uniqueWorkName(scheduledId))
        }
        executeScheduledMessage(scheduledId)
    }

    suspend fun executeScheduledMessage(scheduledId: Long): Boolean = withContext(Dispatchers.IO) {
        val scheduled = db.scheduledMessageDao().getById(scheduledId) ?: return@withContext true
        if (scheduled.status != ScheduledMessageStatus.PENDING) return@withContext true
        if (!provider.isDefaultSmsApp() || !provider.hasSendSmsPermission()) {
            db.scheduledMessageDao().updateStatus(scheduledId, ScheduledMessageStatus.FAILED, "Missing SMS role or SEND_SMS")
            return@withContext false
        }
        val attach = scheduled.attachmentUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val res = if (attach != null) {
            mmsSender.sendMms(scheduled.address, scheduled.body, attach, scheduled.subscriptionId)
        } else {
            smsSender.sendSms(scheduled.address, scheduled.body, scheduled.subscriptionId, scheduled.threadId)
        }
        when (res) {
            is ProviderReadResult.Success -> {
                db.scheduledMessageDao().updateStatus(scheduledId, ScheduledMessageStatus.SENT)
                true
            }
            is ProviderReadResult.Failure -> {
                db.scheduledMessageDao().updateStatus(scheduledId, ScheduledMessageStatus.FAILED, res.reason)
                false
            }
        }
    }

    private fun persistScheduledAttachment(sourceUri: Uri): String? {
        return try {
            val dir = File(context.filesDir, "scheduled_attachments").apply { mkdirs() }
            val dest = File(dir, "sched_${System.currentTimeMillis()}.bin")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            if (dest.exists() && dest.length() > 0L) Uri.fromFile(dest).toString() else sourceUri.toString()
        } catch (_: Exception) {
            sourceUri.toString()
        }
    }

    // ---- Auto-Forward Rules & History ----

    fun observeActiveAutoForwardForConversation(conversationId: Long): Flow<AutoForwardRuleEntity?> =
        db.autoForwardDao().observeActiveForConversation(conversationId)

    suspend fun reconcileExpiredAutoForwardRules() = withContext(Dispatchers.IO) {
        autoForwardManager.expireDueRules(System.currentTimeMillis())
    }

    suspend fun saveAutoForwardRule(
        conversation: ConversationEntity,
        targetAddress: String,
        targetDisplayName: String,
        startAtMillis: Long,
        endAtMillis: Long
    ): Result<Long> = withContext(Dispatchers.IO) {
        val normSource = SmartMessageAnalyzer.normalizeAddress(conversation.address)
        val normTarget = SmartMessageAnalyzer.normalizeAddress(targetAddress)
        if (normTarget.length < 3) {
            return@withContext Result.failure(IllegalArgumentException("Invalid target phone number"))
        }
        if (normTarget == normSource) {
            return@withContext Result.failure(IllegalArgumentException("Target cannot match this chat's own number"))
        }
        val settings = preferences.getSnapshot()
        val maxMonths = settings.autoForwardMaxDurationMonths.coerceIn(1, AutoForwardManager.HARD_MAX_MONTHS)
        val maxEnd = AutoForwardManager.addMonths(startAtMillis, maxMonths)
        if (endAtMillis <= startAtMillis) {
            return@withContext Result.failure(IllegalArgumentException("Stop time must be after start time"))
        }
        val clampedEnd = minOf(endAtMillis, maxEnd)
        val maxMsgs = settings.autoForwardMaxMessagesPerChat.coerceIn(50, AutoForwardManager.HARD_MAX_MESSAGES)
        val now = System.currentTimeMillis()

        // Close any previous active rule on this conversation cleanly in history
        db.autoForwardDao().stopActiveForConversation(
            conversationId = conversation.id,
            stoppedAtMillis = now,
            reason = AutoForwardStopReason.USER_STOPPED
        )

        val resolvedTargetName = targetDisplayName.ifBlank {
            provider.lookupContactName(targetAddress).orEmpty()
        }

        val ruleId = db.autoForwardDao().upsert(
            AutoForwardRuleEntity(
                sourceConversationId = conversation.id,
                sourceAddress = conversation.address,
                sourceNormalizedAddress = normSource,
                sourceDisplayName = conversation.displayName.ifBlank { conversation.address },
                targetAddress = targetAddress.trim(),
                targetNormalizedAddress = normTarget,
                targetDisplayName = resolvedTargetName,
                startAtMillis = startAtMillis,
                endAtMillis = clampedEnd,
                maxMessagesLimit = maxMsgs,
                forwardedCount = 0,
                isActive = true,
                stoppedAtMillis = null,
                stopReason = null,
                createdAtMillis = now
            )
        )
        Result.success(ruleId)
    }

    suspend fun stopAutoForwardRule(ruleId: Long) = withContext(Dispatchers.IO) {
        db.autoForwardDao().stopRule(ruleId, System.currentTimeMillis(), AutoForwardStopReason.USER_STOPPED)
    }

    suspend fun stopAutoForwardForConversation(conversationId: Long) = withContext(Dispatchers.IO) {
        db.autoForwardDao().stopActiveForConversation(
            conversationId,
            System.currentTimeMillis(),
            AutoForwardStopReason.USER_STOPPED
        )
    }

    suspend fun stopAllAutoForwardRules() = withContext(Dispatchers.IO) {
        db.autoForwardDao().stopAllActive(System.currentTimeMillis(), AutoForwardStopReason.ALL_STOPPED)
    }

    suspend fun deleteAutoForwardHistoryEntry(ruleId: Long) = withContext(Dispatchers.IO) {
        db.autoForwardDao().deleteById(ruleId)
    }
}
