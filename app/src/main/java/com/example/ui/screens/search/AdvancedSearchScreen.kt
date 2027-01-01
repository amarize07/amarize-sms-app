package com.example.ui.screens.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdvancedSearchScreen(
    state: SearchUiState,
    onUpdateFilters: ((SearchFilterState) -> SearchFilterState) -> Unit,
    onClearFilters: () -> Unit,
    onResultClick: (Long) -> Unit,
    onBack: () -> Unit
) {
    var showAdvancedPanel by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val filters = state.filters

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.advanced_search)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (filters.hasAnyFilterActive()) {
                        TextButton(onClick = onClearFilters) {
                            Text("Reset")
                        }
                    }
                    IconButton(onClick = { showAdvancedPanel = !showAdvancedPanel }) {
                        Icon(Icons.Default.Tune, contentDescription = "Toggle Filters")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = filters.query,
                onValueChange = { q -> onUpdateFilters { it.copy(query = q) } },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("search_query_input"),
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                trailingIcon = {
                    if (filters.query.isNotEmpty()) {
                        IconButton(onClick = { onUpdateFilters { it.copy(query = "") } }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                }
            )

            AnimatedVisibility(visible = showAdvancedPanel) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = filters.senderQuery,
                            onValueChange = { s -> onUpdateFilters { it.copy(senderQuery = s) } },
                            label = { Text("Sender / Contact") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true
                        )

                        // Category Filter Chips (Main & Sub-categories)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = filters.categoryId == null,
                                    onClick = { onUpdateFilters { it.copy(categoryId = null) } },
                                    label = { Text("Any Category") }
                                )
                            }
                            items(state.categories, key = { it.id }) { cat ->
                                FilterChip(
                                    selected = filters.categoryId == cat.id,
                                    onClick = {
                                        onUpdateFilters {
                                            it.copy(categoryId = if (it.categoryId == cat.id) null else cat.id)
                                        }
                                    },
                                    label = { Text(cat.name) }
                                )
                            }
                        }

                        // Combinable Multi-Filters (works even with empty search query!)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = filters.direction == DirectionFilter.RECEIVED,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            direction = if (it.direction == DirectionFilter.RECEIVED) DirectionFilter.ALL else DirectionFilter.RECEIVED
                                        )
                                    }
                                },
                                label = { Text("Received") }
                            )
                            FilterChip(
                                selected = filters.direction == DirectionFilter.SENT,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            direction = if (it.direction == DirectionFilter.SENT) DirectionFilter.ALL else DirectionFilter.SENT
                                        )
                                    }
                                },
                                label = { Text("Sent") }
                            )
                            FilterChip(
                                selected = filters.readFilter == ReadFilter.UNREAD,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            readFilter = if (it.readFilter == ReadFilter.UNREAD) ReadFilter.ALL else ReadFilter.UNREAD
                                        )
                                    }
                                },
                                label = { Text("Unread") }
                            )
                            FilterChip(
                                selected = filters.readFilter == ReadFilter.READ,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            readFilter = if (it.readFilter == ReadFilter.READ) ReadFilter.ALL else ReadFilter.READ
                                        )
                                    }
                                },
                                label = { Text("Read") }
                            )
                            FilterChip(
                                selected = filters.hasAttachmentsOnly,
                                onClick = { onUpdateFilters { it.copy(hasAttachmentsOnly = !it.hasAttachmentsOnly) } },
                                leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null) },
                                label = { Text("Attachments") }
                            )
                            FilterChip(
                                selected = filters.hasLinksOnly,
                                onClick = { onUpdateFilters { it.copy(hasLinksOnly = !it.hasLinksOnly) } },
                                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                                label = { Text("Links") }
                            )
                            FilterChip(
                                selected = filters.visibility == VisibilityFilter.HIDDEN_ONLY,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            visibility = if (it.visibility == VisibilityFilter.HIDDEN_ONLY) VisibilityFilter.ALL else VisibilityFilter.HIDDEN_ONLY
                                        )
                                    }
                                },
                                label = { Text("Hidden Only") }
                            )
                            FilterChip(
                                selected = filters.visibility == VisibilityFilter.VISIBLE_ONLY,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(
                                            visibility = if (it.visibility == VisibilityFilter.VISIBLE_ONLY) VisibilityFilter.ALL else VisibilityFilter.VISIBLE_ONLY
                                        )
                                    }
                                },
                                label = { Text("Visible Only") }
                            )
                            FilterChip(
                                selected = filters.otpOnly,
                                onClick = { onUpdateFilters { it.copy(otpOnly = !it.otpOnly) } },
                                label = { Text("OTP Codes") }
                            )
                            FilterChip(
                                selected = filters.dateFromMillis != null,
                                onClick = { showDatePicker = true },
                                leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                label = {
                                    if (filters.dateFromMillis != null && filters.dateToMillis != null) {
                                        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
                                        Text("${fmt.format(Date(filters.dateFromMillis))} - ${fmt.format(Date(filters.dateToMillis))}")
                                    } else {
                                        Text("Date Range")
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = if (!filters.hasAnyFilterActive()) {
                    "Enter text or pick any filter above to search"
                } else {
                    "${state.results.size} result(s)"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(state.results, key = { it.message.id }) { item ->
                    ListItem(
                        headlineContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.conversation?.displayName ?: item.message.address,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.message.dateMillis)),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        },
                        supportingContent = {
                            Column {
                                Text(
                                    item.message.body.ifBlank { "[MMS Attachment]" },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.category != null) {
                                    Text(
                                        item.category.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        modifier = Modifier.clickable {
                            onResultClick(item.message.conversationId)
                        }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val dateRangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val start = dateRangeState.selectedStartDateMillis
                    val end = dateRangeState.selectedEndDateMillis?.let { it + 86_399_999L }
                    onUpdateFilters { it.copy(dateFromMillis = start, dateToMillis = end) }
                    showDatePicker = false
                }) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onUpdateFilters { it.copy(dateFromMillis = null, dateToMillis = null) }
                    showDatePicker = false
                }) {
                    Text("Clear")
                }
            }
        ) {
            DateRangePicker(state = dateRangeState, modifier = Modifier.height(420.dp))
        }
    }
}
