package com.example.telephony.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.AmarizeApplication
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import com.example.telephony.SyncPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles SMS/MMS send and delivery PendingIntent results strictly separating TYPE vs STATUS vs ERROR_CODE.
 * Reads BroadcastReceiver resultCode BEFORE calling goAsync() so mPendingResult is still populated.
 */
class SmsStatusReceiver : BroadcastReceiver() {

    private data class MultipartState(
        val totalParts: Int,
        var receivedParts: Int = 0,
        var anyFailed: Boolean = false,
        var firstErrorCode: Int = 0,
        var notifiedFailure: Boolean = false
    )

    companion object {
        const val ACTION_SMS_SENT = "com.example.action.SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.action.SMS_DELIVERED"
        const val ACTION_MMS_SENT = "com.example.action.MMS_SENT"
        const val EXTRA_PROVIDER_ID = "extra_provider_id"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_TOTAL_PARTS = "extra_total_parts"

        private val multipartStates = ConcurrentHashMap<Long, MultipartState>()
        private val deliveryMultipartStates = ConcurrentHashMap<Long, MultipartState>()

        internal fun resetMultipartTrackingForTest() {
            multipartStates.clear()
            deliveryMultipartStates.clear()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val providerId = intent.getLongExtra(EXTRA_PROVIDER_ID, -1L)
        if (providerId <= 0L) return

        // CRITICAL: Read resultCode BEFORE goAsync() — goAsync() clears BroadcastReceiver.mPendingResult
        // which would otherwise make resultCode always return 0 (RESULT_CANCELED) -> false FAILED status!
        val actualResultCode = resultCode
        val totalParts = intent.getIntExtra(EXTRA_TOTAL_PARTS, 1).coerceAtLeast(1)
        val hasErrorCodeExtra = intent.hasExtra("errorCode")
        val errorCode = if (actualResultCode == Activity.RESULT_OK) {
            0
        } else if (hasErrorCodeExtra) {
            intent.getIntExtra("errorCode", actualResultCode)
        } else {
            actualResultCode
        }

        val app = context.applicationContext as? AmarizeApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = app.container
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        val isPartOk = actualResultCode == Activity.RESULT_OK
                        var shouldUpdateDb = true
                        var finalType = if (isPartOk) SmsBoxType.SENT else SmsBoxType.FAILED
                        var finalErrCode = errorCode
                        var shouldNotifyFailure = !isPartOk

                        if (totalParts > 1) {
                            val state = multipartStates.computeIfAbsent(providerId) { MultipartState(totalParts) }
                            synchronized(state) {
                                state.receivedParts += 1
                                if (!isPartOk) {
                                    state.anyFailed = true
                                    if (state.firstErrorCode == 0) state.firstErrorCode = errorCode
                                    finalType = SmsBoxType.FAILED
                                    finalErrCode = state.firstErrorCode
                                    shouldUpdateDb = true
                                    shouldNotifyFailure = !state.notifiedFailure
                                    state.notifiedFailure = true
                                } else if (state.anyFailed) {
                                    // Never overwrite an earlier part failure with SENT
                                    shouldUpdateDb = false
                                    shouldNotifyFailure = false
                                } else if (state.receivedParts < state.totalParts) {
                                    // Wait for remaining parts before marking SENT
                                    shouldUpdateDb = false
                                    shouldNotifyFailure = false
                                } else {
                                    finalType = SmsBoxType.SENT
                                    finalErrCode = 0
                                    shouldUpdateDb = true
                                    shouldNotifyFailure = false
                                }
                                if (state.receivedParts >= state.totalParts) {
                                    multipartStates.remove(providerId)
                                }
                            }
                        }

                        if (shouldUpdateDb) {
                            // Also guard against a previous part failure across process restarts
                            val currentRoomMsg = container.database.messageDao().getByProviderKey(providerId, isMms = false)
                            if (finalType == SmsBoxType.SENT && currentRoomMsg?.type == SmsBoxType.FAILED) {
                                return@launch
                            }
                            container.smsProviderManager.updateSmsType(providerId, finalType, finalErrCode)
                            container.messageSyncManager.updateOutgoingSmsType(providerId, finalType, finalErrCode)

                            if (shouldNotifyFailure && finalType == SmsBoxType.FAILED) {
                                val msg = currentRoomMsg ?: container.database.messageDao().getByProviderKey(providerId, isMms = false)
                                if (msg != null) {
                                    val conv = container.database.conversationDao().getById(msg.conversationId)
                                    val recipient = conv?.displayName?.ifBlank { msg.address } ?: msg.address
                                    container.notificationHelper.showSendFailedNotification(
                                        conversationId = msg.conversationId,
                                        recipientName = recipient,
                                        messageBody = msg.body
                                    )
                                }
                            }
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        val isPartOk = actualResultCode == Activity.RESULT_OK
                        var shouldUpdateDb = true
                        var finalStatus = if (isPartOk) DeliveryStatus.COMPLETE else DeliveryStatus.FAILED
                        var finalErrCode = if (isPartOk) 0 else errorCode

                        if (totalParts > 1) {
                            val state = deliveryMultipartStates.computeIfAbsent(providerId) { MultipartState(totalParts) }
                            synchronized(state) {
                                state.receivedParts += 1
                                if (!isPartOk) {
                                    state.anyFailed = true
                                    if (state.firstErrorCode == 0) state.firstErrorCode = errorCode
                                    finalStatus = DeliveryStatus.FAILED
                                    finalErrCode = state.firstErrorCode
                                    shouldUpdateDb = true
                                } else if (state.anyFailed) {
                                    shouldUpdateDb = false
                                } else if (state.receivedParts < state.totalParts) {
                                    shouldUpdateDb = false
                                } else {
                                    finalStatus = DeliveryStatus.COMPLETE
                                    finalErrCode = 0
                                    shouldUpdateDb = true
                                }
                                if (state.receivedParts >= state.totalParts) {
                                    deliveryMultipartStates.remove(providerId)
                                }
                            }
                        }

                        if (shouldUpdateDb) {
                            val currentRoomMsg = container.database.messageDao().getByProviderKey(providerId, isMms = false)
                            if (finalStatus == DeliveryStatus.COMPLETE && currentRoomMsg?.status == DeliveryStatus.FAILED) {
                                return@launch
                            }
                            // Never mutate TYPE on delivery report!
                            container.smsProviderManager.updateSmsDeliveryStatus(providerId, finalStatus, finalErrCode)
                            container.messageSyncManager.updateSmsDeliveryStatus(providerId, finalStatus, finalErrCode)
                        }
                    }

                    ACTION_MMS_SENT -> {
                        val isOk = actualResultCode == Activity.RESULT_OK
                        val newBox = if (isOk) {
                            Telephony.Mms.MESSAGE_BOX_SENT
                        } else {
                            Telephony.Mms.MESSAGE_BOX_FAILED
                        }
                        val newType = if (isOk) SmsBoxType.SENT else SmsBoxType.FAILED
                        container.smsProviderManager.updateMmsBox(providerId, newBox)
                        container.messageSyncManager.updateOutgoingMmsType(providerId, newType, errorCode)
                        container.syncCoordinator.requestDebouncedSync(SyncPriority.LIVE_RECEIVE)
                        if (!isOk) {
                            val msg = container.database.messageDao().getByProviderKey(providerId, isMms = true)
                            if (msg != null) {
                                val conv = container.database.conversationDao().getById(msg.conversationId)
                                val recipient = conv?.displayName?.ifBlank { msg.address } ?: msg.address
                                container.notificationHelper.showSendFailedNotification(
                                    conversationId = msg.conversationId,
                                    recipientName = recipient,
                                    messageBody = msg.body
                                )
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
