package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.backup.AppConfigBackupManager
import com.example.backup.MessagesXmlBackupManager
import com.example.core.preferences.AppPreferencesRepository
import com.example.core.security.KeystoreSecurityManager
import com.example.data.local.db.AmarizeDatabase
import com.example.data.repository.MessagingRepository
import com.example.notifications.NotificationHelper
import com.example.telephony.AutoForwardManager
import com.example.telephony.MessageSyncManager
import com.example.telephony.MmsSender
import com.example.telephony.SmsProviderManager
import com.example.telephony.SmsSender
import com.example.telephony.SyncCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext
    private val postFirstFrameStarted = AtomicBoolean(false)
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: AmarizeDatabase by lazy { AmarizeDatabase.getInstance(appContext) }
    val preferencesRepository: AppPreferencesRepository by lazy { AppPreferencesRepository(appContext) }
    val securityManager: KeystoreSecurityManager by lazy { KeystoreSecurityManager(appContext) }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(appContext) }
    val smsProviderManager: SmsProviderManager by lazy { SmsProviderManager(appContext) }
    val messageSyncManager: MessageSyncManager by lazy { MessageSyncManager(database, smsProviderManager) }
    val syncCoordinator: SyncCoordinator by lazy { SyncCoordinator(appContext, messageSyncManager, smsProviderManager) }
    val smsSender: SmsSender by lazy {
        SmsSender(appContext, smsProviderManager, messageSyncManager, preferencesRepository, database, notificationHelper)
    }
    val mmsSender: MmsSender by lazy {
        MmsSender(appContext, smsProviderManager, messageSyncManager, preferencesRepository, database, notificationHelper)
    }
    val autoForwardManager: AutoForwardManager by lazy {
        AutoForwardManager(database, smsProviderManager, preferencesRepository, smsSender)
    }
    val repository: MessagingRepository by lazy {
        MessagingRepository(
            context = appContext,
            db = database,
            provider = smsProviderManager,
            syncCoordinator = syncCoordinator,
            smsSender = smsSender,
            mmsSender = mmsSender,
            preferences = preferencesRepository,
            autoForwardManager = autoForwardManager
        )
    }
    val messagesXmlBackupManager: MessagesXmlBackupManager by lazy {
        MessagesXmlBackupManager(
            context = appContext,
            provider = smsProviderManager,
            db = database,
            syncCoordinator = syncCoordinator
        )
    }
    val appConfigBackupManager: AppConfigBackupManager by lazy {
        AppConfigBackupManager(
            context = appContext,
            db = database,
            preferences = preferencesRepository,
            security = securityManager
        )
    }

    /**
     * Runs heavier startup tasks (Room seed + WorkManager database setup) after the first frame
     * renders, avoiding contention during cold start and avoiding timer leaks in unit tests.
     */
    fun runPostFirstFrameStartup() {
        if (!postFirstFrameStarted.compareAndSet(false, true)) return
        applicationScope.launch {
            try {
                syncCoordinator.registerContentObservers()
                AmarizeDatabase.seedDefaultCategories(database)
                syncCoordinator.scheduleWorkManagerSync()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w("AmarizeApplication", "Post-frame startup initialization failed", t)
            }
        }
    }
}

class AmarizeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            try {
                container.notificationHelper.ensureBaseChannels()
                container.syncCoordinator.registerContentObservers()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w("AmarizeApplication", "Startup channel/observer setup failed", t)
            }
        }
    }
}
