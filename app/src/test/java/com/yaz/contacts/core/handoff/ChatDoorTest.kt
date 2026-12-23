package com.yaz.contacts.core.handoff

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ChatDoor, the real class, against a stand-in of SMS's door: what is asked and what is believed, and, as the model's
 * isBlocked answers "no" when the provider is not ready, no answer rather than a crash.
 * https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/master/core/java/android/provider/BlockedNumberContract.java#isBlocked
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ChatDoorTest {

    class Door : ContentProvider() {
        var answered: (Int) -> Int = { it }
        var fails: RuntimeException? = null
        var asked = 0

        override fun onCreate() = true
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            fails?.let { throw it }
            asked = extras?.getStringArrayList("numbers")?.size ?: 0
            return Bundle().apply { putBooleanArray("chat", BooleanArray(answered(asked)) { it == 1 }) }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val ours = Signature("0102")
    private lateinit var door: Door

    @Before
    fun smsIsThere() {
        val packages = shadowOf(context.packageManager)
        packages.getInternalMutablePackageInfo(context.packageName).signatures = arrayOf(ours)
        packages.installPackage(PackageInfo().apply {
            packageName = "com.yaz.sms"
            signatures = arrayOf(ours)
        })
        packages.addOrUpdateProvider(ProviderInfo().apply {
            packageName = "com.yaz.sms"
            authority = "com.yaz.sms.chat"
            name = "com.yaz.sms.core.chat.ChatDoor"
        })
        door = Robolectric.setupContentProvider(Door::class.java, "com.yaz.sms.chat")
    }

    private fun links(count: Int) = runBlocking { ChatDoor.links(context, List(count) { "+3361234$it" }) }

    @Test
    fun theNumbersAreAnsweredInTheirOrder() {
        assertArrayEquals(booleanArrayOf(false, true, false), links(3))
    }

    @Test
    fun atMostFourHundredNumbersAreAsked() {
        assertEquals(400, links(1000)!!.size)
        assertEquals(400, door.asked)
    }

    @Test
    fun anAnswerThatDoesNotMatchWhatWasAskedIsDropped() {
        door.answered = { it + 1 }
        assertNull(links(3))
    }

    @Test
    fun aDoorThatRefusesOrFailsIsNoAnswer() {
        door.fails = SecurityException("Not allowed")
        assertNull(links(3))
        door.fails = IllegalArgumentException("Not ready")
        assertNull(links(3))
    }
}
