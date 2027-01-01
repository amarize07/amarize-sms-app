package com.example.ui.screens.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.AutoForwardRuleEntity
import com.example.telephony.AutoForwardManager
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

@Composable
fun ContactPickerDialog(
    contacts: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSelect: (name: String, number: String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(contacts, query) {
        if (query.isBlank()) contacts
        else contacts.filter { (name, num) ->
            SmartMessageAnalyzer.matchesContactQuery(name, num, query)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pick_contact)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search_contacts)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_picker_search")
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_contacts_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(filtered.size, key = { idx -> "${filtered[idx].first}_${filtered[idx].second}_$idx" }) { idx ->
                            val (name, number) = filtered[idx]
                            ListItem(
                                leadingContent = {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = name.firstOrNull()?.uppercase() ?: "#",
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                },
                                headlineContent = { Text(name, fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text(number) },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelect(name, number) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleMessageDialog(
    initialBody: String,
    hasAttachment: Boolean,
    onDismiss: () -> Unit,
    onConfirmSchedule: (body: String, scheduledAtMillis: Long) -> Unit
) {
    var body by remember { mutableStateOf(initialBody) }
    var scheduledMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + 60L * 60L * 1000L)
    }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val timeFormatter = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scheduled_message_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        errorRes = null
                    },
                    label = { Text(stringResource(R.string.type_message)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_body_input")
                )

                if (hasAttachment) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "MMS attachment included",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            scheduledMillis = System.currentTimeMillis() + 15L * 60_000L
                            errorRes = null
                        },
                        label = { Text("+15m") }
                    )
                    AssistChip(
                        onClick = {
                            scheduledMillis = System.currentTimeMillis() + 60L * 60_000L
                            errorRes = null
                        },
                        label = { Text("+1h") }
                    )
                    AssistChip(
                        onClick = {
                            val cal = Calendar.getInstance().apply {
                                add(Calendar.DAY_OF_MONTH, 1)
                                set(Calendar.HOUR_OF_DAY, 9)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                            }
                            scheduledMillis = cal.timeInMillis
                            errorRes = null
                        },
                        label = { Text("09:00 (+1d)") }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("schedule_date_button")
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dateFormatter.format(Date(scheduledMillis)))
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("schedule_time_button")
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(timeFormatter.format(Date(scheduledMillis)))
                    }
                }

                errorRes?.let { resId ->
                    Text(
                        text = stringResource(resId),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    when {
                        body.isBlank() && !hasAttachment -> errorRes = R.string.schedule_empty_error
                        scheduledMillis <= now + 5_000L -> errorRes = R.string.schedule_future_error
                        else -> onConfirmSchedule(body.trim(), scheduledMillis)
                    }
                },
                modifier = Modifier.testTag("schedule_confirm_button")
            ) {
                Text(stringResource(R.string.schedule_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )

    if (showDatePicker) {
        MaterialDatePickerDialog(
            currentLocalMillis = scheduledMillis,
            onDismiss = { showDatePicker = false },
            onDateSelected = { updated ->
                scheduledMillis = updated
                errorRes = null
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        MaterialTimePickerDialog(
            currentLocalMillis = scheduledMillis,
            onDismiss = { showTimePicker = false },
            onTimeSelected = { updated ->
                scheduledMillis = updated
                errorRes = null
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoForwardDialog(
    conversationAddress: String,
    activeRule: AutoForwardRuleEntity?,
    maxMessagesLimit: Int,
    maxDurationMonths: Int,
    contacts: List<Pair<String, String>>,
    onLoadContacts: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (targetAddress: String, targetName: String, startMillis: Long, endMillis: Long, onResult: (Result<Long>) -> Unit) -> Unit,
    onStopActive: () -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadContacts()
    }

    val safeMaxMonths = maxDurationMonths.coerceIn(1, AutoForwardManager.HARD_MAX_MONTHS)
    val safeMaxMessages = maxMessagesLimit.coerceIn(50, AutoForwardManager.HARD_MAX_MESSAGES)

    var startAtMillis by remember {
        mutableLongStateOf(activeRule?.startAtMillis ?: System.currentTimeMillis())
    }
    var endAtMillis by remember {
        mutableLongStateOf(
            activeRule?.endAtMillis ?: (System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L)
        )
    }
    var recipientNumber by remember { mutableStateOf(activeRule?.targetAddress ?: "") }
    var recipientName by remember { mutableStateOf(activeRule?.targetDisplayName ?: "") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var editingDateForStart by remember { mutableStateOf<Boolean?>(null) }
    var editingTimeForStart by remember { mutableStateOf<Boolean?>(null) }
    var showContactPicker by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val timeFormatter = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    val invalidNumErr = stringResource(R.string.auto_forward_error_invalid_number)
    val sameNumErr = stringResource(R.string.auto_forward_error_same_number)
    val timeOrderErr = stringResource(R.string.auto_forward_error_time_order)
    val maxDurationErr = stringResource(R.string.auto_forward_error_max_duration, safeMaxMonths)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auto_forward_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeRule != null) {
                    val (remDays, remHours) = remember(activeRule.endAtMillis) {
                        AutoForwardManager.computeRemainingDaysAndHours(activeRule.endAtMillis)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.auto_forward_active_badge),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${stringResource(R.string.remaining_days_hours, remDays, remHours)} • ${stringResource(R.string.messages_forwarded_progress, activeRule.forwardedCount, minOf(activeRule.maxMessagesLimit, safeMaxMessages))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            OutlinedButton(
                                onClick = onStopActive,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auto_forward_stop_active_button")
                            ) {
                                Text(stringResource(R.string.auto_forward_stop_button))
                            }
                        }
                    }
                }

                // Recipient phone number + Pick contact
                OutlinedTextField(
                    value = recipientNumber,
                    onValueChange = {
                        recipientNumber = it
                        recipientName = ""
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.auto_forward_recipient)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = { showContactPicker = true },
                            modifier = Modifier.testTag("auto_forward_pick_contact_button")
                        ) {
                            Icon(Icons.Default.Contacts, contentDescription = stringResource(R.string.pick_contact))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_forward_recipient_input")
                )

                // Start Date & Time
                Text(
                    text = stringResource(R.string.auto_forward_start_datetime),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { editingDateForStart = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(dateFormatter.format(Date(startAtMillis)))
                    }
                    OutlinedButton(
                        onClick = { editingTimeForStart = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(timeFormatter.format(Date(startAtMillis)))
                    }
                }

                // Stop Date & Time
                Text(
                    text = stringResource(R.string.auto_forward_stop_datetime),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { editingDateForStart = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(dateFormatter.format(Date(endAtMillis)))
                    }
                    OutlinedButton(
                        onClick = { editingTimeForStart = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(timeFormatter.format(Date(endAtMillis)))
                    }
                }

                // Quick duration presets up to safeMaxMonths
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            endAtMillis = startAtMillis + 24L * 60L * 60L * 1000L
                            errorMessage = null
                        },
                        label = { Text("24h") }
                    )
                    AssistChip(
                        onClick = {
                            endAtMillis = startAtMillis + 7L * 24L * 60L * 60L * 1000L
                            errorMessage = null
                        },
                        label = { Text("7d") }
                    )
                    AssistChip(
                        onClick = {
                            endAtMillis = AutoForwardManager.addMonths(startAtMillis, 1)
                            errorMessage = null
                        },
                        label = { Text(stringResource(R.string.duration_1_month)) }
                    )
                    if (safeMaxMonths >= 2) {
                        AssistChip(
                            onClick = {
                                endAtMillis = AutoForwardManager.addMonths(startAtMillis, 2)
                                errorMessage = null
                            },
                            label = { Text(stringResource(R.string.duration_2_months)) }
                        )
                    }
                    if (safeMaxMonths >= 3) {
                        AssistChip(
                            onClick = {
                                endAtMillis = AutoForwardManager.addMonths(startAtMillis, 3)
                                errorMessage = null
                            },
                            label = { Text(stringResource(R.string.duration_3_months)) }
                        )
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.auto_forward_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.auto_forward_limit_note, safeMaxMessages, safeMaxMonths),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normTarget = SmartMessageAnalyzer.normalizeAddress(recipientNumber)
                    val normConv = SmartMessageAnalyzer.normalizeAddress(conversationAddress)
                    val maxAllowedEnd = AutoForwardManager.addMonths(startAtMillis, safeMaxMonths)
                    when {
                        normTarget.length < 3 -> errorMessage = invalidNumErr
                        normTarget == normConv -> errorMessage = sameNumErr
                        endAtMillis <= startAtMillis -> errorMessage = timeOrderErr
                        endAtMillis > maxAllowedEnd + 60_000L -> errorMessage = maxDurationErr
                        else -> {
                            onSave(
                                recipientNumber.trim(),
                                recipientName,
                                startAtMillis,
                                minOf(endAtMillis, maxAllowedEnd)
                            ) { result ->
                                result.onFailure { ex ->
                                    errorMessage = ex.message ?: invalidNumErr
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("auto_forward_save_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )

    editingDateForStart?.let { isStart ->
        MaterialDatePickerDialog(
            currentLocalMillis = if (isStart) startAtMillis else endAtMillis,
            onDismiss = { editingDateForStart = null },
            onDateSelected = { updated ->
                if (isStart) startAtMillis = updated else endAtMillis = updated
                errorMessage = null
                editingDateForStart = null
            }
        )
    }

    editingTimeForStart?.let { isStart ->
        MaterialTimePickerDialog(
            currentLocalMillis = if (isStart) startAtMillis else endAtMillis,
            onDismiss = { editingTimeForStart = null },
            onTimeSelected = { updated ->
                if (isStart) startAtMillis = updated else endAtMillis = updated
                errorMessage = null
                editingTimeForStart = null
            }
        )
    }

    if (showContactPicker) {
        ContactPickerDialog(
            contacts = contacts,
            onDismiss = { showContactPicker = false },
            onSelect = { name, number ->
                recipientNumber = number
                recipientName = name
                errorMessage = null
                showContactPicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialDatePickerDialog(
    currentLocalMillis: Long,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit
) {
    val initialUtcMillis = remember(currentLocalMillis) {
        val local = Calendar.getInstance().apply { timeInMillis = currentLocalMillis }
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val chosenUtc = datePickerState.selectedDateMillis ?: initialUtcMillis
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = chosenUtc
                }
                val mergedLocal = Calendar.getInstance().apply {
                    timeInMillis = currentLocalMillis
                    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                }.timeInMillis
                onDateSelected(mergedLocal)
            }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTimePickerDialog(
    currentLocalMillis: Long,
    onDismiss: () -> Unit,
    onTimeSelected: (Long) -> Unit
) {
    val cal = remember(currentLocalMillis) {
        Calendar.getInstance().apply { timeInMillis = currentLocalMillis }
    }
    val timeState = rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_time)) },
        text = {
            TimePicker(state = timeState)
        },
        confirmButton = {
            TextButton(onClick = {
                val updated = Calendar.getInstance().apply {
                    timeInMillis = currentLocalMillis
                    set(Calendar.HOUR_OF_DAY, timeState.hour)
                    set(Calendar.MINUTE, timeState.minute)
                    set(Calendar.SECOND, 0)
                }.timeInMillis
                onTimeSelected(updated)
            }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
