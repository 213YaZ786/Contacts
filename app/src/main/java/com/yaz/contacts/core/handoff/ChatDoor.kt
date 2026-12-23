package com.yaz.contacts.core.handoff

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.yaz.contacts.core.dial.Sisters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The door of SMS's encrypted chat, for apps signed with the same key: which numbers have the chat. Nothing is kept here,
 * the answer goes to the page that asked.
 */
object ChatDoor {

    private const val LOG_TAG = "ChatDoor"

    /** Asked only where the provider is SMS's own (Sisters): in a debug build, com.yaz.sms.debug.chat too. */
    private const val AUTHORITY = "com.yaz.sms.chat"

    private const val METHOD_LINKS = "links"
    private const val RES_NUMBERS_WITH_CHAT = "chat"

    /**
     * Whether each of [phoneNumbers] has the chat, in their order (400 asked at most, as SMS answers), asked off the main
     * thread; null when no SMS of ours answers (none installed, or the phone locked).
     * BlockedNumberContract's isBlocked: a question about a phone number put to a provider by call, its res read by key,
     * and a warning and no answer rather than a crash when the provider is not ready; here a list of numbers. As
     * ContactsContract's getDefaultAccountForNewContacts, the response is checked before it is believed: one that does not
     * match what was asked is dropped. No number is logged.
     * https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/master/core/java/android/provider/BlockedNumberContract.java#isBlocked
     * https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/master/core/java/android/provider/ContactsContract.java#L3297-L3320
     */
    suspend fun links(context: Context, phoneNumbers: List<String>): BooleanArray? = withContext(Dispatchers.IO) {
        val asked = phoneNumbers.take(400)
        val extras = Bundle().apply { putStringArrayList("numbers", ArrayList(asked)) }
        Sisters.usable(context, AUTHORITY).firstNotNullOfOrNull { authority ->
            try {
                val res = context.contentResolver.call(Uri.parse("content://$authority"), METHOD_LINKS, null, extras)
                res?.getBooleanArray(RES_NUMBERS_WITH_CHAT)?.takeIf { it.size == asked.size }
            } catch (ex: RuntimeException) {
                // The model's two, an NPE or an IAE from the content resolver, with SecurityException without the
                // permission and IllegalStateException from the other app: we don't want to crash the page.
                if (ex !is NullPointerException && ex !is IllegalArgumentException && ex !is SecurityException && ex !is IllegalStateException) throw ex
                Log.w(LOG_TAG, "links: provider not ready.")
                null
            }
        }
    }
}
