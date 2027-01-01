package com.example.telephony

import android.net.Uri

/**
 * Typed results instead of throwing exceptions across provider boundaries (Section ج.10).
 */
sealed class ProviderReadResult<out T> {
    data class Success<T>(val data: T, val isCompleteRead: Boolean = true) : ProviderReadResult<T>()
    data class Failure(val reason: String, val throwable: Throwable? = null) : ProviderReadResult<Nothing>()
}

/**
 * Strict separation of Message Box TYPE vs Network Delivery STATUS (Section ج.2).
 */
object SmsBoxType {
    const val INBOX = 1
    const val SENT = 2
    const val DRAFT = 3
    const val OUTBOX = 4
    const val FAILED = 5
    const val QUEUED = 6
}

object DeliveryStatus {
    const val NONE = -1
    const val COMPLETE = 0
    const val PENDING = 64
    const val FAILED = 128
}

data class ProviderSmsRecord(
    val providerId: Long,
    val threadId: Long?,
    val address: String,
    val body: String,
    val dateMillis: Long,
    val dateSentMillis: Long,
    val type: Int,
    val status: Int,
    val errorCode: Int,
    val isRead: Boolean,
    val subscriptionId: Int
)

data class ProviderMmsPart(
    val partId: Long,
    val contentType: String,
    val text: String?,
    val dataUri: Uri?,
    val localCachedUri: String?,
    val sizeBytes: Long
)

data class ProviderMmsRecord(
    val providerId: Long,
    val threadId: Long?,
    val address: String,
    val bodyText: String,
    val dateMillis: Long,
    val dateSentMillis: Long,
    val msgBoxType: Int, // Mapped to SmsBoxType equivalents
    val isRead: Boolean,
    val subscriptionId: Int,
    val parts: List<ProviderMmsPart>
)

data class InsertResult(
    val uri: Uri?,
    val providerId: Long,
    val threadId: Long?
)

data class QuickSignature(
    val smsCount: Int,
    val maxSmsId: Long,
    val mmsCount: Int,
    val maxMmsId: Long,
    val unreadCount: Int
)

data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String
)
