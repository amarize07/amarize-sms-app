package com.example

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.core.preferences.AppLanguage
import com.example.core.preferences.AppSettings
import com.example.data.local.db.ConversationEntity
import com.example.data.local.db.MessageEntity
import com.example.notifications.EffectiveNotificationPolicy
import com.example.notifications.NotificationHelper
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import com.example.telephony.receiver.NotificationActionReceiver
import com.example.ui.navigation.DeepLinkTarget
import com.example.ui.screens.categories.CategoriesManagerScreen
import com.example.ui.screens.hidden.HiddenBoxScreen
import com.example.ui.screens.settings.BackupRestoreScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.theme.AmarizeTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.lang.reflect.Constructor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContactIntentNotificationAndArabicTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun attachPendingResult(receiver: BroadcastReceiver, resultCode: Int = 0) {
        val pendingResultClass = BroadcastReceiver.PendingResult::class.java
        val ctor: Constructor<*> = pendingResultClass.declaredConstructors.maxBy { it.parameterCount }
        ctor.isAccessible = true
        val args = Array<Any?>(ctor.parameterTypes.size) { index ->
            when (ctor.parameterTypes[index]) {
                Int::class.javaPrimitiveType -> resultCode
                Boolean::class.javaPrimitiveType -> true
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
            if (runBlocking { predicate() }) return
            Thread.sleep(25L)
        }
    }

    @Test
    fun mainActivity_singleContactIntent_routesToContactChatInsteadOfNewMessage() {
        val sendTo = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:%2B966501112233"))
        val target1 = MainActivity.extractDeepLinkTarget(sendTo)
        assertEquals(DeepLinkTarget.ContactChat("+966501112233", ""), target1)

        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("sms://0501112233?body=hi")).apply {
            putExtra("sms_body", "Salam")
        }
        val target2 = MainActivity.extractDeepLinkTarget(viewIntent)
        assertEquals(DeepLinkTarget.ContactChat("0501112233", "Salam"), target2)

        val multiRecipient = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:0501112233,0509998877"))
        val target3 = MainActivity.extractDeepLinkTarget(multiRecipient)
        assertEquals(DeepLinkTarget.NewMessage("0501112233,0509998877", ""), target3)
    }

    @Test
    fun repository_openOrCreateConversationForAddress_reusesExistingAndCreatesNew() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        val db = app.container.database
        val now = System.currentTimeMillis()

        val existingConvId = db.conversationDao().upsert(
            ConversationEntity(
                threadKey = "t:950",
                threadId = 950L,
                address = "+966501234567",
                normalizedAddress = "501234567",
                displayName = "Fahad",
                snippet = "Previous message",
                lastMessageDate = now
            )
        )

        val matchedId = app.container.repository.openOrCreateConversationForAddress("050 123 4567")
        assertEquals(existingConvId, matchedId)

        val brandNewId = app.container.repository.openOrCreateConversationForAddress(
            address = "+966558887766",
            prefillBody = "Hello!"
        )
        assertNotNull(brandNewId)
        assertTrue((brandNewId ?: 0L) > 0L && brandNewId != existingConvId)
        val createdConv = db.conversationDao().getById(brandNewId!!)
        assertEquals("+966558887766", createdConv?.address)
        assertEquals("Hello!", createdConv?.draftText)
    }

    @Test
    fun notificationHelper_postsReplyAndMarkAsRead_andMarkReadReceiverClearsUnread() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val db = app.container.database
        val now = System.currentTimeMillis()

        val conv = runBlocking {
            val cId = db.conversationDao().upsert(
                ConversationEntity(
                    threadKey = "t:960",
                    threadId = 960L,
                    address = "+966504443322",
                    normalizedAddress = "504443322",
                    displayName = "Salma",
                    snippet = "Unread ping",
                    lastMessageDate = now,
                    unreadCount = 2
                )
            )
            db.messageDao().upsert(
                MessageEntity(
                    providerId = 96_001L,
                    isMms = false,
                    threadId = 960L,
                    conversationId = cId,
                    address = "+966504443322",
                    normalizedAddress = "504443322",
                    body = "Unread ping",
                    dateMillis = now,
                    type = SmsBoxType.INBOX,
                    status = DeliveryStatus.NONE,
                    isRead = false
                )
            )
            db.conversationDao().getById(cId)!!
        }

        val helper = NotificationHelper(app)
        helper.showIncomingMessageNotification(
            conversation = conv,
            senderDisplayName = conv.displayName,
            messageBody = "Unread ping",
            otpCode = null,
            policy = EffectiveNotificationPolicy(
                enabled = true,
                muted = false,
                ringtoneUri = "",
                vibrate = true,
                showContent = true
            )
        )

        val nm = app.getSystemService(NotificationManager::class.java)
        val shadowNm = Shadows.shadowOf(nm)
        val posted = shadowNm.getNotification(conv.id.toInt())
        assertNotNull(posted)

        val actionTitles = posted.actions.mapNotNull { it.title?.toString() }
        assertTrue(actionTitles.contains("Reply"))
        assertTrue(actionTitles.contains("Mark as read"))
        assertEquals(1, posted.actions[0].remoteInputs?.size)

        val receiver = NotificationActionReceiver()
        attachPendingResult(receiver)
        receiver.onReceive(
            app,
            Intent(app, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_READ
                putExtra(NotificationActionReceiver.EXTRA_CONVERSATION_ID, conv.id)
                putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, conv.id.toInt())
            }
        )

        waitUntil {
            db.conversationDao().getById(conv.id)?.unreadCount == 0
        }

        val updatedConv = runBlocking { db.conversationDao().getById(conv.id) }
        val updatedMsg = runBlocking { db.messageDao().getByProviderKey(96_001L, isMms = false) }
        assertEquals(0, updatedConv?.unreadCount)
        assertEquals(true, updatedMsg?.isRead)
        assertNull(shadowNm.getNotification(conv.id.toInt()))
    }

    @Test
    @Config(qualifiers = "ar")
    fun settingsAndSubScreens_renderFullArabicLocalization() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ARABIC)) {
                SettingsScreen(
                    container = app.container,
                    onBack = {},
                    onOpenCategories = {},
                    onOpenBackupRestore = {},
                    onOpenHiddenVault = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("وضع المظهر", substring = true).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الإشعارات العامة", substring = true).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الصندوق المخفي", substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("تفعيل الصندوق المخفي", substring = true).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Theme Mode", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    @Config(qualifiers = "ar")
    fun backupCategoriesAndHiddenScreens_renderArabicLocalization() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ARABIC)) {
                BackupRestoreScreen(container = app.container, onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. النسخ الاحتياطي للرسائل (XML)", substring = true).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToIndex(2)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("تصدير JSON", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ar")
    fun categoriesScreen_rendersArabicLocalization() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ARABIC)) {
                CategoriesManagerScreen(container = app.container, onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("المرسلون المستثنون", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ar")
    fun hiddenBoxScreen_rendersArabicLocalization() {
        val app = ApplicationProvider.getApplicationContext<AmarizeApplication>()

        composeRule.setContent {
            AmarizeTheme(settings = AppSettings(language = AppLanguage.ARABIC)) {
                HiddenBoxScreen(container = app.container, onBack = {}, onConversationClick = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الدردشات المخفية", substring = true).assertIsDisplayed()
    }
}
