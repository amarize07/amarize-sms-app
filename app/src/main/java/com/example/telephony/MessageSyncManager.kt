package com.example.telephony

import androidx.room.withTransaction
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.ExcludedSenderEntity
import com.example.data.local.db.MessageEntity
import com.example.data.local.db.SyncMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Manages ALL writes to the local Room projection under a single Mutex.
 * NEVER writes directly to Android Telephony Provider (Section ج.3).
 */
class MessageSyncManager(
    private val db: AmarizeDatabase,
    private val provider: SmsProviderManager
) {
    private val writeMutex = Mutex()
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()
    private val categoryDao = db.categoryDao()
    private val ruleDao = db.ruleDao()
    private val blockedDao = db.blockedSenderDao()
    private val syncMetaDao = db.syncMetadataDao()

    @Volatile
    private var cachedSignature: QuickSignature? = null

    private class SyncBatchCache(
        val blockedSet: Set<String>,
        val categoriesById: Map<Long, CategoryEntity>,
        val rules: List<CategoryRuleEntity>,
        val excluded: List<ExcludedSenderEntity>,
        initialConversations: List<ConversationEntity>
    ) {
        val contactNameCache = HashMap<String, String>()
        val threadIdCache = HashMap<String, Long?>()
        val convByThreadKey = HashMap<String, ConversationEntity>(initialConversations.size * 2)
        val convByThreadId = HashMap<Long, ConversationEntity>(initialConversations.size * 2)

        init {
            for (conv in initialConversations) {
                convByThreadKey[conv.threadKey] = conv
                conv.threadId?.let { if (it > 0L) convByThreadId[it] = conv }
            }
        }

        fun trackConversation(conv: ConversationEntity) {
            convByThreadKey[conv.threadKey] = conv
            conv.threadId?.let { if (it > 0L) convByThreadId[it] = conv }
        }
    }

    private suspend fun buildBatchCache(): SyncBatchCache {
        return SyncBatchCache(
            blockedSet = blockedDao.getAllOnce().map { it.normalizedAddress }.toHashSet(),
            categoriesById = categoryDao.getAllOnce().associateBy { it.id },
            rules = ruleDao.getEnabledRulesOnce(),
            excluded = ruleDao.getExcludedSendersOnce(),
            initialConversations = conversationDao.getAllOnce()
        )
    }

    suspend fun hasQuickSignatureChanged(): Boolean = withContext(Dispatchers.IO) {
        when (val res = provider.readQuickSignature()) {
            is ProviderReadResult.Success -> {
                val changed = cachedSignature == null || cachedSignature != res.data
                cachedSignature = res.data
                changed
            }
            is ProviderReadResult.Failure -> {
                recordSyncError(res.reason)
                false
            }
        }
    }

    suspend fun invalidateSignatureCache() {
        cachedSignature = null
    }

    /**
     * Records a newly received or outgoing message immediately after Provider insertion.
     * Rejects providerId <= 0, but NEVER drops valid providerId > 0 even when threadId is invalid (Section ج.9).
     */
    suspend fun recordSingleSms(
        providerId: Long,
        threadId: Long?,
        address: String,
        body: String,
        dateMillis: Long,
        dateSentMillis: Long,
        type: Int,
        status: Int,
        errorCode: Int,
        isRead: Boolean,
        subscriptionId: Int
    ): Long? = withContext(Dispatchers.IO) {
        if (providerId <= 0L) return@withContext null
        writeMutex.withLock {
            db.withTransaction {
            val resolvedThread = threadId?.takeIf { it > 0L }
                ?: provider.findExistingThreadIdForAddress(address)
            val needsResolution = resolvedThread == null || resolvedThread <= 0L
            val threadKey = if (!needsResolution) "t:$resolvedThread" else "orphan:$providerId:0"

            val normAddress = SmartMessageAnalyzer.normalizeAddress(address)
            val isBlocked = blockedDao.isBlocked(normAddress)
            val insights = SmartMessageAnalyzer.analyze(body)

            val conversation = ensureConversation(
                threadKey = threadKey,
                threadId = resolvedThread,
                address = address,
                normAddress = normAddress,
                snippet = body,
                dateMillis = dateMillis,
                type = type,
                status = status,
                subscriptionId = subscriptionId,
                incrementUnread = (type == SmsBoxType.INBOX && !isRead),
                isBlocked = isBlocked,
                latestOtp = insights.otpCode,
                reviveIfTrashed = true
            )

            // Evaluate auto-categorization if conversation isn't manually assigned
            if (CategoryRuleEngine.shouldApplyAutoRuleToConversation(conversation)) {
                val categoriesById = categoryDao.getAllOnce().associateBy { it.id }
                val rules = ruleDao.getEnabledRulesOnce()
                val excluded = ruleDao.getExcludedSendersOnce()
                val matched = CategoryRuleEngine.matchCategoryForMessage(
                    address = address,
                    body = body,
                    rules = rules,
                    excludedSenders = excluded,
                    categoriesById = categoriesById
                )
                if (matched != null && conversation.categoryId != matched.id) {
                    conversationDao.updateCategory(
                        conversationId = conversation.id,
                        newCategoryId = matched.id,
                        isManual = false,
                        inVault = matched.isHiddenVault
                    )
                }
            }

            val existing = messageDao.getByProviderKey(providerId, isMms = false)
            val entity = MessageEntity(
                id = existing?.id ?: 0L,
                providerId = providerId,
                isMms = false,
                threadId = resolvedThread,
                conversationId = conversation.id,
                needsThreadResolution = needsResolution,
                address = address,
                normalizedAddress = normAddress,
                body = body,
                dateMillis = dateMillis,
                dateSentMillis = dateSentMillis,
                type = type,
                status = status,
                errorCode = errorCode,
                isRead = isRead,
                subscriptionId = subscriptionId,
                hasAttachments = false,
                isFavorite = existing?.isFavorite ?: false,
                isHidden = existing?.isHidden ?: false,
                reminderAtMillis = existing?.reminderAtMillis,
                otpCode = insights.otpCode,
                hasLinks = insights.links.isNotEmpty(),
                hasSuspiciousLink = insights.hasSuspiciousLink,
                isPossibleSpam = insights.isPossibleSpam,
                isTrashed = existing?.isTrashed ?: false,
                trashedAtMillis = existing?.trashedAtMillis
            )
            messageDao.upsert(entity)
            updateSyncCheckpoints(smsId = providerId)
            conversation.id
            }
        }
    }

    suspend fun recordSingleMms(record: ProviderMmsRecord): Long? = withContext(Dispatchers.IO) {
        if (record.providerId <= 0L) return@withContext null
        writeMutex.withLock {
            db.withTransaction {
                val convId = insertMmsRecordInternal(record)
                updateSyncCheckpoints(mmsId = record.providerId)
                convId
            }
        }
    }

    /**
     * Keyset pagination initial import with checkpoint resume (Section ج.8.أ).
     */
    suspend fun runInitialOrIncrementalImport(): Boolean = withContext(Dispatchers.IO) {
        val meta = syncMetaDao.getMetadata() ?: SyncMetadataEntity()
        var lastSmsId = meta.lastSeenSmsId
        var lastMmsId = meta.lastSeenMmsId

        // 1. Keyset SMS batches (200 per batch)
        while (true) {
            when (val res = provider.readSmsBatchAfter(lastSmsId, batchSize = 200)) {
                is ProviderReadResult.Failure -> {
                    recordSyncError(res.reason)
                    return@withContext false
                }
                is ProviderReadResult.Success -> {
                    if (res.data.isEmpty()) break
                    writeMutex.withLock {
                        db.withTransaction {
                            val cache = buildBatchCache()
                            for (sms in res.data) {
                                insertSmsRecordInternal(sms, cache)
                                if (sms.providerId > lastSmsId) lastSmsId = sms.providerId
                            }
                            updateSyncCheckpoints(smsId = lastSmsId)
                        }
                    }
                    if (res.isCompleteRead) break
                }
            }
        }

        // 2. Keyset MMS batches (50 per batch)
        while (true) {
            when (val res = provider.readMmsBatchAfter(lastMmsId, batchSize = 50)) {
                is ProviderReadResult.Failure -> {
                    recordSyncError(res.reason)
                    return@withContext false
                }
                is ProviderReadResult.Success -> {
                    if (res.data.isEmpty()) break
                    writeMutex.withLock {
                        db.withTransaction {
                            val cache = buildBatchCache()
                            for (mms in res.data) {
                                insertMmsRecordInternal(mms, cache)
                                if (mms.providerId > lastMmsId) lastMmsId = mms.providerId
                            }
                            updateSyncCheckpoints(mmsId = lastMmsId)
                        }
                    }
                    if (res.isCompleteRead) break
                }
            }
        }

        writeMutex.withLock {
            val latest = syncMetaDao.getMetadata() ?: SyncMetadataEntity()
            syncMetaDao.upsert(
                latest.copy(
                    lastSeenSmsId = lastSmsId,
                    lastSeenMmsId = lastMmsId,
                    initialSyncCompleted = true,
                    lastSyncTimestamp = System.currentTimeMillis(),
                    lastSyncError = null,
                    lastSyncErrorTimestamp = null
                )
            )
        }
        invalidateSignatureCache()
        true
    }

    /**
     * Full reconciliation of existing rows + guarded deletion reconciliation (Section ج.8.د & ج.8.هـ).
     */
    suspend fun runFullReconciliation(): Boolean = withContext(Dispatchers.IO) {
        if (!provider.hasReadSmsPermission()) {
            recordSyncError("Cannot reconcile: READ_SMS missing")
            return@withContext false
        }

        // Resolve any messages marked needsThreadResolution
        resolvePendingThreadIds()

        // Re-read from ID 0 in full batches to capture read-status/type updates of existing rows
        val allSmsRes = provider.readAllSmsForBackup()
        if (allSmsRes is ProviderReadResult.Failure) {
            recordSyncError(allSmsRes.reason)
            return@withContext false
        }
        val allMmsRes = provider.readAllMmsForBackup()
        if (allMmsRes is ProviderReadResult.Failure) {
            recordSyncError(allMmsRes.reason)
            return@withContext false
        }

        val smsRecords = (allSmsRes as ProviderReadResult.Success).data
        val mmsRecords = (allMmsRes as ProviderReadResult.Success).data

        val smsProviderIdsRes = provider.readAllProviderIds(isMms = false)
        val mmsProviderIdsRes = provider.readAllProviderIds(isMms = true)

        writeMutex.withLock {
            db.withTransaction {
                val cache = buildBatchCache()
                for (sms in smsRecords) {
                    insertSmsRecordInternal(sms, cache)
                }
                for (mms in mmsRecords) {
                    insertMmsRecordInternal(mms, cache)
                }

                // Guarded Deletion Reconciliation: ONLY executes when full read succeeded completely (Section ج.8.هـ)
                if (smsProviderIdsRes is ProviderReadResult.Success && smsProviderIdsRes.isCompleteRead && smsRecords.isNotEmpty()) {
                    val minId = smsRecords.minOf { it.providerId }
                    val maxId = smsRecords.maxOf { it.providerId }
                    val localIds = messageDao.getProviderIdsInRange(isMms = false, minId = minId, maxId = maxId)
                    val present = smsProviderIdsRes.data
                    for (localPid in localIds) {
                        if (localPid !in present) {
                            messageDao.deleteByProviderKey(localPid, isMms = false)
                        }
                    }
                }
                if (mmsProviderIdsRes is ProviderReadResult.Success && mmsProviderIdsRes.isCompleteRead && mmsRecords.isNotEmpty()) {
                    val minId = mmsRecords.minOf { it.providerId }
                    val maxId = mmsRecords.maxOf { it.providerId }
                    val localIds = messageDao.getProviderIdsInRange(isMms = true, minId = minId, maxId = maxId)
                    val present = mmsProviderIdsRes.data
                    for (localPid in localIds) {
                        if (localPid !in present) {
                            messageDao.deleteByProviderKey(localPid, isMms = true)
                        }
                    }
                }

                conversationDao.deleteOrphanedEmptyConversations()
                refreshAllConversationAggregates()

                val meta = syncMetaDao.getMetadata() ?: SyncMetadataEntity()
                syncMetaDao.upsert(
                    meta.copy(
                        lastSeenSmsId = maxOf(meta.lastSeenSmsId, smsRecords.maxOfOrNull { it.providerId } ?: 0L),
                        lastSeenMmsId = maxOf(meta.lastSeenMmsId, mmsRecords.maxOfOrNull { it.providerId } ?: 0L),
                        initialSyncCompleted = true,
                        lastSyncTimestamp = System.currentTimeMillis(),
                        lastSyncError = null
                    )
                )
            }
        }
        invalidateSignatureCache()
        true
    }

    suspend fun updateOutgoingSmsType(providerId: Long, newType: Int, errorCode: Int) {
        writeMutex.withLock {
            messageDao.updateTypeByProviderId(providerId, isMms = false, type = newType, errorCode = errorCode)
            messageDao.getByProviderKey(providerId, isMms = false)?.let { msg ->
                conversationDao.getById(msg.conversationId)?.let { conv ->
                    if (msg.dateMillis >= conv.lastMessageDate) {
                        conversationDao.upsert(conv.copy(lastMessageType = newType))
                    }
                }
            }
        }
    }

    suspend fun updateOutgoingMmsType(providerId: Long, newType: Int, errorCode: Int = 0) {
        writeMutex.withLock {
            messageDao.updateTypeByProviderId(providerId, isMms = true, type = newType, errorCode = errorCode)
            messageDao.getByProviderKey(providerId, isMms = true)?.let { msg ->
                conversationDao.getById(msg.conversationId)?.let { conv ->
                    if (msg.dateMillis >= conv.lastMessageDate) {
                        conversationDao.upsert(conv.copy(lastMessageType = newType))
                    }
                }
            }
        }
    }

    suspend fun updateSmsDeliveryStatus(providerId: Long, status: Int, errorCode: Int) {
        writeMutex.withLock {
            messageDao.updateDeliveryStatusByProviderId(providerId, isMms = false, status = status, errorCode = errorCode)
            messageDao.getByProviderKey(providerId, isMms = false)?.let { msg ->
                conversationDao.getById(msg.conversationId)?.let { conv ->
                    if (msg.dateMillis >= conv.lastMessageDate) {
                        conversationDao.upsert(conv.copy(lastMessageStatus = status))
                    }
                }
            }
        }
    }

    suspend fun resolvePendingThreadIds() = withContext(Dispatchers.IO) {
        val pending = messageDao.getNeedsThreadResolution()
        if (pending.isEmpty()) return@withContext
        writeMutex.withLock {
            db.withTransaction {
                for (msg in pending) {
                    val resolved = provider.findExistingThreadIdForAddress(msg.address)
                        ?: provider.resolveOrFallbackThreadId(msg.address)
                    if (resolved != null && resolved > 0L) {
                        val conv = ensureConversation(
                            threadKey = "t:$resolved",
                            threadId = resolved,
                            address = msg.address,
                            normAddress = msg.normalizedAddress,
                            snippet = msg.body,
                            dateMillis = msg.dateMillis,
                            type = msg.type,
                            status = msg.status,
                            subscriptionId = msg.subscriptionId,
                            incrementUnread = false,
                            isBlocked = blockedDao.isBlocked(msg.normalizedAddress),
                            latestOtp = msg.otpCode
                        )
                        messageDao.upsert(
                            msg.copy(
                                threadId = resolved,
                                conversationId = conv.id,
                                needsThreadResolution = false
                            )
                        )
                    }
                }
                conversationDao.deleteOrphanedEmptyConversations()
            }
        }
    }

    private suspend fun insertSmsRecordInternal(sms: ProviderSmsRecord, cache: SyncBatchCache? = null) {
        val resolvedThread = sms.threadId?.takeIf { it > 0L }
            ?: if (cache != null) {
                cache.threadIdCache.getOrPut(sms.address) {
                    provider.findExistingThreadIdForAddress(sms.address)
                }
            } else {
                provider.findExistingThreadIdForAddress(sms.address)
            }
        val needsResolution = resolvedThread == null || resolvedThread <= 0L
        val threadKey = if (!needsResolution) "t:$resolvedThread" else "orphan:${sms.providerId}:0"
        val normAddress = SmartMessageAnalyzer.normalizeAddress(sms.address)
        val isBlocked = if (cache != null) normAddress in cache.blockedSet else blockedDao.isBlocked(normAddress)
        val insights = SmartMessageAnalyzer.analyze(sms.body)

        val existing = messageDao.getByProviderKey(sms.providerId, isMms = false)
        val conv = ensureConversation(
            threadKey = threadKey,
            threadId = resolvedThread,
            address = sms.address,
            normAddress = normAddress,
            snippet = sms.body,
            dateMillis = sms.dateMillis,
            type = sms.type,
            status = sms.status,
            subscriptionId = sms.subscriptionId,
            incrementUnread = false,
            isBlocked = isBlocked,
            latestOtp = insights.otpCode,
            cache = cache
        )

        if (existing != null &&
            existing.threadId == resolvedThread &&
            existing.conversationId == conv.id &&
            existing.needsThreadResolution == needsResolution &&
            existing.address == sms.address &&
            existing.body == sms.body &&
            existing.dateMillis == sms.dateMillis &&
            existing.type == sms.type &&
            existing.status == sms.status &&
            existing.errorCode == sms.errorCode &&
            existing.isRead == sms.isRead &&
            existing.subscriptionId == sms.subscriptionId
        ) {
            return
        }

        val entity = MessageEntity(
            id = existing?.id ?: 0L,
            providerId = sms.providerId,
            isMms = false,
            threadId = resolvedThread,
            conversationId = conv.id,
            needsThreadResolution = needsResolution,
            address = sms.address,
            normalizedAddress = normAddress,
            body = sms.body,
            dateMillis = sms.dateMillis,
            dateSentMillis = sms.dateSentMillis,
            type = sms.type,
            status = sms.status,
            errorCode = sms.errorCode,
            isRead = sms.isRead,
            subscriptionId = sms.subscriptionId,
            hasAttachments = false,
            isFavorite = existing?.isFavorite ?: false,
            isHidden = existing?.isHidden ?: false,
            reminderAtMillis = existing?.reminderAtMillis,
            otpCode = insights.otpCode,
            hasLinks = insights.links.isNotEmpty(),
            hasSuspiciousLink = insights.hasSuspiciousLink,
            isPossibleSpam = insights.isPossibleSpam,
            isTrashed = existing?.isTrashed ?: false,
            trashedAtMillis = existing?.trashedAtMillis
        )
        messageDao.upsert(entity)
    }

    private suspend fun insertMmsRecordInternal(mms: ProviderMmsRecord, cache: SyncBatchCache? = null): Long {
        val resolvedThread = mms.threadId?.takeIf { it > 0L }
            ?: if (cache != null) {
                cache.threadIdCache.getOrPut(mms.address) {
                    provider.findExistingThreadIdForAddress(mms.address)
                }
            } else {
                provider.findExistingThreadIdForAddress(mms.address)
            }
        val needsResolution = resolvedThread == null || resolvedThread <= 0L
        val threadKey = if (!needsResolution) "t:$resolvedThread" else "orphan:${mms.providerId}:1"
        val normAddress = SmartMessageAnalyzer.normalizeAddress(mms.address)
        val isBlocked = if (cache != null) normAddress in cache.blockedSet else blockedDao.isBlocked(normAddress)

        val mediaPart = mms.parts.firstOrNull { it.contentType != "text/plain" }
        val snippet = mms.bodyText.ifBlank {
            if (mediaPart != null) "[MMS Attachment]" else "[MMS]"
        }
        val insights = SmartMessageAnalyzer.analyze(mms.bodyText)
        val summary = "${mms.parts.size}|${mms.parts.joinToString(",") { "${it.contentType}:${it.sizeBytes}" }}"

        val existing = messageDao.getByProviderKey(mms.providerId, isMms = true)
        val conv = ensureConversation(
            threadKey = threadKey,
            threadId = resolvedThread,
            address = mms.address,
            normAddress = normAddress,
            snippet = snippet,
            dateMillis = mms.dateMillis,
            type = mms.msgBoxType,
            status = DeliveryStatus.NONE,
            subscriptionId = mms.subscriptionId,
            incrementUnread = false,
            isBlocked = isBlocked,
            latestOtp = insights.otpCode,
            cache = cache
        )

        val attachUri = mediaPart?.localCachedUri ?: mediaPart?.dataUri?.toString()
        if (existing != null &&
            existing.threadId == resolvedThread &&
            existing.conversationId == conv.id &&
            existing.needsThreadResolution == needsResolution &&
            existing.address == mms.address &&
            existing.body == mms.bodyText &&
            existing.dateMillis == mms.dateMillis &&
            existing.type == mms.msgBoxType &&
            existing.isRead == mms.isRead &&
            existing.attachmentUri == attachUri &&
            existing.attachmentSummary == summary
        ) {
            return conv.id
        }

        val entity = MessageEntity(
            id = existing?.id ?: 0L,
            providerId = mms.providerId,
            isMms = true,
            threadId = resolvedThread,
            conversationId = conv.id,
            needsThreadResolution = needsResolution,
            address = mms.address,
            normalizedAddress = normAddress,
            body = mms.bodyText,
            dateMillis = mms.dateMillis,
            dateSentMillis = mms.dateSentMillis,
            type = mms.msgBoxType,
            status = DeliveryStatus.NONE,
            errorCode = 0,
            isRead = mms.isRead,
            subscriptionId = mms.subscriptionId,
            hasAttachments = mms.parts.any { it.contentType != "text/plain" },
            attachmentUri = attachUri,
            attachmentMimeType = mediaPart?.contentType,
            attachmentSummary = summary,
            isFavorite = existing?.isFavorite ?: false,
            isHidden = existing?.isHidden ?: false,
            reminderAtMillis = existing?.reminderAtMillis,
            otpCode = insights.otpCode,
            hasLinks = insights.links.isNotEmpty(),
            hasSuspiciousLink = insights.hasSuspiciousLink,
            isPossibleSpam = insights.isPossibleSpam,
            isTrashed = existing?.isTrashed ?: false,
            trashedAtMillis = existing?.trashedAtMillis
        )
        messageDao.upsert(entity)
        return conv.id
    }

    private suspend fun ensureConversation(
        threadKey: String,
        threadId: Long?,
        address: String,
        normAddress: String,
        snippet: String,
        dateMillis: Long,
        type: Int,
        status: Int,
        subscriptionId: Int,
        incrementUnread: Boolean,
        isBlocked: Boolean,
        latestOtp: String?,
        cache: SyncBatchCache? = null,
        reviveIfTrashed: Boolean = false
    ): ConversationEntity {
        val existing = if (cache != null) {
            (if (threadId != null && threadId > 0L) cache.convByThreadId[threadId] else null)
                ?: cache.convByThreadKey[threadKey]
        } else {
            (if (threadId != null && threadId > 0L) conversationDao.getByThreadId(threadId) else null)
                ?: conversationDao.getByThreadKey(threadKey)
        }

        if (existing != null) {
            val isNewer = dateMillis >= existing.lastMessageDate
            val resolvedName = existing.displayName.ifBlank {
                if (cache != null) {
                    cache.contactNameCache.getOrPut(address) {
                        provider.lookupContactName(address) ?: address.ifBlank { "Unknown" }
                    }
                } else {
                    provider.lookupContactName(address) ?: address.ifBlank { "Unknown" }
                }
            }
            val nextLastDate = maxOf(existing.lastMessageDate, dateMillis)
            val shouldRevive = reviveIfTrashed && existing.isTrashed
            val updated = existing.copy(
                threadId = threadId ?: existing.threadId,
                address = existing.address.ifBlank { address },
                displayName = resolvedName,
                snippet = if (isNewer) snippet else existing.snippet,
                lastMessageDate = nextLastDate,
                unreadCount = if (incrementUnread) existing.unreadCount + 1 else existing.unreadCount,
                lastMessageType = if (isNewer) type else existing.lastMessageType,
                lastMessageStatus = if (isNewer) status else existing.lastMessageStatus,
                lastSubscriptionId = if (isNewer && subscriptionId >= 0) subscriptionId else existing.lastSubscriptionId,
                isBlocked = isBlocked,
                latestOtp = if (isNewer) latestOtp else existing.latestOtp,
                sortDateMillis = maxOf(nextLastDate, existing.draftUpdatedAtMillis ?: 0L),
                isTrashed = if (shouldRevive) false else existing.isTrashed,
                trashedAtMillis = if (shouldRevive) null else existing.trashedAtMillis
            )
            if (updated != existing) {
                conversationDao.upsert(updated)
                cache?.trackConversation(updated)
            }
            return updated
        }

        val contactName = if (cache != null) {
            cache.contactNameCache.getOrPut(address) {
                provider.lookupContactName(address) ?: address.ifBlank { "Unknown" }
            }
        } else {
            provider.lookupContactName(address) ?: address.ifBlank { "Unknown" }
        }
        val categoriesById = cache?.categoriesById ?: categoryDao.getAllOnce().associateBy { it.id }
        val rules = cache?.rules ?: ruleDao.getEnabledRulesOnce()
        val excluded = cache?.excluded ?: ruleDao.getExcludedSendersOnce()
        val matchedCategory = CategoryRuleEngine.matchCategoryForMessage(
            address = address,
            body = snippet,
            rules = rules,
            excludedSenders = excluded,
            categoriesById = categoriesById
        )

        val fresh = ConversationEntity(
            threadKey = threadKey,
            threadId = threadId,
            address = address,
            normalizedAddress = normAddress,
            displayName = contactName,
            snippet = snippet,
            lastMessageDate = dateMillis,
            unreadCount = if (incrementUnread) 1 else 0,
            lastMessageType = type,
            lastMessageStatus = status,
            lastSubscriptionId = subscriptionId,
            categoryId = matchedCategory?.id,
            isManualCategory = false,
            isHiddenInVault = matchedCategory?.isHiddenVault == true,
            isBlocked = isBlocked,
            latestOtp = latestOtp
        )
        val id = conversationDao.upsert(fresh)
        val saved = fresh.copy(id = id)
        cache?.trackConversation(saved)
        return saved
    }

    suspend fun refreshConversationAggregate(conversationId: Long) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val conv = conversationDao.getById(conversationId) ?: return@withContext
            val msgs = messageDao.getAllForConversationOnce(conv.id).filter { !it.isHidden && !it.isTrashed }
            val updated = if (msgs.isEmpty()) {
                conv.copy(
                    snippet = "",
                    unreadCount = 0,
                    lastMessageType = SmsBoxType.INBOX,
                    lastMessageStatus = DeliveryStatus.NONE,
                    latestOtp = null
                )
            } else {
                val last = msgs.last()
                val unread = msgs.count { !it.isRead && it.type == SmsBoxType.INBOX }
                val snippetText = last.body.ifBlank { if (last.hasAttachments) "[MMS]" else "" }
                conv.copy(
                    snippet = snippetText,
                    lastMessageDate = last.dateMillis,
                    unreadCount = unread,
                    lastMessageType = last.type,
                    lastMessageStatus = last.status,
                    latestOtp = last.otpCode,
                    sortDateMillis = maxOf(last.dateMillis, conv.draftUpdatedAtMillis ?: 0L)
                )
            }
            if (updated != conv) {
                conversationDao.upsert(updated)
            }
        }
    }

    private suspend fun refreshAllConversationAggregates() {
        val allConvs = conversationDao.getAllOnce()
        for (conv in allConvs) {
            val msgs = messageDao.getAllForConversationOnce(conv.id).filter { !it.isHidden && !it.isTrashed }
            val updated = if (msgs.isEmpty()) {
                conv.copy(
                    snippet = "",
                    unreadCount = 0,
                    lastMessageType = SmsBoxType.INBOX,
                    lastMessageStatus = DeliveryStatus.NONE,
                    latestOtp = null
                )
            } else {
                val last = msgs.last()
                val unread = msgs.count { !it.isRead && it.type == SmsBoxType.INBOX }
                val snippetText = last.body.ifBlank { if (last.hasAttachments) "[MMS]" else "" }
                conv.copy(
                    snippet = snippetText,
                    lastMessageDate = last.dateMillis,
                    unreadCount = unread,
                    lastMessageType = last.type,
                    lastMessageStatus = last.status,
                    latestOtp = last.otpCode,
                    sortDateMillis = maxOf(last.dateMillis, conv.draftUpdatedAtMillis ?: 0L)
                )
            }
            if (updated != conv) {
                conversationDao.upsert(updated)
            }
        }
    }

    private suspend fun updateSyncCheckpoints(smsId: Long? = null, mmsId: Long? = null) {
        val meta = syncMetaDao.getMetadata() ?: SyncMetadataEntity()
        syncMetaDao.upsert(
            meta.copy(
                lastSeenSmsId = maxOf(meta.lastSeenSmsId, smsId ?: 0L),
                lastSeenMmsId = maxOf(meta.lastSeenMmsId, mmsId ?: 0L),
                lastSyncTimestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordSyncError(message: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val meta = syncMetaDao.getMetadata() ?: SyncMetadataEntity()
            syncMetaDao.upsert(
                meta.copy(
                    lastSyncError = message,
                    lastSyncErrorTimestamp = System.currentTimeMillis()
                )
            )
        }
    }
}
