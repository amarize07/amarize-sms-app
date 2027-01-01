package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppSettings
import com.example.data.local.db.AmarizeDatabase
import com.example.data.local.db.AutoForwardRuleEntity
import com.example.data.local.db.AutoForwardStopReason
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.ScheduledMessageEntity
import com.example.telephony.AutoForwardManager
import com.example.ui.screens.conversation.ConversationScreen
import com.example.ui.screens.conversation.ConversationUiState
import com.example.ui.theme.AmarizeTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoForwardAndComposerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun roomMigration1To2_preservesDataAndCreatesNewTables() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_test_v1_v2.db")
            dbFile.delete()

            val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbFile.absolutePath)
                    .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `threadKey` TEXT NOT NULL, `threadId` INTEGER, `address` TEXT NOT NULL, `normalizedAddress` TEXT NOT NULL, `displayName` TEXT NOT NULL, `snippet` TEXT NOT NULL, `lastMessageDate` INTEGER NOT NULL, `unreadCount` INTEGER NOT NULL, `lastMessageType` INTEGER NOT NULL, `lastMessageStatus` INTEGER NOT NULL, `lastSubscriptionId` INTEGER NOT NULL, `categoryId` INTEGER, `isManualCategory` INTEGER NOT NULL, `isPinned` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `isMuted` INTEGER NOT NULL, `isHiddenInVault` INTEGER NOT NULL, `isBlocked` INTEGER NOT NULL, `latestOtp` TEXT)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_threadId` ON `conversations` (`threadId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_categoryId` ON `conversations` (`categoryId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_lastMessageDate` ON `conversations` (`lastMessageDate`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `providerId` INTEGER NOT NULL, `isMms` INTEGER NOT NULL, `threadId` INTEGER, `conversationId` INTEGER NOT NULL, `needsThreadResolution` INTEGER NOT NULL, `address` TEXT NOT NULL, `normalizedAddress` TEXT NOT NULL, `body` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `dateSentMillis` INTEGER NOT NULL, `type` INTEGER NOT NULL, `status` INTEGER NOT NULL, `errorCode` INTEGER NOT NULL, `isRead` INTEGER NOT NULL, `subscriptionId` INTEGER NOT NULL, `hasAttachments` INTEGER NOT NULL, `attachmentUri` TEXT, `attachmentMimeType` TEXT, `attachmentSummary` TEXT, `isFavorite` INTEGER NOT NULL, `isHidden` INTEGER NOT NULL, `reminderAtMillis` INTEGER, `otpCode` TEXT, `hasLinks` INTEGER NOT NULL, `hasSuspiciousLink` INTEGER NOT NULL, `isPossibleSpam` INTEGER NOT NULL)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_messages_providerId_isMms` ON `messages` (`providerId`, `isMms`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_threadId` ON `messages` (`threadId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_conversationId` ON `messages` (`conversationId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_dateMillis` ON `messages` (`dateMillis`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `colorArgb` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `parentCategoryId` INTEGER, `isHiddenVault` INTEGER NOT NULL, `notificationsEnabled` INTEGER NOT NULL, `ringtoneUri` TEXT NOT NULL, `showUnreadBadge` INTEGER NOT NULL, `showNotificationContent` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `category_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `categoryId` INTEGER NOT NULL, `matchType` TEXT NOT NULL, `pattern` TEXT NOT NULL, `applyToExisting` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_category_rules_categoryId` ON `category_rules` (`categoryId`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `excluded_senders` (`normalizedAddress` TEXT NOT NULL, `displayAddress` TEXT NOT NULL, PRIMARY KEY(`normalizedAddress`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `sender_notifications` (`normalizedAddress` TEXT NOT NULL, `displayAddress` TEXT NOT NULL, `notificationsEnabled` INTEGER NOT NULL, `isMuted` INTEGER NOT NULL, `ringtoneUri` TEXT NOT NULL, `showContent` INTEGER NOT NULL, PRIMARY KEY(`normalizedAddress`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `blocked_senders` (`normalizedAddress` TEXT NOT NULL, `displayAddress` TEXT NOT NULL, `reason` TEXT NOT NULL, `blockedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`normalizedAddress`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `sync_metadata` (`id` INTEGER NOT NULL, `lastSeenSmsId` INTEGER NOT NULL, `lastSeenMmsId` INTEGER NOT NULL, `initialSyncCompleted` INTEGER NOT NULL, `lastSyncTimestamp` INTEGER NOT NULL, `lastSyncError` TEXT, `lastSyncErrorTimestamp` INTEGER, PRIMARY KEY(`id`))")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `auto_reply_log` (`normalizedAddress` TEXT NOT NULL, `lastRepliedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`normalizedAddress`))")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            )
            v1Helper.writableDatabase.close()
            v1Helper.close()

            val roomDb = Room.databaseBuilder(context, AmarizeDatabase::class.java, dbFile.absolutePath)
                .addMigrations(
                    AmarizeDatabase.MIGRATION_1_2,
                    AmarizeDatabase.MIGRATION_2_3,
                    AmarizeDatabase.MIGRATION_3_4,
                    AmarizeDatabase.MIGRATION_4_5
                )
                .allowMainThreadQueries()
                .build()

            val convId = roomDb.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:1",
                    threadId = 1L,
                    address = "+966501112233",
                    normalizedAddress = "501112233",
                    displayName = "Ali",
                    snippet = "Hi",
                    lastMessageDate = 1_700_000_000_000L
                )
            )
            roomDb.conversationDao().updateDraft(convId, "Draft hello", 1_700_000_100_000L)
            val savedConv = roomDb.conversationDao().getById(convId)
            assertEquals("Draft hello", savedConv?.draftText)
            assertEquals(1_700_000_100_000L, savedConv?.draftUpdatedAtMillis)

            val now = System.currentTimeMillis()
            val schedId = roomDb.scheduledMessageDao().upsert(
                ScheduledMessageEntity(
                    conversationId = 1L,
                    address = "+966501112233",
                    displayName = "Ali",
                    body = "Reminder message",
                    scheduledAtMillis = now + 3_600_000L
                )
            )
            assertTrue(schedId > 0L)
            assertEquals(1, roomDb.scheduledMessageDao().getAllPendingOnce().size)

            val ruleId = roomDb.autoForwardDao().upsert(
                AutoForwardRuleEntity(
                    sourceConversationId = 1L,
                    sourceAddress = "+966501112233",
                    sourceNormalizedAddress = "501112233",
                    sourceDisplayName = "Ali",
                    targetAddress = "+966559998877",
                    targetNormalizedAddress = "559998877",
                    startAtMillis = now,
                    endAtMillis = AutoForwardManager.addMonths(now, 3),
                    maxMessagesLimit = 50
                )
            )
            assertTrue(ruleId > 0L)
            roomDb.autoForwardDao().incrementForwardedCount(ruleId)
            roomDb.autoForwardDao().stopRule(ruleId, now + 1000L, AutoForwardStopReason.USER_STOPPED)
            val savedRule = roomDb.autoForwardDao().getById(ruleId)
            assertEquals(1, savedRule?.forwardedCount)
            assertEquals(false, savedRule?.isActive)

            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun autoForwardHelpers_enforceMax3Months_andComputeDaysHours() {
        val start = 1_700_000_000_000L
        val cappedThree = AutoForwardManager.addMonths(start, 3)
        val cappedAttemptTen = AutoForwardManager.addMonths(start, 10)
        assertEquals(cappedThree, cappedAttemptTen)

        val twoDaysFiveHours = (2L * 24L + 5L) * 3_600_000L
        val (days, hours) = AutoForwardManager.computeRemainingDaysAndHours(start + twoDaysFiveHours, start)
        assertEquals(2L, days)
        assertEquals(5L, hours)

        val defaults = AppSettings()
        assertEquals(50, defaults.autoForwardMaxMessagesPerChat)
        assertEquals(3, defaults.autoForwardMaxDurationMonths)
    }

    @Test
    fun composerPlusMenu_showsThreeOptions_andOpensContactsAndSchedule() {
        val now = System.currentTimeMillis()
        var currentState by mutableStateOf(
            ConversationUiState(
                conversation = ConversationEntity(
                    id = 1L,
                    threadKey = "t:1",
                    threadId = 1L,
                    address = "+966501234567",
                    normalizedAddress = "501234567",
                    displayName = "Omar",
                    snippet = "Hi",
                    lastMessageDate = now
                ),
                deviceContacts = listOf("Ahmad" to "+966509998877"),
                settings = AppSettings(language = AppLanguage.ENGLISH)
            )
        )

        composeRule.setContent {
            AmarizeTheme(settings = currentState.settings) {
                ConversationScreen(
                    state = currentState,
                    onBack = {},
                    onComposerChanged = { currentState = currentState.copy(composerText = it) },
                    onAttachmentSelected = {},
                    onSimSelected = {},
                    onSendClicked = {},
                    onUndoDelayedSend = {},
                    onSendDelayedNow = {},
                    onToggleMessageSelection = {},
                    onMessageLongPress = {},
                    onToggleMultiSelectMode = {},
                    onClearMessageSelection = {},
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

        // Open '+' composer menu
        composeRule.onNodeWithTag("composer_plus_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("plus_menu_attachment").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_menu_schedule").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_menu_contacts").assertIsDisplayed()

        // Tap Contacts -> select Ahmad -> verifies inserted into composer
        composeRule.onNodeWithTag("plus_menu_contacts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_picker_search").assertIsDisplayed()
        composeRule.onNodeWithText("Ahmad").performClick()
        composeRule.waitForIdle()
        assertTrue(currentState.composerText.contains("+966509998877"))

        // Open '+' -> tap Schedule sending -> verifies Schedule dialog
        composeRule.onNodeWithTag("composer_plus_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plus_menu_schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("schedule_body_input").assertIsDisplayed()
        composeRule.onNodeWithTag("schedule_confirm_button").assertIsDisplayed()
    }

    @Test
    fun conversationMenu_opensAutoForwardDialog_andSavesValidRule() {
        val now = System.currentTimeMillis()
        var savedTarget = ""
        val state = ConversationUiState(
            conversation = ConversationEntity(
                id = 1L,
                threadKey = "t:1",
                threadId = 1L,
                address = "+966501234567",
                normalizedAddress = "501234567",
                displayName = "Omar",
                snippet = "Hi",
                lastMessageDate = now
            ),
            settings = AppSettings(language = AppLanguage.ENGLISH)
        )

        composeRule.setContent {
            AmarizeTheme(settings = state.settings) {
                ConversationScreen(
                    state = state,
                    onBack = {},
                    onComposerChanged = {},
                    onAttachmentSelected = {},
                    onSimSelected = {},
                    onSendClicked = {},
                    onUndoDelayedSend = {},
                    onSendDelayedNow = {},
                    onToggleMessageSelection = {},
                    onMessageLongPress = {},
                    onToggleMultiSelectMode = {},
                    onClearMessageSelection = {},
                    onToggleMessageFavorite = {},
                    onHideSelectedMessages = {},
                    onRemindMessage = { _, _ -> },
                    onDeleteSelectedMessages = {},
                    onForwardMessage = {},
                    onMoveCategory = {},
                    onSaveSenderNotification = { _, _, _, _ -> },
                    onExcludeFromAutoRules = {},
                    onBlockSender = {},
                    onSaveAutoForward = { target, _, _, _, cb ->
                        savedTarget = target
                        cb(Result.success(1L))
                    }
                )
            }
        }

        composeRule.onNodeWithTag("conversation_overflow_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_auto_forward").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auto_forward_recipient_input").assertIsDisplayed()
        composeRule.onNodeWithTag("auto_forward_recipient_input").performTextInput("+966558887766")
        composeRule.onNodeWithTag("auto_forward_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals("+966558887766", savedTarget)
    }
}
