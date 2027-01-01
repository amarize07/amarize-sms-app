package com.example.telephony.receiver

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import com.example.AmarizeApplication
import com.example.telephony.SyncPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Independent MMS WAP Push receiver (Section ج.6.أ):
 * Extracts Content-Location from WAP Push PDU and triggers SmsManager.downloadMultimediaMessage
 * followed by SyncCoordinator ingestion when downloaded.
 */
class MmsDeliverReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MMS_DOWNLOADED = "com.example.action.MMS_DOWNLOADED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? AmarizeApplication ?: return

        if (intent.action == ACTION_MMS_DOWNLOADED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.syncCoordinator.runSync(SyncPriority.LIVE_RECEIVE)
                } finally {
                    pending.finish()
                }
            }
            return
        }

        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val pduData = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra(
            "subscription",
            intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
        )

        val contentLocation = extractContentLocation(pduData) ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val downloadDir = File(context.cacheDir, "mms_downloads").apply { mkdirs() }
                val destFile = File(downloadDir, "mms_dl_${System.currentTimeMillis()}.pdu")
                val destUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    destFile
                )

                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val base = context.getSystemService(SmsManager::class.java)
                        ?: @Suppress("DEPRECATION") SmsManager.getDefault()
                    if (subId >= 0) base.createForSubscriptionId(subId) else base
                } else {
                    @Suppress("DEPRECATION")
                    if (subId >= 0) SmsManager.getSmsManagerForSubscriptionId(subId)
                    else SmsManager.getDefault()
                }

                val downloadedIntent = Intent(context, MmsDeliverReceiver::class.java).apply {
                    action = ACTION_MMS_DOWNLOADED
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                    downloadedIntent,
                    flags
                )
                smsManager.downloadMultimediaMessage(context, contentLocation, destUri, null, pi)
                app.container.syncCoordinator.requestDebouncedSync(SyncPriority.LIVE_RECEIVE)
            } catch (_: Exception) {
                app.container.messageSyncManager.recordSyncError("MMS download initiation failed")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun extractContentLocation(pdu: ByteArray): String? {
        val raw = String(pdu, StandardCharsets.ISO_8859_1)
        val match = Regex("""https?://[\w\-._~:/?#\[\]@!$&'()*+,;=%]+""").find(raw)
        return match?.value?.takeIf { it.startsWith("http") }
    }
}
