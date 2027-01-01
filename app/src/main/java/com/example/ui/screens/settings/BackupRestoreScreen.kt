package com.example.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.backup.AppConfigBackupPreview
import com.example.backup.MessagesBackupPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val totalMessages by container.repository.totalMessagesCount.collectAsStateWithLifecycle(initialValue = 0)
    val totalConversations by container.repository.totalConversationsCount.collectAsStateWithLifecycle(initialValue = 0)
    val trashedCount by container.repository.trashedMessagesCount.collectAsStateWithLifecycle(initialValue = 0)
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    var pendingMessagesPreview by remember { mutableStateOf<MessagesBackupPreview?>(null) }
    var pendingConfigPreview by remember { mutableStateOf<AppConfigBackupPreview?>(null) }

    // 1. XML Messages Export / Import Launchers
    val exportXmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/xml")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val res = withContext(Dispatchers.IO) {
                    container.messagesXmlBackupManager.exportToUri(uri)
                }
                isBusy = false
                statusText = res.fold(
                    onSuccess = { count -> context.getString(R.string.backup_xml_exported, count) },
                    onFailure = { err -> context.getString(R.string.backup_xml_export_failed, err.message.orEmpty()) }
                )
            }
        }
    }

    val importXmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val preview = withContext(Dispatchers.IO) {
                    container.messagesXmlBackupManager.inspectBackupUri(uri)
                }
                isBusy = false
                if (preview.isValid) {
                    pendingMessagesPreview = preview
                } else {
                    statusText = preview.errorMessage ?: context.getString(R.string.backup_xml_invalid)
                }
            }
        }
    }

    // 2. JSON App Config Export / Import Launchers (Strictly separate!)
    val exportConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val res = withContext(Dispatchers.IO) {
                    container.appConfigBackupManager.exportToUri(uri)
                }
                isBusy = false
                statusText = res.fold(
                    onSuccess = { context.getString(R.string.backup_json_exported) },
                    onFailure = { err -> context.getString(R.string.backup_json_export_failed, err.message.orEmpty()) }
                )
            }
        }
    }

    val importConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val preview = withContext(Dispatchers.IO) {
                    container.appConfigBackupManager.inspectBackupUri(uri)
                }
                isBusy = false
                if (preview.isValid) {
                    pendingConfigPreview = preview
                } else {
                    statusText = preview.errorMessage ?: context.getString(R.string.backup_json_invalid)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_backup)) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            statusText?.let { msg ->
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Text(msg, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Summary stats: Total Messages & Total Conversations
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.backup_stats_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = totalMessages.toString(),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.backup_total_messages),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = totalConversations.toString(),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.backup_total_conversations),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (trashedCount > 0) {
                            Text(
                                text = stringResource(R.string.backup_trash_note, trashedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // System 1: Messages Backup (XML <smses>)
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.backup_xml_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            stringResource(R.string.backup_xml_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { exportXmlLauncher.launch("amarize_messages_${System.currentTimeMillis()}.xml") },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_export_xml))
                            }
                            OutlinedButton(
                                onClick = { importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_import_xml))
                            }
                        }
                    }
                }
            }

            // System 2: App Configuration Backup (JSON)
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SettingsBackupRestore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.backup_json_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            stringResource(R.string.backup_json_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { exportConfigLauncher.launch("amarize_config_${System.currentTimeMillis()}.json") },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_export_json))
                            }
                            OutlinedButton(
                                onClick = { importConfigLauncher.launch(arrayOf("application/json", "*/*")) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_import_json))
                            }
                        }
                    }
                }
            }
        }
    }

    // Selective / Full Restore Dialog for XML Messages Backup
    pendingMessagesPreview?.let { preview ->
        var includeSms by remember { mutableStateOf(true) }
        var includeMms by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { pendingMessagesPreview = null },
            title = { Text(stringResource(R.string.restore_xml_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.restore_xml_verified, preview.smsItems.size, preview.mmsItems.size))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeSms, onCheckedChange = { includeSms = it })
                        Text(stringResource(R.string.restore_sms_option, preview.smsItems.size))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeMms, onCheckedChange = { includeMms = it })
                        Text(stringResource(R.string.restore_mms_option, preview.mmsItems.size))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = includeSms || includeMms,
                    onClick = {
                        pendingMessagesPreview = null
                        scope.launch {
                            isBusy = true
                            val result = withContext(Dispatchers.IO) {
                                container.messagesXmlBackupManager.restoreFromPreview(
                                    preview = preview,
                                    includeSms = includeSms,
                                    includeMms = includeMms
                                )
                            }
                            isBusy = false
                            statusText = context.getString(
                                R.string.restore_xml_done,
                                result.restoredSmsCount,
                                result.restoredMmsCount,
                                result.skippedDuplicatesCount
                            )
                            Toast.makeText(context, statusText, Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.restore_now))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMessagesPreview = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Selective / Full Restore Dialog for JSON Config Backup
    pendingConfigPreview?.let { preview ->
        var cats by remember { mutableStateOf(true) }
        var notifs by remember { mutableStateOf(true) }
        var appearance by remember { mutableStateOf(true) }
        var flags by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { pendingConfigPreview = null },
            title = { Text(stringResource(R.string.restore_config_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.restore_config_verified))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = cats, onCheckedChange = { cats = it })
                        Text(stringResource(R.string.restore_cats_rules_option, preview.categoriesCount, preview.rulesCount))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = notifs, onCheckedChange = { notifs = it })
                        Text(stringResource(R.string.restore_notifs_option, preview.senderNotificationsCount))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = appearance, onCheckedChange = { appearance = it })
                        Text(stringResource(R.string.restore_appearance_option))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = flags, onCheckedChange = { flags = it })
                        Text(
                            stringResource(
                                R.string.restore_flags_option,
                                preview.flaggedConversationsCount + preview.hiddenMessagesCount
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = cats || notifs || appearance || flags,
                    onClick = {
                        pendingConfigPreview = null
                        scope.launch {
                            isBusy = true
                            val res = withContext(Dispatchers.IO) {
                                container.appConfigBackupManager.restoreFromPreview(
                                    preview = preview,
                                    restoreCategoriesAndRules = cats,
                                    restoreNotifications = notifs,
                                    restoreAppearanceAndGeneral = appearance,
                                    restoreConversationAndMessageFlags = flags
                                )
                            }
                            isBusy = false
                            statusText = res.fold(
                                onSuccess = { context.getString(R.string.restore_config_done) },
                                onFailure = { context.getString(R.string.restore_error_msg, it.message.orEmpty()) }
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.restore_selected))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfigPreview = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
