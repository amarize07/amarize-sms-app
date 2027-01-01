package com.example.ui.screens.compose

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.AppContainer
import com.example.R
import com.example.core.smart.SmartMessageAnalyzer
import com.example.telephony.SimInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class RecipientTarget(
    val displayName: String,
    val address: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(
    container: AppContainer,
    initialRecipient: String = "",
    initialBody: String = "",
    onBack: () -> Unit,
    onConversationCreated: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedRecipients by remember {
        val initialList = initialRecipient
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { SmartMessageAnalyzer.normalizeAddress(it) }
            .map { RecipientTarget(displayName = it, address = it) }
        mutableStateOf(initialList)
    }
    var recipientQuery by remember { mutableStateOf("") }
    var messageBody by remember { mutableStateOf(initialBody) }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var contacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sims by remember { mutableStateOf<List<SimInfo>>(emptyList()) }
    var selectedSimId by remember { mutableIntStateOf(-1) }
    var isSending by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> attachmentUri = uri }
    )

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            contacts = container.smsProviderManager.queryDeviceContacts()
            sims = container.smsProviderManager.getAvailableSims()
            selectedSimId = container.preferencesRepository.getSnapshot().defaultSimSlotId
        }
    }

    fun addRecipient(name: String, address: String) {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return
        val alreadyPresent = selectedRecipients.any { existing ->
            SmartMessageAnalyzer.matchesAddress(existing.address, trimmed)
        }
        if (!alreadyPresent) {
            selectedRecipients = selectedRecipients + RecipientTarget(
                displayName = name.trim().ifBlank { trimmed },
                address = trimmed
            )
        }
    }

    fun toggleRecipient(name: String, address: String) {
        val trimmed = address.trim()
        if (trimmed.isBlank()) return
        val existing = selectedRecipients.firstOrNull {
            SmartMessageAnalyzer.matchesAddress(it.address, trimmed)
        }
        if (existing != null) {
            selectedRecipients = selectedRecipients.filterNot { it == existing }
        } else {
            selectedRecipients = selectedRecipients + RecipientTarget(
                displayName = name.trim().ifBlank { trimmed },
                address = trimmed
            )
            recipientQuery = ""
        }
    }

    fun commitTypedQuery() {
        val tokens = recipientQuery.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
        tokens.forEach { token -> addRecipient(token, token) }
        recipientQuery = ""
    }

    val filteredContacts = remember(recipientQuery, contacts) {
        val q = recipientQuery.trim()
        if (q.isEmpty()) {
            contacts.take(150)
        } else {
            contacts.filter { (name, num) ->
                SmartMessageAnalyzer.matchesContactQuery(name, num, q)
            }.take(200)
        }
    }

    val trimmedQuery = recipientQuery.trim()
    val showManualAddRow = trimmedQuery.isNotBlank() &&
        trimmedQuery.any { it.isDigit() } &&
        selectedRecipients.none { SmartMessageAnalyzer.matchesAddress(it.address, trimmedQuery) } &&
        filteredContacts.none { (_, num) -> SmartMessageAnalyzer.matchesAddress(num, trimmedQuery) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.new_message))
                        if (selectedRecipients.size > 1) {
                            Text(
                                text = stringResource(R.string.recipients_count_label, selectedRecipients.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (selectedRecipients.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("selected_recipients_chips"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    selectedRecipients.forEach { target ->
                        val chipLabel = if (target.displayName != target.address) {
                            "${target.displayName} (${target.address})"
                        } else {
                            target.address
                        }
                        InputChip(
                            selected = true,
                            onClick = {
                                selectedRecipients = selectedRecipients.filterNot { it == target }
                            },
                            label = { Text(chipLabel) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.remove_recipient),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("recipient_chip_${target.address}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = recipientQuery,
                onValueChange = { updated ->
                    if (updated.contains(',') || updated.contains(';')) {
                        val parts = updated.split(',', ';')
                        parts.dropLast(1).forEach { token ->
                            val clean = token.trim()
                            if (clean.isNotBlank()) addRecipient(clean, clean)
                        }
                        recipientQuery = parts.lastOrNull().orEmpty()
                    } else {
                        recipientQuery = updated
                    }
                },
                label = { Text(stringResource(R.string.new_message_to_hint)) },
                trailingIcon = {
                    if (recipientQuery.isNotBlank()) {
                        IconButton(
                            onClick = { commitTypedQuery() },
                            modifier = Modifier.testTag("add_recipient_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.add_recipient)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commitTypedQuery() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("recipient_input"),
                shape = RoundedCornerShape(18.dp),
                singleLine = true
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (showManualAddRow) {
                    item(key = "manual_add_row") {
                        ListItem(
                            headlineContent = {
                                Text(stringResource(R.string.add_number_option, trimmedQuery))
                            },
                            leadingContent = {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                            },
                            modifier = Modifier
                                .clickable { commitTypedQuery() }
                                .testTag("add_manual_recipient_row")
                        )
                    }
                }

                itemsIndexed(
                    items = filteredContacts,
                    key = { index, (name, number) -> "${name}_${number}_$index" }
                ) { _, (name, number) ->
                    val isAlreadySelected = selectedRecipients.any {
                        SmartMessageAnalyzer.matchesAddress(it.address, number)
                    }
                    ListItem(
                        headlineContent = { Text(name) },
                        supportingContent = { Text(number) },
                        leadingContent = {
                            Icon(Icons.Default.Person, contentDescription = null)
                        },
                        trailingContent = if (isAlreadySelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        colors = if (isAlreadySelected) {
                            ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            )
                        } else {
                            ListItemDefaults.colors()
                        },
                        modifier = Modifier
                            .clickable { toggleRecipient(name, number) }
                            .testTag("contact_row_$number")
                    )
                }
            }

            if (attachmentUri != null) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.mms_attachment_selected),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { attachmentUri = null }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_attachment)
                        )
                    }
                }
            }

            Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    if (sims.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            sims.forEach { sim ->
                                AssistChip(
                                    onClick = { selectedSimId = sim.subscriptionId },
                                    leadingIcon = { Icon(Icons.Default.SimCard, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    label = { Text("${sim.displayName} (${sim.slotIndex + 1})") }
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom) {
                        IconButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Default.AttachFile, contentDescription = stringResource(R.string.attach_media))
                        }

                        OutlinedTextField(
                            value = messageBody,
                            onValueChange = { messageBody = it },
                            placeholder = { Text(stringResource(R.string.type_message)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("compose_body_input"),
                            shape = RoundedCornerShape(22.dp),
                            maxLines = 4
                        )

                        Spacer(Modifier.width(8.dp))

                        IconButton(
                            enabled = !isSending,
                            onClick = {
                                val pendingTyped = recipientQuery
                                    .split(',', ';')
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                val targets = (selectedRecipients.map { it.address } + pendingTyped)
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinctBy { SmartMessageAnalyzer.normalizeAddress(it) }
                                val text = messageBody.trim()
                                val attach = attachmentUri
                                if (targets.isEmpty() || (text.isBlank() && attach == null)) return@IconButton
                                isSending = true
                                scope.launch {
                                    try {
                                        val result = container.repository.sendToRecipients(
                                            addresses = targets,
                                            body = text,
                                            attachmentUri = attach,
                                            subscriptionId = selectedSimId
                                        )
                                        if (result.totalCount == 1) {
                                            val convId = result.firstConversationId
                                            if (convId != null) {
                                                onConversationCreated(convId)
                                            } else if (result.successCount > 0) {
                                                onBack()
                                            }
                                        } else if (result.successCount > 0) {
                                            val msg = if (result.failureCount == 0) {
                                                context.getString(R.string.sent_to_multiple_toast, result.successCount)
                                            } else {
                                                context.getString(
                                                    R.string.sent_partial_multiple_toast,
                                                    result.successCount,
                                                    result.totalCount
                                                )
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            onBack()
                                        }
                                    } finally {
                                        isSending = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("compose_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.send))
                        }
                    }
                }
            }
        }
    }
}

