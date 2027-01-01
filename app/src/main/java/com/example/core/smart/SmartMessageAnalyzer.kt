package com.example.core.smart

import java.util.Locale

data class MessageSmartInsights(
    val otpCode: String? = null,
    val links: List<LinkInsight> = emptyList(),
    val hasSuspiciousLink: Boolean = false,
    val isPossibleSpam: Boolean = false,
    val spamReasons: List<String> = emptyList(),
    val extractedNumbers: List<String> = emptyList(),
    val extractedAmounts: List<String> = emptyList(),
    val extractedDates: List<String> = emptyList()
)

data class LinkInsight(
    val url: String,
    val isSuspicious: Boolean,
    val reason: String? = null
)

/**
 * Pure, deterministic message intelligence engine ready for future smart extensions:
 * - OTP detection (Arabic & English contexts)
 * - URL & suspicious link detection
 * - Heuristic spam & phishing detection
 * - Phone numbers, monetary amounts, and date extraction
 */
object SmartMessageAnalyzer {

    private val OTP_CONTEXT_REGEX = Regex(
        """(?i)(?:otp|code|pin|verification|verify|passcode|auth|رمز|التحقق|كود|تأكيد|المرور)[^\d]{0,24}(\d{4,8})|(\d{4,8})[^\d]{0,20}(?:otp|code|verification|رمز|التحقق|كود)"""
    )
    private val STANDALONE_OTP_REGEX = Regex("""\b(\d{4,6})\b""")

    private val URL_REGEX = Regex(
        """(?i)\b((?:https?://|www\.)[^\s<>"{}|\\^`\[\]]+)"""
    )

    private val AMOUNT_REGEX = Regex(
        """(?i)(?:[\$€£¥]|SAR|AED|USD|EUR|YER|EGP|KWD|QAR|OMR|BHD|JOD|ر\.س|ريال|دولار|درهم|جنيه)\s?\d[\d,]*(?:\.\d{1,2})?|\d[\d,]*(?:\.\d{1,2})?\s?(?:SAR|AED|USD|EUR|YER|EGP|KWD|QAR|ريال|دولار|درهم|جنيه|[\$€£])"""
    )

    private val DATE_REGEX = Regex(
        """\b(?:\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b"""
    )

    private val PHONE_IN_TEXT_REGEX = Regex(
        """(?<!\d)(?:\+?\d[\d\s\-()]{6,15}\d)(?!\d)"""
    )

    private val SHORTENER_DOMAINS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "buff.ly", "rebrand.ly", "cutt.ly"
    )

    private val SUSPICIOUS_TLDS = setOf(
        ".xyz", ".top", ".tk", ".ml", ".ga", ".cf", ".gq", ".click", ".loan", ".work", ".zip", ".ru"
    )

    private val SPAM_KEYWORDS = listOf(
        "congratulations", "you won", "claim prize", "urgent action", "suspended account",
        "verify your bank", "free gift", "bitcoin", "crypto bonus", "lottery",
        "مبروك ربحت", "جائزة نقدية", "تم إيقاف حسابك", "تحديث بيانات البنك", "اضغط هنا فوراً", "اربح الآن"
    )

    fun analyze(body: String): MessageSmartInsights {
        if (body.isBlank()) return MessageSmartInsights()

        val otp = extractOtp(body)
        val links = extractLinks(body)
        val hasSuspicious = links.any { it.isSuspicious }
        val spamReasons = detectSpamReasons(body, hasSuspicious)
        val amounts = AMOUNT_REGEX.findAll(body).map { it.value.trim() }.distinct().toList()
        val dates = DATE_REGEX.findAll(body).map { it.value.trim() }.distinct().toList()
        val numbers = PHONE_IN_TEXT_REGEX.findAll(body)
            .map { it.value.trim() }
            .filter { candidate ->
                val digits = candidate.count(Char::isDigit)
                digits >= 7 && candidate != otp && !dates.contains(candidate)
            }
            .distinct()
            .toList()

        return MessageSmartInsights(
            otpCode = otp,
            links = links,
            hasSuspiciousLink = hasSuspicious,
            isPossibleSpam = spamReasons.isNotEmpty(),
            spamReasons = spamReasons,
            extractedNumbers = numbers,
            extractedAmounts = amounts,
            extractedDates = dates
        )
    }

    /**
     * Lightweight extractor for UI message bubbles (OTP/links/spam are already persisted in Room).
     * Exits immediately with zero regex work when the message contains no digits.
     */
    fun extractAmountsAndDates(body: String): Pair<List<String>, List<String>> {
        if (body.isBlank() || body.none(Char::isDigit)) {
            return emptyList<String>() to emptyList()
        }
        val amounts = AMOUNT_REGEX.findAll(body).map { it.value.trim() }.distinct().toList()
        val dates = DATE_REGEX.findAll(body).map { it.value.trim() }.distinct().toList()
        return amounts to dates
    }

    fun extractOtp(body: String): String? {
        val contextMatch = OTP_CONTEXT_REGEX.find(body)
        if (contextMatch != null) {
            return contextMatch.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
        }
        val lower = body.lowercase(Locale.ROOT)
        val hints = listOf("code", "otp", "pin", "رمز", "كود", "تحقق", "تفعيل")
        if (hints.any { lower.contains(it) }) {
            return STANDALONE_OTP_REGEX.find(body)?.groupValues?.getOrNull(1)
        }
        return null
    }

    fun extractLinks(body: String): List<LinkInsight> {
        return URL_REGEX.findAll(body).map { match ->
            val url = match.value.trimEnd('.', ',', ';', ')', ']')
            val lower = url.lowercase(Locale.ROOT)
            val reason = when {
                lower.contains("xn--") -> "Punycode internationalized domain"
                Regex("""^https?://\d{1,3}(?:\.\d{1,3}){3}""").containsMatchIn(lower) -> "Direct IP address URL"
                lower.startsWith("http://") -> "Unencrypted HTTP link"
                SHORTENER_DOMAINS.any { lower.contains("://$it/") || lower.startsWith("$it/") } -> "Shortened URL hides destination"
                SUSPICIOUS_TLDS.any { lower.contains("$it/") || lower.endsWith(it) } -> "High-risk domain extension"
                lower.contains("@") -> "Credential-style @ redirect in URL"
                else -> null
            }
            LinkInsight(url = url, isSuspicious = reason != null, reason = reason)
        }.distinctBy { it.url }.toList()
    }

    private fun detectSpamReasons(body: String, hasSuspiciousLink: Boolean): List<String> {
        val lower = body.lowercase(Locale.ROOT)
        val reasons = mutableListOf<String>()
        if (SPAM_KEYWORDS.any { lower.contains(it) }) {
            reasons.add("Phishing or promotional bait keyword")
        }
        if (hasSuspiciousLink && (lower.contains("bank") || lower.contains("verify") || lower.contains("بنك") || lower.contains("حساب"))) {
            reasons.add("Credential request with suspicious link")
        }
        return reasons
    }

    fun normalizeAddress(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.any { it.isLetter() }) {
            // Alphanumeric Sender ID: preserve case-insensitive key
            return trimmed.uppercase(Locale.ROOT)
        }
        val plus = if (trimmed.startsWith("+")) "+" else ""
        val digits = trimmed.filter { it.isDigit() }
        return if (digits.isEmpty()) trimmed else "$plus$digits"
    }

    fun matchesAddress(a: String, b: String): Boolean {
        val normA = normalizeAddress(a)
        val normB = normalizeAddress(b)
        if (normA == normB) return true
        val digitsA = normA.filter { it.isDigit() }
        val digitsB = normB.filter { it.isDigit() }
        if (digitsA.length >= 7 && digitsB.length >= 7) {
            return digitsA.takeLast(9) == digitsB.takeLast(9)
        }
        return false
    }

    fun normalizeForSearch(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                in '\u064B'..'\u065F', '\u0670', '\u0640' -> Unit
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString().trim()
    }

    fun matchesContactQuery(name: String, number: String, query: String): Boolean {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return true
        val normQuery = normalizeForSearch(trimmedQuery)
        if (normQuery.isNotEmpty() && normalizeForSearch(name).contains(normQuery)) {
            return true
        }
        if (number.contains(trimmedQuery, ignoreCase = true)) {
            return true
        }
        val queryDigits = normQuery.filter { it.isDigit() }
        if (queryDigits.isNotEmpty()) {
            val numberDigits = normalizeForSearch(number).filter { it.isDigit() }
            if (numberDigits.contains(queryDigits)) return true
            if (queryDigits.startsWith("00") && queryDigits.length >= 4 &&
                numberDigits.contains(queryDigits.drop(2))
            ) {
                return true
            }
            if (queryDigits.startsWith("0") && queryDigits.length >= 3 &&
                numberDigits.contains(queryDigits.drop(1))
            ) {
                return true
            }
        }
        return false
    }
}

