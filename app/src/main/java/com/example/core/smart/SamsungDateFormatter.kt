package com.example.core.smart

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.example.R
import com.example.data.local.db.MessageEntity
import com.example.telephony.SmsBoxType
import java.util.Calendar
import java.util.Date

/**
 * Samsung Messages (One UI 6) date & time formatting and same-minute grouping helpers.
 */
object SamsungDateFormatter {

    private val calAThreadLocal = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }
    private val calBThreadLocal = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    fun isSameDay(millisA: Long, millisB: Long): Boolean {
        val calA = calAThreadLocal.get()!!.apply { timeInMillis = millisA }
        val calB = calBThreadLocal.get()!!.apply { timeInMillis = millisB }
        return calA.get(Calendar.ERA) == calB.get(Calendar.ERA) &&
            calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }

    private fun isYesterday(millis: Long, nowMillis: Long): Boolean {
        val yesterday = calAThreadLocal.get()!!.apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val target = calBThreadLocal.get()!!.apply { timeInMillis = millis }
        return yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    }

    private fun isSameYear(millis: Long, nowMillis: Long): Boolean {
        val calNow = calAThreadLocal.get()!!.apply { timeInMillis = nowMillis }
        val calTarget = calBThreadLocal.get()!!.apply { timeInMillis = millis }
        return calNow.get(Calendar.YEAR) == calTarget.get(Calendar.YEAR)
    }

    /**
     * Conversation list timestamp:
     * - Today -> time only (e.g., 10:30 AM)
     * - Yesterday -> Yesterday / أمس
     * - Same year -> Month + Day (e.g., Dec 8 / 8 ديسمبر)
     * - Prior years -> Full date with year
     */
    fun formatConversationListTimestamp(
        context: Context,
        millis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeFormat: java.text.DateFormat? = null
    ): String {
        if (millis <= 0L) return ""
        return when {
            isSameDay(millis, nowMillis) -> (timeFormat ?: DateFormat.getTimeFormat(context)).format(Date(millis))
            isYesterday(millis, nowMillis) -> context.getString(R.string.date_yesterday)
            isSameYear(millis, nowMillis) -> DateUtils.formatDateTime(
                context,
                millis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
            )
            else -> DateUtils.formatDateTime(
                context,
                millis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE or DateUtils.FORMAT_SHOW_YEAR
            )
        }
    }

    /**
     * Chat thread centered date separator:
     * - Today / اليوم
     * - Yesterday / أمس
     * - Same year: Weekday, Month Day (e.g., Tue, Dec 8)
     * - Prior year: Weekday, Month Day, Year
     */
    fun formatDayHeader(
        context: Context,
        millis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        return when {
            isSameDay(millis, nowMillis) -> context.getString(R.string.date_today)
            isYesterday(millis, nowMillis) -> context.getString(R.string.date_yesterday)
            isSameYear(millis, nowMillis) -> DateUtils.formatDateTime(
                context,
                millis,
                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR
            )
            else -> DateUtils.formatDateTime(
                context,
                millis,
                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
            )
        }
    }

    fun formatMessageTime(
        context: Context,
        millis: Long,
        timeFormat: java.text.DateFormat? = null
    ): String {
        return (timeFormat ?: DateFormat.getTimeFormat(context)).format(Date(millis))
    }

    /**
     * Samsung Messages groups consecutive messages from the same side within the same minute
     * and shows the timestamp only on the last message of that group.
     */
    fun isSameMinuteGroup(a: MessageEntity, b: MessageEntity): Boolean {
        val sameSide = (a.type == SmsBoxType.INBOX) == (b.type == SmsBoxType.INBOX)
        if (!sameSide) return false
        return isSameDay(a.dateMillis, b.dateMillis) &&
            (a.dateMillis / 60_000L) == (b.dateMillis / 60_000L)
    }
}
