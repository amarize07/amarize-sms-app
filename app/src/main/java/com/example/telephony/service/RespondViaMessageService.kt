package com.example.telephony.service

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.telephony.TelephonyManager
import com.example.AmarizeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Required service for Android ROLE_SMS (Default SMS App) quick-respond from incoming calls.
 */
class RespondViaMessageService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val recipient = extractRecipient(intent.data)
            val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val app = applicationContext as? AmarizeApplication
            if (app != null && recipient.isNotBlank() && message.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app.container.smsSender.sendSms(address = recipient, body = message)
                    } finally {
                        stopSelf(startId)
                    }
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun extractRecipient(uri: Uri?): String {
        val raw = uri?.schemeSpecificPart.orEmpty()
        return raw.substringBefore('?').trim()
    }
}
