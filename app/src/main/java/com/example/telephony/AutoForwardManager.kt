package com.example.telephony

import com.example.core.preferences.AppPreferencesRepository
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.AutoForwardStopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Evaluates per-conversation Auto-Forward rules upon incoming messages,
 * enforcing:
 * - Hard maximum duration of 3 months (respecting user preference 1..3 months)
 * - Hard maximum message cap of 500 per chat (respecting user preference 50..500, default 50)
 * - Self-loop and ping-pong forwarding protection
 * - Automatic expiration and status logging for Forwarding History
 */
class AutoForwardManager(
    private val db: AmarizeDatabase,
    private val providerManager: SmsProviderManager,
    private val preferences: AppPreferencesRepository,
    private val smsSender: SmsSender
) {
    companion object {
        const val HARD_MAX_MONTHS = 3
        const val HARD_MAX_MESSAGES = 500
        const val DEFAULT_MAX_MESSAGES = 50
        private const val FORWARD_PREFIX = "[Fwd:"

        fun addMonths(startMillis: Long, months: Int): Long {
            val capped = months.coerceIn(1, HARD_MAX_MONTHS)
            val cal = Calendar.getInstance().apply {
                timeInMillis = startMillis
                add(Calendar.MONTH, capped)
            }
            return cal.timeInMillis
        }

        fun computeRemainingDaysAndHours(endAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
            val diff = (endAtMillis - nowMillis).coerceAtLeast(0L)
            val totalHours = diff / (60L * 60L * 1000L)
            val days = totalHours / 24L
            val hours = totalHours % 24L
            return days to hours
        }
    }

    suspend fun expireDueRules(nowMillis: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val settings = preferences.getSnapshot()
        val cappedMonths = settings.autoForwardMaxDurationMonths.coerceIn(1, HARD_MAX_MONTHS)
        val activeRules = db.autoForwardDao().getActiveOnce()
        for (rule in activeRules) {
            val maxAllowedEnd = minOf(rule.endAtMillis, addMonths(rule.startAtMillis, cappedMonths))
            val effectiveLimit = minOf(rule.maxMessagesLimit, settings.autoForwardMaxMessagesPerChat)
                .coerceIn(1, HARD_MAX_MESSAGES)
            when {
                nowMillis >= maxAllowedEnd -> {
                    db.autoForwardDao().stopRule(rule.id, maxAllowedEnd, AutoForwardStopReason.EXPIRED)
                }
                rule.forwardedCount >= effectiveLimit -> {
                    db.autoForwardDao().stopRule(rule.id, nowMillis, AutoForwardStopReason.LIMIT_REACHED)
                }
            }
        }
    }

    suspend fun evaluateAndForwardIncomingSms(
        conversationId: Long,
        sourceAddress: String,
        sourceDisplayName: String,
        body: String,
        isBlocked: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        if (isBlocked || body.isBlank()) return@withContext
        if (!providerManager.isDefaultSmsApp() || !providerManager.hasSendSmsPermission()) return@withContext

        val normSource = SmartMessageAnalyzer.normalizeAddress(sourceAddress)
        if (normSource.isBlank()) return@withContext

        val matchingRules = db.autoForwardDao().getActiveMatching(conversationId, normSource)
        if (matchingRules.isEmpty()) return@withContext

        val settings = preferences.getSnapshot()
        val cappedMonths = settings.autoForwardMaxDurationMonths.coerceIn(1, HARD_MAX_MONTHS)
        val allActive = db.autoForwardDao().getActiveOnce()

        for (rule in matchingRules) {
            val hardEndMillis = minOf(rule.endAtMillis, addMonths(rule.startAtMillis, cappedMonths))
            if (nowMillis >= hardEndMillis) {
                db.autoForwardDao().stopRule(rule.id, hardEndMillis, AutoForwardStopReason.EXPIRED)
                continue
            }

            val effectiveLimit = minOf(rule.maxMessagesLimit, settings.autoForwardMaxMessagesPerChat)
                .coerceIn(1, HARD_MAX_MESSAGES)
            if (rule.forwardedCount >= effectiveLimit) {
                db.autoForwardDao().stopRule(rule.id, nowMillis, AutoForwardStopReason.LIMIT_REACHED)
                continue
            }

            if (nowMillis < rule.startAtMillis) {
                continue
            }

            // Self-loop guard
            if (rule.targetNormalizedAddress.isBlank() || rule.targetNormalizedAddress == normSource) {
                continue
            }

            // Ping-pong guard: if message already carries our forwarding tag and target has an active rule back
            val hasReverseRule = allActive.any {
                it.sourceNormalizedAddress == rule.targetNormalizedAddress &&
                    it.targetNormalizedAddress == normSource
            }
            if (hasReverseRule && body.startsWith(FORWARD_PREFIX)) {
                continue
            }

            val senderHeader = if (sourceDisplayName.isNotBlank() && sourceDisplayName != sourceAddress) {
                "$sourceDisplayName ($sourceAddress)"
            } else {
                sourceAddress
            }
            val forwardedBody = "$FORWARD_PREFIX $senderHeader]\n$body"

            val res = smsSender.sendSms(
                address = rule.targetAddress,
                body = forwardedBody
            )
            if (res is ProviderReadResult.Success) {
                db.autoForwardDao().incrementForwardedCount(rule.id)
                val newCount = db.autoForwardDao().getById(rule.id)?.forwardedCount ?: (rule.forwardedCount + 1)
                if (newCount >= effectiveLimit) {
                    db.autoForwardDao().stopRule(rule.id, System.currentTimeMillis(), AutoForwardStopReason.LIMIT_REACHED)
                }
            }
        }
    }
}
