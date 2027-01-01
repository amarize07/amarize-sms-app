package com.example.telephony

import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.ExcludedSenderEntity
import com.example.data.local.db.RuleMatchType

/**
 * Evaluates user-defined auto-categorization rules while enforcing:
 * - Excluded senders are never auto-categorized
 * - Manual category assignments are respected and never overwritten automatically
 * - Strict Single-Category Rule: a conversation belongs to at most ONE categoryId
 */
object CategoryRuleEngine {

    fun matchCategoryForMessage(
        address: String,
        body: String,
        rules: List<CategoryRuleEntity>,
        excludedSenders: List<ExcludedSenderEntity>,
        categoriesById: Map<Long, CategoryEntity>,
        displayName: String = ""
    ): CategoryEntity? {
        val normAddress = SmartMessageAnalyzer.normalizeAddress(address)
        if (excludedSenders.any { SmartMessageAnalyzer.matchesAddress(it.normalizedAddress, normAddress) }) {
            return null
        }

        for (rule in rules) {
            if (!rule.isEnabled) continue
            val pattern = rule.pattern.trim()
            if (pattern.isEmpty()) continue
            val digitPattern = pattern.filter { it.isDigit() || it == '+' }
            val matched = when (runCatching { RuleMatchType.valueOf(rule.matchType) }.getOrNull()) {
                RuleMatchType.SENDER_NUMBER,
                RuleMatchType.SENDER_ID -> {
                    SmartMessageAnalyzer.matchesAddress(address, pattern) ||
                        (digitPattern.isNotEmpty() && normAddress.contains(digitPattern, ignoreCase = true)) ||
                        address.contains(pattern, ignoreCase = true) ||
                        (displayName.isNotBlank() && displayName.contains(pattern, ignoreCase = true))
                }
                RuleMatchType.MESSAGE_TEXT -> body.contains(pattern, ignoreCase = true)
                null -> false
            }
            if (matched) {
                val category = categoriesById[rule.categoryId]
                if (category != null) return category
            }
        }
        return null
    }

    fun shouldApplyAutoRuleToConversation(conversation: ConversationEntity): Boolean {
        return !conversation.isManualCategory
    }
}
