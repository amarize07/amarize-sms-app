package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.preferences.AppSettings
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.ConversationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeCategoryFilter {
    data object All : HomeCategoryFilter
    data class Custom(val categoryId: Long) : HomeCategoryFilter
    data object Archived : HomeCategoryFilter
    data object Favorites : HomeCategoryFilter
}

data class HomeUiState(
    val conversations: List<ConversationEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val selectedFilter: HomeCategoryFilter = HomeCategoryFilter.All,
    val selectedIds: Set<Long> = emptySet(),
    val settings: AppSettings = AppSettings(),
    val isSyncing: Boolean = false,
    val isDefaultSmsApp: Boolean = false,
    val hasRequiredPermissions: Boolean = false,
    val roleCheckCompleted: Boolean = true,
    val unreadCountByCategory: Map<Long, Int> = emptyMap(),
    val totalUnreadCount: Int = 0,
    val hasArchivedConversations: Boolean = false
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val repo = container.repository
    private val selectedFilter = MutableStateFlow<HomeCategoryFilter>(HomeCategoryFilter.All)
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val initialRoleAndPerm = readRoleAndPermissions()
    private val roleAndPermState = MutableStateFlow(initialRoleAndPerm)

    val uiState: StateFlow<HomeUiState> = combine(
        repo.conversations,
        repo.categories,
        container.preferencesRepository.settingsFlow,
        selectedFilter,
        selectedIds,
        repo.isSyncing,
        roleAndPermState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allConvs = values[0] as List<ConversationEntity>
        @Suppress("UNCHECKED_CAST")
        val allCats = values[1] as List<CategoryEntity>
        val settings = values[2] as AppSettings
        val filter = values[3] as HomeCategoryFilter
        @Suppress("UNCHECKED_CAST")
        val selected = values[4] as Set<Long>
        val syncing = values[5] as Boolean
        @Suppress("UNCHECKED_CAST")
        val rolePerms = values[6] as Pair<Boolean, Boolean>

        val nonVaultConvs = allConvs.filter { !it.isHiddenInVault }
        val activeNonVaultConvs = nonVaultConvs.filter { !it.isArchived }
        val archivedNonVaultConvs = nonVaultConvs.filter { it.isArchived }
        val hasArchived = archivedNonVaultConvs.isNotEmpty()
        val effectiveFilter = if (filter == HomeCategoryFilter.Archived && !hasArchived) {
            HomeCategoryFilter.All
        } else {
            filter
        }
        val unreadByCat = HashMap<Long, Int>()
        var totalUnread = 0
        for (conv in activeNonVaultConvs) {
            totalUnread += conv.unreadCount
            val catId = conv.categoryId
            if (catId != null) {
                unreadByCat[catId] = (unreadByCat[catId] ?: 0) + conv.unreadCount
            }
        }

        val filtered = when (effectiveFilter) {
            HomeCategoryFilter.All -> activeNonVaultConvs
            HomeCategoryFilter.Archived -> archivedNonVaultConvs
            HomeCategoryFilter.Favorites -> activeNonVaultConvs
            is HomeCategoryFilter.Custom -> {
                val targetCat = allCats.firstOrNull { it.id == effectiveFilter.categoryId }
                if (targetCat?.isHiddenVault == true) {
                    allConvs.filter { it.isHiddenInVault }
                } else {
                    activeNonVaultConvs.filter { it.categoryId == effectiveFilter.categoryId }
                }
            }
        }

        val visibleCategories = allCats.filter { cat ->
            if (cat.isHiddenVault) {
                settings.hiddenBoxVisible && settings.showHiddenVaultInHomeBar
            } else {
                true
            }
        }.map { cat ->
            if (cat.isHiddenVault) cat.copy(name = settings.hiddenBoxName) else cat
        }

        HomeUiState(
            conversations = filtered,
            categories = visibleCategories,
            selectedFilter = effectiveFilter,
            selectedIds = selected,
            settings = settings,
            isSyncing = syncing,
            isDefaultSmsApp = rolePerms.first,
            hasRequiredPermissions = rolePerms.second,
            roleCheckCompleted = true,
            unreadCountByCategory = unreadByCat,
            totalUnreadCount = totalUnread,
            hasArchivedConversations = hasArchived
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HomeUiState(
                isDefaultSmsApp = initialRoleAndPerm.first,
                hasRequiredPermissions = initialRoleAndPerm.second,
                roleCheckCompleted = true
            )
        )

    private fun readRoleAndPermissions(): Pair<Boolean, Boolean> {
        val isDefault = container.smsProviderManager.isDefaultSmsApp()
        val hasPerms = container.smsProviderManager.hasReadSmsPermission() &&
            container.smsProviderManager.hasSendSmsPermission()
        return isDefault to hasPerms
    }

    fun refreshRoleAndPermissions(triggerSync: Boolean = true) {
        val updated = readRoleAndPermissions()
        if (roleAndPermState.value != updated) {
            roleAndPermState.value = updated
        }
        if (triggerSync) {
            syncOnResume()
        }
    }

    fun syncOnResume() {
        viewModelScope.launch(Dispatchers.IO) {
            container.syncCoordinator.registerContentObservers()
            repo.syncOnResume()
        }
    }

    fun syncNow() {
        if (uiState.value.isSyncing) return
        viewModelScope.launch(Dispatchers.IO) {
            repo.syncNow()
        }
    }

    fun selectFilter(filter: HomeCategoryFilter) {
        selectedFilter.value = filter
        selectedIds.value = emptySet()
    }

    fun toggleSelection(conversationId: Long) {
        val current = selectedIds.value.toMutableSet()
        if (!current.add(conversationId)) current.remove(conversationId)
        selectedIds.value = current
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun pinSelected(pin: Boolean) = runOnSelected { id -> repo.setConversationPinned(id, pin) }
    fun archiveSelected(archive: Boolean) = runOnSelected { id -> repo.setConversationArchived(id, archive) }
    fun muteSelected(mute: Boolean) = runOnSelected { id -> repo.setConversationMuted(id, mute) }
    fun hideSelectedInVault() = runOnSelected { id -> repo.moveConversationToHiddenVault(id, true) }
    fun moveSelectedToCategory(categoryId: Long?) = runOnSelected { id ->
        repo.moveConversationToCategory(id, categoryId)
    }

    fun blockSelected() = viewModelScope.launch {
        val convs = uiState.value.conversations.filter { it.id in selectedIds.value }
        convs.forEach { repo.blockSender(it.address) }
        selectedIds.value = emptySet()
    }

    fun deleteSelected() = runOnSelected { id -> repo.deleteConversation(id) }

    fun markSelectedRead() = runOnSelected { id -> repo.markConversationRead(id) }

    private fun runOnSelected(block: suspend (Long) -> Unit) {
        val targets = selectedIds.value.toList()
        selectedIds.value = emptySet()
        viewModelScope.launch {
            targets.forEach { block(it) }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(container) as T
        }
    }
}
