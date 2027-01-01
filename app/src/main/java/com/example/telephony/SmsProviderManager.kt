package com.example.telephony

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

/**
 * Sole component permitted to read and write Android Telephony Provider (content://sms, content://mms, content://mms-sms)
 * and system Contacts/Subscriptions. NEVER touches Room Database directly (Section ج.3).
 */
class SmsProviderManager(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    fun hasReadSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun hasSendSmsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    fun isDefaultSmsApp(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }

    fun getAvailableSims(): List<SimInfo> {
        if (!hasPhoneStatePermission()) return emptyList()
        return try {
            val subManager = context.getSystemService(SubscriptionManager::class.java)
            @Suppress("MissingPermission")
            val active = subManager?.activeSubscriptionInfoList.orEmpty()
            active.map { info ->
                SimInfo(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    displayName = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                        ?: "SIM ${info.simSlotIndex + 1}",
                    carrierName = info.carrierName?.toString().orEmpty()
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun lookupContactName(address: String): String? {
        if (address.isBlank() || !hasContactsPermission()) return null
        if (address.any { it.isLetter() }) return null
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address)
            )
            resolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun queryDeviceContacts(): List<Pair<String, String>> {
        if (!hasContactsPermission()) return emptyList()
        val contacts = mutableListOf<Pair<String, String>>()
        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.NUMBER} IS NOT NULL",
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = HashSet<String>()
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (num.isNotBlank()) {
                        val normalizedDigits = num.filter { it.isDigit() || it == '+' }.ifEmpty { num }
                        val displayName = name.ifBlank { num }
                        val dedupKey = "${displayName.lowercase()}|$normalizedDigits"
                        if (seen.add(dedupKey)) {
                            contacts.add(displayName to num)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return contacts
    }

    fun resolveOrFallbackThreadId(address: String): Long? {
        if (address.isBlank()) return null
        val direct = try {
            @Suppress("DEPRECATION")
            Telephony.Threads.getOrCreateThreadId(context, address)
        } catch (_: Exception) {
            -1L
        }
        if (direct > 0L) return direct

        // Fallback query on mms-sms conversations
        return try {
            val uri = Uri.parse("content://mms-sms/conversations?simple=true")
            resolver.query(uri, arrayOf("_id"), null, null, null)?.use { cursor ->
                // Unable to filter directly by raw address portably on all OEMs; scan existing SMS for address
                null
            } ?: findExistingThreadIdForAddress(address)
        } catch (_: Exception) {
            findExistingThreadIdForAddress(address)
        }
    }

    fun findExistingThreadIdForAddress(address: String): Long? {
        if (!hasReadSmsPermission() || address.isBlank()) return null
        return try {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.ADDRESS} = ?",
                arrayOf(address),
                "${Telephony.Sms._ID} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val tid = cursor.getLong(0)
                    if (tid > 0L) tid else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Quick Signature check used as a launch/resume gate to skip needless heavy queries (Section ج.8.ب).
     */
    fun readQuickSignature(): ProviderReadResult<QuickSignature> {
        if (!hasReadSmsPermission()) {
            return ProviderReadResult.Failure("READ_SMS permission missing")
        }
        return try {
            val (smsCount, maxSmsId) = queryCountAndMaxId(Telephony.Sms.CONTENT_URI, Telephony.Sms._ID)
            val smsUnread = queryCount(Telephony.Sms.CONTENT_URI, Telephony.Sms._ID, "${Telephony.Sms.READ} = 0")
            val (mmsCount, maxMmsId) = queryCountAndMaxId(Telephony.Mms.CONTENT_URI, Telephony.Mms._ID)
            val mmsUnread = queryCount(Telephony.Mms.CONTENT_URI, Telephony.Mms._ID, "${Telephony.Mms.READ} = 0")

            ProviderReadResult.Success(
                QuickSignature(
                    smsCount = smsCount,
                    maxSmsId = maxSmsId,
                    mmsCount = mmsCount,
                    maxMmsId = maxMmsId,
                    unreadCount = smsUnread + mmsUnread
                )
            )
        } catch (e: Exception) {
            ProviderReadResult.Failure("Failed to compute QuickSignature: ${e.message}", e)
        }
    }

    private fun queryCountAndMaxId(uri: Uri, idColumn: String): Pair<Int, Long> {
        val aggregate = try {
            resolver.query(
                uri,
                arrayOf("COUNT(*)", "MAX($idColumn)"),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getInt(0) to (if (cursor.isNull(1)) 0L else cursor.getLong(1))
                } else {
                    0 to 0L
                }
            }
        } catch (_: Exception) {
            null
        }
        if (aggregate != null) return aggregate

        var count = 0
        var maxId = 0L
        resolver.query(
            uri,
            arrayOf(idColumn),
            null,
            null,
            "$idColumn DESC"
        )?.use { cursor ->
            count = cursor.count
            if (cursor.moveToFirst()) {
                maxId = cursor.getLong(0)
            }
        }
        return count to maxId
    }

    private fun queryCount(uri: Uri, idColumn: String, selection: String): Int {
        val aggregate = try {
            resolver.query(
                uri,
                arrayOf("COUNT(*)"),
                selection,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        } catch (_: Exception) {
            null
        }
        if (aggregate != null) return aggregate

        return resolver.query(
            uri,
            arrayOf(idColumn),
            selection,
            null,
            null
        )?.use { cursor ->
            cursor.count
        } ?: 0
    }

    /**
     * Keyset pagination query for SMS without SQL LIMIT in sortOrder (Section ج.8 & ج.10).
     */
    fun readSmsBatchAfter(lastSeenId: Long, batchSize: Int = 200): ProviderReadResult<List<ProviderSmsRecord>> {
        if (!hasReadSmsPermission()) {
            return ProviderReadResult.Failure("READ_SMS permission missing")
        }
        return try {
            val baseColumns = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.READ
            )
            val extendedColumns = baseColumns + arrayOf(
                Telephony.Sms.DATE_SENT,
                Telephony.Sms.STATUS,
                Telephony.Sms.ERROR_CODE,
                Telephony.Sms.SUBSCRIPTION_ID
            )

            val cursor = queryWithProgressiveColumns(
                uri = Telephony.Sms.CONTENT_URI,
                preferredColumns = extendedColumns,
                fallbackColumns = baseColumns,
                selection = "${Telephony.Sms._ID} > ?",
                selectionArgs = arrayOf(lastSeenId.toString()),
                sortOrder = "${Telephony.Sms._ID} ASC"
            ) ?: return ProviderReadResult.Failure("SMS cursor returned null")

            val results = mutableListOf<ProviderSmsRecord>()
            cursor.use { c ->
                val idIdx = c.getColumnIndex(Telephony.Sms._ID)
                val threadIdx = c.getColumnIndex(Telephony.Sms.THREAD_ID)
                val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
                val dateSentIdx = c.getColumnIndex(Telephony.Sms.DATE_SENT)
                val typeIdx = c.getColumnIndex(Telephony.Sms.TYPE)
                val statusIdx = c.getColumnIndex(Telephony.Sms.STATUS)
                val errIdx = c.getColumnIndex(Telephony.Sms.ERROR_CODE)
                val readIdx = c.getColumnIndex(Telephony.Sms.READ)
                val subIdx = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

                while (c.moveToNext() && results.size < batchSize) {
                    val id = if (idIdx >= 0) c.getLong(idIdx) else -1L
                    if (id <= 0L) continue
                    val rawThread = if (threadIdx >= 0) c.getLong(threadIdx) else -1L
                    results.add(
                        ProviderSmsRecord(
                            providerId = id,
                            threadId = if (rawThread > 0L) rawThread else null,
                            address = if (addrIdx >= 0) c.getString(addrIdx).orEmpty() else "",
                            body = if (bodyIdx >= 0) c.getString(bodyIdx).orEmpty() else "",
                            dateMillis = if (dateIdx >= 0) c.getLong(dateIdx) else System.currentTimeMillis(),
                            dateSentMillis = if (dateSentIdx >= 0) c.getLong(dateSentIdx) else 0L,
                            type = if (typeIdx >= 0) c.getInt(typeIdx) else SmsBoxType.INBOX,
                            status = if (statusIdx >= 0) c.getInt(statusIdx) else DeliveryStatus.NONE,
                            errorCode = if (errIdx >= 0) c.getInt(errIdx) else 0,
                            isRead = if (readIdx >= 0) c.getInt(readIdx) == 1 else true,
                            subscriptionId = if (subIdx >= 0) c.getInt(subIdx) else -1
                        )
                    )
                }
            }
            ProviderReadResult.Success(results, isCompleteRead = results.size < batchSize)
        } catch (e: Exception) {
            ProviderReadResult.Failure("SMS batch read failed: ${e.message}", e)
        }
    }

    /**
     * Keyset pagination query for MMS in smaller batches (default 50) per Section ج.6.ج.
     */
    fun readMmsBatchAfter(lastSeenId: Long, batchSize: Int = 50): ProviderReadResult<List<ProviderMmsRecord>> {
        if (!hasReadSmsPermission()) {
            return ProviderReadResult.Failure("READ_SMS permission missing")
        }
        return try {
            val baseColumns = arrayOf(
                Telephony.Mms._ID,
                Telephony.Mms.THREAD_ID,
                Telephony.Mms.DATE,
                Telephony.Mms.MESSAGE_BOX,
                Telephony.Mms.READ
            )
            val extendedColumns = baseColumns + arrayOf(
                Telephony.Mms.DATE_SENT,
                Telephony.Mms.SUBSCRIPTION_ID
            )
            val cursor = queryWithProgressiveColumns(
                uri = Telephony.Mms.CONTENT_URI,
                preferredColumns = extendedColumns,
                fallbackColumns = baseColumns,
                selection = "${Telephony.Mms._ID} > ?",
                selectionArgs = arrayOf(lastSeenId.toString()),
                sortOrder = "${Telephony.Mms._ID} ASC"
            ) ?: return ProviderReadResult.Failure("MMS cursor returned null")

            val records = mutableListOf<ProviderMmsRecord>()
            cursor.use { c ->
                val idIdx = c.getColumnIndex(Telephony.Mms._ID)
                val threadIdx = c.getColumnIndex(Telephony.Mms.THREAD_ID)
                val dateIdx = c.getColumnIndex(Telephony.Mms.DATE)
                val dateSentIdx = c.getColumnIndex(Telephony.Mms.DATE_SENT)
                val boxIdx = c.getColumnIndex(Telephony.Mms.MESSAGE_BOX)
                val readIdx = c.getColumnIndex(Telephony.Mms.READ)
                val subIdx = c.getColumnIndex(Telephony.Mms.SUBSCRIPTION_ID)

                while (c.moveToNext() && records.size < batchSize) {
                    val id = if (idIdx >= 0) c.getLong(idIdx) else -1L
                    if (id <= 0L) continue
                    val rawThread = if (threadIdx >= 0) c.getLong(threadIdx) else -1L
                    // Telephony MMS dates are stored in seconds; normalize to millis
                    val rawDate = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    val dateMillis = if (rawDate in 1L..9_999_999_999L) rawDate * 1000L else rawDate
                    val rawSent = if (dateSentIdx >= 0) c.getLong(dateSentIdx) else 0L
                    val sentMillis = if (rawSent in 1L..9_999_999_999L) rawSent * 1000L else rawSent
                    val msgBox = if (boxIdx >= 0) c.getInt(boxIdx) else Telephony.Mms.MESSAGE_BOX_INBOX

                    val parts = readMmsParts(id)
                    val address = readMmsAddress(id, msgBox)
                    val textBody = parts.filter { it.contentType == "text/plain" }
                        .mapNotNull { it.text }
                        .joinToString("\n")

                    records.add(
                        ProviderMmsRecord(
                            providerId = id,
                            threadId = if (rawThread > 0L) rawThread else null,
                            address = address,
                            bodyText = textBody,
                            dateMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis(),
                            dateSentMillis = sentMillis,
                            msgBoxType = mapMmsBoxToSmsType(msgBox),
                            isRead = if (readIdx >= 0) c.getInt(readIdx) == 1 else true,
                            subscriptionId = if (subIdx >= 0) c.getInt(subIdx) else -1,
                            parts = parts
                        )
                    )
                }
            }
            ProviderReadResult.Success(records, isCompleteRead = records.size < batchSize)
        } catch (e: Exception) {
            ProviderReadResult.Failure("MMS batch read failed: ${e.message}", e)
        }
    }

    fun readAllProviderIds(isMms: Boolean): ProviderReadResult<Set<Long>> {
        if (!hasReadSmsPermission()) return ProviderReadResult.Failure("READ_SMS permission missing")
        return try {
            val uri = if (isMms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
            val ids = HashSet<Long>()
            resolver.query(uri, arrayOf("_id"), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (id > 0L) ids.add(id)
                }
            } ?: return ProviderReadResult.Failure("Null cursor while reading all IDs")
            ProviderReadResult.Success(ids, isCompleteRead = true)
        } catch (e: Exception) {
            ProviderReadResult.Failure("Failed to read all provider IDs: ${e.message}", e)
        }
    }

    fun readAllSmsForBackup(): ProviderReadResult<List<ProviderSmsRecord>> {
        if (!hasReadSmsPermission()) return ProviderReadResult.Failure("READ_SMS permission missing")
        val all = mutableListOf<ProviderSmsRecord>()
        var lastId = 0L
        while (true) {
            when (val res = readSmsBatchAfter(lastId, 200)) {
                is ProviderReadResult.Failure -> return res
                is ProviderReadResult.Success -> {
                    if (res.data.isEmpty()) break
                    all.addAll(res.data)
                    lastId = res.data.last().providerId
                    if (res.isCompleteRead) break
                }
            }
        }
        return ProviderReadResult.Success(all, isCompleteRead = true)
    }

    fun readAllMmsForBackup(): ProviderReadResult<List<ProviderMmsRecord>> {
        if (!hasReadSmsPermission()) return ProviderReadResult.Failure("READ_SMS permission missing")
        val all = mutableListOf<ProviderMmsRecord>()
        var lastId = 0L
        while (true) {
            when (val res = readMmsBatchAfter(lastId, 50)) {
                is ProviderReadResult.Failure -> return res
                is ProviderReadResult.Success -> {
                    if (res.data.isEmpty()) break
                    all.addAll(res.data)
                    lastId = res.data.last().providerId
                    if (res.isCompleteRead) break
                }
            }
        }
        return ProviderReadResult.Success(all, isCompleteRead = true)
    }

    /**
     * Insert-Once into Inbox (used ONLY by SmsDeliverReceiver or Restore).
     */
    fun insertIncomingSms(
        address: String,
        body: String,
        dateMillis: Long,
        subscriptionId: Int,
        isRead: Boolean = false
    ): ProviderReadResult<InsertResult> {
        return insertSms(
            uri = Telephony.Sms.Inbox.CONTENT_URI,
            address = address,
            body = body,
            dateMillis = dateMillis,
            type = SmsBoxType.INBOX,
            status = DeliveryStatus.NONE,
            isRead = isRead,
            subscriptionId = subscriptionId
        )
    }

    /**
     * Insert outgoing SMS into Outbox (Section ج.5.2).
     */
    fun insertOutgoingSms(
        address: String,
        body: String,
        dateMillis: Long,
        subscriptionId: Int,
        threadId: Long? = null
    ): ProviderReadResult<InsertResult> {
        return insertSms(
            uri = Telephony.Sms.Outbox.CONTENT_URI,
            address = address,
            body = body,
            dateMillis = dateMillis,
            type = SmsBoxType.OUTBOX,
            status = DeliveryStatus.NONE,
            isRead = true,
            subscriptionId = subscriptionId,
            explicitThreadId = threadId
        )
    }

    fun insertSmsWithType(
        address: String,
        body: String,
        dateMillis: Long,
        type: Int,
        status: Int,
        isRead: Boolean,
        subscriptionId: Int
    ): ProviderReadResult<InsertResult> {
        return insertSms(
            uri = Telephony.Sms.CONTENT_URI,
            address = address,
            body = body,
            dateMillis = dateMillis,
            type = type,
            status = status,
            isRead = isRead,
            subscriptionId = subscriptionId
        )
    }

    private fun insertSms(
        uri: Uri,
        address: String,
        body: String,
        dateMillis: Long,
        type: Int,
        status: Int,
        isRead: Boolean,
        subscriptionId: Int,
        explicitThreadId: Long? = null
    ): ProviderReadResult<InsertResult> {
        return try {
            val threadId = explicitThreadId ?: resolveOrFallbackThreadId(address)
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, dateMillis)
                put(Telephony.Sms.DATE_SENT, dateMillis)
                put(Telephony.Sms.READ, if (isRead) 1 else 0)
                put(Telephony.Sms.SEEN, if (isRead) 1 else 0)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.STATUS, status)
                if (threadId != null && threadId > 0L) {
                    put(Telephony.Sms.THREAD_ID, threadId)
                }
                if (subscriptionId >= 0) {
                    put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
                }
            }
            val insertedUri = resolver.insert(uri, values)
                ?: return ProviderReadResult.Failure("ContentResolver.insert returned null (check ROLE_SMS)")
            val id = runCatching { ContentUris.parseId(insertedUri) }.getOrDefault(-1L)
            if (id <= 0L) {
                return ProviderReadResult.Failure("Inserted SMS URI has invalid ID: $insertedUri")
            }
            ProviderReadResult.Success(InsertResult(insertedUri, id, threadId))
        } catch (e: Exception) {
            ProviderReadResult.Failure("Failed to insert SMS into Provider: ${e.message}", e)
        }
    }

    fun updateSmsType(providerId: Long, newType: Int, errorCode: Int = 0): Boolean {
        return try {
            val targetUri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, providerId)
            val values = ContentValues().apply {
                put(Telephony.Sms.TYPE, newType)
                if (errorCode != 0) put(Telephony.Sms.ERROR_CODE, errorCode)
            }
            resolver.update(targetUri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun updateSmsDeliveryStatus(providerId: Long, newStatus: Int, errorCode: Int = 0): Boolean {
        return try {
            val targetUri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, providerId)
            val values = ContentValues().apply {
                put(Telephony.Sms.STATUS, newStatus)
                if (errorCode != 0) put(Telephony.Sms.ERROR_CODE, errorCode)
            }
            resolver.update(targetUri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun markThreadReadInProvider(threadId: Long): Boolean {
        return try {
            val smsValues = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            resolver.update(
                Telephony.Sms.CONTENT_URI,
                smsValues,
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                arrayOf(threadId.toString())
            )
            val mmsValues = ContentValues().apply {
                put(Telephony.Mms.READ, 1)
                put(Telephony.Mms.SEEN, 1)
            }
            resolver.update(
                Telephony.Mms.CONTENT_URI,
                mmsValues,
                "${Telephony.Mms.THREAD_ID} = ? AND ${Telephony.Mms.READ} = 0",
                arrayOf(threadId.toString())
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deleteMessageFromProvider(providerId: Long, isMms: Boolean): Boolean {
        return try {
            val baseUri = if (isMms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
            val uri = ContentUris.withAppendedId(baseUri, providerId)
            resolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun deleteThreadFromProvider(threadId: Long): Boolean {
        return try {
            resolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()))
            resolver.delete(Telephony.Mms.CONTENT_URI, "${Telephony.Mms.THREAD_ID} = ?", arrayOf(threadId.toString()))
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Inserts a complete MMS record (e.g. from incoming WAP Push or Backup Restore) into Telephony MMS Provider.
     */
    fun insertMmsMessage(
        address: String,
        bodyText: String,
        dateMillis: Long,
        msgBox: Int,
        isRead: Boolean,
        subscriptionId: Int,
        attachments: List<Triple<String, ByteArray, String?>> // mimeType, bytes, filename
    ): ProviderReadResult<InsertResult> {
        return try {
            val threadId = resolveOrFallbackThreadId(address)
            val mmsValues = ContentValues().apply {
                if (threadId != null && threadId > 0L) put(Telephony.Mms.THREAD_ID, threadId)
                put(Telephony.Mms.DATE, dateMillis / 1000L)
                put(Telephony.Mms.DATE_SENT, dateMillis / 1000L)
                put(Telephony.Mms.MESSAGE_BOX, msgBox)
                put(Telephony.Mms.READ, if (isRead) 1 else 0)
                put(Telephony.Mms.SEEN, if (isRead) 1 else 0)
                put(Telephony.Mms.MESSAGE_TYPE, 132) // m-retrieve-conf / send-req fallback
                put(Telephony.Mms.MMS_VERSION, 18)
                put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
                if (subscriptionId >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, subscriptionId)
            }
            val mmsUri = resolver.insert(Telephony.Mms.CONTENT_URI, mmsValues)
                ?: return ProviderReadResult.Failure("MMS Provider insert returned null")
            val mmsId = ContentUris.parseId(mmsUri)

            // Insert address
            val addrUri = Uri.parse("content://mms/$mmsId/addr")
            val addrValues = ContentValues().apply {
                put(Telephony.Mms.Addr.ADDRESS, address)
                put(Telephony.Mms.Addr.TYPE, if (msgBox == Telephony.Mms.MESSAGE_BOX_INBOX) 137 else 151) // 137=FROM, 151=TO
                put(Telephony.Mms.Addr.CHARSET, 106)
            }
            resolver.insert(addrUri, addrValues)

            // Insert text part if present
            val partUri = Uri.parse("content://mms/$mmsId/part")
            if (bodyText.isNotBlank()) {
                val textPart = ContentValues().apply {
                    put(Telephony.Mms.Part.CONTENT_TYPE, "text/plain")
                    put(Telephony.Mms.Part.CHARSET, 106)
                    put(Telephony.Mms.Part.TEXT, bodyText)
                    put(Telephony.Mms.Part.CONTENT_ID, "<text_0>")
                }
                resolver.insert(partUri, textPart)
            }

            // Insert binary parts
            attachments.forEachIndexed { idx, (mime, bytes, name) ->
                val partValues = ContentValues().apply {
                    put(Telephony.Mms.Part.CONTENT_TYPE, mime)
                    put(Telephony.Mms.Part.CONTENT_ID, "<part_$idx>")
                    put(Telephony.Mms.Part.CONTENT_LOCATION, name ?: "attachment_$idx")
                }
                val createdPartUri = resolver.insert(partUri, partValues)
                if (createdPartUri != null && bytes.isNotEmpty()) {
                    resolver.openOutputStream(createdPartUri)?.use { os ->
                        os.write(bytes)
                    }
                }
            }

            ProviderReadResult.Success(InsertResult(mmsUri, mmsId, threadId))
        } catch (e: Exception) {
            ProviderReadResult.Failure("Failed to insert MMS: ${e.message}", e)
        }
    }

    fun updateMmsBox(mmsId: Long, newBox: Int): Boolean {
        return try {
            val uri = ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, mmsId)
            val values = ContentValues().apply { put(Telephony.Mms.MESSAGE_BOX, newBox) }
            resolver.update(uri, values, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun readMmsParts(mmsId: Long): List<ProviderMmsPart> {
        val parts = mutableListOf<ProviderMmsPart>()
        try {
            val uri = Uri.parse("content://mms/part")
            resolver.query(
                uri,
                arrayOf(
                    Telephony.Mms.Part._ID,
                    Telephony.Mms.Part.CONTENT_TYPE,
                    Telephony.Mms.Part.TEXT,
                    Telephony.Mms.Part._DATA
                ),
                "${Telephony.Mms.Part.MSG_ID} = ?",
                arrayOf(mmsId.toString()),
                null
            )?.use { c ->
                val idIdx = c.getColumnIndex(Telephony.Mms.Part._ID)
                val ctIdx = c.getColumnIndex(Telephony.Mms.Part.CONTENT_TYPE)
                val textIdx = c.getColumnIndex(Telephony.Mms.Part.TEXT)
                while (c.moveToNext()) {
                    val partId = if (idIdx >= 0) c.getLong(idIdx) else continue
                    val ct = if (ctIdx >= 0) c.getString(ctIdx).orEmpty() else "application/octet-stream"
                    if (ct == "application/smil") continue
                    val text = if (textIdx >= 0) c.getString(textIdx) else null
                    val partUri = Uri.parse("content://mms/part/$partId")
                    var cachedUri: String? = null
                    var size = 0L
                    if (ct != "text/plain") {
                        val cached = cacheMmsPartToLocalFile(mmsId, partId, ct, partUri)
                        cachedUri = cached.first
                        size = cached.second
                    } else {
                        size = text?.toByteArray()?.size?.toLong() ?: 0L
                    }
                    parts.add(
                        ProviderMmsPart(
                            partId = partId,
                            contentType = ct,
                            text = text,
                            dataUri = partUri,
                            localCachedUri = cachedUri,
                            sizeBytes = size
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return parts
    }

    private fun cacheMmsPartToLocalFile(
        mmsId: Long,
        partId: Long,
        mimeType: String,
        partUri: Uri
    ): Pair<String?, Long> {
        return try {
            val dir = File(context.filesDir, "mms_attachments").apply { mkdirs() }
            val ext = when {
                mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
                mimeType.contains("png") -> "png"
                mimeType.contains("gif") -> "gif"
                mimeType.contains("webp") -> "webp"
                mimeType.contains("mp4") -> "mp4"
                mimeType.contains("3gpp") -> "3gp"
                mimeType.contains("amr") -> "amr"
                mimeType.contains("mp3") || mimeType.contains("mpeg") -> "mp3"
                else -> "bin"
            }
            val file = File(dir, "mms_${mmsId}_${partId}.$ext")
            if (file.exists() && file.length() > 0L) {
                return Uri.fromFile(file).toString() to file.length()
            }
            resolver.openInputStream(partUri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            if (file.exists() && file.length() > 0L) {
                Uri.fromFile(file).toString() to file.length()
            } else {
                null to 0L
            }
        } catch (_: Exception) {
            null to 0L
        }
    }

    private fun readMmsAddress(mmsId: Long, msgBox: Int): String {
        return try {
            val uri = Uri.parse("content://mms/$mmsId/addr")
            val targetType = if (msgBox == Telephony.Mms.MESSAGE_BOX_INBOX) 137 else 151
            var fallback = ""
            resolver.query(
                uri,
                arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE),
                null,
                null,
                null
            )?.use { c ->
                val addrIdx = c.getColumnIndex(Telephony.Mms.Addr.ADDRESS)
                val typeIdx = c.getColumnIndex(Telephony.Mms.Addr.TYPE)
                while (c.moveToNext()) {
                    val addr = if (addrIdx >= 0) c.getString(addrIdx).orEmpty() else ""
                    val type = if (typeIdx >= 0) c.getInt(typeIdx) else 0
                    if (addr.isNotBlank() && addr != "insert-address-token") {
                        if (type == targetType) return addr
                        if (fallback.isBlank()) fallback = addr
                    }
                }
            }
            fallback
        } catch (_: Exception) {
            ""
        }
    }

    private fun mapMmsBoxToSmsType(msgBox: Int): Int = when (msgBox) {
        Telephony.Mms.MESSAGE_BOX_INBOX -> SmsBoxType.INBOX
        Telephony.Mms.MESSAGE_BOX_SENT -> SmsBoxType.SENT
        Telephony.Mms.MESSAGE_BOX_DRAFTS -> SmsBoxType.DRAFT
        Telephony.Mms.MESSAGE_BOX_OUTBOX -> SmsBoxType.OUTBOX
        Telephony.Mms.MESSAGE_BOX_FAILED -> SmsBoxType.FAILED
        else -> SmsBoxType.INBOX
    }

    private fun queryWithProgressiveColumns(
        uri: Uri,
        preferredColumns: Array<String>,
        fallbackColumns: Array<String>,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? {
        return try {
            resolver.query(uri, preferredColumns, selection, selectionArgs, sortOrder)
        } catch (_: Exception) {
            try {
                resolver.query(uri, fallbackColumns, selection, selectionArgs, sortOrder)
            } catch (_: Exception) {
                resolver.query(uri, null, selection, selectionArgs, sortOrder)
            }
        }
    }
}
