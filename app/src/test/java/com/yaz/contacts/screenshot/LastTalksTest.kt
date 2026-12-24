package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.data.contacts.PrivateBook
import com.yaz.contacts.data.settings.Settings
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.contact.PrivateScreen
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The last call and the last message on a person's page, with Dialer's and SMS's people doors a fake provider under
 * their authority, their packages signed with our key, and the setting turned one way then the other, its effect read
 * where the user meets it. Written as SettingsBothWaysTest turns a setting and reads the screens.
 * https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/SettingsBothWaysTest.kt#L84-L163
 * not ported: closeTheLock, list, lastNameFirst, sortOrder, shownAccounts, onlyWithNumbers
 * (in app/src/test/java/com/yaz/contacts/screenshot/SettingsBothWaysTest.kt#SettingsBothWaysTest)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class LastTalksTest : ScreenshotBase() {

    /** A people door as Talks asks it: "last" with the numbers, answered with their times in the same order. */
    class PeopleDoor : ContentProvider() {
        @Volatile var at = emptyMap<String, Long>()
        @Volatile var gate: CountDownLatch? = null
        val asked = AtomicInteger()

        override fun onCreate() = true
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            if (method != "last") return null
            val numbers = extras?.getStringArrayList("numbers") ?: return null
            asked.incrementAndGet()
            gate?.await(10, TimeUnit.SECONDS)
            return Bundle().apply { putLongArray("at", LongArray(numbers.size) { at[numbers[it]] ?: 0L }) }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private val day = 24L * 3600 * 1000
    private val ours = Signature("0102")
    private val first = "+33612345678"
    private val second = "+33140000000"
    private val name = People.longName.name

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        shadowOf(compose.activity.packageManager).getInternalMutablePackageInfo(compose.activity.packageName).signatures = arrayOf(ours)
    }

    private fun store(): SettingsStore = GlobalContext.get().get()

    private fun change(transform: (Settings) -> Settings) {
        store().update(transform)
        compose.waitForIdle()
    }

    private fun shows(text: String): Boolean = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun top(text: String): Float = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    // One of our apps with its people door: installed, signed, its provider under its authority.
    private fun peopleDoor(app: String, signature: Signature = ours): PeopleDoor {
        val packages = shadowOf(compose.activity.packageManager)
        packages.installPackage(PackageInfo().apply {
            packageName = "com.yaz.$app"
            signatures = arrayOf(signature)
        })
        packages.addOrUpdateProvider(ProviderInfo().apply {
            packageName = "com.yaz.$app"
            authority = "com.yaz.$app.people"
            this.name = "com.yaz.$app.PeopleProvider"
        })
        return Robolectric.setupContentProvider(PeopleDoor::class.java, "com.yaz.$app.people")
    }

    // Dialer's page of a number, without which the page has no "Calls with them".
    private fun dialer(): PeopleDoor {
        val door = peopleDoor("dialer")
        val packages = shadowOf(compose.activity.packageManager)
        val component = ComponentName("com.yaz.dialer", "com.yaz.dialer.Number")
        packages.addActivityIfNotPresent(component)
        packages.addIntentFilterForActivity(component, IntentFilter("com.dialer.app.action.SHOW_NUMBER").apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("tel")
        })
        // Called 3 days ago on the first number, 10 on the second: the last is the first's.
        door.at = mapOf(first to FIXED_NOW - 3 * day, second to FIXED_NOW - 10 * day, "+213551234567" to FIXED_NOW - 3 * day)
        return door
    }

    private fun sms(signature: Signature = ours): PeopleDoor {
        val door = peopleDoor("sms", signature)
        door.at = mapOf(second to FIXED_NOW - day, "+213551234567" to FIXED_NOW - day)
        return door
    }

    private fun show(readable: Boolean = true, body: @Composable () -> Unit) {
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            if (readable) ReadableScroll { body() } else body()
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun contact(details: Details = People.longDetails) =
        show { ContactScreen(id = details.id, onBack = {}, onEdit = {}, onDeleted = {}, shown = details) }

    private fun private() = show {
        PrivateScreen(id = "p1", onBack = {}, onPublic = {}, shown = listOf(PrivateBook.Person(id = "p1", details = People.longDetails, at = FIXED_NOW)))
    }

    private fun until(done: () -> Boolean) = compose.waitUntil(5_000) { done() }

    // Time enough for an answer asked off the main thread to reach the page.
    private fun waitAMoment() {
        Thread.sleep(300)
        compose.waitForIdle()
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun started(): Intent? = shadowOf(compose.activity.application).nextStartedActivity

    private fun assertLastOnes() {
        until { shows("Last call 3 days ago") && shows("Last message yesterday") }
        // The words replace "In Dialer" on the calls' row alone: Block keeps its own.
        assertEquals(1, compose.onAllNodesWithText("In Dialer").fetchSemanticsNodes().size)
        assertFalse(shows("In SMS"))
    }

    @Test
    fun aContactsPageSaysTheLastCallAndTheLastMessage() {
        dialer()
        sms()
        contact()
        assertLastOnes()
    }

    @Test
    fun aPrivatePageSaysThemToo() {
        dialer()
        sms()
        private()
        assertLastOnes()
    }

    @Test
    fun theRowsStandBeforeTheDoorsAnswerSoNothingJumps() {
        val gate = CountDownLatch(1)
        dialer().gate = gate
        sms()
        contact()
        assertTrue(shows("Calls with them"))
        assertTrue(shows("Messages with them"))
        assertTrue(shows("In SMS"))
        val before = top("Block")
        gate.countDown()
        assertLastOnes()
        assertEquals(before, top("Block"), 0f)
    }

    @Test
    fun withoutSmsThereIsNoMessagesRow() {
        dialer()
        contact()
        until { shows("Last call 3 days ago") }
        assertFalse(shows("Messages with them"))
    }

    @Test
    fun anotherKeysSmsIsNeverAsked() {
        dialer()
        val other = sms(Signature("0304"))
        contact()
        until { shows("Last call 3 days ago") }
        waitAMoment()
        assertEquals(0, other.asked.get())
        assertFalse(shows("Messages with them"))
    }

    @Test
    fun theDoorsAreAskedAgainAsThePageResumesNeverOnATimer() {
        val calls = dialer()
        val messages = sms()
        contact()
        assertLastOnes()
        compose.mainClock.advanceTimeBy(600_000)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(10))
        waitAMoment()
        assertEquals(1, calls.asked.get())
        assertEquals(1, messages.asked.get())
        messages.at = mapOf(first to FIXED_NOW - 2 * day)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.waitForIdle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        until { shows("Last message 2 days ago") }
        assertEquals(2, calls.asked.get())
    }

    @Test
    fun aTapOnMessagesOpensTheConversation() {
        sms()
        contact(People.arabicDetails)
        press("Messages with them")
        val intent = started()!!
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("smsto", intent.data!!.scheme)
        assertEquals("+213551234567", intent.data!!.schemeSpecificPart)
    }

    @Test
    fun aTapOnMessagesWithTwoNumbersAsksWhichOne() {
        sms()
        contact()
        press("Messages with them")
        assertNull(started())
        compose.onNodeWithText("Messages with $name").assertExists()
        inDialog(Numbers.format(compose.activity, second)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(second, started()!!.data!!.schemeSpecificPart)
    }

    @Test
    fun theSettingOffAsksNeitherDoorAndHidesTheMessagesRow() {
        val calls = dialer()
        val messages = sms()
        change { it.copy(lastTalks = false) }
        contact()
        waitAMoment()
        assertEquals(0, calls.asked.get())
        assertEquals(0, messages.asked.get())
        assertTrue(shows("Calls with them"))
        assertFalse(shows("Messages with them"))
        assertFalse(shows("Last call 3 days ago"))
        change { it.copy(lastTalks = true) }
        assertLastOnes()
        change { it.copy(lastTalks = false) }
        until { !shows("Last call 3 days ago") }
        assertFalse(shows("Messages with them"))
    }

    @Test
    fun theSettingIsATileInContacts() {
        show(readable = false) { SettingsScreen(onBack = {}) }
        // On a phone the sections start folded.
        compose.onNode(hasText("Contacts") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(store().current.lastTalks)
        press("Last call and message")
        assertFalse(store().current.lastTalks)
        press("Last call and message")
        assertTrue(store().current.lastTalks)
    }

    // The two rows said, drawn: the page scrolled down to them.
    private fun lastOnesDrawn(): () -> Unit {
        dialer()
        sms()
        return {
            until { shows("Last call 3 days ago") && shows("Last message yesterday") }
            compose.onNodeWithText("Add to the home screen").performScrollTo()
            compose.waitForIdle()
        }
    }

    @Test
    fun talksPictures() {
        val ready = lastOnesDrawn()
        capture("contact_talks", interact = ready) { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }
        captureEdge("contact_talks", interact = ready) { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }
    }
}
