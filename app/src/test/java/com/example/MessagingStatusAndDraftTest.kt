package com.example

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Intent
import android.os.Looper
import android.telephony.SmsManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppSettings
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MessageEntity
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import com.example.telephony.receiver.SmsStatusReceiver
import com.example.ui.screens.conversation.ConversationScreen
import com.example.ui.screens.conversation.ConversationUiState
import com.example.ui.screens.conversation.ConversationViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeUiState
import com.example.ui.theme.AmarizeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.example.ui.screens.compose.NewMessageScreen
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.lang.reflect.Constructor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MessagingStatusAndDraftTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetTracker() {
        SmsStatusReceiver.resetMultipartTrackingForTest()
    }

    private fun attachPendingResult(receiver: BroadcastReceiver, resultCode: Int) {
        val pendingResultClass = BroadcastReceiver.PendingResult::class.java
        val ctor: Constructor<*> = pendingResultClass.declaredConstructors.maxBy { it.parameterCount }
        ctor.isAccessible = true
        val args = Array<Any?>(ctor.parameterTypes.size) { index ->
            when (ctor.parameterTypes[index]) {
                Int::class.javaPrimitiveType -> resultCode
                Boolean::class.javaPrimitiveType -> true
                android.os.IBinder::class.java -> null
                String::class.java -> null
                android.os.Bundle::class.java -> null
                else -> null
            }
        }
        val pr = ctor.newInstance(*args) as BroadcastReceiver.PendingResult
        val field = BroadcastReceiver::class.java.getDeclaredField("mPendingResult")
        field.isAccessible = true
        field.set(receiver, pr)
    }

    private fun waitUntil(timeoutMs: Long = 3_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val done = runBlocking { predicate() }
            if (done) return
            Thread.sleep(25L)
        }
    }

    @Test
    fun smsStatusReceiver_resultOkAfterGoAsyncFix_marksMessageSentInRoom() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()
        val providerId = 91_001L

        runBlocking {
            db.messageDao().deleteByProviderKey(providerId, isMms = false)
            val convId = db.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:910",
                    threadId = 910L,
                    address = "+966501112233",
                    normalizedAddress = "501112233",
                    displayName = "Ali",
                    snippet = "Test outgoing",
                    lastMessageDate = now,
                    lastMessageType = SmsBoxType.OUTBOX
                )
            )
            db.messageDao().upsert(
                MessageEntity(
                    providerId = providerId,
                    isMms = false,
                    threadId = 910L,
                    conversationId = convId,
                    address = "+966501112233",
                    normalizedAddress = "501112233",
                    body = "Test outgoing",
                    dateMillis = now,
                    type = SmsBoxType.OUTBOX,
                    status = DeliveryStatus.NONE
                )
            )
        }

        val receiver = SmsStatusReceiver()
        attachPendingResult(receiver, Activity.RESULT_OK)
        val intent = Intent(app, SmsStatusReceiver::class.java).apply {
            action = SmsStatusReceiver.ACTION_SMS_SENT
            putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
            putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, 0)
            putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, 1)
        }
        receiver.onReceive(app, intent)

        waitUntil {
            db.messageDao().getByProviderKey(providerId, isMms = false)?.type == SmsBoxType.SENT
        }

        val updated = runBlocking { db.messageDao().getByProviderKey(providerId, isMms = false) }
        assertEquals(SmsBoxType.SENT, updated?.type)
        assertEquals(0, updated?.errorCode)
    }

    @Test
    fun smsStatusReceiver_multipartPartialFailure_staysFailedEvenAfterLaterOkPart() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()
        val providerId = 91_002L

        runBlocking {
            db.messageDao().deleteByProviderKey(providerId, isMms = false)
            val convId = db.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:911",
                    threadId = 911L,
                    address = "+966509998877",
                    normalizedAddress = "509998877",
                    displayName = "Sara",
                    snippet = "Long multi-part",
                    lastMessageDate = now,
                    lastMessageType = SmsBoxType.OUTBOX
                )
            )
            db.messageDao().upsert(
                MessageEntity(
                    providerId = providerId,
                    isMms = false,
                    threadId = 911L,
                    conversationId = convId,
                    address = "+966509998877",
                    normalizedAddress = "509998877",
                    body = "Long multi-part message",
                    dateMillis = now,
                    type = SmsBoxType.OUTBOX,
                    status = DeliveryStatus.NONE
                )
            )
        }

        val r1 = SmsStatusReceiver()
        attachPendingResult(r1, SmsManager.RESULT_ERROR_NO_SERVICE)
        r1.onReceive(
            app,
            Intent(app, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_SMS_SENT
                putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
                putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, 0)
                putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, 2)
            }
        )

        waitUntil {
            db.messageDao().getByProviderKey(providerId, isMms = false)?.type == SmsBoxType.FAILED
        }

        val r2 = SmsStatusReceiver()
        attachPendingResult(r2, Activity.RESULT_OK)
        r2.onReceive(
            app,
            Intent(app, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_SMS_SENT
                putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
                putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, 1)
                putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, 2)
            }
        )

        Thread.sleep(200L)
        val finalMsg = runBlocking { db.messageDao().getByProviderKey(providerId, isMms = false) }
        assertEquals(SmsBoxType.FAILED, finalMsg?.type)
    }

    @Test
    fun failedMessageRedIcon_opensResendEditDeleteOptions_andTriggersCallbacks() {
        val now = System.currentTimeMillis()
        var resentId = -1L
        var editedBody = ""
        var deletedId = -1L

        val failedMsg = MessageEntity(
            id = 505L,
            providerId = 505L,
            threadId = 1L,
            conversationId = 1L,
            address = "+966501234567",
            normalizedAddress = "501234567",
            body = "Failed text body",
            dateMillis = now,
            type = SmsBoxType.FAILED,
            status = DeliveryStatus.NONE
        )

        val state by mutableStateOf(
            ConversationUiState(
                conversation = ConversationEntity(
                    id = 1L,
                    threadKey = "t:1",
                    threadId = 1L,
                    address = "+966501234567",
                    normalizedAddress = "501234567",
                    displayName = "Omar",
                    snippet = "Failed text body",
                    lastMessageDate = now,
                    lastMessageType = SmsBoxType.FAILED
                ),
                messages = listOf(failedMsg),
                settings = AppSettings(language = AppLanguage.ENGLISH)
            )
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
                    onResendFailedMessage = { resentId = it },
                    onEditFailedMessage = { editedBody = it.body },
                    onDeleteFailedMessage = { deletedId = it }
                )
            }
        }

        // Red error icon is displayed beside failed bubble
        composeRule.onNodeWithTag("failed_message_icon_505").assertIsDisplayed()

        // Tap red icon -> Resend / Edit / Delete options appear -> Click Resend
        composeRule.onNodeWithTag("failed_message_icon_505").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("failed_action_resend").assertIsDisplayed()
        composeRule.onNodeWithTag("failed_action_edit").assertIsDisplayed()
        composeRule.onNodeWithTag("failed_action_delete").assertIsDisplayed()
        composeRule.onNodeWithTag("failed_action_resend").performClick()
        composeRule.waitForIdle()
        assertEquals(505L, resentId)

        // Open again -> Click Edit
        composeRule.onNodeWithTag("failed_message_icon_505").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("failed_action_edit").performClick()
        composeRule.waitForIdle()
        assertEquals("Failed text body", editedBody)

        // Open again -> Click Delete
        composeRule.onNodeWithTag("failed_message_icon_505").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("failed_action_delete").performClick()
        composeRule.waitForIdle()
        assertEquals(505L, deletedId)
    }

    @Test
    fun homeScreen_displaysDraftPrefix_andFailedIndicator() {
        val now = System.currentTimeMillis()
        val homeState = HomeUiState(
            conversations = listOf(
                ConversationEntity(
                    id = 1L,
                    threadKey = "t:1",
                    threadId = 1L,
                    address = "+966501111111",
                    normalizedAddress = "501111111",
                    displayName = "Khalid",
                    snippet = "Last sent",
                    lastMessageDate = now - 5_000L,
                    draftText = "Unsent draft text",
                    draftUpdatedAtMillis = now
                ),
                ConversationEntity(
                    id = 2L,
                    threadKey = "t:2",
                    threadId = 2L,
                    address = "+966502222222",
                    normalizedAddress = "502222222",
                    displayName = "Mona",
                    snippet = "Hello there",
                    lastMessageDate = now - 10_000L,
                    lastMessageType = SmsBoxType.FAILED
                )
            ),
            settings = AppSettings(language = AppLanguage.ENGLISH),
            isDefaultSmsApp = true,
            hasRequiredPermissions = true
        )

        composeRule.setContent {
            AmarizeTheme(settings = homeState.settings) {
                HomeScreen(
                    state = homeState,
                    onSelectFilter = {},
                    onToggleSelection = {},
                    onClearSelection = {},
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

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("conversation_draft_snippet_1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("conversation_failed_snippet_2", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(homeState.conversations.first().draftText.isNotBlank())
    }

    @Test
    fun conversationViewModel_editFailedMessage_preservesConversationAndDraft() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()
        val providerId = 91_004L

        val (convId, msgId) = runBlocking {
            db.messageDao().deleteByProviderKey(providerId, isMms = false)
            val cId = db.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:914",
                    threadId = 914L,
                    address = "+966503334455",
                    normalizedAddress = "503334455",
                    displayName = "Nadia",
                    snippet = "Retry me",
                    lastMessageDate = now,
                    lastMessageType = SmsBoxType.FAILED
                )
            )
            val mId = db.messageDao().upsert(
                MessageEntity(
                    providerId = providerId,
                    isMms = false,
                    threadId = 914L,
                    conversationId = cId,
                    address = "+966503334455",
                    normalizedAddress = "503334455",
                    body = "Retry me",
                    dateMillis = now,
                    type = SmsBoxType.FAILED,
                    status = DeliveryStatus.NONE,
                    errorCode = 1
                )
            )
            cId to mId
        }

        val vm = ConversationViewModel(convId, app.container)
        val collectorJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            vm.uiState.collect()
        }
        try {
            waitUntil { vm.uiState.value.conversation != null }
            val failedMsg = runBlocking { db.messageDao().getById(msgId)!! }
            vm.editFailedMessage(failedMsg)

            waitUntil {
                db.messageDao().getById(msgId) == null &&
                    db.conversationDao().getById(convId)?.draftText == "Retry me" &&
                    db.conversationDao().getById(convId)?.lastMessageType == SmsBoxType.INBOX
            }

            val updatedConv = runBlocking { db.conversationDao().getById(convId) }
            assertNotNull(updatedConv)
            assertEquals("Retry me", updatedConv?.draftText)
            assertEquals("", updatedConv?.snippet)
            assertEquals(SmsBoxType.INBOX, updatedConv?.lastMessageType)
            assertEquals("Retry me", vm.uiState.value.composerText)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun smsStatusReceiver_deliveryMultipartPartialFailure_preservesFailedAndMessageType() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()
        val providerId = 91_003L

        runBlocking {
            db.messageDao().deleteByProviderKey(providerId, isMms = false)
            val convId = db.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:913",
                    threadId = 913L,
                    address = "+966507778899",
                    normalizedAddress = "507778899",
                    displayName = "Tariq",
                    snippet = "Multipart delivery",
                    lastMessageDate = now,
                    lastMessageType = SmsBoxType.SENT,
                    lastMessageStatus = DeliveryStatus.PENDING
                )
            )
            db.messageDao().upsert(
                MessageEntity(
                    providerId = providerId,
                    isMms = false,
                    threadId = 913L,
                    conversationId = convId,
                    address = "+966507778899",
                    normalizedAddress = "507778899",
                    body = "Multipart delivery report test",
                    dateMillis = now,
                    type = SmsBoxType.SENT,
                    status = DeliveryStatus.PENDING
                )
            )
        }

        val r1 = SmsStatusReceiver()
        attachPendingResult(r1, SmsManager.RESULT_ERROR_GENERIC_FAILURE)
        r1.onReceive(
            app,
            Intent(app, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
                putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, 0)
                putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, 2)
            }
        )

        waitUntil {
            db.messageDao().getByProviderKey(providerId, isMms = false)?.status == DeliveryStatus.FAILED
        }

        val r2 = SmsStatusReceiver()
        attachPendingResult(r2, Activity.RESULT_OK)
        r2.onReceive(
            app,
            Intent(app, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                putExtra(SmsStatusReceiver.EXTRA_PROVIDER_ID, providerId)
                putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, 1)
                putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, 2)
            }
        )

        Thread.sleep(200L)
        val finalMsg = runBlocking { db.messageDao().getByProviderKey(providerId, isMms = false) }
        assertEquals(DeliveryStatus.FAILED, finalMsg?.status)
        assertEquals(SmsBoxType.SENT, finalMsg?.type)
    }

    @Test
    fun messageSyncManager_refreshConversationAggregate_clearsStaleStateWhenEmpty() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()
        val providerId = 91_005L

        db.messageDao().deleteByProviderKey(providerId, isMms = false)
        val convId = db.conversationDao().upsert(
            ConversationEntity(
                threadKey = "t:915",
                threadId = 915L,
                address = "+966504445566",
                normalizedAddress = "504445566",
                displayName = "Huda",
                snippet = "Stale failed snippet",
                lastMessageDate = now,
                unreadCount = 3,
                lastMessageType = SmsBoxType.FAILED,
                lastMessageStatus = DeliveryStatus.FAILED,
                latestOtp = "123456"
            )
        )
        db.messageDao().upsert(
            MessageEntity(
                providerId = providerId,
                isMms = false,
                threadId = 915L,
                conversationId = convId,
                address = "+966504445566",
                normalizedAddress = "504445566",
                body = "Hidden msg",
                dateMillis = now,
                type = SmsBoxType.FAILED,
                status = DeliveryStatus.NONE,
                isHidden = true
            )
        )

        app.container.messageSyncManager.refreshConversationAggregate(convId)

        val cleaned = db.conversationDao().getById(convId)
        assertNotNull(cleaned)
        assertEquals("", cleaned?.snippet)
        assertEquals(0, cleaned?.unreadCount)
        assertEquals(SmsBoxType.INBOX, cleaned?.lastMessageType)
        assertEquals(DeliveryStatus.NONE, cleaned?.lastMessageStatus)
        assertNull(cleaned?.latestOtp)
    }

    @Test
    fun conversationScreen_messageDetails_displaysDeliveredStatusWhenComplete() {
        val msg = MessageEntity(
            id = 51L,
            providerId = 801L,
            conversationId = 10L,
            address = "+966501112233",
            normalizedAddress = "501112233",
            body = "Delivered check",
            dateMillis = System.currentTimeMillis(),
            type = SmsBoxType.SENT,
            status = DeliveryStatus.COMPLETE
        )
        val conv = ConversationEntity(
            id = 10L,
            threadKey = "t:10",
            threadId = 10L,
            address = "+966501112233",
            normalizedAddress = "501112233",
            displayName = "Omar",
            snippet = "Delivered check",
            lastMessageDate = msg.dateMillis,
            lastMessageType = SmsBoxType.SENT,
            lastMessageStatus = DeliveryStatus.COMPLETE
        )

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ENGLISH)) {
                ConversationScreen(
                    state = ConversationUiState(
                        conversation = conv,
                        messages = listOf(msg),
                        settings = AppSettings(language = AppLanguage.ENGLISH)
                    ),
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
                    onResendFailedMessage = {},
                    onEditFailedMessage = {},
                    onDeleteFailedMessage = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_bubble_51").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_view_details").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("message_details_dialog").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Delivered", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun newMessageScreen_loadsOver400Contacts_andSupportsMultiRecipientSelection() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)

        val rows = (1..450).map { i ->
            val name = if (i == 450) "Zaid LastContact" else "Contact %03d".format(i)
            val phone = "+966 55 %03d %04d".format(i / 1000, i)
            name to phone
        }
        val fakeProvider = object : ContentProvider() {
            override fun onCreate() = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): Cursor {
                val cursor = MatrixCursor(
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    )
                )
                rows.forEach { (n, p) -> cursor.addRow(arrayOf(n, p)) }
                return cursor
            }
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        }
        ShadowContentResolver.registerProviderInternal(
            ContactsContract.AUTHORITY,
            fakeProvider
        )

        val queried = app.container.smsProviderManager.queryDeviceContacts()
        assertEquals(450, queried.size)
        assertTrue(queried.any { it.first == "Zaid LastContact" })

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ENGLISH)) {
                NewMessageScreen(
                    container = app.container,
                    onBack = {},
                    onConversationCreated = {}
                )
            }
        }

        waitUntil {
            composeRule.onAllNodesWithText("Contact 001", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Search for the 450th contact by partial name
        composeRule.onNodeWithTag("recipient_input").performTextInput("Zaid")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_row_+966 55 000 0450").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Search by formatted number without spaces/country code prefix and add 2nd recipient
        composeRule.onNodeWithTag("recipient_input").performTextInput("0550000002")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("contact_row_+966 55 000 0002").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selected_recipients_chips").assertIsDisplayed()
        composeRule.onNodeWithTag("recipient_chip_+966 55 000 0450").assertIsDisplayed()
        composeRule.onNodeWithTag("recipient_chip_+966 55 000 0002").assertIsDisplayed()
        composeRule.onNodeWithText("2 recipients selected", substring = true).assertIsDisplayed()
    }
}

