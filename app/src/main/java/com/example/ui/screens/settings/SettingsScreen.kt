package com.example.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.automirrored.filled.ForwardToInbox
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.AutoDelete
import androidx.core.content.IntentCompat
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.core.preferences.AppAccentPalette
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppSettings
import com.example.core.preferences.FontScalePreset
import com.example.core.preferences.ThemeMode
import com.example.ui.theme.primaryColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenHiddenVault: () -> Unit,
    onOpenAutoForward: () -> Unit = {},
    onOpenForwardingHistory: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenBlockedContacts: () -> Unit = {},
    onOpenBlockedMessages: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val blockedSenders by container.repository.blockedSenders.collectAsStateWithLifecycle(initialValue = emptyList())
    val blockedConvs by container.repository.blockedConversations.collectAsStateWithLifecycle(initialValue = emptyList())
    val blockedMsgs by container.repository.blockedMessages.collectAsStateWithLifecycle(initialValue = emptyList())
    val senderNotifs by container.repository.senderNotifications.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeAutoForwards by container.repository.activeAutoForwardRules.collectAsStateWithLifecycle(initialValue = emptyList())
    val trashedCount by container.repository.trashedMessagesCount.collectAsStateWithLifecycle(initialValue = 0)
    val totalMessages by container.repository.totalMessagesCount.collectAsStateWithLifecycle(initialValue = 0)
    val totalConversations by container.repository.totalConversationsCount.collectAsStateWithLifecycle(initialValue = 0)
    val allConvs by container.repository.conversations.collectAsStateWithLifecycle(initialValue = emptyList())
    val hiddenMsgs by container.repository.hiddenMessages.collectAsStateWithLifecycle(initialValue = emptyList())
    val hiddenConvsCount = remember(allConvs) { allConvs.count { it.isHiddenInVault } }
    val hiddenMsgsCount = hiddenMsgs.size
    val sims = remember { container.smsProviderManager.getAvailableSims() }

    var showAboutArchitectureDialog by remember { mutableStateOf(false) }
    var showUsageGuideDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showRenameVaultDialog by remember { mutableStateOf(false) }
    var showDisableHiddenConfirm by remember { mutableStateOf(false) }
    var showAutoReplyDialog by remember { mutableStateOf(false) }
    var showSenderOverridesDialog by remember { mutableStateOf(false) }

    var showYearPickerDialog by remember { mutableStateOf(false) }
    var availableYears by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var pendingYearDelete by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pendingKeepLatestDelete by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    var sliderFontScale by remember { mutableFloatStateOf(settings.fontScaleFactor) }
    LaunchedEffect(settings.fontScaleFactor) {
        sliderFontScale = settings.fontScaleFactor
    }

    val globalRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = res.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            scope.launch {
                container.preferencesRepository.updateSettings { it.copy(globalRingtoneUri = uri?.toString().orEmpty()) }
            }
        }
    }

    val hiddenRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = res.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            scope.launch {
                container.preferencesRepository.updateSettings { it.copy(hiddenBoxRingtoneUri = uri?.toString().orEmpty()) }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance & Customization
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_appearance),
                    icon = Icons.Default.Palette
                ) {
                    Text(stringResource(R.string.theme_mode), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val modeLabel = when (mode) {
                                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            }
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    scope.launch {
                                        container.preferencesRepository.updateSettings { it.copy(themeMode = mode) }
                                    }
                                },
                                label = { Text(modeLabel) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.accent_color), style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        AppAccentPalette.entries.forEach { palette ->
                            val selected = settings.accentPalette == palette
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 34.dp else 28.dp)
                                    .clip(CircleShape)
                                    .background(palette.primaryColor())
                                    .clickable {
                                        scope.launch {
                                            container.preferencesRepository.updateSettings { it.copy(accentPalette = palette) }
                                        }
                                    }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    val fontPercent = (sliderFontScale * 100f).roundToInt()
                    val fontLabel = when {
                        sliderFontScale < 0.95f -> stringResource(R.string.font_small)
                        sliderFontScale <= 1.05f -> stringResource(R.string.font_normal)
                        sliderFontScale <= 1.25f -> stringResource(R.string.font_large)
                        else -> stringResource(R.string.font_extra_large)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.font_size),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$fontLabel (${stringResource(R.string.font_size_percent, fontPercent)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (kotlin.math.abs(sliderFontScale - 1.0f) > 0.01f) {
                            TextButton(
                                onClick = {
                                    sliderFontScale = 1.0f
                                    scope.launch {
                                        container.preferencesRepository.updateSettings {
                                            it.copy(fontScaleFactor = 1.0f, fontScale = FontScalePreset.NORMAL)
                                        }
                                    }
                                }
                            ) {
                                Text(stringResource(R.string.font_size_reset))
                            }
                        }
                    }
                    Slider(
                        value = sliderFontScale,
                        onValueChange = { raw ->
                            sliderFontScale = (raw * 20f).roundToInt() / 20f
                        },
                        onValueChangeFinished = {
                            val clamped = sliderFontScale.coerceIn(0.85f, 1.45f)
                            val nearestPreset = FontScalePreset.entries.minByOrNull {
                                kotlin.math.abs(it.scale - clamped)
                            } ?: FontScalePreset.NORMAL
                            scope.launch {
                                container.preferencesRepository.updateSettings {
                                    it.copy(fontScaleFactor = clamped, fontScale = nearestPreset)
                                }
                            }
                        },
                        valueRange = 0.85f..1.45f,
                        steps = 11,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("font_size_slider")
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.font_size_preview_sample),
                            fontSize = (15f * sliderFontScale).sp,
                            lineHeight = (22f * sliderFontScale).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.language_direction), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.language == AppLanguage.SYSTEM,
                            onClick = { scope.launch { container.preferencesRepository.updateSettings { it.copy(language = AppLanguage.SYSTEM) } } },
                            label = { Text(stringResource(R.string.theme_system)) }
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.ARABIC,
                            onClick = { scope.launch { container.preferencesRepository.updateSettings { it.copy(language = AppLanguage.ARABIC) } } },
                            label = { Text("العربية (RTL)") }
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.ENGLISH,
                            onClick = { scope.launch { container.preferencesRepository.updateSettings { it.copy(language = AppLanguage.ENGLISH) } } },
                            label = { Text("English (LTR)") }
                        )
                    }
                }
            }

            // 2. Privacy & Security
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_privacy),
                    icon = Icons.Default.Security
                ) {
                    SettingsSwitchRow(stringResource(R.string.privacy_lockscreen_preview), settings.showContentInLockscreen) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(showContentInLockscreen = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.privacy_otp_detection), settings.otpDetectionEnabled) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(otpDetectionEnabled = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.privacy_suspicious_link), settings.suspiciousLinkProtection) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(suspiciousLinkProtection = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.privacy_spam_detection), settings.spamDetectionEnabled) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(spamDetectionEnabled = v) } }
                    }
                }
            }

            // 3. Notifications & Sounds
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_notifications),
                    icon = Icons.Default.Notifications
                ) {
                    SettingsSwitchRow(stringResource(R.string.notif_global), settings.globalNotificationsEnabled) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(globalNotificationsEnabled = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.notif_vibrate), settings.globalVibrate) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(globalVibrate = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.notif_unread_counters), settings.globalShowUnreadBadge) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(globalShowUnreadBadge = v) } }
                    }
                    SettingsSwitchRow(stringResource(R.string.notif_preview_text), settings.globalShowPreview) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(globalShowPreview = v) } }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                }
                                globalRingtoneLauncher.launch(intent)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.notif_global_tone))
                        }
                        OutlinedButton(
                            onClick = { showSenderOverridesDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.notif_sender_tones, senderNotifs.size))
                        }
                    }
                }
            }

            // 4. Hidden Box (Collapsed by default)
            item {
                ExpandableSettingsCard(
                    title = stringResource(R.string.settings_hidden_box),
                    subtitle = stringResource(if (settings.hiddenBoxVisible) R.string.status_on else R.string.status_disabled),
                    icon = Icons.Default.Lock,
                    initiallyExpanded = false,
                    testTag = "settings_card_hidden_box"
                ) {
                    SettingsSwitchRow(stringResource(R.string.hidden_enable), settings.hiddenBoxVisible) { v ->
                        if (v) {
                            scope.launch { container.preferencesRepository.updateSettings { it.copy(hiddenBoxVisible = true) } }
                        } else if (hiddenConvsCount > 0 || hiddenMsgsCount > 0) {
                            showDisableHiddenConfirm = true
                        } else {
                            scope.launch {
                                container.preferencesRepository.updateSettings { it.copy(hiddenBoxVisible = false) }
                                container.repository.unhideAllHiddenContent()
                            }
                        }
                    }
                    SettingsSwitchRow(stringResource(R.string.hidden_show_in_bar), settings.showHiddenVaultInHomeBar) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(showHiddenVaultInHomeBar = v) } }
                    }
                    if (!settings.showHiddenVaultInHomeBar) {
                        Text(
                            text = stringResource(R.string.hidden_bar_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    SettingsSwitchRow(stringResource(R.string.hidden_show_preview), settings.hiddenBoxShowNotificationContent) { v ->
                        scope.launch {
                            container.preferencesRepository.updateSettings { it.copy(hiddenBoxShowNotificationContent = v) }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    if (settings.hiddenBoxRingtoneUri.isNotBlank()) {
                                        putExtra(
                                            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                            runCatching { Uri.parse(settings.hiddenBoxRingtoneUri) }.getOrNull()
                                        )
                                    }
                                }
                                hiddenRingtoneLauncher.launch(intent)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hidden_ringtone_button")
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (settings.hiddenBoxRingtoneUri.isBlank()) R.string.hidden_ringtone_button
                                    else R.string.hidden_ringtone_set
                                )
                            )
                        }
                        if (settings.hiddenBoxRingtoneUri.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        container.preferencesRepository.updateSettings { it.copy(hiddenBoxRingtoneUri = "") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.hidden_ringtone_clear))
                            }
                        }
                    }
                    SettingsSwitchRow(stringResource(R.string.hidden_pin_lock), settings.hiddenBoxPinEnabled) { v ->
                        if (v) showSetPinDialog = true
                        else scope.launch {
                            container.preferencesRepository.updateSettings {
                                it.copy(hiddenBoxPinEnabled = false, hiddenBoxPinHash = "", hiddenBoxPinSalt = "")
                            }
                        }
                    }
                    SettingsSwitchRow(stringResource(R.string.hidden_biometric_unlock), settings.hiddenBoxBiometricEnabled) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(hiddenBoxBiometricEnabled = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showRenameVaultDialog = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.hidden_rename_button, settings.hiddenBoxName))
                        }
                        Button(onClick = onOpenHiddenVault, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.hidden_open_vault))
                        }
                    }
                }
            }

            // 5. Category Management
            item {
                SettingsNavigationCard(
                    title = stringResource(R.string.settings_categories),
                    subtitle = stringResource(R.string.settings_categories_subtitle),
                    icon = Icons.Default.Category,
                    onClick = onOpenCategories
                )
            }

            // 6. Messages & Sending (Delay Sending & Auto Reply)
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_sending),
                    icon = Icons.AutoMirrored.Filled.Send
                ) {
                    SettingsSwitchRow(stringResource(R.string.sending_delay_toggle), settings.delaySendingEnabled) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(delaySendingEnabled = v) } }
                    }
                    if (settings.delaySendingEnabled) {
                        Text(stringResource(R.string.sending_delay_duration), style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 5, 10, 15).forEach { sec ->
                                FilterChip(
                                    selected = settings.delaySendingSeconds == sec,
                                    onClick = {
                                        scope.launch {
                                            container.preferencesRepository.updateSettings { it.copy(delaySendingSeconds = sec) }
                                        }
                                    },
                                    label = { Text(stringResource(R.string.seconds_short, sec)) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.auto_reply_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (settings.autoReplyEnabled) {
                                    stringResource(R.string.auto_reply_active_status, settings.autoReplyCooldownMinutes)
                                } else {
                                    stringResource(R.string.status_disabled)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.autoReplyEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Badge(
                            containerColor = if (settings.autoReplyEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(stringResource(if (settings.autoReplyEnabled) R.string.status_on else R.string.status_off))
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { showAutoReplyDialog = true }) { Text(stringResource(R.string.configure)) }
                    }
                }
            }

            // 6b. Auto-Forward (Single Unified Card — Collapsed by default)
            item {
                ExpandableSettingsCard(
                    title = stringResource(R.string.settings_auto_forward),
                    subtitle = stringResource(R.string.settings_auto_forward_subtitle, activeAutoForwards.size),
                    icon = Icons.AutoMirrored.Filled.ForwardToInbox,
                    initiallyExpanded = false,
                    testTag = "settings_card_auto_forward"
                ) {
                    Text(
                        text = stringResource(R.string.auto_forward_max_messages_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 100, 200, 300, 400, 500).forEach { limit ->
                            FilterChip(
                                selected = settings.autoForwardMaxMessagesPerChat == limit,
                                onClick = {
                                    scope.launch {
                                        container.preferencesRepository.updateSettings {
                                            it.copy(autoForwardMaxMessagesPerChat = limit)
                                        }
                                    }
                                },
                                label = { Text("$limit") }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.auto_forward_max_duration_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            1 to R.string.duration_1_month,
                            2 to R.string.duration_2_months,
                            3 to R.string.duration_3_months
                        ).forEach { (months, labelRes) ->
                            FilterChip(
                                selected = settings.autoForwardMaxDurationMonths == months,
                                onClick = {
                                    scope.launch {
                                        container.preferencesRepository.updateSettings {
                                            it.copy(autoForwardMaxDurationMonths = months)
                                        }
                                    }
                                },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    SettingsInlineNavRow(
                        title = stringResource(R.string.settings_auto_forward),
                        subtitle = stringResource(R.string.settings_auto_forward_subtitle, activeAutoForwards.size),
                        icon = Icons.AutoMirrored.Filled.ForwardToInbox,
                        onClick = onOpenAutoForward
                    )

                    HorizontalDivider()

                    SettingsInlineNavRow(
                        title = stringResource(R.string.settings_forwarding_history),
                        subtitle = stringResource(R.string.settings_forwarding_history_subtitle),
                        icon = Icons.Default.History,
                        onClick = onOpenForwardingHistory
                    )
                }
            }

            // 7. Delivery Reports
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_delivery_reports),
                    icon = Icons.Default.DoneAll
                ) {
                    SettingsSwitchRow(stringResource(R.string.delivery_reports_toggle), settings.requestDeliveryReports) { v ->
                        scope.launch { container.preferencesRepository.updateSettings { it.copy(requestDeliveryReports = v) } }
                    }
                    Text(
                        text = stringResource(R.string.delivery_reports_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 8. SIM Cards
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_sim),
                    icon = Icons.Default.SimCard
                ) {
                    if (sims.isEmpty()) {
                        Text(stringResource(R.string.sim_single_active), style = MaterialTheme.typography.bodySmall)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.defaultSimSlotId == -1,
                                onClick = {
                                    scope.launch { container.preferencesRepository.updateSettings { it.copy(defaultSimSlotId = -1) } }
                                },
                                label = { Text(stringResource(R.string.sim_system_default)) }
                            )
                            sims.forEach { sim ->
                                FilterChip(
                                    selected = settings.defaultSimSlotId == sim.subscriptionId,
                                    onClick = {
                                        scope.launch {
                                            container.preferencesRepository.updateSettings { it.copy(defaultSimSlotId = sim.subscriptionId) }
                                        }
                                    },
                                    label = { Text("${sim.displayName} (${sim.carrierName})") }
                                )
                            }
                        }
                    }
                }
            }

            // 9. Blocking & Spam (Samsung Messages style)
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_blocking),
                    icon = Icons.Default.Block
                ) {
                    SettingsInlineNavRow(
                        title = stringResource(R.string.blocked_contacts_title),
                        subtitle = stringResource(R.string.blocked_contacts_subtitle, blockedSenders.size),
                        icon = Icons.Default.Block,
                        onClick = onOpenBlockedContacts
                    )
                    HorizontalDivider()
                    SettingsInlineNavRow(
                        title = stringResource(R.string.blocked_messages_title),
                        subtitle = stringResource(
                            R.string.blocked_messages_subtitle,
                            blockedConvs.size,
                            blockedMsgs.size
                        ),
                        icon = Icons.Default.Security,
                        onClick = onOpenBlockedMessages
                    )
                }
            }

            // 10. Delete Options (Trash & Old Messages — Collapsed by default, NO Auto-Delete)
            item {
                ExpandableSettingsCard(
                    title = stringResource(R.string.settings_delete_options),
                    subtitle = stringResource(R.string.trash_subtitle, trashedCount),
                    icon = Icons.Default.Delete,
                    initiallyExpanded = false,
                    testTag = "settings_card_delete_options"
                ) {
                    SettingsInlineNavRow(
                        title = stringResource(R.string.trash_title),
                        subtitle = stringResource(R.string.trash_subtitle, trashedCount),
                        icon = Icons.Default.RestoreFromTrash,
                        onClick = onOpenTrash
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = stringResource(R.string.old_messages_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SettingsInlineNavRow(
                        title = stringResource(R.string.delete_by_year),
                        subtitle = stringResource(R.string.delete_by_year_subtitle),
                        icon = Icons.Default.AutoDelete,
                        onClick = {
                            scope.launch {
                                availableYears = container.repository.getAvailableMessageYears()
                                showYearPickerDialog = true
                            }
                        }
                    )

                    Text(
                        text = stringResource(R.string.delete_older_than_latest_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5000, 3000, 1000).forEach { keepCount ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val willMove = container.repository.countMessagesOlderThanLatest(keepCount)
                                        if (willMove <= 0) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.no_older_messages_toast, keepCount),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            pendingKeepLatestDelete = keepCount to willMove
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(stringResource(R.string.keep_latest_option, keepCount))
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.old_messages_no_auto_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 11. Backup & Restore
            item {
                SettingsNavigationCard(
                    title = stringResource(R.string.settings_backup),
                    subtitle = stringResource(R.string.backup_stats_subtitle, totalMessages, totalConversations),
                    icon = Icons.Default.Backup,
                    onClick = onOpenBackupRestore
                )
            }

            // 12. About App
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_about),
                    icon = Icons.Default.Info
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.app_full_name), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.about_company), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.about_email),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAboutArchitectureDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("about_architecture_button")
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.about_architecture_title))
                        }
                        Button(
                            onClick = { showUsageGuideDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("about_usage_guide_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.usage_guide_title))
                        }
                    }
                }
            }
        }
    }

    if (showAboutArchitectureDialog) {
        AlertDialog(
            onDismissRequest = { showAboutArchitectureDialog = false },
            title = { Text(stringResource(R.string.about_architecture_title)) },
            text = {
                Text(
                    text = stringResource(R.string.about_architecture_body),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                Button(onClick = { showAboutArchitectureDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showUsageGuideDialog) {
        AlertDialog(
            onDismissRequest = { showUsageGuideDialog = false },
            title = { Text(stringResource(R.string.usage_guide_title)) },
            text = {
                Text(
                    text = stringResource(R.string.usage_guide_body),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                Button(onClick = { showUsageGuideDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showYearPickerDialog) {
        AlertDialog(
            onDismissRequest = { showYearPickerDialog = false },
            title = { Text(stringResource(R.string.delete_by_year_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (availableYears.isEmpty()) {
                        Text(stringResource(R.string.delete_by_year_empty))
                    } else {
                        availableYears.forEach { (year, count) ->
                            OutlinedButton(
                                onClick = {
                                    showYearPickerDialog = false
                                    pendingYearDelete = year to count
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.year_message_count, year, count))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showYearPickerDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    pendingYearDelete?.let { (year, count) ->
        AlertDialog(
            onDismissRequest = { pendingYearDelete = null },
            title = { Text(stringResource(R.string.delete_by_year_confirm_title, year)) },
            text = { Text(stringResource(R.string.delete_by_year_confirm_body, count, year)) },
            confirmButton = {
                Button(onClick = {
                    pendingYearDelete = null
                    scope.launch {
                        val moved = container.repository.trashMessagesByYear(year)
                        Toast.makeText(
                            context,
                            context.getString(R.string.moved_count_to_trash_toast, moved),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.move_to_trash_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingYearDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pendingKeepLatestDelete?.let { (keepCount, willMove) ->
        AlertDialog(
            onDismissRequest = { pendingKeepLatestDelete = null },
            title = { Text(stringResource(R.string.delete_older_confirm_title, keepCount)) },
            text = { Text(stringResource(R.string.delete_older_confirm_body, willMove, keepCount)) },
            confirmButton = {
                Button(onClick = {
                    pendingKeepLatestDelete = null
                    scope.launch {
                        val moved = container.repository.trashMessagesOlderThanLatest(keepCount)
                        Toast.makeText(
                            context,
                            context.getString(R.string.moved_count_to_trash_toast, moved),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.move_to_trash_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingKeepLatestDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showSetPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = { Text(stringResource(R.string.set_hidden_pin_title)) },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text(stringResource(R.string.pin_hint_4_digits)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newPin.length >= 4,
                    onClick = {
                        val (hash, salt) = container.securityManager.hashPin(newPin)
                        scope.launch {
                            container.preferencesRepository.updateSettings {
                                it.copy(hiddenBoxPinEnabled = true, hiddenBoxPinHash = hash, hiddenBoxPinSalt = salt)
                            }
                        }
                        showSetPinDialog = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showRenameVaultDialog) {
        var name by remember { mutableStateOf(settings.hiddenBoxName) }
        AlertDialog(
            onDismissRequest = { showRenameVaultDialog = false },
            title = { Text(stringResource(R.string.rename_hidden_box_title)) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        scope.launch {
                            container.preferencesRepository.updateSettings { it.copy(hiddenBoxName = name.trim()) }
                        }
                        showRenameVaultDialog = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameVaultDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showDisableHiddenConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableHiddenConfirm = false },
            title = { Text(stringResource(R.string.hidden_disable_confirm_title)) },
            text = {
                Text(stringResource(R.string.hidden_disable_confirm_body, hiddenConvsCount, hiddenMsgsCount))
            },
            confirmButton = {
                Button(onClick = {
                    showDisableHiddenConfirm = false
                    scope.launch {
                        container.preferencesRepository.updateSettings { it.copy(hiddenBoxVisible = false) }
                        val (unhiddenConvs, unhiddenMsgs) = container.repository.unhideAllHiddenContent()
                        Toast.makeText(
                            context,
                            context.getString(R.string.hidden_unhidden_toast, unhiddenConvs, unhiddenMsgs),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.hidden_disable_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableHiddenConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAutoReplyDialog) {
        var enabled by remember { mutableStateOf(settings.autoReplyEnabled) }
        var msg by remember { mutableStateOf(settings.autoReplyMessage) }
        var schedule by remember { mutableStateOf(settings.autoReplyScheduleEnabled) }
        var startHr by remember { mutableStateOf(settings.autoReplyStartHour.toString()) }
        var endHr by remember { mutableStateOf(settings.autoReplyEndHour.toString()) }
        var cooldown by remember { mutableStateOf(settings.autoReplyCooldownMinutes.toString()) }

        AlertDialog(
            onDismissRequest = { showAutoReplyDialog = false },
            title = { Text(stringResource(R.string.auto_reply_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSwitchRow(stringResource(R.string.auto_reply_enable_switch), enabled) { enabled = it }
                    OutlinedTextField(
                        value = msg,
                        onValueChange = { msg = it },
                        label = { Text(stringResource(R.string.auto_reply_message_label)) },
                        maxLines = 3
                    )
                    OutlinedTextField(
                        value = cooldown,
                        onValueChange = { cooldown = it.filter(Char::isDigit) },
                        label = { Text(stringResource(R.string.auto_reply_cooldown_label)) },
                        singleLine = true
                    )
                    SettingsSwitchRow(stringResource(R.string.auto_reply_schedule_switch), schedule) { schedule = it }
                    if (schedule) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = startHr,
                                onValueChange = { startHr = it.filter(Char::isDigit) },
                                label = { Text(stringResource(R.string.auto_reply_start_hour_label)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = endHr,
                                onValueChange = { endHr = it.filter(Char::isDigit) },
                                label = { Text(stringResource(R.string.auto_reply_end_hour_label)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        container.preferencesRepository.updateSettings {
                            it.copy(
                                autoReplyEnabled = enabled,
                                autoReplyMessage = msg.trim(),
                                autoReplyScheduleEnabled = schedule,
                                autoReplyStartHour = (startHr.toIntOrNull() ?: 22).coerceIn(0, 23),
                                autoReplyEndHour = (endHr.toIntOrNull() ?: 7).coerceIn(0, 23),
                                autoReplyCooldownMinutes = (cooldown.toIntOrNull() ?: 30).coerceAtLeast(1)
                            )
                        }
                    }
                    showAutoReplyDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAutoReplyDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }



    if (showSenderOverridesDialog) {
        AlertDialog(
            onDismissRequest = { showSenderOverridesDialog = false },
            title = { Text(stringResource(R.string.sender_overrides_title)) },
            text = {
                Column {
                    if (senderNotifs.isEmpty()) {
                        Text(stringResource(R.string.sender_overrides_empty))
                    } else {
                        senderNotifs.forEach { sn ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sn.displayAddress, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        stringResource(
                                            if (sn.isMuted) R.string.sender_override_muted else R.string.sender_override_custom
                                        ),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = {
                                    scope.launch { container.repository.deleteSenderNotification(sn.normalizedAddress) }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.remove_override))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSenderOverridesDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun ExpandableSettingsCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    initiallyExpanded: Boolean = false,
    testTag: String = "",
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (!expanded && !subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = 4.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        ListItem(
            headlineContent = { Text(title, fontWeight = FontWeight.Bold) },
            supportingContent = { Text(subtitle) },
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
        )
    }
}

@Composable
private fun SettingsInlineNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
