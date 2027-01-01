package com.example.telephony.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.AmarizeApplication
import com.example.core.smart.SmartMessageAnalyzer
import com.example.telephony.DeliveryStatus
import com.example.telephony.ProviderReadResult
import com.example.telephony.SmsBoxType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Incoming SMS BroadcastReceiver (Section ج.4):
 * Receives SMS_DELIVER_ACTION -> merges multipart PDUs -> inserts ONCE into Provider ->
 * syncs to Room -> applies auto-categorization -> checks block/mute/hidden -> notifies -> evaluates Auto-Reply.
 */
class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? AmarizeApplication ?: run {
            pendingResult.finish()
            return
        }

        val sender = messages.first().originatingAddress.orEmpty()
        val fullBody = messages.joinToString(separator = "") { it.messageBody.orEmpty() }
        val timestamp = messages.first().timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val subId = intent.getIntExtra(
            "subscription",
            intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                val normAddress = SmartMessageAnalyzer.normalizeAddress(sender)
                val isBlocked = container.database.blockedSenderDao().isBlocked(normAddress)

                // Insert once into Telephony Provider (Inbox)
                val insertRes = container.smsProviderManager.insertIncomingSms(
                    address = sender,
                    body = fullBody,
                    dateMillis = timestamp,
                    subscriptionId = subId,
                    isRead = isBlocked
                )

                if (insertRes is ProviderReadResult.Success) {
                    val inserted = insertRes.data
                    val convId = container.messageSyncManager.recordSingleSms(
                        providerId = inserted.providerId,
                        threadId = inserted.threadId,
                        address = sender,
                        body = fullBody,
                        dateMillis = timestamp,
                        dateSentMillis = timestamp,
                        type = SmsBoxType.INBOX,
                        status = DeliveryStatus.NONE,
                        errorCode = 0,
                        isRead = isBlocked,
                        subscriptionId = subId
                    )

                    if (!isBlocked && convId != null) {
                        val conv = container.database.conversationDao().getById(convId)
                        if (conv != null) {
                            val settings = container.preferencesRepository.getSnapshot()
                            val category = conv.categoryId?.let { container.database.categoryDao().getById(it) }
                            val senderNotif = container.database.senderNotificationDao().getByAddress(normAddress)
                            val policy = container.notificationHelper.resolvePolicy(
                                global = settings,
                                category = category,
                                sender = senderNotif,
                                conversation = conv
                            )
                            val otp = if (settings.otpDetectionEnabled) {
                                SmartMessageAnalyzer.extractOtp(fullBody)
                            } else null
                            container.notificationHelper.showIncomingMessageNotification(
                                conversation = conv,
                                senderDisplayName = conv.displayName,
                                messageBody = fullBody,
                                otpCode = otp,
                                policy = policy
                            )

                            // Evaluate per-chat Auto-Forward rules
                            container.autoForwardManager.evaluateAndForwardIncomingSms(
                                conversationId = conv.id,
                                sourceAddress = sender,
                                sourceDisplayName = conv.displayName,
                                body = fullBody,
                                isBlocked = isBlocked,
                                nowMillis = System.currentTimeMillis()
                            )
                        }
                    }

                    // Evaluate Auto-Reply
                    container.smsSender.evaluateAndSendAutoReply(sender, isBlocked)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
