package com.example.ui.screens.conversation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.preferences.AppSettings
import com.example.data.local.db.AutoForwardRuleEntity
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MessageEntity
import com.example.data.local.db.ScheduledMessageEntity
import com.example.data.local.db.SenderNotificationEntity
import com.example.telephony.SimInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingDelayedSend(
    val body: String,
    val attachmentUri: Uri?,
    val subscriptionId: Int,
    val remainingSeconds: Int
)

data class ConversationUiState(
    val conversation: ConversationEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val senderNotification: SenderNotificationEntity? = null,
    val settings: AppSettings = AppSettings(),
    val sims: List<SimInfo> = emptyList(),
    val selectedSimId: Int = -1,
    val selectedMessageIds: Set<Long> = emptySet(),
    val isMultiSelectMode: Boolean = false,
    val pendingDelayedSend: PendingDelayedSend? = null,
    val pendingAttachmentUri: Uri? = null,
    val composerText: String = "",
    val scheduledMessages: List<ScheduledMessageEntity> = emptyList(),
    val activeAutoForward: AutoForwardRuleEntity? = null,
    val deviceContacts: List<Pair<String, String>> = emptyList()
)

class ConversationViewModel(
    private val conversationId: Long,
    private val container: AppContainer
) : ViewModel() {

    private val repo = container.repository
    private val selectedMessageIds = MutableStateFlow<Set<Long>>(emptySet())
    private val isMultiSelectMode = MutableStateFlow(false)
    private val selectedSimId = MutableStateFlow(-1)
    private val pendingDelayed = MutableStateFlow<PendingDelayedSend?>(null)
    private val pendingAttachment = MutableStateFlow<Uri?>(null)
    private val composerText = MutableStateFlow("")
    private var delayJob: Job? = null
    private var draftSaveJob: Job? = null
    private var draftInitialized = false
    private var lastPersistedDraft: String? = null

    private val availableSims = MutableStateFlow<List<SimInfo>>(emptyList())
    private val deviceContacts = MutableStateFlow<List<Pair<String, String>>>(emptyList())

    val uiState: StateFlow<ConversationUiState> = combine(
        repo.observeConversation(conversationId),
        repo.observeVisibleMessages(conversationId),
        repo.categories,
        repo.senderNotifications,
        container.preferencesRepository.settingsFlow,
        selectedMessageIds,
        isMultiSelectMode,
        selectedSimId,
        pendingDelayed,
        pendingAttachment,
        composerText,
        availableSims,
        repo.observePendingScheduledForConversation(conversationId),
        repo.observeActiveAutoForwardForConversation(conversationId),
        deviceContacts
    ) { values ->
        val conv = values[0] as ConversationEntity?
        @Suppress("UNCHECKED_CAST")
        val msgs = values[1] as List<MessageEntity>
        @Suppress("UNCHECKED_CAST")
        val cats = values[2] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val senderNotifs = values[3] as List<SenderNotificationEntity>
        val settings = values[4] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val selMsgs = values[5] as Set<Long>
        val multiMode = values[6] as Boolean
        val simId = values[7] as Int
        val delayed = values[8] as PendingDelayedSend?
        val attachment = values[9] as Uri?
        val text = values[10] as String
        @Suppress("UNCHECKED_CAST")
        val simsList = values[11] as List<SimInfo>
        @Suppress("UNCHECKED_CAST")
        val scheduled = values[12] as List<ScheduledMessageEntity>
        val autoForward = values[13] as AutoForwardRuleEntity?
        @Suppress("UNCHECKED_CAST")
        val contacts = values[14] as List<Pair<String, String>>

        val senderNotif = conv?.let { c ->
            senderNotifs.firstOrNull { it.normalizedAddress == c.normalizedAddress }
        }

        ConversationUiState(
            conversation = conv,
            messages = msgs,
            categories = cats.filter { !it.isHiddenVault },
            senderNotification = senderNotif,
            settings = settings,
            sims = simsList,
            selectedSimId = if (simId >= 0) simId else settings.defaultSimSlotId,
            selectedMessageIds = selMsgs,
            isMultiSelectMode = multiMode,
            pendingDelayedSend = delayed,
            pendingAttachmentUri = attachment,
            composerText = text,
            scheduledMessages = scheduled,
            activeAutoForward = autoForward,
            deviceContacts = contacts
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ConversationUiState()
        )

    init {
        viewModelScope.launch {
            val conv = repo.getConversationById(conversationId)
            if (conv != null && !draftInitialized) {
                draftInitialized = true
                lastPersistedDraft = conv.draftText
                if (conv.draftText.isNotEmpty() && composerText.value.isEmpty()) {
                    composerText.value = conv.draftText
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.markConversationRead(conversationId)
        }
        viewModelScope.launch(Dispatchers.IO) {
            availableSims.value = container.smsProviderManager.getAvailableSims()
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.reconcileExpiredAutoForwardRules()
        }
    }

    fun loadContactsIfNeeded() {
        if (deviceContacts.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            deviceContacts.value = container.smsProviderManager.queryDeviceContacts()
        }
    }

    fun scheduleMessage(body: String, attachmentUri: Uri?, scheduledAtMillis: Long) {
        val conv = uiState.value.conversation ?: return
        val cleanBody = body.trim()
        if (cleanBody.isEmpty() && attachmentUri == null) return
        val subId = uiState.value.selectedSimId
        draftSaveJob?.cancel()
        composerText.value = ""
        pendingAttachment.value = null
        clearDraftInDb()
        viewModelScope.launch {
            repo.scheduleMessage(
                conversation = conv,
                body = cleanBody,
                attachmentUri = attachmentUri,
                subscriptionId = subId,
                scheduledAtMillis = scheduledAtMillis
            )
        }
    }

    fun cancelScheduledMessage(scheduledId: Long) {
        viewModelScope.launch {
            repo.cancelScheduledMessage(scheduledId)
        }
    }

    fun sendScheduledMessageNow(scheduledId: Long) {
        viewModelScope.launch {
            repo.sendScheduledMessageNow(scheduledId)
        }
    }

    fun saveAutoForwardRule(
        targetAddress: String,
        targetDisplayName: String,
        startAtMillis: Long,
        endAtMillis: Long,
        onComplete: (Result<Long>) -> Unit
    ) {
        val conv = uiState.value.conversation ?: return
        viewModelScope.launch {
            val res = repo.saveAutoForwardRule(
                conversation = conv,
                targetAddress = targetAddress,
                targetDisplayName = targetDisplayName,
                startAtMillis = startAtMillis,
                endAtMillis = endAtMillis
            )
            withContext(Dispatchers.Main) {
                onComplete(res)
            }
        }
    }

    fun stopAutoForwardForConversation() {
        viewModelScope.launch {
            repo.stopAutoForwardForConversation(conversationId)
        }
    }

    fun updateComposerText(value: String) {
        composerText.value = value
        scheduleDebouncedDraftSave(value)
    }

    private fun scheduleDebouncedDraftSave(value: String) {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(300L)
            persistDraftNow(value)
        }
    }

    private fun clearDraftInDb() {
        lastPersistedDraft = ""
        draftInitialized = true
        container.applicationScope.launch {
            repo.saveDraft(conversationId, "")
        }
    }

    private suspend fun persistDraftNow(value: String) {
        val normalized = if (value.isBlank()) "" else value
        if (normalized == lastPersistedDraft) return
        lastPersistedDraft = normalized
        draftInitialized = true
        repo.saveDraft(conversationId, normalized)
    }

    fun flushDraft() {
        draftSaveJob?.cancel()
        val current = composerText.value
        if (!draftInitialized && current.isEmpty()) return
        val normalized = if (current.isBlank()) "" else current
        if (normalized == lastPersistedDraft) return
        lastPersistedDraft = normalized
        container.applicationScope.launch {
            repo.saveDraft(conversationId, normalized)
        }
    }

    override fun onCleared() {
        draftSaveJob?.cancel()
        val current = composerText.value
        val shouldPersistDraft = !(!draftInitialized && current.isEmpty())
        val normalized = if (current.isBlank()) "" else current
        val needsDraftWrite = shouldPersistDraft && normalized != lastPersistedDraft
        if (needsDraftWrite) {
            lastPersistedDraft = normalized
        }
        container.applicationScope.launch {
            if (needsDraftWrite) {
                repo.saveDraft(conversationId, normalized)
            }
            repo.cleanupEmptyConversationIfNeeded(conversationId)
        }
        super.onCleared()
    }

    fun setAttachment(uri: Uri?) {
        pendingAttachment.value = uri
    }

    fun selectSim(subscriptionId: Int) {
        selectedSimId.value = subscriptionId
    }

    fun onSendClicked() {
        val conv = uiState.value.conversation ?: return
        val text = composerText.value.trim()
        val attach = pendingAttachment.value
        if (text.isEmpty() && attach == null) return

        val settings = uiState.value.settings
        val subId = uiState.value.selectedSimId

        draftSaveJob?.cancel()
        composerText.value = ""
        pendingAttachment.value = null
        clearDraftInDb()

        if (settings.delaySendingEnabled && settings.delaySendingSeconds > 0) {
            startDelayedSend(conv.address, conv.threadId, text, attach, subId, settings.delaySendingSeconds)
        } else {
            dispatchMessageNow(conv.address, conv.threadId, text, attach, subId)
        }
    }

    private fun startDelayedSend(
        address: String,
        threadId: Long?,
        body: String,
        attachmentUri: Uri?,
        subId: Int,
        seconds: Int
    ) {
        delayJob?.cancel()
        delayJob = viewModelScope.launch {
            for (rem in seconds downTo 1) {
                pendingDelayed.value = PendingDelayedSend(body, attachmentUri, subId, rem)
                delay(1000L)
            }
            pendingDelayed.value = null
            dispatchMessageNow(address, threadId, body, attachmentUri, subId)
        }
    }

    fun undoDelayedSend() {
        val current = pendingDelayed.value ?: return
        delayJob?.cancel()
        pendingDelayed.value = null
        composerText.value = current.body
        pendingAttachment.value = current.attachmentUri
        scheduleDebouncedDraftSave(current.body)
    }

    fun sendDelayedNow() {
        val current = pendingDelayed.value ?: return
        val conv = uiState.value.conversation ?: return
        delayJob?.cancel()
        pendingDelayed.value = null
        dispatchMessageNow(conv.address, conv.threadId, current.body, current.attachmentUri, current.subscriptionId)
    }

    private fun dispatchMessageNow(
        address: String,
        threadId: Long?,
        body: String,
        attachmentUri: Uri?,
        subId: Int
    ) {
        container.applicationScope.launch {
            if (attachmentUri != null) {
                repo.sendMms(address, body, attachmentUri, subId)
            } else {
                repo.sendSms(address, body, subId, threadId)
            }
        }
    }

    fun resendFailedMessage(messageId: Long) {
        container.applicationScope.launch {
            repo.resendFailedMessage(messageId)
        }
    }

    fun editFailedMessage(message: MessageEntity) {
        draftSaveJob?.cancel()
        composerText.value = message.body
        if (message.hasAttachments && !message.attachmentUri.isNullOrBlank()) {
            pendingAttachment.value = runCatching { Uri.parse(message.attachmentUri) }.getOrNull()
        }
        val normalized = if (message.body.isBlank()) "" else message.body
        lastPersistedDraft = normalized
        draftInitialized = true
        viewModelScope.launch {
            repo.saveDraft(conversationId, normalized)
            repo.deleteMessage(message.id, deleteConversationIfEmpty = false)
        }
    }

    fun deleteFailedMessage(messageId: Long) {
        viewModelScope.launch {
            repo.deleteMessage(messageId, deleteConversationIfEmpty = false)
        }
    }

    fun onMessageLongPress(id: Long) {
        val current = selectedMessageIds.value
        if (current.isEmpty() && !isMultiSelectMode.value) {
            selectedMessageIds.value = setOf(id)
        } else {
            isMultiSelectMode.value = true
            selectedMessageIds.value = current + id
        }
    }

    fun toggleMessageSelection(id: Long) {
        val current = selectedMessageIds.value.toMutableSet()
        if (isMultiSelectMode.value) {
            if (!current.add(id)) current.remove(id)
            selectedMessageIds.value = current
        } else {
            if (id in current && current.size == 1) {
                selectedMessageIds.value = emptySet()
            } else {
                selectedMessageIds.value = setOf(id)
            }
        }
    }

    fun toggleMultiSelectMode() {
        val next = !isMultiSelectMode.value
        isMultiSelectMode.value = next
        if (!next && selectedMessageIds.value.size > 1) {
            selectedMessageIds.value = setOf(selectedMessageIds.value.first())
        }
    }

    fun clearMessageSelection() {
        selectedMessageIds.value = emptySet()
        isMultiSelectMode.value = false
    }

    fun toggleMessageFavorite(messageId: Long) {
        val msg = uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        viewModelScope.launch {
            repo.setMessageFavorite(msg.id, !msg.isFavorite)
        }
    }

    fun favoriteSelected() {
        val ids = selectedMessageIds.value.toList()
        val msgs = uiState.value.messages.filter { it.id in ids }
        clearMessageSelection()
        viewModelScope.launch {
            msgs.forEach { repo.setMessageFavorite(it.id, !it.isFavorite) }
        }
    }

    fun hideSelectedMessages() {
        val ids = selectedMessageIds.value.toList()
        clearMessageSelection()
        viewModelScope.launch {
            ids.forEach { repo.setMessageHidden(it, true) }
        }
    }

    fun remindMessage(messageId: Long, delayMinutes: Long) {
        val conv = uiState.value.conversation ?: return
        val msg = uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        viewModelScope.launch {
            repo.scheduleMessageReminder(msg.id, conv.id, conv.displayName, msg.body, delayMinutes)
        }
    }

    fun remindSelected(delayMinutes: Long) {
        val conv = uiState.value.conversation ?: return
        val firstId = selectedMessageIds.value.firstOrNull() ?: return
        val msg = uiState.value.messages.firstOrNull { it.id == firstId } ?: return
        clearMessageSelection()
        viewModelScope.launch {
            repo.scheduleMessageReminder(msg.id, conv.id, conv.displayName, msg.body, delayMinutes)
        }
    }

    fun deleteSelectedMessages() {
        val ids = selectedMessageIds.value.toList()
        clearMessageSelection()
        viewModelScope.launch {
            ids.forEach { repo.deleteMessage(it, deleteConversationIfEmpty = false) }
        }
    }

    fun moveConversationToCategory(categoryId: Long?) {
        viewModelScope.launch {
            repo.moveConversationToCategory(conversationId, categoryId)
        }
    }

    fun saveSenderNotification(
        enabled: Boolean,
        muted: Boolean,
        ringtoneUri: String,
        showContent: Boolean
    ) {
        val conv = uiState.value.conversation ?: return
        viewModelScope.launch {
            repo.saveSenderNotification(
                SenderNotificationEntity(
                    normalizedAddress = conv.normalizedAddress,
                    displayAddress = conv.displayName,
                    notificationsEnabled = enabled,
                    isMuted = muted,
                    ringtoneUri = ringtoneUri,
                    showContent = showContent
                )
            )
        }
    }

    fun excludeFromAutoRules() {
        val conv = uiState.value.conversation ?: return
        viewModelScope.launch {
            repo.addExcludedSender(conv.address)
        }
    }

    fun blockSender() {
        val conv = uiState.value.conversation ?: return
        viewModelScope.launch {
            repo.blockSender(conv.address)
        }
    }

    class Factory(
        private val conversationId: Long,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConversationViewModel(conversationId, container) as T
        }
    }
}
