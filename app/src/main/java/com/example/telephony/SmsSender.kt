package com.example.telephony

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import com.example.core.preferences.AppPreferencesRepository
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.AutoReplyLogEntity
import com.example.notifications.NotificationHelper
import com.example.telephony.receiver.SmsStatusReceiver
import java.util.Calendar

/**
 * Outgoing SMS & Auto-Reply engine strictly enforcing Section ج.5:
 * 1. Resolve threadId with fallback
 * 2. Insert into Outbox (type=OUTBOX, status=-1)
 * 3. Record in Room
 * 4. Build PendingIntents for ACTION_SMS_SENT and (if enabled) ACTION_SMS_DELIVERED
 * 5. Send via SmsManager; catch synchronous failures and mark FAILED
 */
class SmsSender(
    private val context: Context,
    private val providerManager: SmsProviderManager,
    private val syncManager: MessageSyncManager,
    private val preferences: AppPreferencesRepository,
    private val db: AmarizeDatabase,
    private val notificationHelper: NotificationHelper? = null
) {

    fun resolveSmsManager(subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
                ?: @Suppress("DEPRECATION") SmsManager.getDefault()
            if (subscriptionId >= 0) base.createForSubscriptionId(subscriptionId) else base
        } else {
            @Suppress("DEPRECATION")
            if (subscriptionId >= 0) SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            else SmsManager.getDefault()
        }
    }

    suspend fun sendSms(
        address: String,
        body: String,
        subscriptionId: Int = -1,
        explicitThreadId: Long? = null
    ): ProviderReadResult<InsertResult> {
        if (address.isBlank() || body.isBlank()) {
            return ProviderReadResult.Failure("Address or body cannot be empty")
        }
        val settings = preferences.getSnapshot()
        val chosenSub = if (subscriptionId >= 0) subscriptionId else settings.defaultSimSlotId
        val now = System.currentTimeMillis()

        val insertRes = providerManager.insertOutgoingSms(
            address = address,
            body = body,
            dateMillis = now,
            subscriptionId = chosenSub,
            threadId = explicitThreadId
        )
        if (insertRes is ProviderReadResult.Failure) return insertRes
        val inserted = (insertRes as ProviderReadResult.Success).data

        val conversationId = syncManager.recordSingleSms(
            providerId = inserted.providerId,
            threadId = inserted.threadId,
            address = address,
            body = body,
            dateMillis = now,
            dateSentMillis = now,
            type = SmsBoxType.OUTBOX,
            status = DeliveryStatus.NONE,
            errorCode = 0,
            isRead = true,
            subscriptionId = chosenSub
        )

        val requestDelivery = settings.requestDeliveryReports
        val smsManager = resolveSmsManager(chosenSub)

        try {
            val parts = smsManager.divideMessage(body)
            val totalParts = parts.size.coerceAtLeast(1)
            val baseReqCode = (inserted.providerId and 0xFFFFFL) * 100L
            if (totalParts <= 1) {
                val sentPi = buildStatusPendingIntent(
                    action = SmsStatusReceiver.ACTION_SMS_SENT,
                    providerId = inserted.providerId,
                    requestCode = baseReqCode.toInt(),
                    partIndex = 0,
                    totalParts = 1
                )
                val deliveredPi = if (requestDelivery) {
                    buildStatusPendingIntent(
                        action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                        providerId = inserted.providerId,
                        requestCode = (baseReqCode + 50L).toInt(),
                        partIndex = 0,
                        totalParts = 1
                    )
                } else null
                smsManager.sendTextMessage(address, null, body, sentPi, deliveredPi)
            } else {
                val sentIntents = ArrayList<PendingIntent>(totalParts)
                val deliveredIntents = if (requestDelivery) ArrayList<PendingIntent>(totalParts) else null
                parts.indices.forEach { index ->
                    sentIntents.add(
                        buildStatusPendingIntent(
                            action = SmsStatusReceiver.ACTION_SMS_SENT,
                            providerId = inserted.providerId,
                            requestCode = (baseReqCode + index).toInt(),
                            partIndex = index,
                            totalParts = totalParts
                        )
                    )
                    if (deliveredIntents != null) {
                        deliveredIntents.add(
                            buildStatusPendingIntent(
                                action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                                providerId = inserted.providerId,
                                requestCode = (baseReqCode + 50L + index).toInt(),
                                partIndex = index,
                                totalParts = totalParts
                            )
                        )
                    }
                }
                smsManager.sendMultipartTextMessage(address, null, parts, sentIntents, deliveredIntents)
            }
        } catch (e: Exception) {
            // Synchronous failure: mark FAILED immediately in Provider & Room
            val errCode = SmsManager.RESULT_ERROR_GENERIC_FAILURE
            providerManager.updateSmsType(inserted.providerId, SmsBoxType.FAILED, errCode)
            syncManager.updateOutgoingSmsType(inserted.providerId, SmsBoxType.FAILED, errCode)
            if (conversationId != null && conversationId > 0L) {
                val recipientName = db.conversationDao().getById(conversationId)?.displayName?.ifBlank { address } ?: address
                notificationHelper?.showSendFailedNotification(conversationId, recipientName, body)
            }
            return ProviderReadResult.Failure("Send failed synchronously: ${e.message}", e)
        }

        return insertRes
    }

    /**
     * Evaluates Auto-Reply rules for an incoming SMS while preventing spam loops and respecting
     * Default SMS App role, blocked senders, shortcodes/alphanumeric IDs, schedule, and cooldown.
     */
    suspend fun evaluateAndSendAutoReply(incomingAddress: String, isBlocked: Boolean) {
        if (isBlocked) return
        if (!providerManager.isDefaultSmsApp() || !providerManager.hasSendSmsPermission()) return
        // Never auto-reply to alphanumeric Sender IDs or shortcodes (< 7 digits)
        if (incomingAddress.any { it.isLetter() } || incomingAddress.count(Char::isDigit) < 7) return

        val settings = preferences.getSnapshot()
        if (!settings.autoReplyEnabled || settings.autoReplyMessage.isBlank()) return
        if (settings.autoReplyScheduleEnabled && !isWithinSchedule(settings.autoReplyStartHour, settings.autoReplyEndHour)) {
            return
        }

        val norm = SmartMessageAnalyzer.normalizeAddress(incomingAddress)
        val now = System.currentTimeMillis()
        val lastReply = db.autoReplyLogDao().getLastReply(norm)
        val cooldownMillis = settings.autoReplyCooldownMinutes.coerceAtLeast(1) * 60_000L
        if (lastReply != null && (now - lastReply.lastRepliedAtMillis) < cooldownMillis) {
            return
        }

        db.autoReplyLogDao().recordReply(AutoReplyLogEntity(norm, now))
        sendSms(address = incomingAddress, body = settings.autoReplyMessage)
    }

    private fun isWithinSchedule(startHour: Int, endHour: Int): Boolean {
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) {
            currentHour in startHour until endHour
        } else {
            currentHour >= startHour || currentHour < endHour
        }
    }

    private fun buildStatusPendingIntent(
        action: String,
        providerId: Long,
        requestCode: Int,
        partIndex: Int,
        totalParts: Int
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
            putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, partIndex)
            putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, totalParts)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}
