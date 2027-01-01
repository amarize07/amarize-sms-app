package com.example.ui.screens.hidden

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.core.preferences.AppSettings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenBoxScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onConversationClick: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val conversations by container.repository.conversations.collectAsStateWithLifecycle(initialValue = emptyList())
    val hiddenMessages by container.repository.hiddenMessages.collectAsStateWithLifecycle(initialValue = emptyList())

    val vaultConversations = remember(conversations) { conversations.filter { it.isHiddenInVault } }
    val requiresAuth = settings.hiddenBoxPinEnabled || settings.hiddenBoxBiometricEnabled
    var unlocked by remember(requiresAuth) { mutableStateOf(!requiresAuth) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(requiresAuth, settings.hiddenBoxBiometricEnabled) {
        if (!unlocked && settings.hiddenBoxBiometricEnabled && container.securityManager.canUseBiometrics()) {
            val activity = context as? FragmentActivity
            if (activity != null) {
                container.securityManager.authenticateBiometric(
                    activity = activity,
                    title = settings.hiddenBoxName,
                    subtitle = context.getString(R.string.unlock_hidden_box),
                    negativeText = context.getString(R.string.cancel),
                    onSuccess = { unlocked = true },
                    onError = {}
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(settings.hiddenBoxName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!unlocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(stringResource(R.string.unlock_hidden_box), style = MaterialTheme.typography.titleLarge)

                        if (settings.hiddenBoxPinEnabled) {
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = {
                                    pinInput = it
                                    pinError = false
                                },
                                label = { Text(stringResource(R.string.enter_pin)) },
                                visualTransformation = PasswordVisualTransformation(),
                                isError = pinError,
                                supportingText = if (pinError) {
                                    { Text(stringResource(R.string.wrong_pin)) }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val valid = container.securityManager.verifyPin(
                                        pinInput,
                                        settings.hiddenBoxPinHash,
                                        settings.hiddenBoxPinSalt
                                    )
                                    if (valid) unlocked = true else pinError = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.confirm))
                            }
                        }

                        if (settings.hiddenBoxBiometricEnabled && container.securityManager.canUseBiometrics()) {
                            OutlinedButton(
                                onClick = {
                                    val activity = context as? FragmentActivity ?: return@OutlinedButton
                                    container.securityManager.authenticateBiometric(
                                        activity = activity,
                                        title = settings.hiddenBoxName,
                                        subtitle = context.getString(R.string.unlock_hidden_box),
                                        negativeText = context.getString(R.string.cancel),
                                        onSuccess = { unlocked = true },
                                        onError = {}
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.use_biometric))
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(stringResource(R.string.hidden_chats_tab, vaultConversations.size)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${stringResource(R.string.tab_hidden_messages)} (${hiddenMessages.size})") }
                    )
                }

                if (selectedTab == 0) {
                    if (vaultConversations.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.hidden_chats_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(vaultConversations, key = { it.id }) { conv ->
                                ListItem(
                                    headlineContent = { Text(conv.displayName, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text(conv.snippet, maxLines = 1) },
                                    trailingContent = {
                                        TextButton(onClick = {
                                            scope.launch { container.repository.moveConversationToHiddenVault(conv.id, false) }
                                        }) {
                                            Text(stringResource(R.string.restore_action))
                                        }
                                    },
                                    modifier = Modifier.clickable { onConversationClick(conv.id) }
                                )
                            }
                        }
                    }
                } else {
                    if (hiddenMessages.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.hidden_messages_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                            items(hiddenMessages, key = { it.id }) { msg ->
                                ListItem(
                                    headlineContent = { Text(msg.address, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text(msg.body.ifBlank { "[MMS]" }, maxLines = 2) },
                                    trailingContent = {
                                        IconButton(onClick = {
                                            scope.launch { container.repository.setMessageHidden(msg.id, false) }
                                        }) {
                                            Icon(Icons.Default.Visibility, contentDescription = stringResource(R.string.unhide))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
