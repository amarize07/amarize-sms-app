package com.example.telephony.receiver

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.AmarizeApplication
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_COPY_OTP = "com.example.action.COPY_OTP"
        const val ACTION_DIRECT_REPLY = "com.example.action.DIRECT_REPLY"
        const val ACTION_MARK_READ = "com.example.action.MARK_READ"
        const val EXTRA_OTP = "extra_otp"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        when (intent.action) {
            ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(EXTRA_OTP) ?: return
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                if (notifId >= 0) NotificationManagerCompat.from(context).cancel(notifId)
            }
            ACTION_MARK_READ -> {
                val convId = intent.getLongExtra(EXTRA_CONVERSATION_ID, -1L)
                val app = context.applicationContext as? AmarizeApplication
                if (convId > 0L && app != null) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            app.container.repository.markConversationRead(convId)
                            if (notifId >= 0) {
                                NotificationManagerCompat.from(context).cancel(notifId)
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                } else if (notifId >= 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            }
            ACTION_DIRECT_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(NotificationHelper.KEY_DIRECT_REPLY)
                    ?.toString()
                    ?.trim()
                val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
                val convId = intent.getLongExtra(EXTRA_CONVERSATION_ID, -1L)
                if (replyText.isNullOrBlank() || address.isBlank()) return

                val app = context.applicationContext as? AmarizeApplication ?: return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app.container.smsSender.sendSms(address = address, body = replyText)
                        if (convId > 0L) {
                            app.container.repository.markConversationRead(convId)
                        }
                        if (notifId >= 0) {
                            NotificationManagerCompat.from(context).cancel(notifId)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
