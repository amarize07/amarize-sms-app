package com.example

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppSettings
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MessageEntity
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import com.example.ui.screens.conversation.ConversationScreen
import com.example.ui.screens.conversation.ConversationUiState
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeUiState
import com.example.ui.theme.AmarizeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConversationMenuRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(
        language: AppLanguage = AppLanguage.ENGLISH,
        selectedIds: Set<Long> = emptySet(),
        multiSelect: Boolean = false
    ): ConversationUiState {
        val now = System.currentTimeMillis()
        return ConversationUiState(
            conversation = ConversationEntity(
                id = 1L,
                threadKey = "t:1",
                threadId = 1L,
                address = "+966501234567",
                normalizedAddress = "501234567",
                displayName = "AMARIZE Contact",
                snippet = "Hello",
                lastMessageDate = now
            ),
            messages = listOf(
                MessageEntity(
                    id = 101L,
                    providerId = 101L,
                    threadId = 1L,
                    conversationId = 1L,
                    address = "+966501234567",
                    normalizedAddress = "501234567",
                    body = "First test message",
                    dateMillis = now - 60_000L,
                    type = SmsBoxType.INBOX,
                    status = DeliveryStatus.NONE
                ),
                MessageEntity(
                    id = 102L,
                    providerId = 102L,
                    threadId = 1L,
                    conversationId = 1L,
                    address = "+966501234567",
                    normalizedAddress = "501234567",
                    body = "Second outgoing message",
                    dateMillis = now,
                    type = SmsBoxType.SENT,
                    status = DeliveryStatus.COMPLETE
                )
            ),
            settings = AppSettings(language = language),
            selectedMessageIds = selectedIds,
            isMultiSelectMode = multiSelect
        )
    }

    @Test
    fun singleTapDoesNotShowMenu_longPressShowsAnchoredMenuWithAllSevenItems_ltrAndRtl() {
        var currentState by mutableStateOf(sampleState(AppLanguage.ARABIC))

        composeRule.setContent {
            AmarizeTheme(settings = currentState.settings) {
                ConversationScreen(
                    state = currentState,
                    onBack = {},
                    onComposerChanged = {},
                    onAttachmentSelected = {},
                    onSimSelected = {},
                    onSendClicked = {},
                    onUndoDelayedSend = {},
                    onSendDelayedNow = {},
                    onToggleMessageSelection = { id ->
                        val next = currentState.selectedMessageIds.toMutableSet()
                        if (currentState.isMultiSelectMode) {
                            if (!next.add(id)) next.remove(id)
                        } else if (id in next && next.size == 1) {
                            next.clear()
                        } else {
                            next.clear()
                            next.add(id)
                        }
                        currentState = currentState.copy(selectedMessageIds = next)
                    },
                    onMessageLongPress = { id ->
                        val current = currentState.selectedMessageIds
                        currentState = if (current.isEmpty() && !currentState.isMultiSelectMode) {
                            currentState.copy(selectedMessageIds = setOf(id))
                        } else {
                            currentState.copy(isMultiSelectMode = true, selectedMessageIds = current + id)
                        }
                    },
                    onToggleMultiSelectMode = {
                        currentState = currentState.copy(isMultiSelectMode = !currentState.isMultiSelectMode)
                    },
                    onClearMessageSelection = {
                        currentState = currentState.copy(selectedMessageIds = emptySet(), isMultiSelectMode = false)
                    },
                    onToggleMessageFavorite = {},
                    onHideSelectedMessages = {},
                    onRemindMessage = { _, _ -> },
                    onDeleteSelectedMessages = {},
                    onForwardMessage = {},
                    onMoveCategory = {},
                    onSaveSenderNotification = { _, _, _, _ -> },
                    onExcludeFromAutoRules = {},
                    onBlockSender = {}
                )
            }
        }

        // Single tap must NOT open the floating menu
        composeRule.onNodeWithTag("message_bubble_101").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_context_menu").assertDoesNotExist()

        // Long press opens the 7-item anchored menu + selection top bar
        composeRule.onNodeWithTag("message_bubble_101").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("message_context_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_copy_text").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_select_text").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_forward").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_share").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_star_message").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_reminder").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_view_details").assertIsDisplayed()

        composeRule.onNodeWithTag("menu_view_details").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_context_menu").assertDoesNotExist()

        currentState = sampleState(AppLanguage.ENGLISH)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_102").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_context_menu").assertIsDisplayed()
    }

    @Test
    fun longPressAndMultiSelect_showsTopBarControlsCorrectly() {
        var currentState by mutableStateOf(sampleState())

        composeRule.setContent {
            AmarizeTheme(settings = currentState.settings) {
                ConversationScreen(
                    state = currentState,
                    onBack = {},
                    onComposerChanged = {},
                    onAttachmentSelected = {},
                    onSimSelected = {},
                    onSendClicked = {},
                    onUndoDelayedSend = {},
                    onSendDelayedNow = {},
                    onToggleMessageSelection = { id ->
                        val next = currentState.selectedMessageIds.toMutableSet()
                        if (currentState.isMultiSelectMode) {
                            if (!next.add(id)) next.remove(id)
                        } else {
                            next.clear()
                            next.add(id)
                        }
                        currentState = currentState.copy(selectedMessageIds = next)
                    },
                    onMessageLongPress = { id ->
                        currentState = currentState.copy(selectedMessageIds = currentState.selectedMessageIds + id)
                    },
                    onToggleMultiSelectMode = {
                        currentState = currentState.copy(isMultiSelectMode = !currentState.isMultiSelectMode)
                    },
                    onClearMessageSelection = {
                        currentState = currentState.copy(selectedMessageIds = emptySet(), isMultiSelectMode = false)
                    },
                    onToggleMessageFavorite = {},
                    onHideSelectedMessages = {},
                    onRemindMessage = { _, _ -> },
                    onDeleteSelectedMessages = {},
                    onForwardMessage = {},
                    onMoveCategory = {},
                    onSaveSenderNotification = { _, _, _, _ -> },
                    onExcludeFromAutoRules = {},
                    onBlockSender = {}
                )
            }
        }

        composeRule.onNodeWithTag("message_bubble_101").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("multi_select_mode_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hide_selected_messages_button").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_selected_messages_button").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_selected_messages_button").assertDoesNotExist()
        composeRule.onNodeWithTag("message_context_menu").assertIsDisplayed()

        // Tapping multi-select mode in TopAppBar works even while menu was open and closes the menu
        composeRule.onNodeWithTag("multi_select_mode_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_context_menu").assertDoesNotExist()

        composeRule.onNodeWithTag("message_bubble_102").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("copy_selected_messages_button").assertIsDisplayed()
    }

    @Test
    fun homeSelection_systemBackPress_clearsSelectionFirst() {
        val now = System.currentTimeMillis()
        var homeState by mutableStateOf(
            HomeUiState(
                conversations = listOf(
                    ConversationEntity(
                        id = 1L,
                        threadKey = "t:1",
                        threadId = 1L,
                        address = "+966501234567",
                        normalizedAddress = "501234567",
                        displayName = "AMARIZE Contact",
                        snippet = "Hello",
                        lastMessageDate = now
                    )
                ),
                selectedIds = setOf(1L)
            )
        )
        var dispatcher: androidx.activity.OnBackPressedDispatcher? = null

        composeRule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            AmarizeTheme(settings = AppSettings()) {
                HomeScreen(
                    state = homeState,
                    onSelectFilter = {},
                    onToggleSelection = {},
                    onClearSelection = { homeState = homeState.copy(selectedIds = emptySet()) },
                    onConversationClick = {},
                    onNewMessageClick = {},
                    onSearchClick = {},
                    onStarredMessagesClick = {},
                    onSettingsClick = {},
                    onCategoriesClick = {},
                    onOpenHiddenVault = {},
                    onRequestDefaultSms = {},
                    onRequestPermissions = {},
                    onSyncNow = {},
                    onPinSelected = {},
                    onArchiveSelected = {},
                    onMuteSelected = {},
                    onHideSelectedInVault = {},
                    onMoveSelectedToCategory = {},
                    onBlockSelected = {},
                    onDeleteSelected = {},
                    onMarkSelectedRead = {}
                )
            }
        }

        composeRule.runOnIdle {
            dispatcher?.onBackPressed()
        }
        composeRule.waitForIdle()

        assertTrue(homeState.selectedIds.isEmpty())
    }
}
