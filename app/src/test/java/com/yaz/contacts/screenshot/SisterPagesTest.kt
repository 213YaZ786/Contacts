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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.data.contacts.Offers
import com.yaz.contacts.data.contacts.PrivateBook
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.contact.PrivateScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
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
 * A person's page with our other apps there: SMS's chat door and encrypted call, Dialer's page of a number. Packages,
 * signatures, a provider and activities are set up as Robolectric documents for ShadowPackageManager (installPackage with
 * PackageInfo.signatures, addOrUpdateProvider, addIntentFilterForActivity) and setupContentProvider; the pages are the
 * app's own ContactScreen and PrivateScreen over fixed people, driven as PagesBehaviourTest drives a screen.
 * https://robolectric.org/javadoc/latest/org/robolectric/shadows/ShadowPackageManager.html
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SisterPagesTest : ScreenshotBase() {

    /** SMS's ChatDoor as it answers: "links" with a BooleanArray "chat" in the numbers' order. */
    class Door : ContentProvider() {
        @Volatile var chat = emptySet<String>()
        val asked = AtomicInteger()

        override fun onCreate() = true
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            if (method != "links") return null
            val numbers = extras?.getStringArrayList("numbers") ?: return null
            asked.incrementAndGet()
            return Bundle().apply { putBooleanArray("chat", BooleanArray(numbers.size) { numbers[it] in chat }) }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private val ours = Signature("0102")
    private val first = "+33612345678"
    private val second = "+33140000000"
    private val name = People.longName.name
    private val person = listOf(PrivateBook.Person(id = "p1", details = People.longDetails, at = FIXED_NOW))

    private fun packages() = shadowOf(compose.activity.packageManager)

    private fun install(app: String, signature: Signature = ours) = packages().installPackage(PackageInfo().apply {
        packageName = app
        signatures = arrayOf(signature)
    })

    private fun answers(app: String, action: String, scheme: String) {
        val component = ComponentName(app, "$app.Door")
        packages().addActivityIfNotPresent(component)
        packages().addIntentFilterForActivity(component, IntentFilter(action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme(scheme)
        })
    }

    private fun sms(signature: Signature = ours): Door {
        install("com.yaz.sms", signature)
        packages().addOrUpdateProvider(ProviderInfo().apply {
            packageName = "com.yaz.sms"
            authority = "com.yaz.sms.chat"
            this.name = "com.yaz.sms.core.chat.ChatDoor"
        })
        answers("com.yaz.sms", "com.yaz.sms.action.ENCRYPTED_CALL", "smsto")
        answers("com.yaz.sms", "com.yaz.sms.action.SHOW_KEYS", "smsto")
        return Robolectric.setupContentProvider(Door::class.java, "com.yaz.sms.chat")
    }

    private fun dialer() {
        install("com.yaz.dialer")
        answers("com.yaz.dialer", "com.dialer.app.action.SHOW_NUMBER", "tel")
    }

    @Before
    fun thisAppIsSigned() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        packages().getInternalMutablePackageInfo(compose.activity.packageName).signatures = arrayOf(ours)
    }

    // SMS's copy of a checked key, set as its provider would have left it: the Vault that seals it has no Keystore here.
    @Suppress("UNCHECKED_CAST")
    private fun verified(map: Map<String, Boolean>) {
        val offers = GlobalContext.get().get<Offers>()
        val field = Offers::class.java.getDeclaredField("_verified").apply { isAccessible = true }
        (field.get(offers) as MutableStateFlow<Map<String, Boolean>>).value = map
    }

    @After
    fun forgetVerified() = verified(emptyMap())

    private fun setContent(content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
                }
            }
        }
        settle()
    }

    private fun contact(shown: com.yaz.contacts.core.contacts.Details = People.longDetails) =
        setContent { ContactScreen(id = shown.id, onBack = {}, onEdit = {}, onDeleted = {}, shown = shown) }

    private fun private(details: com.yaz.contacts.core.contacts.Details = People.longDetails) =
        setContent { PrivateScreen(id = "p1", onBack = {}, onPublic = {}, shown = listOf(person[0].copy(details = details))) }

    // As PagesBehaviourTest#settle and #until (a dialog's window is measured by the same hook).
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
                ?.findViewById<android.view.ViewGroup>(android.R.id.content)
            ((dialog?.getChildAt(0) as? android.view.ViewGroup)?.getChildAt(0) as? androidx.compose.ui.platform.ViewRootForTest)?.measureAndLayoutForTest()
        }
    }

    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (!done()) {
                Thread.sleep(50)
                settle()
            }
        }
        assertTrue("Still waiting", done())
    }

    // Time enough for an answer asked off the main thread to reach the page.
    private fun waitAMoment() {
        Thread.sleep(300)
        settle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun press(node: SemanticsNodeInteraction) {
        node.performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun press(text: String) = press(compose.onNodeWithText(text))

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun formatted(number: String) = Numbers.format(compose.activity, number)

    private fun started(): Intent? = shadowOf(compose.activity.application).nextStartedActivity

    private fun assertCall(number: String, video: Boolean) {
        val intent = started()!!
        assertEquals("com.yaz.sms.action.ENCRYPTED_CALL", intent.action)
        assertEquals("smsto", intent.data!!.scheme)
        assertEquals(number, intent.data!!.schemeSpecificPart)
        assertEquals("com.yaz.sms", intent.`package`)
        assertEquals(video, intent.getBooleanExtra("video", !video))
    }

    // One number with the chat: both tiles go to it at once, nothing asked.
    private fun oneNumberWithTheChat(page: () -> Unit) {
        sms().chat = setOf(second)
        page()
        until { shows("Video call") }
        press("Video call")
        assertCall(second, video = true)
        press("Encrypted call")
        assertCall(second, video = false)
    }

    @Test
    fun theContactPageCallsTheNumberThatHasTheChat() = oneNumberWithTheChat { contact() }

    @Test
    fun thePrivatePageCallsTheNumberThatHasTheChat() = oneNumberWithTheChat { private() }

    // Two numbers with the chat: which one, nothing started before the answer.
    private fun twoNumbersWithTheChat(page: () -> Unit) {
        sms().chat = setOf(first, second)
        page()
        until { shows("Encrypted call") }
        press("Encrypted call")
        assertNull(started())
        compose.onNodeWithText("Encrypted call $name").assertExists()
        press(inDialog(formatted(second)))
        assertCall(second, video = false)
        press("Video call")
        press(inDialog(formatted(first)))
        assertCall(first, video = true)
    }

    @Test
    fun theContactPageAsksWhichNumberForACall() = twoNumbersWithTheChat { contact() }

    @Test
    fun thePrivatePageAsksWhichNumberForACall() = twoNumbersWithTheChat { private() }

    @Test
    fun noChatNoTilesAndNoSmsNoCrash() {
        contact()
        waitAMoment()
        assertTrue(shows("Call"))
        assertTrue(!shows("Encrypted call") && !shows("Video call"))
        val door = sms()
        private()
        until { door.asked.get() > 0 }
        waitAMoment()
        assertTrue(!shows("Encrypted call") && !shows("Video call"))
    }

    // An SMS signed by another key is never asked (Sisters).
    @Test
    fun anotherKeysSmsIsNeverAsked() {
        val door = sms(Signature("0304"))
        door.chat = setOf(first, second)
        contact()
        waitAMoment()
        assertEquals(0, door.asked.get())
        assertTrue(!shows("Encrypted call"))
    }

    @Test
    fun theDoorIsAskedAgainAsThePageResumesNeverOnATimer() {
        val door = sms()
        contact()
        until { door.asked.get() == 1 }
        compose.mainClock.advanceTimeBy(600_000)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(10))
        waitAMoment()
        assertEquals(1, door.asked.get())
        assertTrue(!shows("Video call"))
        door.chat = setOf(first)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        until { shows("Video call") }
        assertEquals(2, door.asked.get())
        // And gone once SMS no longer says so.
        door.chat = emptySet()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        until { !shows("Video call") }
    }

    private val mark = "Encrypted chat, verified"

    @Test
    fun theVerifiedMarkNeedsTheDoorToSayTheChatIsThere() {
        val door = sms()
        contact()
        verified(mapOf(Offers.key(first) to true, Offers.key(second) to true))
        until { door.asked.get() > 0 }
        waitAMoment()
        assertTrue("SMS's old copy shown with no chat", !shows(mark) && !shows("Encrypted chat"))
    }

    @Test
    fun theVerifiedMarkAsksTheKeysOfTheNumberThatHasTheChat() {
        sms().chat = setOf(second)
        contact()
        verified(mapOf(Offers.key(first) to true, Offers.key(second) to true))
        until { shows(mark) }
        press(mark)
        val intent = started()!!
        assertEquals("com.yaz.sms.action.SHOW_KEYS", intent.action)
        assertEquals(second, intent.data!!.schemeSpecificPart)
    }

    private fun assertNumberPage(number: String) {
        val intent = started()!!
        assertEquals("com.dialer.app.action.SHOW_NUMBER", intent.action)
        assertEquals(number, intent.data!!.schemeSpecificPart)
        assertEquals("com.yaz.dialer", intent.`package`)
    }

    // "Calls with them" and "Block" with two numbers ask which one; both lead to Dialer's page of it.
    private fun twoNumbersForDialer(page: () -> Unit) {
        dialer()
        page()
        listOf("Calls with them" to "Calls with $name", "Block" to "Block $name").forEach { (row, title) ->
            press(row)
            assertNull(started())
            compose.onNodeWithText(title).assertExists()
            press(inDialog(formatted(second)))
            assertNumberPage(second)
            assertTrue(!shows(title))
        }
    }

    @Test
    fun theContactPageAsksWhichNumberForItsCallsAndBlock() = twoNumbersForDialer { contact() }

    @Test
    fun thePrivatePageHasCallsAndBlockAndAsksWhichNumber() = twoNumbersForDialer { private() }

    // With one number, nothing is asked, as before.
    private fun oneNumberForDialer(page: () -> Unit) {
        dialer()
        page()
        listOf("Calls with them", "Block").forEach { row ->
            press(row)
            assertNumberPage("+213551234567")
        }
    }

    @Test
    fun theContactPageWithOneNumberAsksNothing() = oneNumberForDialer { contact(People.arabicDetails) }

    @Test
    fun thePrivatePageWithOneNumberAsksNothing() = oneNumberForDialer { private(People.arabicDetails) }

    // Without Dialer "Block" opens Android's list: createManageBlockedNumbersIntent takes no number, so with two numbers
    // nothing is asked.
    // https://developer.android.com/reference/android/telecom/TelecomManager#createManageBlockedNumbersIntent()
    // Driven as Compose's testing guide says: https://developer.android.com/develop/ui/compose/testing/apis
    @Test
    fun withoutDialerBlockAsksForNoNumber() {
        contact()
        press("Block")
        assertTrue(!shows("Block $name"))
    }

    // Without Dialer the private page says the same words as the contact page.
    @Test
    fun withoutDialerThePrivatePageBlocksThroughAndroid() {
        private()
        assertTrue(!shows("Calls with them"))
        compose.onNodeWithText("Android's blocked numbers").assertExists()
    }

    // The tiles and the mark, drawn: phone and tablet, day and night, 200 % and 360 dp.
    private fun chatShown(): () -> Unit {
        sms().chat = setOf(first)
        return {
            verified(mapOf(Offers.key(first) to true))
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Video call").fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText(mark).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun chatPictures() {
        val ready = chatShown()
        capture("contact_chat", interact = ready) { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }
        captureEdge("contact_chat", interact = ready) { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }
    }
}
