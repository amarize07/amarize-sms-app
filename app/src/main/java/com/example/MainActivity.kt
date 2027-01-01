package com.example

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.LanguageManager
import com.example.core.preferences.ThemeMode
import com.example.ui.navigation.AmarizeNavGraph
import com.example.ui.navigation.DeepLinkTarget
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.theme.AmarizeTheme

class MainActivity : FragmentActivity() {

    private lateinit var homeViewModel: HomeViewModel
    private var appliedLanguage: AppLanguage = AppLanguage.SYSTEM
    private var pendingDeepLink by mutableStateOf<DeepLinkTarget?>(null)

    override fun attachBaseContext(newBase: Context) {
        val lang = LanguageManager.getLanguageSync(newBase)
        appliedLanguage = lang
        super.attachBaseContext(LanguageManager.wrapContext(newBase, lang))
    }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        homeViewModel.refreshRoleAndPermissions()
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        homeViewModel.refreshRoleAndPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialAppearance = LanguageManager.getCachedAppearanceSettingsSync(this)
        val systemIsDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialIsDark = when (initialAppearance.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> systemIsDark
        }
        val barStyle = if (initialIsDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )

        val app = application as AmarizeApplication
        val container = app.container
        homeViewModel = ViewModelProvider(this, HomeViewModel.Factory(container))[HomeViewModel::class.java]

        if (savedInstanceState == null) {
            pendingDeepLink = extractDeepLinkTarget(intent)
        }

        setContent {
            val cachedAppearance = remember {
                LanguageManager.getCachedAppearanceSettingsSync(this@MainActivity)
            }
            val loadedSettings by container.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = cachedAppearance
            )
            val targetLang = loadedSettings.language
            LaunchedEffect(targetLang) {
                if (targetLang != appliedLanguage) {
                    LanguageManager.saveLanguageSync(this@MainActivity, targetLang)
                    recreate()
                }
            }

            AmarizeTheme(settings = loadedSettings) {
                AmarizeNavGraph(
                    container = container,
                    homeViewModel = homeViewModel,
                    deepLinkTarget = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null },
                    onRequestDefaultSms = ::requestDefaultSmsRole,
                    onRequestPermissions = ::requestRequiredPermissions
                )
            }
        }

        window.decorView.post {
            container.runPostFirstFrameStartup()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkTarget(intent)?.let { target ->
            pendingDeepLink = target
        }
    }

    override fun onResume() {
        super.onResume()
        homeViewModel.refreshRoleAndPermissions(triggerSync = false)
        window.decorView.post {
            homeViewModel.syncOnResume()
        }
    }

    private fun requestDefaultSmsRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
            }
        } else {
            val intent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
            }
            roleLauncher.launch(intent)
        }
    }

    private fun requestRequiredPermissions() {
        val perms = buildList {
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_MMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionsLauncher.launch(perms.toTypedArray())
    }

    companion object {
        internal fun extractDeepLinkTarget(intent: Intent?): DeepLinkTarget? {
            if (intent == null) return null
            val convId = intent.getLongExtra("conversation_id", -1L).takeIf { it > 0L }
            if (convId != null) {
                return DeepLinkTarget.Conversation(convId)
            }
            val recipient = extractRecipientFromSendIntent(intent)
            val body = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!recipient.isNullOrBlank()) {
                val splitRecipients = recipient.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
                return if (splitRecipients.size == 1) {
                    DeepLinkTarget.ContactChat(splitRecipients.first(), body.orEmpty())
                } else {
                    DeepLinkTarget.NewMessage(recipient, body.orEmpty())
                }
            }
            if (!body.isNullOrBlank()) {
                return DeepLinkTarget.NewMessage("", body)
            }
            return null
        }

        internal fun extractRecipientFromSendIntent(intent: Intent?): String? {
            if (intent == null) return null
            val action = intent.action
            if (action == Intent.ACTION_SENDTO || action == Intent.ACTION_SEND || action == Intent.ACTION_VIEW) {
                val rawPart = intent.data?.schemeSpecificPart?.substringBefore('?')
                val decoded = rawPart?.let { Uri.decode(it) }?.removePrefix("//")?.trim()
                if (!decoded.isNullOrBlank()) return decoded
                val extraAddress = intent.getStringExtra("address")?.trim()
                if (!extraAddress.isNullOrBlank()) return extraAddress
            }
            return null
        }
    }
}
