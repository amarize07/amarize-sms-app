package com.example.telephony

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import com.example.core.preferences.AppPreferencesRepository
import com.example.data.local.db.AmarizeDatabase
import com.example.notifications.NotificationHelper
import com.example.telephony.receiver.SmsStatusReceiver
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Independent MMS Outgoing Path (Section ج.6.ب):
 * Builds a compliant m-send-req PDU, persists in Mms.Outbox, syncs to Room, and dispatches via SmsManager.sendMultimediaMessage.
 */
class MmsSender(
    private val context: Context,
    private val providerManager: SmsProviderManager,
    private val syncManager: MessageSyncManager,
    private val preferences: AppPreferencesRepository,
    private val db: AmarizeDatabase? = null,
    private val notificationHelper: NotificationHelper? = null
) {

    suspend fun sendMms(
        address: String,
        bodyText: String,
        attachmentUri: Uri?,
        subscriptionId: Int = -1
    ): ProviderReadResult<InsertResult> {
        if (address.isBlank()) return ProviderReadResult.Failure("Recipient cannot be empty")
        val settings = preferences.getSnapshot()
        val chosenSub = if (subscriptionId >= 0) subscriptionId else settings.defaultSimSlotId
        val now = System.currentTimeMillis()

        val attachments = mutableListOf<Triple<String, ByteArray, String?>>()
        if (attachmentUri != null) {
            val mime = context.contentResolver.getType(attachmentUri) ?: "image/jpeg"
            val bytes = context.contentResolver.openInputStream(attachmentUri)?.use { it.readBytes() }
            if (bytes != null && bytes.isNotEmpty()) {
                attachments.add(Triple(mime, bytes, "attachment"))
            }
        }

        val insertRes = providerManager.insertMmsMessage(
            address = address,
            bodyText = bodyText,
            dateMillis = now,
            msgBox = Telephony.Mms.MESSAGE_BOX_OUTBOX,
            isRead = true,
            subscriptionId = chosenSub,
            attachments = attachments
        )
        if (insertRes is ProviderReadResult.Failure) return insertRes
        val inserted = (insertRes as ProviderReadResult.Success).data

        // Sync outgoing MMS immediately into Room
        val parts = mutableListOf<ProviderMmsPart>()
        if (bodyText.isNotBlank()) {
            parts.add(ProviderMmsPart(0L, "text/plain", bodyText, null, null, bodyText.length.toLong()))
        }
        attachments.forEachIndexed { idx, (mime, bytes, _) ->
            parts.add(
                ProviderMmsPart(
                    partId = (idx + 1).toLong(),
                    contentType = mime,
                    text = null,
                    dataUri = attachmentUri,
                    localCachedUri = attachmentUri?.toString(),
                    sizeBytes = bytes.size.toLong()
                )
            )
        }
        val conversationId = syncManager.recordSingleMms(
            ProviderMmsRecord(
                providerId = inserted.providerId,
                threadId = inserted.threadId,
                address = address,
                bodyText = bodyText,
                dateMillis = now,
                dateSentMillis = now,
                msgBoxType = SmsBoxType.OUTBOX,
                isRead = true,
                subscriptionId = chosenSub,
                parts = parts
            )
        )

        // Write lightweight SendReq PDU to FileProvider-backed file and transmit via SmsManager
        try {
            val pduBytes = buildMinimalSendReqPdu(address, bodyText, attachments)
            val pduDir = File(context.cacheDir, "mms_pdu").apply { mkdirs() }
            val pduFile = File(pduDir, "send_${inserted.providerId}.pdu")
            FileOutputStream(pduFile).use { it.write(pduBytes) }
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pduFile
            )

            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = context.getSystemService(SmsManager::class.java)
                    ?: @Suppress("DEPRECATION") SmsManager.getDefault()
                if (chosenSub >= 0) base.createForSubscriptionId(chosenSub) else base
            } else {
                @Suppress("DEPRECATION")
                if (chosenSub >= 0) SmsManager.getSmsManagerForSubscriptionId(chosenSub)
                else SmsManager.getDefault()
            }

            val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_MMS_SENT
                putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, inserted.providerId)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val requestCode = ((inserted.providerId and 0xFFFFFL) * 100L + 99L).toInt()
            val pi = PendingIntent.getBroadcast(context, requestCode, sentIntent, flags)
            smsManager.sendMultimediaMessage(context, contentUri, null, null, pi)
        } catch (e: Exception) {
            providerManager.updateMmsBox(inserted.providerId, Telephony.Mms.MESSAGE_BOX_FAILED)
            syncManager.updateOutgoingMmsType(inserted.providerId, SmsBoxType.FAILED, SmsManager.RESULT_ERROR_GENERIC_FAILURE)
            if (conversationId != null && conversationId > 0L) {
                val recipientName = db?.conversationDao()?.getById(conversationId)?.displayName?.ifBlank { address } ?: address
                notificationHelper?.showSendFailedNotification(conversationId, recipientName, bodyText)
            }
            return ProviderReadResult.Failure("MMS send failed synchronously: ${e.message}", e)
        }

        return insertRes
    }

    private fun buildMinimalSendReqPdu(
        recipient: String,
        bodyText: String,
        attachments: List<Triple<String, ByteArray, String?>>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // X-Mms-Message-Type: m-send-req (0x8C, 0x80)
        out.write(0x8C)
        out.write(0x80)
        // X-Mms-Transaction-ID (0x98)
        out.write(0x98)
        out.write("amz_${System.currentTimeMillis()}".toByteArray(StandardCharsets.US_ASCII))
        out.write(0x00)
        // X-Mms-MMS-Version: 1.2 (0x8D, 0x92)
        out.write(0x8D)
        out.write(0x92)
        // From: insert-address-token (0x89, 0x01, 0x81)
        out.write(0x89)
        out.write(0x01)
        out.write(0x81)
        // To (0x97)
        out.write(0x97)
        out.write("$recipient/TYPE=PLMN".toByteArray(StandardCharsets.US_ASCII))
        out.write(0x00)
        // Content-Type: application/vnd.wap.multipart.mixed (0x84, 0xA3)
        out.write(0x84)
        out.write(0xA3)

        val totalParts = (if (bodyText.isNotBlank()) 1 else 0) + attachments.size
        out.write(totalParts.coerceAtLeast(1))
        if (bodyText.isNotBlank()) {
            val textBytes = bodyText.toByteArray(StandardCharsets.UTF_8)
            val ctBytes = "text/plain".toByteArray(StandardCharsets.US_ASCII)
            out.write(ctBytes.size + 1)
            writeUintVar(out, textBytes.size)
            out.write(ctBytes)
            out.write(0x00)
            out.write(textBytes)
        }
        attachments.forEach { (mime, bytes, _) ->
            val ctBytes = mime.toByteArray(StandardCharsets.US_ASCII)
            out.write(ctBytes.size + 1)
            writeUintVar(out, bytes.size)
            out.write(ctBytes)
            out.write(0x00)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun writeUintVar(out: ByteArrayOutputStream, value: Int) {
        var v = value
        val bytes = ByteArray(5)
        var count = 0
        do {
            bytes[count++] = (v and 0x7F).toByte()
            v = v ushr 7
        } while (v > 0)
        for (i in count - 1 downTo 0) {
            val b = bytes[i].toInt() or (if (i > 0) 0x80 else 0)
            out.write(b)
        }
    }
}
