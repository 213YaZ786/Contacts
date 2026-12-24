package com.yaz.contacts.core.handoff

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import com.yaz.contacts.core.dial.Sisters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * When the user last talked with people, and whom they talk with often
 * without having saved them: asked of Dialer (calls) and SMS (messages)
 * through their doors for apps signed with the same key. Read only, never
 * kept: Contacts holds no call log and no messages.
 */
object Talks {

    /** Asked only where the provider is that app's own (Sisters). */
    const val DIALER = "com.yaz.dialer.people"
    const val SMS = "com.yaz.sms.people"

    /**
     * The last call or message with each of [numbers], 0 when none; at most
     * 500 asked at once. Null when neither Dialer nor SMS answered, so no
     * one is shown as forgotten for want of an answer. [sides] asks one of
     * them alone: Dialer for the calls, SMS for the messages.
     */
    suspend fun last(context: Context, numbers: List<String>, sides: List<String> = listOf(DIALER, SMS)): LongArray? = withContext(Dispatchers.IO) {
        val asked = numbers.take(500)
        val out = LongArray(asked.size)
        if (asked.isEmpty()) return@withContext out
        val extras = Bundle().apply { putStringArrayList("numbers", ArrayList(asked)) }
        var answered = false
        for (side in sides) {
            val at = call(context, side, "last", extras)?.getLongArray("at") ?: continue
            answered = true
            for (i in out.indices) if (i < at.size && at[i] in (out[i] + 1)..System.currentTimeMillis()) out[i] = at[i]
        }
        if (answered) out else null
    }

    /**
     * When a call or a message was, relative to now, as the model says a call's date in its log ("3 days ago",
     * "yesterday", the day itself past a week). Said mid-sentence here, so the relative words of the week lose their
     * capital; a date keeps it.
     * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-24.0/java/com/android/dialer/app/calllog/PhoneCallDetailsHelper.java#getCallDate
     * not ported: the Calls.VOICEMAIL_TYPE branch and its getGranularDateTime (platform: the doors give times alone)
     */
    fun getCallDate(date: Long): String {
        val relative = DateUtils.getRelativeTimeSpanString(
            date,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
        return if (System.currentTimeMillis() - date < DateUtils.WEEK_IN_MILLIS) relative.replaceFirstChar { it.lowercase() } else relative
    }

    /** Numbers not saved that the user called or wrote often lately, most first. */
    suspend fun frequent(context: Context, days: Int = 90): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>()
        val extras = Bundle().apply { putInt("days", days.coerceIn(1, 90)) }
        for (side in listOf(DIALER, SMS)) {
            val result = call(context, side, "frequent", extras) ?: continue
            val numbers = result.getStringArrayList("numbers").orEmpty()
            val n = result.getIntArray("counts") ?: continue
            numbers.forEachIndexed { i, number ->
                val key = number.filter { it.isDigit() || it == '+' }.take(20)
                if (key.count(Char::isDigit) >= 6 && i < n.size) counts[key] = (counts[key] ?: 0) + n[i].coerceIn(0, 10_000)
            }
        }
        counts.entries.sortedByDescending { it.value }.take(20).map { it.key to it.value }
    }

    private fun call(context: Context, base: String, method: String, extras: Bundle): Bundle? {
        for (authority in Sisters.usable(context, base)) {
            val result = runCatching { context.contentResolver.call(Uri.parse("content://$authority"), method, null, extras) }.getOrNull()
            if (result != null) return result
        }
        return null
    }
}
