package com.example.telephony

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.telephony.worker.InitialImportWorker
import com.example.telephony.worker.PeriodicReconciliationWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

enum class SyncPriority {
    LIVE_RECEIVE,
    LAUNCH_OR_RESUME,
    PERIODIC_RECONCILE,
    INITIAL_IMPORT
}

/**
 * Single central coordinator for all Telephony -> Room synchronization (Section ج.7).
 * Enforces process-level Mutex, 350ms debounce coalescing, priority ordering, and ContentObservers.
 * Never accesses Provider or Room directly—delegates to MessageSyncManager.
 */
class SyncCoordinator(
    private val context: Context,
    private val syncManager: MessageSyncManager,
    private val providerManager: SmsProviderManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var debounceJob: Job? = null
    @Volatile
    private var observersRegistered = false

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            requestDebouncedSync(SyncPriority.LIVE_RECEIVE)
        }
    }

    @Synchronized
    fun registerContentObservers() {
        if (observersRegistered || !providerManager.hasReadSmsPermission()) return
        try {
            val resolver = context.contentResolver
            resolver.registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, contentObserver)
            resolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, contentObserver)
            resolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, contentObserver)
            observersRegistered = true
        } catch (_: Exception) {
        }
    }

    fun unregisterContentObservers() {
        if (!observersRegistered) return
        try {
            context.contentResolver.unregisterContentObserver(contentObserver)
            observersRegistered = false
        } catch (_: Exception) {
        }
    }

    fun scheduleWorkManagerSync() {
        if (!providerManager.hasReadSmsPermission()) return
        val wm = WorkManager.getInstance(context)

        val initialWork = OneTimeWorkRequestBuilder<InitialImportWorker>()
            .setConstraints(Constraints.NONE)
            .build()
        wm.enqueueUniqueWork(
            "amarize_initial_import",
            ExistingWorkPolicy.KEEP,
            initialWork
        )

        val periodicWork = PeriodicWorkRequestBuilder<PeriodicReconciliationWorker>(
            1, TimeUnit.HOURS
        ).build()
        wm.enqueueUniquePeriodicWork(
            "amarize_periodic_reconciliation",
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWork
        )
    }

    fun requestDebouncedSync(priority: SyncPriority = SyncPriority.LIVE_RECEIVE) {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(350L) // Coalescing window (Section ج.7)
            runSync(priority)
        }
    }

    suspend fun runSync(priority: SyncPriority): Boolean = withContext(Dispatchers.IO) {
        if (!providerManager.hasReadSmsPermission()) return@withContext false
        if (priority == SyncPriority.LAUNCH_OR_RESUME && syncMutex.isLocked) {
            return@withContext true
        }
        syncMutex.withLock {
            _isSyncing.value = true
            try {
                when (priority) {
                    SyncPriority.INITIAL_IMPORT -> syncManager.runInitialOrIncrementalImport()
                    SyncPriority.LAUNCH_OR_RESUME -> {
                        if (syncManager.hasQuickSignatureChanged()) {
                            syncManager.runInitialOrIncrementalImport()
                        } else {
                            true
                        }
                    }
                    SyncPriority.LIVE_RECEIVE -> syncManager.runInitialOrIncrementalImport()
                    SyncPriority.PERIODIC_RECONCILE -> syncManager.runFullReconciliation()
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    suspend fun forceFullSync(): Boolean {
        debounceJob?.cancel()
        return runSync(SyncPriority.PERIODIC_RECONCILE)
    }

    suspend fun refreshConversationAggregate(conversationId: Long) {
        syncManager.refreshConversationAggregate(conversationId)
    }
}
