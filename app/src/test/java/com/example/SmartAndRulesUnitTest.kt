package com.example

import com.example.core.smart.SamsungDateFormatter
import com.example.core.smart.SmartMessageAnalyzer
import com.example.data.local.db.CategoryEntity
import com.example.data.local.db.CategoryRuleEntity
import com.example.data.local.db.ExcludedSenderEntity
import com.example.data.local.db.MessageEntity
import com.example.data.local.db.RuleMatchType
import com.example.telephony.CategoryRuleEngine
import com.example.telephony.DeliveryStatus
import com.example.telephony.SmsBoxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SmartAndRulesUnitTest {

    @Test
    fun `extracts English and Arabic OTP codes accurately`() {
        val en = SmartMessageAnalyzer.analyze("Your verification code is 482910. Do not share it.")
        assertEquals("482910", en.otpCode)

        val ar = SmartMessageAnalyzer.analyze("رمز التحقق الخاص بك هو 915422 لتأكيد العملية")
        assertEquals("915422", ar.otpCode)
    }

    @Test
    fun `detects suspicious phishing links and amounts`() {
        val insights = SmartMessageAnalyzer.analyze(
            "Verify your bank account now at http://bit.ly/fake-bank for 1500 SAR refund on 12/08/2026"
        )
        assertTrue(insights.hasSuspiciousLink)
        assertTrue(insights.isPossibleSpam)
        assertTrue(insights.extractedAmounts.any { it.contains("1500") })
        assertTrue(insights.extractedDates.contains("12/08/2026"))
    }

    @Test
    fun `category rule engine respects excluded senders`() {
        val cat = CategoryEntity(id = 2L, name = "Banks", colorArgb = 0xFF009E73)
        val rules = listOf(
            CategoryRuleEntity(id = 1L, categoryId = 2L, matchType = RuleMatchType.SENDER_ID.name, pattern = "ALRAJHI")
        )
        val excluded = listOf(
            ExcludedSenderEntity(normalizedAddress = "ALRAJHI", displayAddress = "ALRAJHI")
        )

        val matchedExcluded = CategoryRuleEngine.matchCategoryForMessage(
            address = "ALRAJHI",
            body = "Balance update",
            rules = rules,
            excludedSenders = excluded,
            categoriesById = mapOf(2L to cat)
        )
        assertNull(matchedExcluded)

        val matchedAllowed = CategoryRuleEngine.matchCategoryForMessage(
            address = "ALRAJHI",
            body = "Balance update",
            rules = rules,
            excludedSenders = emptyList(),
            categoriesById = mapOf(2L to cat)
        )
        assertNotNull(matchedAllowed)
        assertEquals(2L, matchedAllowed?.id)
        assertFalse(SmartMessageAnalyzer.matchesAddress("+966501234567", "0509999999"))
        assertTrue(SmartMessageAnalyzer.matchesAddress("+966501234567", "0501234567"))
    }

    @Test
    fun `samsung date formatter groups same day and same minute on same side`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 8, 10, 15, 5)
            set(Calendar.MILLISECOND, 0)
        }
        val t1 = cal.timeInMillis
        val t2SameMin = t1 + 30_000L
        val t3NextMin = t1 + 65_000L
        val t4NextDay = t1 + 24 * 60 * 60 * 1000L

        assertTrue(SamsungDateFormatter.isSameDay(t1, t2SameMin))
        assertFalse(SamsungDateFormatter.isSameDay(t1, t4NextDay))

        val m1 = MessageEntity(
            providerId = 1, conversationId = 1, address = "+1", normalizedAddress = "+1",
            body = "Hi", dateMillis = t1, type = SmsBoxType.INBOX, status = DeliveryStatus.NONE
        )
        val m2 = MessageEntity(
            providerId = 2, conversationId = 1, address = "+1", normalizedAddress = "+1",
            body = "There", dateMillis = t2SameMin, type = SmsBoxType.INBOX, status = DeliveryStatus.NONE
        )
        val m3Sent = MessageEntity(
            providerId = 3, conversationId = 1, address = "+1", normalizedAddress = "+1",
            body = "Yo", dateMillis = t2SameMin, type = SmsBoxType.SENT, status = DeliveryStatus.NONE
        )
        val m4Later = MessageEntity(
            providerId = 4, conversationId = 1, address = "+1", normalizedAddress = "+1",
            body = "Next", dateMillis = t3NextMin, type = SmsBoxType.INBOX, status = DeliveryStatus.NONE
        )

        assertTrue(SamsungDateFormatter.isSameMinuteGroup(m1, m2))
        assertFalse(SamsungDateFormatter.isSameMinuteGroup(m1, m3Sent))
        assertFalse(SamsungDateFormatter.isSameMinuteGroup(m1, m4Later))
    }

    @Test
    fun `matchesContactQuery handles Arabic normalization, formatted phone numbers, and leading zero`() {
        assertTrue(SmartMessageAnalyzer.matchesContactQuery("أحمد محمد", "+966 55 123 4567", "احمد"))
        assertTrue(SmartMessageAnalyzer.matchesContactQuery("سارة", "050-987-6543", "ساره"))
        assertTrue(SmartMessageAnalyzer.matchesContactQuery("Khalid", "+966 55 123 4567", "0551234"))
        assertTrue(SmartMessageAnalyzer.matchesContactQuery("Khalid", "+966 55 123 4567", "٠٥٥١٢٣"))
        assertFalse(SmartMessageAnalyzer.matchesContactQuery("Khalid", "+966 55 123 4567", "0599999"))
    }
}

