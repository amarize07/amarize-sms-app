package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.preferences.AppSettings
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.SenderNotificationEntity
import com.example.telephony.receiver.NotificationActionReceiver

data class EffectiveNotificationPolicy(
    val enabled: Boolean,
    val muted: Boolean,
    val ringtoneUri: String,
    val vibrate: Boolean,
    val showContent: Boolean
)

/**
 * Multi-level notification resolution (Section 3 of requirements):
 * Priority order: Per-Sender -> Category -> Global App Settings.
 * Enforces mute (no sound/vibration) and privacy preview masking, plus Copy OTP & Direct Reply.
 */
class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_DEFAULT = "amarize_messages_default"
        const val CHANNEL_SILENT = "amarize_messages_silent"
        const val CHANNEL_REMINDERS = "amarize_reminders"
        const val CHANNEL_FAILED = "amarize_send_failed"
        const val KEY_DIRECT_REPLY = "key_direct_reply_text"
    }

    fun ensureBaseChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val defaultChannel = NotificationChannel(
            CHANNEL_DEFAULT,
            context.getString(R.string.channel_messages_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_SILENT,
            context.getString(R.string.channel_silent_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
        }

        val failedChannel = NotificationChannel(
            CHANNEL_FAILED,
            context.getString(R.string.channel_failed_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(defaultChannel, silentChannel, reminderChannel, failedChannel))
    }

    fun resolvePolicy(
        global: AppSettings,
        category: CategoryEntity?,
        sender: SenderNotificationEntity?,
        conversation: ConversationEntity?
    ): EffectiveNotificationPolicy {
        val isMuted = (sender?.isMuted == true) || (conversation?.isMuted == true) ||
            (category?.notificationsEnabled == false)
        val enabled = when {
            sender != null -> sender.notificationsEnabled
            category != null -> category.notificationsEnabled
            else -> global.globalNotificationsEnabled
        }
        val isVault = conversation?.isHiddenInVault == true
        val ringtone = when {
            isVault && global.hiddenBoxRingtoneUri.isNotBlank() -> global.hiddenBoxRingtoneUri
            sender != null && sender.ringtoneUri.isNotBlank() -> sender.ringtoneUri
            category != null && category.ringtoneUri.isNotBlank() -> category.ringtoneUri
            else -> global.globalRingtoneUri
        }
        val showContent = when {
            !global.showContentInLockscreen -> false
            isVault -> global.hiddenBoxShowNotificationContent
            sender != null -> sender.showContent
            category != null -> category.showNotificationContent
            else -> global.globalShowPreview
        }
        return EffectiveNotificationPolicy(
            enabled = enabled,
            muted = isMuted,
            ringtoneUri = ringtone,
            vibrate = global.globalVibrate && !isMuted,
            showContent = showContent
        )
    }

    fun showIncomingMessageNotification(
        conversation: ConversationEntity,
        senderDisplayName: String,
        messageBody: String,
        otpCode: String?,
        policy: EffectiveNotificationPolicy
    ) {
        if (!policy.enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()

        val channelId = if (policy.muted) {
            CHANNEL_SILENT
        } else {
            resolveOrCreateCustomSoundChannel(policy.ringtoneUri, policy.vibrate)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("conversation_id", conversation.id)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            conversation.id.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val visibleTitle = if (conversation.isHiddenInVault && !policy.showContent) {
            context.getString(R.string.notification_private_message_title)
        } else {
            senderDisplayName
        }
        val visibleText = when {
            !policy.showContent ->
                context.getString(R.string.notification_hidden_content_body)
            else -> messageBody
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(visibleTitle)
            .setContentText(visibleText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(visibleText))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setPriority(if (policy.muted) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)

        if (policy.muted) {
            builder.setSilent(true)
        }

        // Quick Action 1: Copy OTP
        if (!otpCode.isNullOrBlank() && policy.showContent && !conversation.isHiddenInVault) {
            val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_OTP
                putExtra(NotificationActionReceiver.EXTRA_OTP, otpCode)
                putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, conversation.id.toInt())
            }
            val copyPending = PendingIntent.getBroadcast(
                context,
                (conversation.id * 10 + 1).toInt(),
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.copy_otp, otpCode), copyPending)
        }

        // Quick Action 2 & 3: Direct Reply + Mark as read
        if (!conversation.isHiddenInVault) {
            val remoteInput = RemoteInput.Builder(KEY_DIRECT_REPLY)
                .setLabel(context.getString(R.string.type_message))
                .build()
            val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DIRECT_REPLY
                putExtra(NotificationActionReceiver.EXTRA_ADDRESS, conversation.address)
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversation.id)
                putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, conversation.id.toInt())
            }
            val replyPending = PendingIntent.getBroadcast(
                context,
                (conversation.id * 10 + 2).toInt(),
                replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val replyAction = NotificationCompat.Action.Builder(
                0,
                context.getString(R.string.notification_action_reply),
                replyPending
            )
                .addRemoteInput(remoteInput)
                .build()
            builder.addAction(replyAction)

            val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_READ
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conversation.id)
                putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, conversation.id.toInt())
            }
            val markReadPending = PendingIntent.getBroadcast(
                context,
                (conversation.id * 10 + 3).toInt(),
                markReadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                context.getString(R.string.notification_action_mark_read),
                markReadPending
            )
        }

        NotificationManagerCompat.from(context).notify(conversation.id.toInt(), builder.build())
    }

    fun showReminderNotification(conversationId: Long, senderName: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("conversation_id", conversationId)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            (conversationId + 50000).toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(context.getString(R.string.notification_reminder_title, senderName))
            .setContentText(body)
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        NotificationManagerCompat.from(context).notify((conversationId + 50000).toInt(), notif)
    }

    fun showSendFailedNotification(conversationId: Long, recipientName: String, messageBody: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureBaseChannels()
        val notifId = (conversationId + 70_000L).toInt()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (conversationId > 0L) putExtra("conversation_id", conversationId)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = context.getString(R.string.notification_send_failed_title)
        val bodyText = context.getString(
            R.string.notification_send_failed_body,
            recipientName.ifBlank { "recipient" }
        )
        val bigText = if (messageBody.isNotBlank()) "$bodyText\n\"${messageBody.take(120)}\"" else bodyText

        val notif = NotificationCompat.Builder(context, CHANNEL_FAILED)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notif)
    }

    private fun resolveOrCreateCustomSoundChannel(ringtoneUri: String, vibrate: Boolean): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CHANNEL_DEFAULT
        if (ringtoneUri.isBlank()) return CHANNEL_DEFAULT
        val manager = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL_DEFAULT
        val hash = SmartMessageAnalyzer.normalizeAddress(ringtoneUri).hashCode().toString()
        val channelId = "amarize_custom_${hash}_v${if (vibrate) 1 else 0}"
        if (manager.getNotificationChannel(channelId) == null) {
            val soundUri = runCatching { Uri.parse(ringtoneUri) }.getOrNull()
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                channelId,
                context.getString(R.string.channel_custom_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                setSound(soundUri, attrs)
                enableVibration(vibrate)
            }
            manager.createNotificationChannel(channel)
        }
        return channelId
    }
}
