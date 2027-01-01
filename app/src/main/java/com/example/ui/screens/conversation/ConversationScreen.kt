package com.example.ui.screens.conversation

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.ForwardToInbox
import androidx.compose.material.icons.automirrored.filled.ScheduleSend
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.core.content.IntentCompat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import coil.compose.AsyncImage
import com.example.R
import com.example.core.smart.SamsungDateFormatter
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.MessageEntity
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticWarning
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    state: ConversationUiState,
    onBack: () -> Unit,
    onComposerChanged: (String) -> Unit,
    onAttachmentSelected: (Uri?) -> Unit,
    onSimSelected: (Int) -> Unit,
    onSendClicked: () -> Unit,
    onUndoDelayedSend: () -> Unit,
    onSendDelayedNow: () -> Unit,
    onToggleMessageSelection: (Long) -> Unit,
    onMessageLongPress: (Long) -> Unit,
    onToggleMultiSelectMode: () -> Unit,
    onClearMessageSelection: () -> Unit,
    onToggleMessageFavorite: (Long) -> Unit,
    onHideSelectedMessages: () -> Unit,
    onRemindMessage: (Long, Long) -> Unit,
    onDeleteSelectedMessages: () -> Unit,
    onForwardMessage: (String) -> Unit,
    onMoveCategory: (Long?) -> Unit,
    onSaveSenderNotification: (Boolean, Boolean, String, Boolean) -> Unit,
    onExcludeFromAutoRules: () -> Unit,
    onBlockSender: () -> Unit,
    onLoadContacts: () -> Unit = {},
    onScheduleMessage: (String, Uri?, Long) -> Unit = { _, _, _ -> },
    onCancelScheduledMessage: (Long) -> Unit = {},
    onSendScheduledMessageNow: (Long) -> Unit = {},
    onSaveAutoForward: (String, String, Long, Long, (Result<Long>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onStopAutoForward: () -> Unit = {},
    onFlushDraft: () -> Unit = {},
    onResendFailedMessage: (Long) -> Unit = {},
    onEditFailedMessage: (MessageEntity) -> Unit = {},
    onDeleteFailedMessage: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val timeFormat = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val nowMillis = remember(state.conversation?.id) { System.currentTimeMillis() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                onFlushDraft()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            onFlushDraft()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val listState = rememberLazyListState()
    val showScrollToLatest by remember(state.messages.size) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            state.messages.isNotEmpty() && lastVisible < state.messages.lastIndex - 1
        }
    }
    var showMenu by remember { mutableStateOf(false) }
    var showQuickReplies by remember { mutableStateOf(false) }
    var showMoveCategoryDialog by remember { mutableStateOf(false) }
    var showSenderNotifDialog by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showContactPickerForComposer by remember { mutableStateOf(false) }
    var showAutoForwardDialog by remember { mutableStateOf(false) }
    var activeMenuMessageId by remember { mutableStateOf<Long?>(null) }
    var activeMenuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val bubbleBoundsRef = remember { HashMap<Long, Rect>() }
    var rootWindowOrigin by remember { mutableStateOf(Offset.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var selectTextBody by remember { mutableStateOf<String?>(null) }
    var detailsMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var reminderTargetMessageId by remember { mutableStateOf<Long?>(null) }

    // In-chat Search (Samsung / WhatsApp style)
    var isInChatSearchActive by remember { mutableStateOf(false) }
    var inChatSearchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val matchingIndices = remember(state.messages, inChatSearchQuery) {
        if (inChatSearchQuery.isBlank()) emptyList()
        else state.messages.mapIndexedNotNull { idx, msg ->
            if (msg.body.contains(inChatSearchQuery, ignoreCase = true)) idx else null
        }
    }
    var currentMatchCursor by remember { mutableIntStateOf(0) }
    val currentMatchedMessageId = matchingIndices.getOrNull(currentMatchCursor)?.let { state.messages.getOrNull(it)?.id }

    LaunchedEffect(isInChatSearchActive) {
        if (isInChatSearchActive) {
            searchFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(matchingIndices) {
        if (matchingIndices.isNotEmpty()) {
            currentMatchCursor = matchingIndices.lastIndex
            listState.animateScrollToItem(matchingIndices[currentMatchCursor])
        } else {
            currentMatchCursor = 0
        }
    }

    // Android Photo Picker (Play Policy compliant zero-permission media selection)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> onAttachmentSelected(uri) }
    )

    var positionedConvId by remember { mutableStateOf<Long?>(null) }
    var hasPositionedAtLatest by remember { mutableStateOf(false) }
    var lastKnownMessageCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.conversation?.id, state.messages.size) {
        val convId = state.conversation?.id
        if (convId != null && positionedConvId != null && positionedConvId != convId) {
            hasPositionedAtLatest = false
            lastKnownMessageCount = 0
        }
        if (convId != null) {
            positionedConvId = convId
        }
        val count = state.messages.size
        if (count > 0 && !isInChatSearchActive) {
            if (!hasPositionedAtLatest) {
                listState.scrollToItem(count - 1, scrollOffset = 100_000)
                hasPositionedAtLatest = true
            } else if (count > lastKnownMessageCount) {
                listState.animateScrollToItem(count - 1)
            }
        }
        lastKnownMessageCount = count
    }

    val selectionActive = state.selectedMessageIds.isNotEmpty() || state.isMultiSelectMode
    val conv = state.conversation

    BackHandler(enabled = selectionActive || isInChatSearchActive || activeMenuMessageId != null || showPlusMenu) {
        when {
            activeMenuMessageId != null -> activeMenuMessageId = null
            showPlusMenu -> showPlusMenu = false
            selectionActive -> onClearMessageSelection()
            isInChatSearchActive -> {
                isInChatSearchActive = false
                inChatSearchQuery = ""
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selectionActive) {
                TopAppBar(
                    title = { Text(stringResource(R.string.selected_count, state.selectedMessageIds.size)) },
                    navigationIcon = {
                        IconButton(onClick = {
                            activeMenuMessageId = null
                            onClearMessageSelection()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        FilledTonalIconToggleButton(
                            checked = state.isMultiSelectMode,
                            onCheckedChange = {
                                activeMenuMessageId = null
                                onToggleMultiSelectMode()
                            },
                            modifier = Modifier.testTag("multi_select_mode_button")
                        ) {
                            Icon(
                                Icons.Default.Checklist,
                                contentDescription = stringResource(R.string.multi_select_mode)
                            )
                        }
                        if (state.selectedMessageIds.size > 1) {
                            IconButton(
                                onClick = {
                                    activeMenuMessageId = null
                                    val selectedText = state.messages
                                        .filter { it.id in state.selectedMessageIds }
                                        .joinToString("\n") { it.body }
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("Message", selectedText))
                                    Toast.makeText(context, context.getString(R.string.text_copied), Toast.LENGTH_SHORT).show()
                                    onClearMessageSelection()
                                },
                                modifier = Modifier.testTag("copy_selected_messages_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.copy))
                            }
                        }
                        IconButton(
                            onClick = {
                                activeMenuMessageId = null
                                onHideSelectedMessages()
                            },
                            enabled = state.selectedMessageIds.isNotEmpty(),
                            modifier = Modifier.testTag("hide_selected_messages_button")
                        ) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = stringResource(R.string.hide))
                        }
                        IconButton(
                            onClick = {
                                activeMenuMessageId = null
                                onDeleteSelectedMessages()
                            },
                            enabled = state.selectedMessageIds.isNotEmpty(),
                            modifier = Modifier.testTag("delete_selected_messages_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else if (isInChatSearchActive) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                isInChatSearchActive = false
                                inChatSearchQuery = ""
                            },
                            modifier = Modifier.testTag("close_in_chat_search")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close))
                        }
                    },
                    title = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = inChatSearchQuery,
                                onValueChange = { inChatSearchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(searchFocusRequester)
                                    .testTag("in_chat_search_input"),
                                decorationBox = { innerTextField ->
                                    if (inChatSearchQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.search_in_chat),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                            if (inChatSearchQuery.isNotBlank()) {
                                Text(
                                    text = if (matchingIndices.isEmpty()) "0/0" else "${currentMatchCursor + 1}/${matchingIndices.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        if (inChatSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { inChatSearchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                            }
                        }
                        IconButton(
                            enabled = matchingIndices.isNotEmpty(),
                            onClick = {
                                if (matchingIndices.isNotEmpty()) {
                                    currentMatchCursor = if (currentMatchCursor > 0) currentMatchCursor - 1 else matchingIndices.lastIndex
                                    scope.launch { listState.animateScrollToItem(matchingIndices[currentMatchCursor]) }
                                }
                            },
                            modifier = Modifier.testTag("search_prev_match")
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.previous_match))
                        }
                        IconButton(
                            enabled = matchingIndices.isNotEmpty(),
                            onClick = {
                                if (matchingIndices.isNotEmpty()) {
                                    currentMatchCursor = if (currentMatchCursor < matchingIndices.lastIndex) currentMatchCursor + 1 else 0
                                    scope.launch { listState.animateScrollToItem(matchingIndices[currentMatchCursor]) }
                                }
                            },
                            modifier = Modifier.testTag("search_next_match")
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.next_match))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = conv?.displayName?.ifBlank { conv.address } ?: "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (conv != null && conv.displayName != conv.address) {
                                Text(
                                    text = conv.address,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            onFlushDraft()
                            onBack()
                        }, modifier = Modifier.testTag("back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                activeMenuMessageId = null
                                isInChatSearchActive = true
                            },
                            modifier = Modifier.testTag("in_chat_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_in_chat))
                        }
                        IconButton(onClick = { showSenderNotifDialog = true }) {
                            Icon(
                                if (state.senderNotification?.isMuted == true) Icons.Default.NotificationsOff
                                else Icons.Default.NotificationsActive,
                                contentDescription = stringResource(R.string.settings_notifications)
                            )
                        }
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("conversation_overflow_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.auto_forward)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ForwardToInbox, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showAutoForwardDialog = true
                                },
                                modifier = Modifier.testTag("menu_auto_forward")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.move_to_category)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showMoveCategoryDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Exclude from auto-rules") },
                                onClick = {
                                    showMenu = false
                                    onExcludeFromAutoRules()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.block_sender)) },
                                onClick = {
                                    showMenu = false
                                    onBlockSender()
                                    onBack()
                                }
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .onSizeChanged { rootSize = it }
                .onGloballyPositioned { coords ->
                    rootWindowOrigin = coords.positionInWindow()
                }
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            // Message List with Samsung One UI 6 Day Separators & Same-Minute Grouping
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (state.messages.isEmpty() || hasPositionedAtLatest) 1f else 0f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = state.messages,
                        key = { _, m -> m.id },
                        contentType = { _, _ -> "message" }
                    ) { index, msg ->
                        val prevMillis = if (index > 0) state.messages[index - 1].dateMillis else -1L
                        val showDateHeader = index == 0 ||
                            !SamsungDateFormatter.isSameDay(prevMillis, msg.dateMillis)
                        val isLastInMinuteGroup = index == state.messages.lastIndex ||
                            !SamsungDateFormatter.isSameMinuteGroup(msg, state.messages[index + 1])

                        if (showDateHeader) {
                            val headerLabel = remember(msg.dateMillis, nowMillis) {
                                SamsungDateFormatter.formatDayHeader(context, msg.dateMillis, nowMillis)
                            }
                            DaySeparatorHeader(label = headerLabel)
                        }

                        MessageBubbleRow(
                            message = msg,
                            isSelected = msg.id in state.selectedMessageIds,
                            isMultiSelectMode = state.isMultiSelectMode,
                            isMenuHighlighted = activeMenuMessageId == msg.id,
                            highlightQuery = if (isInChatSearchActive) inChatSearchQuery else "",
                            isCurrentSearchMatch = isInChatSearchActive && currentMatchedMessageId == msg.id,
                            showTimestamp = isLastInMinuteGroup,
                            timeFormat = timeFormat,
                            showDeliveryBadge = state.settings.requestDeliveryReports,
                            showLinkWarnings = state.settings.suspiciousLinkProtection,
                            showSpamWarnings = state.settings.spamDetectionEnabled,
                            otpDetectionEnabled = state.settings.otpDetectionEnabled,
                            onBubblePositioned = { rect -> bubbleBoundsRef[msg.id] = rect },
                            onClick = {
                                if (selectionActive) {
                                    focusManager.clearFocus()
                                    activeMenuMessageId = null
                                    onToggleMessageSelection(msg.id)
                                } else {
                                    activeMenuMessageId = null
                                    showQuickReplies = false
                                }
                            },
                            onLongClick = {
                                focusManager.clearFocus()
                                val wasSelectionActive = selectionActive
                                onMessageLongPress(msg.id)
                                if (!wasSelectionActive) {
                                    activeMenuAnchorBounds = bubbleBoundsRef[msg.id]
                                    activeMenuMessageId = msg.id
                                } else {
                                    activeMenuMessageId = null
                                }
                            },
                            onCopyOtp = { otp ->
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                                Toast.makeText(context, context.getString(R.string.otp_copied), Toast.LENGTH_SHORT).show()
                            },
                            onResendFailed = { onResendFailedMessage(msg.id) },
                            onEditFailed = { onEditFailedMessage(msg) },
                            onDeleteFailed = { onDeleteFailedMessage(msg.id) }
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToLatest,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    Surface(
                        onClick = {
                            scope.launch {
                                if (state.messages.isNotEmpty()) {
                                    listState.animateScrollToItem(state.messages.lastIndex)
                                }
                            }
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
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.scroll_to_latest),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Delay Sending Countdown Banner (with Undo / Edit / Send Now)
            AnimatedVisibility(visible = state.pendingDelayedSend != null) {
                state.pendingDelayedSend?.let { pending ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.delay_sending_countdown, pending.remainingSeconds),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onUndoDelayedSend) {
                                Text(stringResource(R.string.undo_edit))
                            }
                            Button(onClick = onSendDelayedNow) {
                                Text(stringResource(R.string.send_now))
                            }
                        }
                    }
                }
            }

            // Quick Replies Tray
            AnimatedVisibility(visible = showQuickReplies) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.settings.quickReplies) { reply ->
                        AssistChip(
                            onClick = {
                                onComposerChanged(
                                    if (state.composerText.isBlank()) reply else "${state.composerText} $reply"
                                )
                                showQuickReplies = false
                            },
                            label = { Text(reply) }
                        )
                    }
                }
            }

            // Pending Scheduled Messages Banner
            AnimatedVisibility(visible = state.scheduledMessages.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.scheduled_banner_count, state.scheduledMessages.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        state.scheduledMessages.take(3).forEach { sched ->
                            val schedDate = remember(sched.scheduledAtMillis) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(sched.scheduledAtMillis))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sched.body.ifBlank { "[MMS]" },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = stringResource(R.string.scheduled_for_time, schedDate),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                                    )
                                }
                                TextButton(onClick = { onSendScheduledMessageNow(sched.id) }) {
                                    Text(stringResource(R.string.send_now))
                                }
                                IconButton(
                                    onClick = { onCancelScheduledMessage(sched.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                                }
                            }
                        }
                    }
                }
            }

            // Attachment Preview Bar
            AnimatedVisibility(visible = state.pendingAttachmentUri != null) {
                state.pendingAttachmentUri?.let { uri ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "MMS Attachment",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("MMS attachment ready", modifier = Modifier.weight(1f))
                        IconButton(onClick = { onAttachmentSelected(null) }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove attachment")
                        }
                    }
                }
            }

            // One UI 6 Composer Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (state.sims.size > 1) {
                        Row(
                            modifier = Modifier.padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.sims.forEach { sim ->
                                val selected = state.selectedSimId == sim.subscriptionId
                                AssistChip(
                                    onClick = { onSimSelected(sim.subscriptionId) },
                                    leadingIcon = {
                                        Icon(Icons.Default.SimCard, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    label = {
                                        Text(
                                            "${sim.displayName} (${sim.slotIndex + 1})",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom) {
                        Box {
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    showPlusMenu = true
                                },
                                modifier = Modifier.testTag("composer_plus_button")
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = stringResource(R.string.add_options)
                                )
                            }
                            DropdownMenu(
                                expanded = showPlusMenu,
                                onDismissRequest = { showPlusMenu = false },
                                modifier = Modifier.testTag("composer_plus_menu")
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.attachment)) },
                                    leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null) },
                                    onClick = {
                                        showPlusMenu = false
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("plus_menu_attachment")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.schedule_sending)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ScheduleSend, contentDescription = null) },
                                    onClick = {
                                        showPlusMenu = false
                                        showScheduleDialog = true
                                    },
                                    modifier = Modifier.testTag("plus_menu_schedule")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contacts)) },
                                    leadingIcon = { Icon(Icons.Default.Contacts, contentDescription = null) },
                                    onClick = {
                                        showPlusMenu = false
                                        onLoadContacts()
                                        showContactPickerForComposer = true
                                    },
                                    modifier = Modifier.testTag("plus_menu_contacts")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.composerText,
                            onValueChange = onComposerChanged,
                            placeholder = { Text(stringResource(R.string.type_message)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input"),
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 5,
                            trailingIcon = {
                                TextButton(onClick = { showQuickReplies = !showQuickReplies }) {
                                    Text("⚡")
                                }
                            }
                        )

                        Spacer(Modifier.width(6.dp))

                        IconButton(
                            onClick = onSendClicked,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.send),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }

        val menuMessage = if (
            activeMenuMessageId != null &&
            !state.isMultiSelectMode &&
            state.selectedMessageIds.size <= 1
        ) {
            state.messages.firstOrNull { it.id == activeMenuMessageId }
        } else {
            null
        }
        if (menuMessage != null) {
            MessageContextMenuOverlay(
                message = menuMessage,
                anchorBoundsInWindow = activeMenuAnchorBounds,
                rootWindowOrigin = rootWindowOrigin,
                rootSize = rootSize,
                onDismiss = { activeMenuMessageId = null },
                onCopyText = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("Message", menuMessage.body))
                    Toast.makeText(context, context.getString(R.string.text_copied), Toast.LENGTH_SHORT).show()
                },
                onSelectText = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    selectTextBody = menuMessage.body
                },
                onForward = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    onForwardMessage(menuMessage.body)
                },
                onShare = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, menuMessage.body)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share)))
                },
                onToggleStar = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    onToggleMessageFavorite(menuMessage.id)
                },
                onReminder = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    reminderTargetMessageId = menuMessage.id
                },
                onViewDetails = {
                    activeMenuMessageId = null
                    onClearMessageSelection()
                    detailsMessage = menuMessage
                }
            )
        }
        }
    }

    if (showMoveCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showMoveCategoryDialog = false },
            title = { Text(stringResource(R.string.move_to_category)) },
            text = {
                Column {
                    TextButton(onClick = {
                        onMoveCategory(null)
                        showMoveCategoryDialog = false
                    }) { Text(stringResource(R.string.tab_all)) }
                    state.categories.forEach { cat ->
                        TextButton(onClick = {
                            onMoveCategory(cat.id)
                            showMoveCategoryDialog = false
                        }) {
                            Text(cat.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveCategoryDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    reminderTargetMessageId?.let { targetMsgId ->
        AlertDialog(
            onDismissRequest = { reminderTargetMessageId = null },
            title = { Text(stringResource(R.string.remind_later)) },
            text = {
                Column {
                    listOf(15L to "15 minutes", 60L to "1 hour", 180L to "3 hours", 1440L to "Tomorrow").forEach { (mins, label) ->
                        TextButton(
                            onClick = {
                                onRemindMessage(targetMsgId, mins)
                                reminderTargetMessageId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reminderTargetMessageId = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    selectTextBody?.let { selectableBody ->
        AlertDialog(
            onDismissRequest = { selectTextBody = null },
            title = { Text(stringResource(R.string.select_text)) },
            text = {
                SelectionContainer {
                    Text(
                        text = selectableBody,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("Message", selectableBody))
                    Toast.makeText(context, context.getString(R.string.text_copied), Toast.LENGTH_SHORT).show()
                    selectTextBody = null
                }) {
                    Text(stringResource(R.string.copy_text))
                }
            },
            dismissButton = {
                TextButton(onClick = { selectTextBody = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    detailsMessage?.let { msg ->
        val fullDate = remember(msg.dateMillis) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(msg.dateMillis))
        }
        val msgTypeLabel = if (msg.hasAttachments) {
            stringResource(R.string.message_type_mms)
        } else {
            stringResource(R.string.message_type_sms)
        }
        val boxLabel = when (msg.type) {
            SmsBoxType.INBOX -> stringResource(R.string.status_received)
            SmsBoxType.SENT -> stringResource(R.string.status_sent)
            SmsBoxType.OUTBOX, SmsBoxType.QUEUED -> stringResource(R.string.status_sending)
            SmsBoxType.FAILED -> stringResource(R.string.status_failed)
            SmsBoxType.DRAFT -> stringResource(R.string.status_draft)
            else -> "-"
        }
        val deliveryLabel = if (msg.type == SmsBoxType.SENT) {
            when (msg.status) {
                DeliveryStatus.COMPLETE -> stringResource(R.string.delivery_delivered)
                DeliveryStatus.PENDING -> stringResource(R.string.delivery_pending)
                DeliveryStatus.FAILED -> stringResource(R.string.delivery_failed)
                else -> null
            }
        } else {
            null
        }
        val statusSummary = if (!deliveryLabel.isNullOrBlank()) {
            "$boxLabel • $deliveryLabel"
        } else {
            boxLabel
        }
        AlertDialog(
            onDismissRequest = { detailsMessage = null },
            modifier = Modifier.testTag("message_details_dialog"),
            title = { Text(stringResource(R.string.message_details)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${stringResource(R.string.detail_type)}: $msgTypeLabel")
                    Text("${stringResource(R.string.detail_from_to)}: ${msg.address}")
                    Text("${stringResource(R.string.detail_date)}: $fullDate")
                    Text("${stringResource(R.string.detail_status)}: $statusSummary")
                    if (!msg.attachmentMimeType.isNullOrBlank()) {
                        Text("Media: ${msg.attachmentMimeType}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsMessage = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showSenderNotifDialog) {
        SenderNotificationDialog(
            current = state.senderNotification,
            onDismiss = { showSenderNotifDialog = false },
            onSave = { enabled, muted, ringtone, showContent ->
                onSaveSenderNotification(enabled, muted, ringtone, showContent)
                showSenderNotifDialog = false
            }
        )
    }

    if (showScheduleDialog) {
        ScheduleMessageDialog(
            initialBody = state.composerText,
            hasAttachment = state.pendingAttachmentUri != null,
            onDismiss = { showScheduleDialog = false },
            onConfirmSchedule = { body, scheduledAtMillis ->
                onScheduleMessage(body, state.pendingAttachmentUri, scheduledAtMillis)
                showScheduleDialog = false
                Toast.makeText(context, context.getString(R.string.scheduled_toast_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showContactPickerForComposer) {
        ContactPickerDialog(
            contacts = state.deviceContacts,
            onDismiss = { showContactPickerForComposer = false },
            onSelect = { name, number ->
                val contactSnippet = "$name\n$number"
                val merged = if (state.composerText.isBlank()) {
                    contactSnippet
                } else {
                    "${state.composerText.trimEnd()}\n$contactSnippet"
                }
                onComposerChanged(merged)
                showContactPickerForComposer = false
            }
        )
    }

    if (showAutoForwardDialog && conv != null) {
        AutoForwardDialog(
            conversationAddress = conv.address,
            activeRule = state.activeAutoForward,
            maxMessagesLimit = state.settings.autoForwardMaxMessagesPerChat,
            maxDurationMonths = state.settings.autoForwardMaxDurationMonths,
            contacts = state.deviceContacts,
            onLoadContacts = onLoadContacts,
            onDismiss = { showAutoForwardDialog = false },
            onSave = { targetAddress, targetName, startMillis, endMillis, onResult ->
                onSaveAutoForward(targetAddress, targetName, startMillis, endMillis) { res ->
                    res.onSuccess {
                        showAutoForwardDialog = false
                        Toast.makeText(context, context.getString(R.string.auto_forward_saved_toast), Toast.LENGTH_SHORT).show()
                    }
                    onResult(res)
                }
            },
            onStopActive = {
                onStopAutoForward()
                showAutoForwardDialog = false
                Toast.makeText(context, context.getString(R.string.auto_forward_stopped_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun DaySeparatorHeader(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: MessageEntity,
    isSelected: Boolean,
    isMultiSelectMode: Boolean,
    isMenuHighlighted: Boolean,
    highlightQuery: String,
    isCurrentSearchMatch: Boolean,
    showTimestamp: Boolean,
    timeFormat: java.text.DateFormat,
    showDeliveryBadge: Boolean,
    showLinkWarnings: Boolean,
    showSpamWarnings: Boolean,
    otpDetectionEnabled: Boolean,
    onBubblePositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onResendFailed: () -> Unit,
    onEditFailed: () -> Unit,
    onDeleteFailed: () -> Unit
) {
    val context = LocalContext.current
    val isOutgoing = message.type != SmsBoxType.INBOX
    val isFailed = isOutgoing && message.type == SmsBoxType.FAILED
    var showFailedMenu by remember { mutableStateOf(false) }
    val bubbleShape = remember(isOutgoing) {
        RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (isOutgoing) 20.dp else 6.dp,
            bottomEnd = if (isOutgoing) 6.dp else 20.dp
        )
    }
    val bubbleColor = when {
        isSelected -> MaterialTheme.colorScheme.tertiaryContainer
        isOutgoing -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onTertiaryContainer
        isOutgoing -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    val (extractedAmounts, extractedDates) = remember(message.body) {
        SmartMessageAnalyzer.extractAmountsAndDates(message.body)
    }
    val annotatedBody = remember(message.body, highlightQuery, isCurrentSearchMatch) {
        if (highlightQuery.isBlank()) {
            null
        } else {
            buildAnnotatedString {
                append(message.body)
                val q = highlightQuery.lowercase()
                val lowerBody = message.body.lowercase()
                var startIdx = 0
                while (true) {
                    val found = lowerBody.indexOf(q, startIdx)
                    if (found < 0) break
                    addStyle(
                        style = SpanStyle(
                            background = if (isCurrentSearchMatch) Color(0xFFFFB300) else Color(0xFFFFE082),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        ),
                        start = found,
                        end = found + q.length
                    )
                    startIdx = found + q.length.coerceAtLeast(1)
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isMultiSelectMode && !isOutgoing) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(22.dp)
                        .clickable { onClick() }
                )
            }

            if (isFailed && !isMultiSelectMode) {
                Box(modifier = Modifier.padding(end = 4.dp)) {
                    IconButton(
                        onClick = { showFailedMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("failed_message_icon_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Error,
                            contentDescription = stringResource(R.string.failed_message_options),
                            tint = SemanticDanger,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showFailedMenu,
                        onDismissRequest = { showFailedMenu = false },
                        modifier = Modifier.testTag("failed_message_actions_menu")
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.resend)) },
                            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                            onClick = {
                                showFailedMenu = false
                                onResendFailed()
                            },
                            modifier = Modifier.testTag("failed_action_resend")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit)) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                showFailedMenu = false
                                onEditFailed()
                            },
                            modifier = Modifier.testTag("failed_action_edit")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.delete),
                                    color = SemanticDanger
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = SemanticDanger
                                )
                            },
                            onClick = {
                                showFailedMenu = false
                                onDeleteFailed()
                            },
                            modifier = Modifier.testTag("failed_action_delete")
                        )
                    }
                }
            }

            Box {
                val borderMod = when {
                    isMenuHighlighted -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, bubbleShape)
                    isCurrentSearchMatch -> Modifier.border(2.dp, Color(0xFFFFB300), bubbleShape)
                    else -> Modifier
                }
                Box(
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .defaultMinSize(minWidth = 64.dp, minHeight = 44.dp)
                        .clip(bubbleShape)
                        .background(bubbleColor)
                        .then(borderMod)
                        .onGloballyPositioned { coords ->
                            onBubblePositioned(coords.boundsInWindow())
                        }
                        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                        .testTag("message_bubble_${message.id}")
                ) {
                    CompositionLocalProvider(LocalContentColor provides textColor) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (message.hasAttachments && !message.attachmentUri.isNullOrBlank()) {
                            AsyncImage(
                                model = message.attachmentUri,
                                contentDescription = "MMS media",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                            if (message.body.isNotBlank()) Spacer(Modifier.height(8.dp))
                        }

                        if (message.body.isNotBlank()) {
                            if (annotatedBody != null) {
                                Text(
                                    text = annotatedBody,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = textColor
                                )
                            } else {
                                Text(
                                    text = message.body,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = textColor
                                )
                            }
                        }

                if (showLinkWarnings && message.hasSuspiciousLink) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = SemanticWarning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.suspicious_link_warning),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOutgoing) Color.Yellow else SemanticWarning
                        )
                    }
                }

                if (showSpamWarnings && message.isPossibleSpam && !isOutgoing) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SemanticDanger, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.spam_warning),
                            style = MaterialTheme.typography.labelSmall,
                            color = SemanticDanger
                        )
                    }
                }

                // OTP Copy Action inside bubble (when enabled in settings)
                if (otpDetectionEnabled && !message.otpCode.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable { onCopyOtp(message.otpCode) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.copy_otp, message.otpCode),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Extracted Amounts / Dates / Phone Numbers chips
                if (extractedAmounts.isNotEmpty() || extractedDates.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        extractedAmounts.take(2).forEach { amt ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.08f)
                            ) {
                                Text(amt, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        extractedDates.take(1).forEach { dt ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.08f)
                            ) {
                                Text(dt, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                    }
                }
            }
            }
            }

            if (isMultiSelectMode && isOutgoing) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(22.dp)
                        .clickable { onClick() }
                )
            }
        }

        // Metadata row strictly separating TYPE badge vs optional STATUS delivery badge (Section ج.2)
        val showStatusBadges = isOutgoing && (message.type == SmsBoxType.FAILED || message.type == SmsBoxType.OUTBOX || message.type == SmsBoxType.QUEUED || showTimestamp)
        if (showTimestamp || message.isFavorite || showStatusBadges) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (message.isFavorite) {
                    Icon(Icons.Default.Star, contentDescription = "Favorite", tint = SemanticWarning, modifier = Modifier.size(12.dp))
                }
                if (showTimestamp) {
                    val formattedTime = remember(message.dateMillis, timeFormat) {
                        SamsungDateFormatter.formatMessageTime(context, message.dateMillis, timeFormat)
                    }
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showStatusBadges) {
                    val typeLabel = when (message.type) {
                        SmsBoxType.OUTBOX, SmsBoxType.QUEUED -> stringResource(R.string.status_sending)
                        SmsBoxType.SENT -> stringResource(R.string.status_sent)
                        SmsBoxType.FAILED -> stringResource(R.string.status_failed)
                        else -> ""
                    }
                    if (typeLabel.isNotBlank()) {
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.type == SmsBoxType.FAILED) SemanticDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (isFailed && !isMultiSelectMode) {
                                Modifier.clickable { showFailedMenu = true }
                            } else {
                                Modifier
                            }
                        )
                    }
                    if ((showDeliveryBadge || message.status == DeliveryStatus.COMPLETE || message.status == DeliveryStatus.FAILED) && message.type == SmsBoxType.SENT) {
                        val deliveryLabel = when (message.status) {
                            DeliveryStatus.COMPLETE -> stringResource(R.string.delivery_delivered)
                            DeliveryStatus.PENDING -> stringResource(R.string.delivery_pending)
                            DeliveryStatus.FAILED -> stringResource(R.string.delivery_failed)
                            else -> ""
                        }
                        if (deliveryLabel.isNotBlank()) {
                            Text(
                                text = "• $deliveryLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (message.status == DeliveryStatus.FAILED) SemanticDanger else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageContextMenuOverlay(
    message: MessageEntity,
    anchorBoundsInWindow: Rect?,
    rootWindowOrigin: Offset,
    rootSize: IntSize,
    onDismiss: () -> Unit,
    onCopyText: () -> Unit,
    onSelectText: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onToggleStar: () -> Unit,
    onReminder: () -> Unit,
    onViewDetails: () -> Unit
) {
    val density = LocalDensity.current
    val originalLayoutDirection = LocalLayoutDirection.current
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    val estimatedWidthPx = with(density) { 228.dp.roundToPx() }
    val estimatedHeightPx = with(density) { 330.dp.roundToPx() }
    val effectiveMenuSize = if (menuSize != IntSize.Zero) {
        menuSize
    } else {
        IntSize(estimatedWidthPx, estimatedHeightPx)
    }

    val marginPx = with(density) { 14.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val topSafePx = with(density) { 8.dp.roundToPx() }
    val bottomSafePx = with(density) { 12.dp.roundToPx() }

    val computedOffset = remember(
        anchorBoundsInWindow,
        rootWindowOrigin,
        rootSize,
        effectiveMenuSize
    ) {
        if (rootSize.width <= 0 || rootSize.height <= 0) {
            IntOffset(marginPx, topSafePx)
        } else if (anchorBoundsInWindow == null) {
            IntOffset(
                x = ((rootSize.width - effectiveMenuSize.width) / 2)
                    .coerceAtLeast(marginPx),
                y = ((rootSize.height - effectiveMenuSize.height) / 2)
                    .coerceAtLeast(topSafePx)
            )
        } else {
            val relLeft = anchorBoundsInWindow.left - rootWindowOrigin.x
            val relRight = anchorBoundsInWindow.right - rootWindowOrigin.x
            val relTop = anchorBoundsInWindow.top - rootWindowOrigin.y
            val relBottom = anchorBoundsInWindow.bottom - rootWindowOrigin.y

            val anchorCenterX = (relLeft + relRight) / 2f
            val isOnRightHalf = anchorCenterX > rootSize.width / 2f
            val rawX = if (isOnRightHalf) {
                (relRight - effectiveMenuSize.width).toInt()
            } else {
                relLeft.toInt()
            }
            val maxX = (rootSize.width - effectiveMenuSize.width - marginPx)
                .coerceAtLeast(marginPx)
            val clampedX = rawX.coerceIn(marginPx, maxX)

            val spaceBelow = rootSize.height - bottomSafePx - relBottom
            val spaceAbove = relTop - topSafePx
            val rawY = if (spaceBelow >= effectiveMenuSize.height + gapPx ||
                spaceBelow >= spaceAbove
            ) {
                (relBottom + gapPx).toInt()
            } else {
                (relTop - effectiveMenuSize.height - gapPx).toInt()
            }
            val maxY = (rootSize.height - effectiveMenuSize.height - bottomSafePx)
                .coerceAtLeast(topSafePx)
            val clampedY = rawY.coerceIn(topSafePx, maxY)

            IntOffset(clampedX, clampedY)
        }
    }

    // Force LTR for the positioning container so Box's default TopStart alignment
    // is physical TopLeft regardless of RTL. The menu content restores the app's
    // original layout direction so labels/icons stay correctly mirrored in Arabic.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("message_menu_scrim")
        ) {
            Surface(
                modifier = Modifier
                    .absoluteOffset { computedOffset }
                    .onSizeChanged { menuSize = it }
                    .widthIn(min = 210.dp, max = 250.dp)
                    .heightIn(max = 380.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("message_context_menu"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides originalLayoutDirection
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp)
                    ) {
                        MessageContextMenuRow(
                            label = stringResource(R.string.copy_text),
                            icon = Icons.Default.ContentCopy,
                            enabled = message.body.isNotBlank(),
                            testTag = "menu_copy_text",
                            onClick = onCopyText
                        )
                        MessageContextMenuRow(
                            label = stringResource(R.string.select_text),
                            icon = Icons.Default.TextFields,
                            enabled = message.body.isNotBlank(),
                            testTag = "menu_select_text",
                            onClick = onSelectText
                        )
                        MessageContextMenuRow(
                            label = stringResource(R.string.forward),
                            icon = Icons.AutoMirrored.Filled.Forward,
                            enabled = true,
                            testTag = "menu_forward",
                            onClick = onForward
                        )
                        MessageContextMenuRow(
                            label = stringResource(R.string.share),
                            icon = Icons.Default.Share,
                            enabled = true,
                            testTag = "menu_share",
                            onClick = onShare
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 4.dp
                            ),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.4f
                            )
                        )
                        MessageContextMenuRow(
                            label = if (message.isFavorite) {
                                stringResource(R.string.unstar_message)
                            } else {
                                stringResource(R.string.star_message)
                            },
                            icon = if (message.isFavorite) {
                                Icons.Default.Star
                            } else {
                                Icons.Default.StarOutline
                            },
                            enabled = true,
                            testTag = "menu_star_message",
                            onClick = onToggleStar
                        )
                        MessageContextMenuRow(
                            label = stringResource(R.string.reminder),
                            icon = Icons.Default.Schedule,
                            enabled = true,
                            testTag = "menu_reminder",
                            onClick = onReminder
                        )
                        MessageContextMenuRow(
                            label = stringResource(R.string.view_details),
                            icon = Icons.Default.Info,
                            enabled = true,
                            testTag = "menu_view_details",
                            onClick = onViewDetails
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageContextMenuRow(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
        )
    }
}

@Composable
private fun SenderNotificationDialog(
    current: com.example.data.local.db.SenderNotificationEntity?,
    onDismiss: () -> Unit,
    onSave: (Boolean, Boolean, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(current?.notificationsEnabled ?: true) }
    var muted by remember { mutableStateOf(current?.isMuted ?: false) }
    var ringtone by remember { mutableStateOf(current?.ringtoneUri ?: "") }
    var showContent by remember { mutableStateOf(current?.showContent ?: true) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = res.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            ringtone = uri?.toString().orEmpty()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sender Notification Override") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Notifications enabled", modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mute sender", modifier = Modifier.weight(1f))
                    Switch(checked = muted, onCheckedChange = { muted = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Show message content", modifier = Modifier.weight(1f))
                    Switch(checked = showContent, onCheckedChange = { showContent = it })
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            if (ringtone.isNotBlank()) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(ringtone))
                            }
                        }
                        ringtoneLauncher.launch(intent)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (ringtone.isBlank()) "Choose Custom Tone" else "Custom Tone Selected ✓")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(enabled, muted, ringtone, showContent) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
