package com.example.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MessageEntity
import com.example.telephony.SmsBoxType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class DirectionFilter { ALL, RECEIVED, SENT }
enum class ReadFilter { ALL, UNREAD, READ }
enum class VisibilityFilter { ALL, VISIBLE_ONLY, HIDDEN_ONLY }

data class SearchFilterState(
    val query: String = "",
    val senderQuery: String = "",
    val categoryId: Long? = null, // Matches main or sub-category
    val dateFromMillis: Long? = null,
    val dateToMillis: Long? = null,
    val direction: DirectionFilter = DirectionFilter.ALL,
    val readFilter: ReadFilter = ReadFilter.ALL,
    val hasAttachmentsOnly: Boolean = false,
    val hasLinksOnly: Boolean = false,
    val visibility: VisibilityFilter = VisibilityFilter.ALL,
    val otpOnly: Boolean = false
) {
    fun hasAnyFilterActive(): Boolean {
        return query.isNotBlank() ||
            senderQuery.isNotBlank() ||
            categoryId != null ||
            dateFromMillis != null ||
            dateToMillis != null ||
            direction != DirectionFilter.ALL ||
            readFilter != ReadFilter.ALL ||
            hasAttachmentsOnly ||
            hasLinksOnly ||
            visibility != VisibilityFilter.ALL ||
            otpOnly
    }
}

data class SearchResultItem(
    val message: MessageEntity,
    val conversation: ConversationEntity?,
    val category: CategoryEntity?
)

data class SearchUiState(
    val filters: SearchFilterState = SearchFilterState(),
    val categories: List<CategoryEntity> = emptyList(),
    val results: List<SearchResultItem> = emptyList()
)

class SearchViewModel(container: AppContainer) : ViewModel() {

    private val repo = container.repository
    private val filterState = MutableStateFlow(SearchFilterState())

    val uiState: StateFlow<SearchUiState> = combine(
        filterState,
        repo.allMessages,
        repo.conversations,
        repo.categories
    ) { filters, messages, conversations, categories ->
        val convMap = conversations.associateBy { it.id }
        val catMap = categories.associateBy { it.id }

        // Collect selected category + its subcategories
        val matchingCatIds: Set<Long>? = filters.categoryId?.let { targetId ->
            val subIds = categories.filter { it.parentCategoryId == targetId }.map { it.id }
            (subIds + targetId).toSet()
        }

        val results = if (!filters.hasAnyFilterActive()) {
            emptyList()
        } else {
            messages.mapNotNull { msg ->
                val conv = convMap[msg.conversationId]
                val cat = conv?.categoryId?.let { catMap[it] }

                // Text search (merged with all filters)
                if (filters.query.isNotBlank()) {
                    val q = filters.query.trim()
                    val matchText = msg.body.contains(q, ignoreCase = true) ||
                        msg.address.contains(q, ignoreCase = true) ||
                        (conv?.displayName?.contains(q, ignoreCase = true) == true)
                    if (!matchText) return@mapNotNull null
                }

                // Sender / contact filter
                if (filters.senderQuery.isNotBlank()) {
                    val sq = filters.senderQuery.trim()
                    val matchSender = msg.address.contains(sq, ignoreCase = true) ||
                        SmartMessageAnalyzer.matchesAddress(msg.address, sq) ||
                        (conv?.displayName?.contains(sq, ignoreCase = true) == true)
                    if (!matchSender) return@mapNotNull null
                }

                // Category (Main or Sub-category)
                if (matchingCatIds != null) {
                    if (conv?.categoryId !in matchingCatIds) return@mapNotNull null
                }

                // Date range
                if (filters.dateFromMillis != null && msg.dateMillis < filters.dateFromMillis) {
                    return@mapNotNull null
                }
                if (filters.dateToMillis != null && msg.dateMillis > filters.dateToMillis) {
                    return@mapNotNull null
                }

                // Received vs Sent
                when (filters.direction) {
                    DirectionFilter.RECEIVED -> if (msg.type != SmsBoxType.INBOX) return@mapNotNull null
                    DirectionFilter.SENT -> if (msg.type == SmsBoxType.INBOX) return@mapNotNull null
                    DirectionFilter.ALL -> Unit
                }

                // Read vs Unread
                when (filters.readFilter) {
                    ReadFilter.READ -> if (!msg.isRead) return@mapNotNull null
                    ReadFilter.UNREAD -> if (msg.isRead) return@mapNotNull null
                    ReadFilter.ALL -> Unit
                }

                // Attachments
                if (filters.hasAttachmentsOnly && !msg.hasAttachments) return@mapNotNull null

                // Links
                if (filters.hasLinksOnly && !msg.hasLinks) return@mapNotNull null

                // Hidden vs Visible
                val isHiddenAnywhere = msg.isHidden || (conv?.isHiddenInVault == true)
                when (filters.visibility) {
                    VisibilityFilter.VISIBLE_ONLY -> if (isHiddenAnywhere) return@mapNotNull null
                    VisibilityFilter.HIDDEN_ONLY -> if (!isHiddenAnywhere) return@mapNotNull null
                    VisibilityFilter.ALL -> Unit
                }

                // OTP quick filter
                if (filters.otpOnly && msg.otpCode.isNullOrBlank()) return@mapNotNull null

                SearchResultItem(msg, conv, cat)
            }.take(250)
        }

        SearchUiState(
            filters = filters,
            categories = categories,
            results = results
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState()
    )

    fun updateFilters(transform: (SearchFilterState) -> SearchFilterState) {
        filterState.value = transform(filterState.value)
    }

    fun clearFilters() {
        filterState.value = SearchFilterState()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(container) as T
        }
    }
}
