package com.example.ui.screens.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.ForwardToInbox
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.data.local.db.AutoForwardRuleEntity
import com.example.data.local.db.AutoForwardStopReason
import com.example.telephony.AutoForwardManager
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoForwardActiveScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onConversationClick: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val activeRules by container.repository.activeAutoForwardRules.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(Unit) {
        container.repository.reconcileExpiredAutoForwardRules()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_auto_forward)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (activeRules.isNotEmpty()) {
                        TextButton(
                            onClick = { scope.launch { container.repository.stopAllAutoForwardRules() } },
                            modifier = Modifier.testTag("auto_forward_stop_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.stop_all),
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (activeRules.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.AutoMirrored.Filled.ForwardToInbox,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.no_active_auto_forwards),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(activeRules, key = { it.id }) { rule ->
                    val (remDays, remHours) = remember(rule.endAtMillis) {
                        AutoForwardManager.computeRemainingDaysAndHours(rule.endAtMillis)
                    }
                    val targetLabel = if (rule.targetDisplayName.isNotBlank()) {
                        "${rule.targetDisplayName} (${rule.targetAddress})"
                    } else {
                        rule.targetAddress
                    }

                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConversationClick(rule.sourceConversationId) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = rule.sourceDisplayName.ifBlank { rule.sourceAddress },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${stringResource(R.string.detail_forwarded_to)}: $targetLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.remaining_days_hours, remDays, remHours),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.messages_forwarded_progress, rule.forwardedCount, rule.maxMessagesLimit),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            OutlinedButton(
                                onClick = {
                                    scope.launch { container.repository.stopAutoForwardRule(rule.id) }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.testTag("stop_auto_forward_${rule.id}")
                            ) {
                                Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.stop))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardingHistoryScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val history by container.repository.autoForwardHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedEntry by remember { mutableStateOf<AutoForwardRuleEntity?>(null) }

    LaunchedEffect(Unit) {
        container.repository.reconcileExpiredAutoForwardRules()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_forwarding_history)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { innerPadding ->
        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.no_forwarding_history),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(history, key = { it.id }) { rule ->
                    val targetLabel = if (rule.targetDisplayName.isNotBlank()) {
                        "${rule.targetDisplayName} (${rule.targetAddress})"
                    } else {
                        rule.targetAddress
                    }
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedEntry = rule }
                            .testTag("history_item_${rule.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = rule.sourceDisplayName.ifBlank { rule.sourceAddress },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Badge(
                                        containerColor = if (rule.isActive) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = if (rule.isActive) {
                                                stringResource(R.string.status_active)
                                            } else {
                                                stopReasonLabel(rule.stopReason)
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = "${stringResource(R.string.detail_forwarded_to)}: $targetLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.messages_forwarded_progress, rule.forwardedCount, rule.maxMessagesLimit),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        val dtFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
        val (remDays, remHours) = remember(entry.endAtMillis, entry.isActive) {
            if (entry.isActive) {
                AutoForwardManager.computeRemainingDaysAndHours(entry.endAtMillis)
            } else {
                0L to 0L
            }
        }
        val targetLabel = if (entry.targetDisplayName.isNotBlank()) {
            "${entry.targetDisplayName} (${entry.targetAddress})"
        } else {
            entry.targetAddress
        }

        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            title = { Text(stringResource(R.string.forwarding_details_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = entry.sourceDisplayName.ifBlank { entry.sourceAddress },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text("${stringResource(R.string.detail_forwarded_to)}: $targetLabel")
                    Text("${stringResource(R.string.detail_started_at)}: ${dtFormat.format(Date(entry.startAtMillis))}")
                    Text(
                        "${stringResource(R.string.detail_remaining_time)}: " +
                            stringResource(R.string.remaining_days_hours, remDays, remHours)
                    )
                    val stoppedText = if (entry.isActive || entry.stoppedAtMillis == null) {
                        stringResource(R.string.status_still_running)
                    } else {
                        "${dtFormat.format(Date(entry.stoppedAtMillis))} (${stopReasonLabel(entry.stopReason)})"
                    }
                    Text("${stringResource(R.string.detail_stopped_at)}: $stoppedText")
                    Text("${stringResource(R.string.detail_forwarded_count)}: ${entry.forwardedCount} / ${entry.maxMessagesLimit}")
                }
            },
            confirmButton = {
                if (entry.isActive) {
                    Button(
                        onClick = {
                            scope.launch { container.repository.stopAutoForwardRule(entry.id) }
                            selectedEntry = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(R.string.stop))
                    }
                } else {
                    TextButton(onClick = { selectedEntry = null }) {
                        Text(stringResource(R.string.close))
                    }
                }
            },
            dismissButton = {
                if (!entry.isActive) {
                    TextButton(
                        onClick = {
                            scope.launch { container.repository.deleteAutoForwardHistoryEntry(entry.id) }
                            selectedEntry = null
                        }
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.delete))
                    }
                } else {
                    TextButton(onClick = { selectedEntry = null }) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        )
    }
}

@Composable
private fun stopReasonLabel(reason: String?): String = when (reason) {
    AutoForwardStopReason.USER_STOPPED -> stringResource(R.string.reason_user_stopped)
    AutoForwardStopReason.EXPIRED -> stringResource(R.string.reason_expired)
    AutoForwardStopReason.LIMIT_REACHED -> stringResource(R.string.reason_limit_reached)
    AutoForwardStopReason.ALL_STOPPED -> stringResource(R.string.reason_all_stopped)
    else -> stringResource(R.string.reason_expired)
}
