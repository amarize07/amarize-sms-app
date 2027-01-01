package com.example.backup

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Base64
import android.util.Xml
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AmarizeDatabase
import com.example.telephony.DeliveryStatus
import com.example.telephony.ProviderReadResult
import com.example.telephony.SmsBoxType
import com.example.telephony.SmsProviderManager
import com.example.telephony.SyncCoordinator
import com.example.telephony.SyncPriority
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

data class ParsedSmsBackupItem(
    val address: String,
    val body: String,
    val dateMillis: Long,
    val type: Int,
    val status: Int,
    val isRead: Boolean,
    val subId: Int
)

data class ParsedMmsPartItem(
    val contentType: String,
    val text: String?,
    val base64Data: String?,
    val filename: String?
)

data class ParsedMmsBackupItem(
    val address: String,
    val dateMillis: Long,
    val msgBox: Int,
    val isRead: Boolean,
    val subId: Int,
    val parts: List<ParsedMmsPartItem>
)

data class MessagesBackupPreview(
    val isValid: Boolean,
    val errorMessage: String? = null,
    val smsItems: List<ParsedSmsBackupItem> = emptyList(),
    val mmsItems: List<ParsedMmsBackupItem> = emptyList(),
    val uniqueSenders: List<String> = emptyList()
)

data class MessagesRestoreResult(
    val restoredSmsCount: Int,
    val restoredMmsCount: Int,
    val skippedDuplicatesCount: Int
)

/**
 * Independent Messages Backup & Restore (XML <smses> compatible with SMS Backup & Restore).
 * Strictly messages ONLY—never includes app settings or categories.
 * Restores into Android Telephony Provider first, then syncs Room.
 */
class MessagesXmlBackupManager(
    private val context: Context,
    private val provider: SmsProviderManager,
    private val db: AmarizeDatabase,
    private val syncCoordinator: SyncCoordinator
) {

    fun exportToUri(outputUri: Uri): Result<Int> {
        return runCatching {
            val smsRes = provider.readAllSmsForBackup()
            val mmsRes = provider.readAllMmsForBackup()
            val smsList = (smsRes as? ProviderReadResult.Success)?.data
                ?: throw IllegalStateException((smsRes as? ProviderReadResult.Failure)?.reason ?: "Failed reading SMS")
            val mmsList = (mmsRes as? ProviderReadResult.Success)?.data
                ?: emptyList()

            context.contentResolver.openOutputStream(outputUri)?.use { os ->
                writeXml(os, smsList, mmsList)
            } ?: throw IllegalStateException("Unable to open output stream")

            smsList.size + mmsList.size
        }
    }

    suspend fun exportTrashToUri(outputUri: Uri): Result<Int> {
        return runCatching {
            val trashed = db.messageDao().getTrashedMessagesOnce()
            val (smsList, mmsList) = mapEntitiesToProviderRecords(trashed)
            context.contentResolver.openOutputStream(outputUri)?.use { os ->
                writeXml(os, smsList, mmsList)
            } ?: throw IllegalStateException("Unable to open output stream")

            smsList.size + mmsList.size
        }
    }

    suspend fun exportCategoryToUri(categoryId: Long, outputUri: Uri): Result<Int> {
        return runCatching {
            val categoryConvs = db.conversationDao().getAllOnce()
                .filter { it.categoryId == categoryId && !it.isTrashed }
            val messages = categoryConvs.flatMap { conv ->
                db.messageDao().getNonTrashedForConversationOnce(conv.id)
            }.sortedBy { it.dateMillis }
            val (smsList, mmsList) = mapEntitiesToProviderRecords(messages)
            context.contentResolver.openOutputStream(outputUri)?.use { os ->
                writeXml(os, smsList, mmsList)
            } ?: throw IllegalStateException("Unable to open output stream")

            smsList.size + mmsList.size
        }
    }

    private fun mapEntitiesToProviderRecords(
        messages: List<com.example.data.local.db.MessageEntity>
    ): Pair<List<com.example.telephony.ProviderSmsRecord>, List<com.example.telephony.ProviderMmsRecord>> {
        val smsList = messages.filter { !it.isMms }.map { msg ->
            com.example.telephony.ProviderSmsRecord(
                providerId = msg.providerId,
                threadId = msg.threadId,
                address = msg.address,
                body = msg.body,
                dateMillis = msg.dateMillis,
                dateSentMillis = msg.dateSentMillis,
                type = msg.type,
                status = msg.status,
                errorCode = msg.errorCode,
                isRead = msg.isRead,
                subscriptionId = msg.subscriptionId
            )
        }
        val mmsList = messages.filter { it.isMms }.map { msg ->
            val parts = mutableListOf<com.example.telephony.ProviderMmsPart>()
            if (msg.body.isNotBlank()) {
                parts.add(
                    com.example.telephony.ProviderMmsPart(
                        partId = 0L,
                        contentType = "text/plain",
                        text = msg.body,
                        dataUri = null,
                        localCachedUri = null,
                        sizeBytes = msg.body.toByteArray(StandardCharsets.UTF_8).size.toLong()
                    )
                )
            }
            if (!msg.attachmentUri.isNullOrBlank()) {
                parts.add(
                    com.example.telephony.ProviderMmsPart(
                        partId = 1L,
                        contentType = msg.attachmentMimeType ?: "application/octet-stream",
                        text = null,
                        dataUri = runCatching { Uri.parse(msg.attachmentUri) }.getOrNull(),
                        localCachedUri = msg.attachmentUri,
                        sizeBytes = 0L
                    )
                )
            }
            com.example.telephony.ProviderMmsRecord(
                providerId = msg.providerId,
                threadId = msg.threadId,
                address = msg.address,
                dateMillis = msg.dateMillis,
                dateSentMillis = msg.dateSentMillis,
                msgBoxType = msg.type,
                isRead = msg.isRead,
                subscriptionId = msg.subscriptionId,
                bodyText = msg.body,
                parts = parts
            )
        }
        return smsList to mmsList
    }

    private fun writeXml(
        os: OutputStream,
        smsList: List<com.example.telephony.ProviderSmsRecord>,
        mmsList: List<com.example.telephony.ProviderMmsRecord>
    ) {
        val serializer = Xml.newSerializer()
        serializer.setOutput(os, StandardCharsets.UTF_8.name())
        serializer.startDocument("UTF-8", true)
        serializer.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true)
        serializer.startTag(null, "smses")
        serializer.attribute(null, "count", (smsList.size + mmsList.size).toString())
        serializer.attribute(null, "backup_date", System.currentTimeMillis().toString())

        for (sms in smsList) {
            serializer.startTag(null, "sms")
            serializer.attribute(null, "protocol", "0")
            serializer.attribute(null, "address", sms.address)
            serializer.attribute(null, "date", sms.dateMillis.toString())
            serializer.attribute(null, "type", sms.type.toString())
            serializer.attribute(null, "subject", "null")
            serializer.attribute(null, "body", sms.body)
            serializer.attribute(null, "toa", "null")
            serializer.attribute(null, "sc_toa", "null")
            serializer.attribute(null, "service_center", "null")
            serializer.attribute(null, "read", if (sms.isRead) "1" else "0")
            serializer.attribute(null, "status", sms.status.toString())
            serializer.attribute(null, "locked", "0")
            serializer.attribute(null, "date_sent", sms.dateSentMillis.toString())
            serializer.attribute(null, "sub_id", sms.subscriptionId.toString())
            serializer.endTag(null, "sms")
        }

        for (mms in mmsList) {
            serializer.startTag(null, "mms")
            serializer.attribute(null, "date", mms.dateMillis.toString())
            serializer.attribute(null, "msg_box", mapSmsTypeToMmsBox(mms.msgBoxType).toString())
            serializer.attribute(null, "address", mms.address)
            serializer.attribute(null, "read", if (mms.isRead) "1" else "0")
            serializer.attribute(null, "sub_id", mms.subscriptionId.toString())

            serializer.startTag(null, "parts")
            for ((idx, part) in mms.parts.withIndex()) {
                serializer.startTag(null, "part")
                serializer.attribute(null, "seq", idx.toString())
                serializer.attribute(null, "ct", part.contentType)
                if (part.text != null) {
                    serializer.attribute(null, "text", part.text)
                }
                if (part.contentType != "text/plain") {
                    val uri = part.localCachedUri?.let { Uri.parse(it) } ?: part.dataUri
                    val b64 = uri?.let { readUriBase64(it) }
                    if (b64 != null) serializer.attribute(null, "data", b64)
                }
                serializer.endTag(null, "part")
            }
            serializer.endTag(null, "parts")

            serializer.startTag(null, "addrs")
            serializer.startTag(null, "addr")
            serializer.attribute(null, "address", mms.address)
            serializer.attribute(null, "type", if (mms.msgBoxType == SmsBoxType.INBOX) "137" else "151")
            serializer.endTag(null, "addr")
            serializer.endTag(null, "addrs")

            serializer.endTag(null, "mms")
        }

        serializer.endTag(null, "smses")
        serializer.endDocument()
    }

    fun inspectBackupUri(inputUri: Uri): MessagesBackupPreview {
        return try {
            context.contentResolver.openInputStream(inputUri)?.use { stream ->
                parseXmlStream(stream)
            } ?: MessagesBackupPreview(isValid = false, errorMessage = "Unable to open XML file")
        } catch (e: Exception) {
            MessagesBackupPreview(isValid = false, errorMessage = "Invalid XML backup: ${e.message}")
        }
    }

    private fun parseXmlStream(stream: InputStream): MessagesBackupPreview {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, null)

        var rootValidated = false
        val smsItems = mutableListOf<ParsedSmsBackupItem>()
        val mmsItems = mutableListOf<ParsedMmsBackupItem>()

        var currentMmsAddress = ""
        var currentMmsDate = 0L
        var currentMmsBox = Telephony.Mms.MESSAGE_BOX_INBOX
        var currentMmsRead = true
        var currentMmsSubId = -1
        var currentMmsParts = mutableListOf<ParsedMmsPartItem>()
        var insideMms = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "smses" -> rootValidated = true
                        "sms" -> {
                            val addr = parser.getAttributeValue(null, "address").orEmpty()
                            val body = parser.getAttributeValue(null, "body").orEmpty()
                            val date = parser.getAttributeValue(null, "date")?.toLongOrNull() ?: System.currentTimeMillis()
                            val type = parser.getAttributeValue(null, "type")?.toIntOrNull() ?: SmsBoxType.INBOX
                            val status = parser.getAttributeValue(null, "status")?.toIntOrNull() ?: DeliveryStatus.NONE
                            val read = parser.getAttributeValue(null, "read") != "0"
                            val subId = parser.getAttributeValue(null, "sub_id")?.toIntOrNull() ?: -1
                            if (addr.isNotBlank()) {
                                smsItems.add(ParsedSmsBackupItem(addr, body, date, type, status, read, subId))
                            }
                        }
                        "mms" -> {
                            insideMms = true
                            currentMmsAddress = parser.getAttributeValue(null, "address").orEmpty()
                            currentMmsDate = parser.getAttributeValue(null, "date")?.toLongOrNull() ?: System.currentTimeMillis()
                            currentMmsBox = parser.getAttributeValue(null, "msg_box")?.toIntOrNull() ?: Telephony.Mms.MESSAGE_BOX_INBOX
                            currentMmsRead = parser.getAttributeValue(null, "read") != "0"
                            currentMmsSubId = parser.getAttributeValue(null, "sub_id")?.toIntOrNull() ?: -1
                            currentMmsParts = mutableListOf()
                        }
                        "part" -> if (insideMms) {
                            val ct = parser.getAttributeValue(null, "ct") ?: "text/plain"
                            val text = parser.getAttributeValue(null, "text")
                            val data = parser.getAttributeValue(null, "data")
                            val name = parser.getAttributeValue(null, "name") ?: parser.getAttributeValue(null, "cl")
                            currentMmsParts.add(ParsedMmsPartItem(ct, text, data, name))
                        }
                        "addr" -> if (insideMms && currentMmsAddress.isBlank()) {
                            val addr = parser.getAttributeValue(null, "address").orEmpty()
                            if (addr.isNotBlank() && addr != "insert-address-token") {
                                currentMmsAddress = addr
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "mms" && insideMms) {
                        if (currentMmsAddress.isNotBlank()) {
                            mmsItems.add(
                                ParsedMmsBackupItem(
                                    address = currentMmsAddress,
                                    dateMillis = currentMmsDate,
                                    msgBox = currentMmsBox,
                                    isRead = currentMmsRead,
                                    subId = currentMmsSubId,
                                    parts = currentMmsParts.toList()
                                )
                            )
                        }
                        insideMms = false
                    }
                }
            }
            eventType = parser.next()
        }

        if (!rootValidated) {
            return MessagesBackupPreview(isValid = false, errorMessage = "Missing <smses> root tag")
        }
        val senders = (smsItems.map { it.address } + mmsItems.map { it.address }).distinct().sorted()
        return MessagesBackupPreview(
            isValid = true,
            smsItems = smsItems,
            mmsItems = mmsItems,
            uniqueSenders = senders
        )
    }

    /**
     * Restores SMS/MMS via Telephony Provider first with 1-minute date-window + metadata duplicate prevention.
     * Supports selective restore by message type and optional sender whitelist.
     */
    suspend fun restoreFromPreview(
        preview: MessagesBackupPreview,
        includeSms: Boolean,
        includeMms: Boolean,
        selectedSenders: Set<String>? = null
    ): MessagesRestoreResult {
        var restoredSms = 0
        var restoredMms = 0
        var skipped = 0
        val messageDao = db.messageDao()

        if (includeSms) {
            for (sms in preview.smsItems) {
                if (selectedSenders != null && sms.address !in selectedSenders) continue
                val windowStart = sms.dateMillis - 60_000L
                val windowEnd = sms.dateMillis + 60_000L
                val candidates = messageDao.getMessagesInDateWindow(isMms = false, minDate = windowStart, maxDate = windowEnd)
                val isDuplicate = candidates.any { existing ->
                    existing.type == sms.type &&
                        existing.body == sms.body &&
                        SmartMessageAnalyzer.matchesAddress(existing.address, sms.address)
                }
                if (isDuplicate) {
                    skipped++
                    continue
                }
                val res = provider.insertSmsWithType(
                    address = sms.address,
                    body = sms.body,
                    dateMillis = sms.dateMillis,
                    type = sms.type,
                    status = sms.status,
                    isRead = sms.isRead,
                    subscriptionId = sms.subId
                )
                if (res is ProviderReadResult.Success) restoredSms++
            }
        }

        if (includeMms) {
            for (mms in preview.mmsItems) {
                if (selectedSenders != null && mms.address !in selectedSenders) continue
                val windowStart = mms.dateMillis - 60_000L
                val windowEnd = mms.dateMillis + 60_000L
                val candidates = messageDao.getMessagesInDateWindow(isMms = true, minDate = windowStart, maxDate = windowEnd)
                val expectedSummary = buildMmsPartSignature(mms.parts)
                val bodyText = mms.parts.filter { it.contentType == "text/plain" }.mapNotNull { it.text }.joinToString("\n")
                val isDuplicate = candidates.any { existing ->
                    existing.body == bodyText &&
                        SmartMessageAnalyzer.matchesAddress(existing.address, mms.address) &&
                        existing.attachmentSummary?.startsWith("${mms.parts.size}|") == true &&
                        (expectedSummary.isEmpty() || existing.attachmentSummary == expectedSummary)
                }
                if (isDuplicate) {
                    skipped++
                    continue
                }
                val binaryParts = mms.parts.filter { it.contentType != "text/plain" && !it.base64Data.isNullOrBlank() }
                    .map { part ->
                        val bytes = runCatching { Base64.decode(part.base64Data, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
                        Triple(part.contentType, bytes, part.filename)
                    }
                val res = provider.insertMmsMessage(
                    address = mms.address,
                    bodyText = bodyText,
                    dateMillis = mms.dateMillis,
                    msgBox = mms.msgBox,
                    isRead = mms.isRead,
                    subscriptionId = mms.subId,
                    attachments = binaryParts
                )
                if (res is ProviderReadResult.Success) restoredMms++
            }
        }

        syncCoordinator.runSync(SyncPriority.LIVE_RECEIVE)
        return MessagesRestoreResult(restoredSms, restoredMms, skipped)
    }

    private fun buildMmsPartSignature(parts: List<ParsedMmsPartItem>): String {
        val desc = parts.joinToString(",") { part ->
            val size = if (part.contentType == "text/plain") {
                part.text?.toByteArray()?.size?.toLong() ?: 0L
            } else {
                part.base64Data?.let { (it.length * 3L) / 4L } ?: 0L
            }
            "${part.contentType}:$size"
        }
        return "${parts.size}|$desc"
    }

    private fun readUriBase64(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.isEmpty()) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun mapSmsTypeToMmsBox(smsType: Int): Int = when (smsType) {
        SmsBoxType.INBOX -> Telephony.Mms.MESSAGE_BOX_INBOX
        SmsBoxType.SENT -> Telephony.Mms.MESSAGE_BOX_SENT
        SmsBoxType.DRAFT -> Telephony.Mms.MESSAGE_BOX_DRAFTS
        SmsBoxType.OUTBOX -> Telephony.Mms.MESSAGE_BOX_OUTBOX
        SmsBoxType.FAILED -> Telephony.Mms.MESSAGE_BOX_FAILED
        else -> Telephony.Mms.MESSAGE_BOX_INBOX
    }
}
