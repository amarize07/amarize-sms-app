package com.example.ui.screens.home

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.MarkunreadMailbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.smart.SamsungDateFormatter
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.ConversationEntity
import com.example.telephony.SmsBoxType
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SyncSweepBlue
import com.example.ui.theme.SyncSweepBlueHighlight
import com.example.ui.theme.SyncSweepSheen
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onSelectFilter: (HomeCategoryFilter) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onConversationClick: (Long) -> Unit,
    onNewMessageClick: () -> Unit,
    onSearchClick: () -> Unit,
    onStarredMessagesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCategoriesClick: () -> Unit,
    onOpenHiddenVault: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSyncNow: () -> Unit,
    onPinSelected: (Boolean) -> Unit,
    onArchiveSelected: (Boolean) -> Unit,
    onMuteSelected: (Boolean) -> Unit,
    onHideSelectedInVault: () -> Unit,
    onMoveSelectedToCategory: (Long?) -> Unit,
    onBlockSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onMarkSelectedRead: () -> Unit
) {
    val context = LocalContext.current
    val timeFormat = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val nowMillis = remember(state.conversations.size, state.conversations.firstOrNull()?.lastMessageDate) {
        System.currentTimeMillis()
    }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val showScrollToLatest by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    // 3-tap secret trigger on app name in Top Bar when Hidden Vault is hidden from Home Category Bar
    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    val selectionActive = state.selectedIds.isNotEmpty()

    BackHandler(enabled = selectionActive || showOverflowMenu) {
        when {
            showOverflowMenu -> showOverflowMenu = false
            selectionActive -> onClearSelection()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selectionActive) {
                TopAppBar(
                    title = { Text(stringResource(R.string.selected_count, state.selectedIds.size)) },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        IconButton(onClick = onMarkSelectedRead) {
                            Icon(Icons.Default.MarkChatRead, contentDescription = "Mark read")
                        }
                        IconButton(onClick = { onPinSelected(true) }) {
                            Icon(Icons.Default.PushPin, contentDescription = stringResource(R.string.pin))
                        }
                        IconButton(onClick = { showMoveDialog = true }) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = stringResource(R.string.move_to_category))
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Column(
                            modifier = Modifier.clickable {
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime > 1500L) {
                                    titleTapCount = 1
                                } else {
                                    titleTapCount++
                                }
                                lastTapTime = now
                                if (titleTapCount >= 3) {
                                    titleTapCount = 0
                                    if (state.settings.hiddenBoxVisible) {
                                        onOpenHiddenVault()
                                    }
                                }
                            }
                        ) {
                            AmarizeBrandTitle(
                                text = stringResource(R.string.app_name),
                                isSyncing = state.isSyncing
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onSyncNow,
                            modifier = Modifier.testTag("sync_button")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = stringResource(R.string.sync_now))
                        }
                        IconButton(
                            onClick = onSearchClick,
                            modifier = Modifier.testTag("search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.advanced_search))
                        }
                        IconButton(
                            onClick = onCategoriesClick,
                            modifier = Modifier.testTag("categories_button")
                        ) {
                            Icon(Icons.Default.Category, contentDescription = stringResource(R.string.settings_categories))
                        }
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("home_more_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.settings))
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.starred_messages)) },
                                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onStarredMessagesClick()
                                },
                                modifier = Modifier.testTag("menu_starred_messages")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings)) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onSettingsClick()
                                },
                                modifier = Modifier.testTag("menu_settings")
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        floatingActionButton = {
            if (!selectionActive) {
                FloatingActionButton(
                    onClick = onNewMessageClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier.testTag("compose_fab")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.new_message))
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = selectionActive) {
                Surface(
                    tonalElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = { onArchiveSelected(state.selectedFilter != HomeCategoryFilter.Archived) }) {
                            Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (state.selectedFilter == HomeCategoryFilter.Archived) stringResource(R.string.unarchive)
                                else stringResource(R.string.archive)
                            )
                        }
                        TextButton(onClick = { onMuteSelected(true) }) {
                            Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.mute))
                        }
                        TextButton(onClick = onHideSelectedInVault) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.hide))
                        }
                        TextButton(onClick = onBlockSelected) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.block_sender))
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // One UI 6 Category Pill Bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val selected = state.selectedFilter == HomeCategoryFilter.All
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(HomeCategoryFilter.All) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.tab_all))
                                if (state.settings.globalShowUnreadBadge && state.totalUnreadCount > 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Badge { Text(state.totalUnreadCount.toString()) }
                                }
                            }
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                items(state.categories, key = { it.id }) { category ->
                    val selected = (state.selectedFilter as? HomeCategoryFilter.Custom)?.categoryId == category.id
                    val unread = state.unreadCountByCategory[category.id] ?: 0
                    val catColor = Color(category.colorArgb)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (category.isHiddenVault) {
                                onOpenHiddenVault()
                            } else {
                                onSelectFilter(HomeCategoryFilter.Custom(category.id))
                            }
                        },
                        leadingIcon = {
                            if (category.isHiddenVault) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(catColor)
                                )
                            }
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(category.name)
                                if (category.showUnreadBadge && state.settings.globalShowUnreadBadge && unread > 0 && !category.isHiddenVault) {
                                    Spacer(Modifier.width(6.dp))
                                    Badge(containerColor = catColor) { Text(unread.toString()) }
                                }
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = catColor.copy(alpha = 0.16f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (state.hasArchivedConversations) {
                    item {
                        FilterChip(
                            selected = state.selectedFilter == HomeCategoryFilter.Archived,
                            onClick = { onSelectFilter(HomeCategoryFilter.Archived) },
                            label = { Text(stringResource(R.string.tab_archived)) },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("tab_archived_chip")
                        )
                    }
                }
            }

            // Onboarding / Default SMS & Permissions Cards (only after role & permission check completes)
            if (state.roleCheckCompleted && !state.isDefaultSmsApp) {
                ActionBannerCard(
                    title = stringResource(R.string.default_sms_banner_title),
                    body = stringResource(R.string.default_sms_banner_body),
                    actionLabel = stringResource(R.string.set_as_default),
                    onAction = onRequestDefaultSms
                )
            }
            if (state.roleCheckCompleted && !state.hasRequiredPermissions) {
                ActionBannerCard(
                    title = stringResource(R.string.permissions_needed_title),
                    body = stringResource(R.string.permissions_needed_body),
                    actionLabel = stringResource(R.string.grant_permissions),
                    onAction = onRequestPermissions
                )
            }

            // Conversations List inside rounded One UI 6 container
            if (state.conversations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Outlined.MarkunreadMailbox,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.no_conversations),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.no_conversations_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)
                        ) {
                            items(
                                items = state.conversations,
                                key = { it.id },
                                contentType = { "conversation" }
                            ) { conv ->
                                ConversationRow(
                                    conversation = conv,
                                    category = conv.categoryId?.let { categoryMap[it] },
                                    isSelected = conv.id in state.selectedIds,
                                    showUnreadBadge = state.settings.globalShowUnreadBadge,
                                    otpDetectionEnabled = state.settings.otpDetectionEnabled,
                                    timeFormat = timeFormat,
                                    nowMillis = nowMillis,
                                    onClick = {
                                        if (selectionActive) onToggleSelection(conv.id)
                                        else onConversationClick(conv.id)
                                    },
                                    onLongClick = { onToggleSelection(conv.id) },
                                    onCopyOtp = { otp ->
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                                        Toast.makeText(context, context.getString(R.string.otp_copied), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToLatest,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                        ) {
                            Surface(
                                onClick = {
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                                tonalElevation = 4.dp,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("scroll_to_latest_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.scroll_to_latest),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text(stringResource(R.string.move_to_category)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onMoveSelectedToCategory(null)
                            showMoveDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.tab_all))
                    }
                    state.categories.filter { !it.isHiddenVault }.forEach { cat ->
                        TextButton(
                            onClick = {
                                onMoveSelectedToCategory(cat.id)
                                showMoveDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorArgb))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(cat.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text("Delete ${state.selectedIds.size} selected conversation(s) from device?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSelected()
                    showDeleteConfirm = false
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun AmarizeBrandTitle(
    text: String,
    isSyncing: Boolean
) {
    val baseStyle = MaterialTheme.typography.titleLarge
    if (!isSyncing) {
        Text(
            text = text,
            style = baseStyle,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("home_app_title")
        )
        return
    }

    var textWidthPx by remember { mutableFloatStateOf(0f) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val transition = rememberInfiniteTransition(label = "amarize_sync_light_sweep")
    val sweepFraction by transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync_light_sweep_fraction"
    )
    val effectiveWidth = if (textWidthPx > 0f) textWidthPx else 420f
    val bandWidth = effectiveWidth * 0.42f
    val progress = if (isRtl) 1f - sweepFraction else sweepFraction
    val center = effectiveWidth * progress
    val startX = center - bandWidth / 2f
    val endX = center + bandWidth / 2f
    val sweepBrush = Brush.linearGradient(
        colors = listOf(
            SyncSweepBlue,
            SyncSweepBlueHighlight,
            SyncSweepSheen,
            SyncSweepBlueHighlight,
            SyncSweepBlue
        ),
        start = Offset(startX, 0f),
        end = Offset(endX, 40f)
    )

    Text(
        text = text,
        style = baseStyle.copy(brush = sweepBrush),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layoutResult ->
            val measured = layoutResult.size.width.toFloat()
            if (measured > 0f && measured != textWidthPx) {
                textWidthPx = measured
            }
        },
        modifier = Modifier.testTag("home_app_title_syncing")
    )
}

@Composable
private fun ActionBannerCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(12.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(18.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationEntity,
    category: CategoryEntity?,
    isSelected: Boolean,
    showUnreadBadge: Boolean,
    otpDetectionEnabled: Boolean,
    timeFormat: java.text.DateFormat,
    nowMillis: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopyOtp: (String) -> Unit
) {
    val context = LocalContext.current
    val avatarColor = category?.let { Color(it.colorArgb) } ?: MaterialTheme.colorScheme.primary
    val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("conversation_row_${conversation.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(avatarColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            } else {
                Text(
                    text = conversation.displayName.take(1).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.titleMedium,
                    color = avatarColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conversation.displayName.ifBlank { conversation.address },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (conversation.isPinned) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                }
                if (conversation.isMuted) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (conversation.lastSubscriptionId >= 0) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.SimCard, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(3.dp))
            val hasDraft = conversation.draftText.isNotBlank()
            val isLastFailed = !hasDraft && conversation.lastMessageType == SmsBoxType.FAILED
            when {
                hasDraft -> {
                    val draftPrefix = stringResource(R.string.draft_prefix)
                    val cleanDraft = conversation.draftText.trim().replace('\n', ' ')
                    val annotatedDraft = remember(draftPrefix, cleanDraft) {
                        buildAnnotatedString {
                            pushStyle(SpanStyle(color = SemanticDanger, fontWeight = FontWeight.Bold))
                            append(draftPrefix)
                            pop()
                            append(" ")
                            append(cleanDraft)
                        }
                    }
                    Text(
                        text = annotatedDraft,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("conversation_draft_snippet_${conversation.id}")
                    )
                }
                isLastFailed -> {
                    val failedPrefix = stringResource(R.string.failed_prefix)
                    val annotatedFailed = remember(failedPrefix, conversation.snippet) {
                        buildAnnotatedString {
                            pushStyle(SpanStyle(color = SemanticDanger, fontWeight = FontWeight.SemiBold))
                            append(failedPrefix)
                            pop()
                            append(" ")
                            append(conversation.snippet)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("conversation_failed_snippet_${conversation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Error,
                            contentDescription = failedPrefix,
                            tint = SemanticDanger,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = annotatedFailed,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                else -> {
                    Text(
                        text = conversation.snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (conversation.unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (category != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(category.colorArgb).copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(category.colorArgb),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (otpDetectionEnabled && !conversation.latestOtp.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable { onCopyOtp(conversation.latestOtp) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "OTP ${conversation.latestOtp}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        val displayTimestamp = if (conversation.draftText.isNotBlank()) {
            conversation.draftUpdatedAtMillis ?: conversation.lastMessageDate
        } else {
            conversation.lastMessageDate
        }
        val formattedTimestamp = remember(displayTimestamp, nowMillis, timeFormat) {
            SamsungDateFormatter.formatConversationListTimestamp(
                context = context,
                millis = displayTimestamp,
                nowMillis = nowMillis,
                timeFormat = timeFormat
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formattedTimestamp,
                style = MaterialTheme.typography.labelSmall,
                color = if (conversation.unreadCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showUnreadBadge && conversation.unreadCount > 0) {
                Spacer(Modifier.height(6.dp))
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(conversation.unreadCount.toString())
                }
            }
        }
    }
}
