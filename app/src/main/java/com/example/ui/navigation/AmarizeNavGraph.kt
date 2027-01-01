package com.example.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.ui.screens.categories.CategoriesManagerScreen
import com.example.ui.screens.compose.NewMessageScreen
import com.example.ui.screens.conversation.ConversationScreen
import com.example.ui.screens.conversation.ConversationViewModel
import com.example.ui.screens.hidden.HiddenBoxScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.search.AdvancedSearchScreen
import com.example.ui.screens.search.SearchViewModel
import com.example.ui.screens.settings.AutoForwardActiveScreen
import com.example.ui.screens.settings.BackupRestoreScreen
import com.example.ui.screens.settings.BlockedContactsScreen
import com.example.ui.screens.settings.BlockedMessagesScreen
import com.example.ui.screens.settings.ForwardingHistoryScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.TrashScreen
import com.example.ui.screens.starred.StarredMessagesScreen

sealed interface DeepLinkTarget {
    data class Conversation(val conversationId: Long) : DeepLinkTarget
    data class ContactChat(val recipient: String, val body: String = "") : DeepLinkTarget
    data class NewMessage(val recipient: String, val body: String = "") : DeepLinkTarget
}

object AmarizeRoutes {
    const val HOME = "home"
    const val CONVERSATION = "conversation/{conversationId}"
    const val NEW_MESSAGE = "new_message?recipient={recipient}&body={body}"
    const val SEARCH = "search"
    const val CATEGORIES = "categories"
    const val HIDDEN_BOX = "hidden_box"
    const val STARRED_MESSAGES = "starred_messages"
    const val SETTINGS = "settings"
    const val BACKUP_RESTORE = "backup_restore"
    const val AUTO_FORWARD = "auto_forward"
    const val FORWARDING_HISTORY = "forwarding_history"
    const val TRASH = "trash"
    const val BLOCKED_CONTACTS = "blocked_contacts"
    const val BLOCKED_MESSAGES = "blocked_messages"

    fun conversationRoute(id: Long) = "conversation/$id"
    fun newMessageRoute(recipient: String = "", body: String = "") =
        "new_message?recipient=${Uri.encode(recipient)}&body=${Uri.encode(body)}"
}

@Composable
fun AmarizeNavGraph(
    container: AppContainer,
    homeViewModel: HomeViewModel,
    deepLinkTarget: DeepLinkTarget? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onRequestDefaultSms: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val navController = rememberNavController()

    LaunchedEffect(deepLinkTarget) {
        when (deepLinkTarget) {
            is DeepLinkTarget.Conversation -> {
                navController.navigate(AmarizeRoutes.conversationRoute(deepLinkTarget.conversationId)) {
                    popUpTo(AmarizeRoutes.HOME)
                    launchSingleTop = true
                }
                onDeepLinkConsumed()
            }
            is DeepLinkTarget.ContactChat -> {
                val convId = container.repository.openOrCreateConversationForAddress(
                    address = deepLinkTarget.recipient,
                    prefillBody = deepLinkTarget.body
                )
                if (convId != null && convId > 0L) {
                    navController.navigate(AmarizeRoutes.conversationRoute(convId)) {
                        popUpTo(AmarizeRoutes.HOME)
                        launchSingleTop = true
                    }
                } else {
                    navController.navigate(
                        AmarizeRoutes.newMessageRoute(deepLinkTarget.recipient, deepLinkTarget.body)
                    ) {
                        popUpTo(AmarizeRoutes.HOME)
                        launchSingleTop = true
                    }
                }
                onDeepLinkConsumed()
            }
            is DeepLinkTarget.NewMessage -> {
                navController.navigate(
                    AmarizeRoutes.newMessageRoute(deepLinkTarget.recipient, deepLinkTarget.body)
                ) {
                    popUpTo(AmarizeRoutes.HOME)
                    launchSingleTop = true
                }
                onDeepLinkConsumed()
            }
            null -> Unit
        }
    }

    NavHost(
        navController = navController,
        startDestination = AmarizeRoutes.HOME
    ) {
        composable(AmarizeRoutes.HOME) {
            val state by homeViewModel.uiState.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                onSelectFilter = homeViewModel::selectFilter,
                onToggleSelection = homeViewModel::toggleSelection,
                onClearSelection = homeViewModel::clearSelection,
                onConversationClick = { id -> navController.navigate(AmarizeRoutes.conversationRoute(id)) },
                onNewMessageClick = { navController.navigate(AmarizeRoutes.newMessageRoute()) },
                onSearchClick = { navController.navigate(AmarizeRoutes.SEARCH) },
                onStarredMessagesClick = { navController.navigate(AmarizeRoutes.STARRED_MESSAGES) },
                onSettingsClick = { navController.navigate(AmarizeRoutes.SETTINGS) },
                onCategoriesClick = { navController.navigate(AmarizeRoutes.CATEGORIES) },
                onOpenHiddenVault = { navController.navigate(AmarizeRoutes.HIDDEN_BOX) },
                onRequestDefaultSms = onRequestDefaultSms,
                onRequestPermissions = onRequestPermissions,
                onSyncNow = homeViewModel::syncNow,
                onPinSelected = homeViewModel::pinSelected,
                onArchiveSelected = homeViewModel::archiveSelected,
                onMuteSelected = homeViewModel::muteSelected,
                onHideSelectedInVault = homeViewModel::hideSelectedInVault,
                onMoveSelectedToCategory = homeViewModel::moveSelectedToCategory,
                onBlockSelected = homeViewModel::blockSelected,
                onDeleteSelected = homeViewModel::deleteSelected,
                onMarkSelectedRead = homeViewModel::markSelectedRead
            )
        }

        composable(
            route = AmarizeRoutes.CONVERSATION,
            arguments = listOf(navArgument("conversationId") { type = NavType.LongType })
        ) { backStackEntry ->
            val convId = backStackEntry.arguments?.getLong("conversationId") ?: 0L
            val vm: ConversationViewModel = viewModel(
                factory = ConversationViewModel.Factory(convId, container)
            )
            val state by vm.uiState.collectAsStateWithLifecycle()
            ConversationScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onComposerChanged = vm::updateComposerText,
                onAttachmentSelected = vm::setAttachment,
                onSimSelected = vm::selectSim,
                onSendClicked = vm::onSendClicked,
                onUndoDelayedSend = vm::undoDelayedSend,
                onSendDelayedNow = vm::sendDelayedNow,
                onToggleMessageSelection = vm::toggleMessageSelection,
                onMessageLongPress = vm::onMessageLongPress,
                onToggleMultiSelectMode = vm::toggleMultiSelectMode,
                onClearMessageSelection = vm::clearMessageSelection,
                onToggleMessageFavorite = vm::toggleMessageFavorite,
                onHideSelectedMessages = vm::hideSelectedMessages,
                onRemindMessage = vm::remindMessage,
                onDeleteSelectedMessages = vm::deleteSelectedMessages,
                onForwardMessage = { body ->
                    navController.navigate(AmarizeRoutes.newMessageRoute(body = body))
                },
                onMoveCategory = vm::moveConversationToCategory,
                onSaveSenderNotification = vm::saveSenderNotification,
                onExcludeFromAutoRules = vm::excludeFromAutoRules,
                onBlockSender = vm::blockSender,
                onLoadContacts = vm::loadContactsIfNeeded,
                onScheduleMessage = vm::scheduleMessage,
                onCancelScheduledMessage = vm::cancelScheduledMessage,
                onSendScheduledMessageNow = vm::sendScheduledMessageNow,
                onSaveAutoForward = vm::saveAutoForwardRule,
                onStopAutoForward = vm::stopAutoForwardForConversation,
                onFlushDraft = vm::flushDraft,
                onResendFailedMessage = vm::resendFailedMessage,
                onEditFailedMessage = vm::editFailedMessage,
                onDeleteFailedMessage = vm::deleteFailedMessage
            )
        }

        composable(
            route = AmarizeRoutes.NEW_MESSAGE,
            arguments = listOf(
                navArgument("recipient") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("body") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val recipient = backStackEntry.arguments?.getString("recipient").orEmpty()
            val body = backStackEntry.arguments?.getString("body").orEmpty()
            NewMessageScreen(
                container = container,
                initialRecipient = recipient,
                initialBody = body,
                onBack = { navController.popBackStack() },
                onConversationCreated = { convId ->
                    navController.navigate(AmarizeRoutes.conversationRoute(convId)) {
                        popUpTo(AmarizeRoutes.HOME)
                    }
                }
            )
        }

        composable(AmarizeRoutes.SEARCH) {
            val vm: SearchViewModel = viewModel(factory = SearchViewModel.Factory(container))
            val state by vm.uiState.collectAsStateWithLifecycle()
            AdvancedSearchScreen(
                state = state,
                onUpdateFilters = vm::updateFilters,
                onClearFilters = vm::clearFilters,
                onResultClick = { convId -> navController.navigate(AmarizeRoutes.conversationRoute(convId)) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.CATEGORIES) {
            CategoriesManagerScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.HIDDEN_BOX) {
            HiddenBoxScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onConversationClick = { convId -> navController.navigate(AmarizeRoutes.conversationRoute(convId)) }
            )
        }

        composable(AmarizeRoutes.STARRED_MESSAGES) {
            StarredMessagesScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onConversationClick = { convId -> navController.navigate(AmarizeRoutes.conversationRoute(convId)) }
            )
        }

        composable(AmarizeRoutes.SETTINGS) {
            SettingsScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onOpenCategories = { navController.navigate(AmarizeRoutes.CATEGORIES) },
                onOpenBackupRestore = { navController.navigate(AmarizeRoutes.BACKUP_RESTORE) },
                onOpenHiddenVault = { navController.navigate(AmarizeRoutes.HIDDEN_BOX) },
                onOpenAutoForward = { navController.navigate(AmarizeRoutes.AUTO_FORWARD) },
                onOpenForwardingHistory = { navController.navigate(AmarizeRoutes.FORWARDING_HISTORY) },
                onOpenTrash = { navController.navigate(AmarizeRoutes.TRASH) },
                onOpenBlockedContacts = { navController.navigate(AmarizeRoutes.BLOCKED_CONTACTS) },
                onOpenBlockedMessages = { navController.navigate(AmarizeRoutes.BLOCKED_MESSAGES) }
            )
        }

        composable(AmarizeRoutes.AUTO_FORWARD) {
            AutoForwardActiveScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onConversationClick = { convId -> navController.navigate(AmarizeRoutes.conversationRoute(convId)) }
            )
        }

        composable(AmarizeRoutes.FORWARDING_HISTORY) {
            ForwardingHistoryScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.BACKUP_RESTORE) {
            BackupRestoreScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.TRASH) {
            TrashScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.BLOCKED_CONTACTS) {
            BlockedContactsScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AmarizeRoutes.BLOCKED_MESSAGES) {
            BlockedMessagesScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
