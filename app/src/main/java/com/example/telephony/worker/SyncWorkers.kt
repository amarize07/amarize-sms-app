package com.example.telephony.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AmarizeApplication
import com.example.telephony.SyncPriority

class InitialImportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AmarizeApplication ?: return Result.failure()
        val ok = app.container.syncCoordinator.runSync(SyncPriority.INITIAL_IMPORT)
        return if (ok) Result.success() else Result.retry()
    }
}

class PeriodicReconciliationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AmarizeApplication ?: return Result.success()
        val pm = app.container.smsProviderManager
        // Mandatory guard (Section ج.8.د): run only when ROLE_SMS and READ_SMS are held
        if (!pm.isDefaultSmsApp() || !pm.hasReadSmsPermission()) {
            return Result.success()
        }
        val ok = app.container.syncCoordinator.runSync(SyncPriority.PERIODIC_RECONCILE)
        return if (ok) Result.success() else Result.retry()
    }
}

class MessageReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_CONVERSATION_ID = "conversation_id"
        const val KEY_SENDER_NAME = "sender_name"
        const val KEY_MESSAGE_BODY = "message_body"
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? AmarizeApplication ?: return Result.failure()
        val convId = inputData.getLong(KEY_CONVERSATION_ID, -1L)
        val senderName = inputData.getString(KEY_SENDER_NAME) ?: "Message"
        val body = inputData.getString(KEY_MESSAGE_BODY).orEmpty()
        if (convId > 0L) {
            app.container.notificationHelper.showReminderNotification(convId, senderName, body)
        }
        return Result.success()
    }
}

class ScheduledMessageWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_SCHEDULED_ID = "scheduled_message_id"
        fun uniqueWorkName(scheduledId: Long) = "scheduled_sms_$scheduledId"
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? AmarizeApplication ?: return Result.failure()
        val scheduledId = inputData.getLong(KEY_SCHEDULED_ID, -1L)
        if (scheduledId <= 0L) return Result.failure()

        val sentOk = app.container.repository.executeScheduledMessage(scheduledId)
        return if (sentOk) Result.success() else Result.failure()
    }
}

