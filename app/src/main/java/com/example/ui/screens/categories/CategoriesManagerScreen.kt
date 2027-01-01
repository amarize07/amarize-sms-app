package com.example.ui.screens.categories

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.RuleMatchType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CATEGORY_PALETTE = listOf(
    0xFF1B6EF3L, 0xFF009E73L, 0xFFE67E22L, 0xFF6C5CE7L,
    0xFFD6336CL, 0xFF0EA5E9L, 0xFF16A34AL, 0xFFDC2626L
)

private data class SenderRuleTarget(
    val displayName: String,
    val address: String
)

private enum class RuleUiMode {
    SENDER,
    MESSAGE_TEXT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesManagerScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories by container.repository.categories.collectAsStateWithLifecycle(initialValue = emptyList())
    val rules by container.repository.rules.collectAsStateWithLifecycle(initialValue = emptyList())
    val excluded by container.repository.excludedSenders.collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by container.repository.conversations.collectAsStateWithLifecycle(initialValue = emptyList())

    val regularCategories = remember(categories) { categories.filter { !it.isHiddenVault } }

    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddRuleForCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var excludedInput by remember { mutableStateOf("") }
    var categoryToDelete by remember { mutableStateOf<CategoryEntity?>(null) }
    var pendingExportCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    val exportCategoryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/xml")
    ) { uri: Uri? ->
        val target = pendingExportCategory
        pendingExportCategory = null
        if (uri != null && target != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    container.messagesXmlBackupManager.exportCategoryToUri(target.id, uri)
                }
                res.onSuccess { count ->
                    val msg = if (count == 0) {
                        context.getString(R.string.category_export_xml_empty, target.name)
                    } else {
                        context.getString(R.string.category_export_xml_success, count, target.name)
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.backup_xml_export_failed, err.message ?: "Error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_categories)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("category_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.category_new))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(regularCategories, key = { _, c -> c.id }) { index, cat ->
                val catRules = rules.filter { it.categoryId == cat.id }
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorArgb))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val parentName = cat.parentCategoryId?.let { pid ->
                                    regularCategories.firstOrNull { it.id == pid }?.name
                                }
                                if (parentName != null) {
                                    Text(
                                        stringResource(R.string.category_subcategory_of, parentName),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val mutable = regularCategories.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index - 1, item)
                                    scope.launch { container.repository.reorderCategories(mutable) }
                                }
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                            }
                            IconButton(
                                enabled = index < regularCategories.lastIndex,
                                onClick = {
                                    val mutable = regularCategories.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    scope.launch { container.repository.reorderCategories(mutable) }
                                }
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                            }
                            IconButton(onClick = { editingCategory = cat }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.category_edit))
                            }
                            IconButton(onClick = { categoryToDelete = cat }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }

                        if (catRules.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            catRules.forEach { rule ->
                                val matchTypeLabel = when (rule.matchType) {
                                    RuleMatchType.SENDER_NUMBER.name,
                                    RuleMatchType.SENDER_ID.name -> stringResource(R.string.rule_type_sender)
                                    RuleMatchType.MESSAGE_TEXT.name -> stringResource(R.string.rule_type_text)
                                    else -> rule.matchType
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Rule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "$matchTypeLabel: \"${rule.pattern}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { scope.launch { container.repository.deleteCategoryRule(rule.id) } }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (cat.notificationsEnabled) R.string.category_alerts_on else R.string.category_alerts_muted
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        pendingExportCategory = cat
                                        val safeName = cat.name
                                            .trim()
                                            .replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
                                            .ifBlank { "category_${cat.id}" }
                                        exportCategoryLauncher.launch("amarize_${safeName}_${System.currentTimeMillis()}.xml")
                                    },
                                    modifier = Modifier.testTag("category_export_xml_${cat.id}")
                                ) {
                                    Icon(
                                        Icons.Default.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.category_export_xml))
                                }
                                TextButton(
                                    onClick = { showAddRuleForCategory = cat },
                                    modifier = Modifier.testTag("category_add_rule_${cat.id}")
                                ) {
                                    Text(stringResource(R.string.category_add_rule))
                                }
                            }
                        }
                    }
                }
            }

            // Excluded Senders from Auto-Categorization
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.category_excluded_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = excludedInput,
                                onValueChange = { excludedInput = it },
                                placeholder = { Text(stringResource(R.string.category_excluded_hint)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                val valStr = excludedInput.trim()
                                if (valStr.isNotBlank()) {
                                    scope.launch { container.repository.addExcludedSender(valStr) }
                                    excludedInput = ""
                                }
                            }) {
                                Text(stringResource(R.string.category_exclude_action))
                            }
                        }
                        excluded.forEach { ex ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ex.displayAddress, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    scope.launch { container.repository.removeExcludedSender(ex.normalizedAddress) }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingCategory != null) {
        CategoryEditDialog(
            initial = editingCategory,
            availableParents = regularCategories.filter { it.id != editingCategory?.id },
            onDismiss = {
                showCreateDialog = false
                editingCategory = null
            },
            onSave = { cat ->
                scope.launch {
                    val toSave = if (cat.id == 0L) cat.copy(sortOrder = regularCategories.size) else cat
                    container.repository.saveCategory(toSave)
                }
                showCreateDialog = false
                editingCategory = null
            }
        )
    }

    showAddRuleForCategory?.let { targetCat ->
        val conversationSenders = remember(conversations) {
            conversations
                .map { it.displayName.ifBlank { it.address } to it.address }
                .filter { it.second.isNotBlank() }
        }
        AddRuleDialog(
            categoryName = targetCat.name,
            container = container,
            conversationSenders = conversationSenders,
            onDismiss = { showAddRuleForCategory = null },
            onSaveRules = { newRules, applyExisting ->
                scope.launch {
                    val existingForCat = rules.filter { it.categoryId == targetCat.id }
                    for ((matchType, pattern) in newRules) {
                        val clean = pattern.trim()
                        if (clean.isBlank()) continue
                        val alreadyExists = existingForCat.any {
                            it.matchType == matchType.name && it.pattern.equals(clean, ignoreCase = true)
                        }
                        if (!alreadyExists) {
                            container.repository.saveCategoryRule(
                                CategoryRuleEntity(
                                    categoryId = targetCat.id,
                                    matchType = matchType.name,
                                    pattern = clean,
                                    applyToExisting = applyExisting,
                                    isEnabled = true
                                )
                            )
                        }
                    }
                }
                showAddRuleForCategory = null
            }
        )
    }

    categoryToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text(stringResource(R.string.category_delete_title, target.name)) },
            text = {
                Text(stringResource(R.string.category_delete_body))
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { container.repository.deleteCategorySafely(target.id) }
                    categoryToDelete = null
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditDialog(
    initial: CategoryEntity?,
    availableParents: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (CategoryEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var colorArgb by remember { mutableLongStateOf(initial?.colorArgb ?: CATEGORY_PALETTE.first()) }
    var parentId by remember { mutableStateOf(initial?.parentCategoryId) }
    var notifEnabled by remember { mutableStateOf(initial?.notificationsEnabled ?: true) }
    var ringtoneUri by remember { mutableStateOf(initial?.ringtoneUri ?: "") }
    var showBadge by remember { mutableStateOf(initial?.showUnreadBadge ?: true) }
    var showContent by remember { mutableStateOf(initial?.showNotificationContent ?: true) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = res.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            ringtoneUri = uri?.toString().orEmpty()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.category_new else R.string.category_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.category_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.category_color_label), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CATEGORY_PALETTE.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(if (colorArgb == argb) 32.dp else 26.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { colorArgb = argb }
                        )
                    }
                }
                if (availableParents.isNotEmpty()) {
                    Text(stringResource(R.string.category_parent_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = parentId == null,
                            onClick = { parentId = null },
                            label = { Text(stringResource(R.string.category_parent_none)) }
                        )
                        availableParents.forEach { p ->
                            FilterChip(
                                selected = parentId == p.id,
                                onClick = { parentId = p.id },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.category_notif_enabled), modifier = Modifier.weight(1f))
                    Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.category_show_badge), modifier = Modifier.weight(1f))
                    Switch(checked = showBadge, onCheckedChange = { showBadge = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.category_show_content), modifier = Modifier.weight(1f))
                    Switch(checked = showContent, onCheckedChange = { showContent = it })
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        }
                        ringtoneLauncher.launch(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (ringtoneUri.isBlank()) R.string.category_custom_tone else R.string.category_custom_tone_set))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: CategoryEntity(name = name, colorArgb = colorArgb)).copy(
                            name = name.trim(),
                            colorArgb = colorArgb,
                            parentCategoryId = parentId,
                            notificationsEnabled = notifEnabled,
                            ringtoneUri = ringtoneUri,
                            showUnreadBadge = showBadge,
                            showNotificationContent = showContent
                        )
                    )
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRuleDialog(
    categoryName: String,
    container: AppContainer,
    conversationSenders: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSaveRules: (List<Pair<RuleMatchType, String>>, Boolean) -> Unit
) {
    var mode by remember { mutableStateOf(RuleUiMode.SENDER) }
    var textPattern by remember { mutableStateOf("") }
    var senderQuery by remember { mutableStateOf("") }
    var selectedSenders by remember { mutableStateOf<List<SenderRuleTarget>>(emptyList()) }
    var applyExisting by remember { mutableStateOf(true) }
    var allCandidates by remember { mutableStateOf<List<Pair<String, String>>>(conversationSenders) }

    LaunchedEffect(Unit) {
        val deviceContacts = withContext(Dispatchers.IO) {
            container.smsProviderManager.queryDeviceContacts()
        }
        val merged = (deviceContacts + conversationSenders)
            .filter { it.second.isNotBlank() }
            .distinctBy { SmartMessageAnalyzer.normalizeAddress(it.second) }
        allCandidates = merged
    }

    fun addSender(name: String, address: String) {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return
        val alreadyPresent = selectedSenders.any { existing ->
            SmartMessageAnalyzer.matchesAddress(existing.address, trimmed) ||
                existing.address.equals(trimmed, ignoreCase = true)
        }
        if (!alreadyPresent) {
            selectedSenders = selectedSenders + SenderRuleTarget(
                displayName = name.trim().ifBlank { trimmed },
                address = trimmed
            )
        }
    }

    fun toggleSender(name: String, address: String) {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return
        val existing = selectedSenders.firstOrNull {
            SmartMessageAnalyzer.matchesAddress(it.address, trimmed) ||
                it.address.equals(trimmed, ignoreCase = true)
        }
        if (existing != null) {
            selectedSenders = selectedSenders.filterNot { it == existing }
        } else {
            selectedSenders = selectedSenders + SenderRuleTarget(
                displayName = name.trim().ifBlank { trimmed },
                address = trimmed
            )
            senderQuery = ""
        }
    }

    fun commitTypedQuery() {
        val tokens = senderQuery.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
        tokens.forEach { token -> addSender(token, token) }
        senderQuery = ""
    }

    val filteredSenders = remember(senderQuery, allCandidates) {
        val q = senderQuery.trim()
        if (q.isEmpty()) {
            allCandidates.take(100)
        } else {
            allCandidates.filter { (name, num) ->
                SmartMessageAnalyzer.matchesContactQuery(name, num, q) ||
                    num.contains(q, ignoreCase = true) ||
                    name.contains(q, ignoreCase = true)
            }.take(150)
        }
    }

    val trimmedQuery = senderQuery.trim()
    val showManualAddRow = trimmedQuery.isNotBlank() &&
        selectedSenders.none {
            SmartMessageAnalyzer.matchesAddress(it.address, trimmedQuery) ||
                it.address.equals(trimmedQuery, ignoreCase = true)
        } &&
        filteredSenders.none { (_, num) ->
            SmartMessageAnalyzer.matchesAddress(num, trimmedQuery) ||
                num.equals(trimmedQuery, ignoreCase = true)
        }

    val canSave = when (mode) {
        RuleUiMode.SENDER -> selectedSenders.isNotEmpty() || trimmedQuery.isNotBlank()
        RuleUiMode.MESSAGE_TEXT -> textPattern.isNotBlank()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_rule_title, categoryName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mode == RuleUiMode.SENDER,
                        onClick = { mode = RuleUiMode.SENDER },
                        label = { Text(stringResource(R.string.rule_type_sender)) },
                        modifier = Modifier.testTag("rule_mode_sender")
                    )
                    FilterChip(
                        selected = mode == RuleUiMode.MESSAGE_TEXT,
                        onClick = { mode = RuleUiMode.MESSAGE_TEXT },
                        label = { Text(stringResource(R.string.rule_type_text)) },
                        modifier = Modifier.testTag("rule_mode_text")
                    )
                }

                if (mode == RuleUiMode.MESSAGE_TEXT) {
                    OutlinedTextField(
                        value = textPattern,
                        onValueChange = { textPattern = it },
                        label = { Text(stringResource(R.string.rule_pattern_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rule_text_pattern_input")
                    )
                } else {
                    if (selectedSenders.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selected_rule_senders_chips"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            selectedSenders.forEach { target ->
                                val chipLabel = if (target.displayName != target.address) {
                                    "${target.displayName} (${target.address})"
                                } else {
                                    target.address
                                }
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        selectedSenders = selectedSenders.filterNot { it == target }
                                    },
                                    label = { Text(chipLabel) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.remove_recipient),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = senderQuery,
                        onValueChange = { updated ->
                            if (updated.contains(',') || updated.contains(';')) {
                                val parts = updated.split(',', ';')
                                parts.dropLast(1).forEach { token ->
                                    val clean = token.trim()
                                    if (clean.isNotBlank()) addSender(clean, clean)
                                }
                                senderQuery = parts.lastOrNull().orEmpty()
                            } else {
                                senderQuery = updated
                            }
                        },
                        label = { Text(stringResource(R.string.rule_sender_search_hint)) },
                        trailingIcon = {
                            if (senderQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { commitTypedQuery() },
                                    modifier = Modifier.testTag("rule_add_sender_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_recipient))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commitTypedQuery() }),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rule_sender_input")
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        if (showManualAddRow) {
                            item(key = "manual_sender_row") {
                                ListItem(
                                    headlineContent = {
                                        Text(stringResource(R.string.rule_add_manual_sender, trimmedQuery))
                                    },
                                    leadingContent = {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null)
                                    },
                                    modifier = Modifier
                                        .clickable { commitTypedQuery() }
                                        .testTag("rule_manual_add_row")
                                )
                            }
                        }

                        if (filteredSenders.isEmpty() && !showManualAddRow) {
                            item(key = "empty_senders") {
                                Text(
                                    text = stringResource(R.string.rule_no_matching_senders),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filteredSenders,
                                key = { index, (name, addr) -> "${name}_${addr}_$index" }
                            ) { _, (name, addr) ->
                                val isSelected = selectedSenders.any {
                                    SmartMessageAnalyzer.matchesAddress(it.address, addr) ||
                                        it.address.equals(addr, ignoreCase = true)
                                }
                                ListItem(
                                    headlineContent = { Text(name) },
                                    supportingContent = if (name != addr) {
                                        { Text(addr) }
                                    } else null,
                                    leadingContent = {
                                        Icon(Icons.Default.Person, contentDescription = null)
                                    },
                                    trailingContent = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else null,
                                    colors = if (isSelected) {
                                        ListItemDefaults.colors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                        )
                                    } else {
                                        ListItemDefaults.colors()
                                    },
                                    modifier = Modifier.clickable { toggleSender(name, addr) }
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rule_apply_existing), modifier = Modifier.weight(1f))
                    Switch(checked = applyExisting, onCheckedChange = { applyExisting = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val rulesToSave = when (mode) {
                        RuleUiMode.MESSAGE_TEXT -> listOf(RuleMatchType.MESSAGE_TEXT to textPattern.trim())
                        RuleUiMode.SENDER -> {
                            val pendingTyped = senderQuery
                                .split(',', ';')
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                            val addresses = (selectedSenders.map { it.address } + pendingTyped)
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .distinctBy { SmartMessageAnalyzer.normalizeAddress(it) }
                            addresses.map { addr ->
                                val matchType = if (addr.any { it.isDigit() }) {
                                    RuleMatchType.SENDER_NUMBER
                                } else {
                                    RuleMatchType.SENDER_ID
                                }
                                matchType to addr
                            }
                        }
                    }
                    onSaveRules(rulesToSave, applyExisting)
                }
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
