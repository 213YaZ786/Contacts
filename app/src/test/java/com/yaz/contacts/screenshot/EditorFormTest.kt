package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.SyncAdapterType
import android.database.Cursor
import android.database.MatrixCursor
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.SipAddress
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.yaz.contacts.navigation.ContactsApp
import com.yaz.contacts.navigation.LocalCardScreen
import com.yaz.contacts.navigation.Routes
import com.yaz.contacts.ui.component.LoadingMark
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Address
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Group
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.core.contacts.Organization
import com.yaz.contacts.core.handoff.Drafts
import com.yaz.contacts.core.handoff.HandOff
import com.yaz.contacts.core.handoff.HandOffs
import com.yaz.contacts.core.security.AppLock
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.main.Locked
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

/**
 * The editor as the user meets it, on the real screen: the keyboard, what is typed kept, what is saved.
 * The saved state is restored by Compose's StateRestorationTester
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test-junit4/src/androidMain/kotlin/androidx/compose/ui/test/junit4/StateRestorationTester.android.kt
 * and the keyboard's insets are dispatched to Compose's view as androidx's own inset tests do
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorFormTest : ScreenshotBase() {

    /** As EditorAnswerTest's stand-in: takes every write, answers every read with one row of sevens. */
    open class Writes : ContentProvider() {
        var inserts = 0
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            val columns = projection ?: arrayOf("_id")
            return MatrixCursor(columns).apply { addRow(columns.map { "7" }.toTypedArray()) }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            inserts++
            return ContentUris.withAppendedId(uri, 7)
        }
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 1
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 1
    }

    /** A store that refuses every write. */
    class Refuses : Writes() {
        override fun insert(uri: Uri, values: ContentValues?): Uri = throw IllegalStateException("refused")
    }

    /** One contact of two accounts, its name given by the second one's raw contact. */
    class TwoAccounts : Writes() {
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            val columns = projection ?: arrayOf("_id")
            val rows = MatrixCursor(columns)
            when (uri.pathSegments.firstOrNull()) {
                "contacts" -> rows.addRow(arrayOf<Any?>("lookup", "Ada", null, null, 0, null, 0, 2L))
                "raw_contacts" -> listOf(1L to "a@example.org", 2L to "b@example.org").forEach { (id, name) ->
                    val row = mapOf<String, Any>("_id" to id, "account_type" to "com.google", "account_name" to name)
                    rows.addRow(columns.map { row[it] }.toTypedArray())
                }
            }
            return rows
        }
    }

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // AppLock is held in memory for the process: what a test opened is closed again.
    @After
    fun closeLock() {
        appLockOpen().value = false
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        AppTheme(darkTheme = false, dynamicColor = false) {
            val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
            CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }

    private var drawn = 0

    private fun editor(contactId: Long? = null, prefill: Details? = null, shown: Details? = null, onClose: () -> Unit = {}, onSaved: (ContactWriter.Saved) -> Unit = {}) {
        compose.mainClock.autoAdvance = false
        val picture = drawn++
        compose.activity.setContent {
            Frame { key(picture) { EditorScreen(contactId = contactId, prefill = prefill, onClose = onClose, onSaved = onSaved, shown = shown) } }
        }
        settle()
    }

    // The clock moved by hand (a field's cursor never rests), as EditorAnswerTest's.
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // What works on Dispatchers.IO is waited for, two seconds at most.
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (!done()) {
                Thread.sleep(50)
                settle()
            }
        }
        assertTrue("Still waiting", done())
    }

    private fun field(label: String) = hasSetTextAction() and hasText(label)

    // Scrolling runs on the clock's frames, which the other steps move by hand, as
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test-junit4/src/androidMain/kotlin/androidx/compose/ui/test/junit4/StateRestorationTester.android.kt#StateRestorationTester
    private fun scrolled(node: SemanticsMatcher): SemanticsNodeInteraction {
        compose.mainClock.autoAdvance = true
        val found = compose.onNode(node).performScrollTo()
        compose.mainClock.autoAdvance = false
        return found
    }

    private fun type(label: String, text: String) {
        scrolled(field(label)).performTextInput(text)
        settle()
    }

    // Pressed and focused through their own semantics actions: a row scrolled to an edge lies under the floating
    // title or buttons. A field's focus is asked as Compose's focusable offers it
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/Focusable.kt#requestFocus
    private fun tap(text: String) {
        scrolled(hasText(text)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun focus(label: String) {
        scrolled(field(label)).performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun composeView() = (compose.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)

    private fun keyboard(height: Int) {
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                composeView(),
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            )
        }
        settle()
    }

    // The keyboard up: the focused field sits whole above the keyboard and Save and Cancel.
    @Test
    fun theKeyboardLeavesTheNoteAboveSaveAndCancel() {
        editor()
        focus("Notes")
        keyboard(1000)
        val note = compose.onNode(field("Notes")).fetchSemanticsNode()
        val save = compose.onNodeWithText("Save").fetchSemanticsNode()
        val screen = composeView().height
        assertTrue("Save under the keyboard", save.boundsInRoot.bottom <= screen - 1000)
        val bottom = note.positionInRoot.y + note.size.height
        assertTrue("Note ends at $bottom, Save starts at ${save.boundsInRoot.top}", bottom <= save.boundsInRoot.top)
        assertTrue("Note above the window", note.positionInRoot.y >= 0f)
    }

    private fun chooseReadyPicture() {
        compose.onNode(hasContentDescription("Choose a picture")).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNode(SemanticsMatcher("the butterflies") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "butterflies" }).performClick()
        settle()
    }

    private fun photoShown() = compose.onAllNodesWithContentDescription("Photo").fetchSemanticsNodes().isNotEmpty()

    // A rotation, or Android ending the process: the typed fields, More and the chosen photo come back.
    @Test
    fun theTypedFormSurvivesRecreation() {
        val tester = StateRestorationTester(compose)
        compose.mainClock.autoAdvance = false
        tester.setContent { Frame { EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {}) } }
        settle()
        type("First name", "Ada")
        tap("More fields")
        type("Nickname", "Countess")
        chooseReadyPicture()
        assertTrue(photoShown())
        compose.mainClock.autoAdvance = true
        tester.emulateSavedInstanceStateRestore()
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNode(field("First name")).assertTextContains("Ada")
        compose.onNode(field("Nickname")).assertTextContains("Countess")
        assertTrue("More folded again", !shows("More fields"))
        until { photoShown() }
    }

    // Drawn under Compose's StateRestorationTester, then saved and restored
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test-junit4/src/androidMain/kotlin/androidx/compose/ui/test/junit4/StateRestorationTester.android.kt#emulateSavedInstanceStateRestore
    private fun restored(contactId: Long?, shown: Details?, before: () -> Unit) {
        val tester = StateRestorationTester(compose)
        compose.mainClock.autoAdvance = false
        tester.setContent { Frame { EditorScreen(contactId = contactId, prefill = null, onClose = {}, onSaved = {}, shown = shown) } }
        settle()
        before()
        compose.mainClock.autoAdvance = true
        tester.emulateSavedInstanceStateRestore()
        compose.mainClock.autoAdvance = false
        settle()
    }

    // Where a new contact goes, once chosen, is kept.
    @Test
    fun theChosenAccountSurvivesRecreation() {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        Robolectric.setupContentProvider(TwoAccounts::class.java, ContactsContract.AUTHORITY)
        restored(contactId = null, shown = null) {
            tap("Saved in Google, a@example.org")
            tap("Google, b@example.org")
        }
        assertTrue("The chosen account was lost", shows("Saved in Google, b@example.org"))
    }

    // A photo taken away stays away.
    @Test
    fun theRemovedPhotoSurvivesRecreation() {
        restored(contactId = 1, shown = Details(id = 1, mainRaw = 1, name = Name(given = "Ada"), photo = "content://com.android.contacts/display_photo/1")) {
            tap("Remove photo")
        }
        assertTrue("The photo came back", !shows("Remove photo"))
    }

    @Suppress("UNCHECKED_CAST")
    private fun appLockOpen(): MutableStateFlow<Boolean> =
        AppLock::class.java.getDeclaredField("_open").apply { isAccessible = true }.get(null) as MutableStateFlow<Boolean>

    // The app lock closes over the editor and opens again: what was typed is still there.
    @Test
    fun theTypedFormSurvivesTheAppLock() {
        Shadow.extract<ShadowBiometricManager>(compose.activity.getSystemService(BiometricManager::class.java))
            .setAuthenticatorType(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        GlobalContext.get().get<SettingsStore>().update { it.copy(lock = true, lockAfterSeconds = 60) }
        appLockOpen().value = true
        AppLock.leave()
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            Frame { with(compose.activity) { Locked { EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {}) } } }
        }
        settle()
        type("First name", "Ada")
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        assertTrue("Not locked", shows("Contacts is locked"))
        appLockOpen().value = true
        settle()
        compose.onNode(field("First name")).assertTextContains("Ada")
    }

    // A contact holding any one thing is saved.
    @Test
    fun aContactHoldingAnyOneThingIsSaved() {
        Robolectric.setupContentProvider(Writes::class.java, ContactsContract.AUTHORITY)
        val lone = mapOf(
            "note" to Details(note = Labelled(kind = 0, value = "met at the fair")),
            "date" to Details(events = listOf(Labelled(kind = Event.TYPE_BIRTHDAY, value = "--04-01"))),
            "website" to Details(websites = listOf(Labelled(kind = Website.TYPE_HOMEPAGE, value = "example.org"))),
            "job title" to Details(organization = Organization(title = "Baker")),
            "department" to Details(organization = Organization(department = "Ovens")),
            "relation" to Details(relations = listOf(Labelled(kind = Relation.TYPE_SPOUSE, value = "Sam"))),
            "SIP" to Details(sips = listOf(Labelled(kind = SipAddress.TYPE_HOME, value = "a@sip.example.org"))),
            "phonetic name" to Details(name = Name(phoneticGiven = "Ay da")),
            "messenger" to Details(messengers = listOf(Labelled(kind = Im.TYPE_OTHER, value = "ada")))
        )
        lone.forEach { (kind, one) ->
            var saved: ContactWriter.Saved? = null
            editor(prefill = one, onSaved = { saved = it })
            compose.onNodeWithText("Save").performClick()
            settle()
            repeat(40) {
                if (saved == null) {
                    Thread.sleep(50)
                    settle()
                }
            }
            assertTrue("A contact with a $kind alone was not saved", saved != null)
        }
    }

    // A label alone, ticked in the editor, is a contact too: AOSP's trimEmpty counts its membership row.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#L413-L450
    @Test
    fun aContactHoldingALabelAloneIsSaved() {
        Robolectric.setupContentProvider(Writes::class.java, ContactsContract.AUTHORITY)
        var saved: ContactWriter.Saved? = null
        editor(onSaved = { saved = it })
        groups(Group(3, "Chess", "", 0))
        tap("Chess")
        compose.onNodeWithText("Save").performClick()
        settle()
        until { saved != null }
    }

    // The store's labels, given as if Android had them, through Robolectric's ReflectionHelpers
    // https://raw.githubusercontent.com/robolectric/robolectric/master/shadowapi/src/main/java/org/robolectric/util/ReflectionHelpers.java#getField
    private fun groups(vararg labels: Group) {
        val store = GlobalContext.get().get<ContactStore>()
        ReflectionHelpers.getField<MutableStateFlow<List<Group>>>(store, "_groups").value = labels.toList()
        settle()
    }

    // Nothing typed: Save leaves as AOSP's editor does, and writes nothing.
    @Test
    fun saveWithNothingLeavesAndWritesNothing() {
        val store = Robolectric.setupContentProvider(Writes::class.java, ContactsContract.AUTHORITY)
        var closed = 0
        var saved: ContactWriter.Saved? = null
        editor(onClose = { closed++ }, onSaved = { saved = it })
        compose.onNodeWithText("Save").performClick()
        settle()
        assertEquals(1, closed)
        assertEquals(null, saved)
        assertEquals(0, store.inserts)
    }

    // A write the store refuses is said in words, and the editor stays with what was typed.
    @Test
    fun aSaveThatFailsSaysSo() {
        Robolectric.setupContentProvider(Refuses::class.java, ContactsContract.AUTHORITY)
        var closed = 0
        editor(onClose = { closed++ })
        type("First name", "Ada")
        compose.onNodeWithText("Save").performClick()
        settle()
        until { ShadowToast.getTextOfLatestToast() != null }
        assertEquals("Could not save", ShadowToast.getTextOfLatestToast())
        assertEquals(0, closed)
        compose.onNode(field("First name")).assertTextContains("Ada")
    }

    // An existing contact emptied of everything is not silently left as it was, nor deleted: it says so.
    @Test
    fun anEmptiedContactIsNotSaved() {
        Robolectric.setupContentProvider(Writes::class.java, ContactsContract.AUTHORITY)
        var saved: ContactWriter.Saved? = null
        editor(contactId = 1, shown = Details(id = 1, mainRaw = 1, name = Name(rowId = 5, given = "Ada")), onSaved = { saved = it })
        compose.onNode(field("First name")).performTextClearance()
        settle()
        compose.onNodeWithText("Save").performClick()
        settle()
        assertEquals("Could not save", ShadowToast.getTextOfLatestToast())
        assertEquals(null, saved)
    }

    // The store says which account the contact's edited raw contact is in.
    @Test
    fun theStoreNamesTheContactsOwnAccount() {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        Robolectric.setupContentProvider(TwoAccounts::class.java, ContactsContract.AUTHORITY)
        val details = runBlocking { GlobalContext.get().get<ContactStore>().details(5) }
        assertEquals("com.google/b@example.org", details?.mainAccount?.key)
    }

    // The labels offered are those of the contact's account, not of the one new contacts go to.
    @Test
    fun labelsAreTheContactsOwnAccounts() {
        val theirs = Account("com.google", "b@example.org", "b@example.org")
        editor(contactId = 1, shown = Details(id = 1, mainRaw = 1, accounts = listOf(theirs), mainAccount = theirs, name = Name(given = "Ada")))
        groups(Group(1, "Chess", theirs.key, 0), Group(2, "Neighbours", "", 0))
        assertTrue("The contact's label is missing", shows("Chess"))
        assertTrue("Another account's label offered", !shows("Neighbours"))
    }

    // Android's keyboard is told what each field takes, read from what the field gives the input method.
    private fun keyboardOf(label: String): EditorInfo {
        focus(label)
        return EditorInfo().also { composeView().onCreateInputConnection(it) }
    }

    @Test
    fun eachFieldAsksItsKeyboard() {
        editor()
        tap("More fields")
        val words = InputType.TYPE_TEXT_FLAG_CAP_WORDS
        val sentences = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        listOf("First name", "Middle name", "Last name").forEach {
            assertNotEquals("$it without capitals", 0, keyboardOf(it).inputType and words)
        }
        listOf("Title (Dr, Mrs)", "Suffix (Jr, III)").forEach {
            assertEquals("$it capitalised", 0, keyboardOf(it).inputType and (words or sentences or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS))
        }
        assertEquals(EditorInfo.IME_ACTION_NEXT, keyboardOf("Company").imeOptions and EditorInfo.IME_MASK_ACTION)
        assertNotEquals("Notes without sentence capitals", 0, keyboardOf("Notes").inputType and sentences)
    }

    @Test
    fun nextGoesToTheFollowingField() {
        editor()
        compose.onNode(field("First name")).performClick()
        settle()
        compose.onNode(field("First name")).performImeAction()
        settle()
        compose.onNode(field("Last name")).assertIsFocused()
    }

    // An optional field that holds something shows without "More fields", and stays while it is emptied.
    @Test
    fun optionalFieldsWithAValueShow() {
        editor(
            contactId = 1,
            shown = Details(
                id = 1, mainRaw = 1,
                name = Name(prefix = "Dr", given = "Ada", middle = "Augusta", suffix = "III", phoneticGiven = "Ay da"),
                nickname = Labelled(kind = 1, value = "Countess"),
                organization = Organization(department = "Engines")
            )
        )
        listOf(
            "Title (Dr, Mrs)" to "Dr", "Middle name" to "Augusta", "Suffix (Jr, III)" to "III",
            "First name as it sounds" to "Ay da", "Nickname" to "Countess", "Department" to "Engines"
        ).forEach { (label, value) -> compose.onNode(field(label)).assertTextContains(value) }
        assertTrue("An empty optional field shows", !shows("Last name as it sounds"))
        assertTrue(shows("More fields"))
        scrolled(field("Department")).performTextClearance()
        settle()
        compose.onNode(field("Department")).assertExists()
    }

    private fun length(label: String) =
        compose.onNode(field(label)).fetchSemanticsNode().config[SemanticsProperties.EditableText].text.length

    // A value longer than the limit is never cut: it can be shortened, not grown.
    @Test
    fun aLongValueIsNeverCut() {
        editor(contactId = 1, shown = Details(id = 1, mainRaw = 1, note = Labelled(rowId = 3, kind = 0, value = "x".repeat(6000))))
        scrolled(field("Notes")).performTextReplacement("x".repeat(5990))
        settle()
        assertEquals(5990, length("Notes"))
        compose.onNode(field("Notes")).performTextReplacement("x".repeat(5991))
        settle()
        assertEquals(5990, length("Notes"))
    }

    @Test
    fun typingStopsAtTheLimit() {
        editor()
        type("First name", "x".repeat(400))
        assertEquals(300, length("First name"))
    }

    // A new contact opens on the first name with the keyboard up; an existing one does not.
    @Test
    fun aNewContactStartsOnTheFirstName() {
        editor()
        compose.onNode(field("First name")).assertIsFocused()
        assertTrue("No keyboard", shadowOf(compose.activity.getSystemService(InputMethodManager::class.java)).isSoftInputVisible)
    }

    @Test
    fun anExistingContactTakesNoFocus() {
        editor(contactId = 1, shown = People.longDetails)
        compose.onNode(field("First name")).assertIsNotFocused()
    }

    // "Scan a business card" comes back to the same editor, with what was typed and the card together.
    // https://developer.android.com/guide/navigation/use-graph/programmatic
    @Test
    fun theCardComesBackToTheSameEditor() {
        var finished = 0
        var read: (Details) -> Unit = {}
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            Frame {
                CompositionLocalProvider(LocalCardScreen provides { _, onDetails -> read = onDetails }) {
                    ContactsApp(Routes.edit(), finish = { finished++ })
                }
            }
        }
        settle()
        type("First name", "Ada")
        tap("Scan a business card")
        compose.runOnUiThread {
            read(
                Details(
                    organization = Organization(company = "Acme"),
                    phones = listOf(Labelled(kind = ContactsContract.CommonDataKinds.Phone.TYPE_WORK, value = "+33612345678"))
                )
            )
        }
        settle()
        compose.onNode(field("First name")).assertTextContains("Ada")
        compose.onNode(field("Company")).assertTextContains("Acme")
        assertTrue("The card's number is missing", shows("+33612345678"))
        compose.onNodeWithText("Cancel").performClick()
        settle()
        compose.onNodeWithText("Leave").performClick()
        settle()
        assertEquals("A second editor was left below", 1, finished)
    }

    /**
     * One contact, Ada Lovelace (contact 5), its raw contacts of [accountType] one per name of [owners], and its data
     * rows; every write is noted, a new row or raw contact answered with the id 7.
     */
    class Book : ContentProvider() {
        var accountType = "com.google"
        var owners = listOf("a@example.org")
        var data = listOf<Map<String, Any?>>(
            mapOf("_id" to 10L, "raw_contact_id" to 1L, "contact_id" to 5L, "mimetype" to StructuredName.CONTENT_ITEM_TYPE, "data1" to "Ada Lovelace", "data2" to "Ada", "data3" to "Lovelace"),
            mapOf("_id" to 11L, "raw_contact_id" to 1L, "contact_id" to 5L, "mimetype" to Phone.CONTENT_ITEM_TYPE, "data1" to "+33612345678", "data2" to Phone.TYPE_MOBILE)
        )
        val inserts = mutableListOf<Pair<Uri, ContentValues>>()
        val updates = mutableListOf<Pair<Uri, ContentValues>>()
        val deletes = mutableListOf<Uri>()

        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            val path = uri.pathSegments
            val found: List<Map<String, Any?>> = when (path.firstOrNull()) {
                "contacts" -> listOf(mapOf("_id" to 5L, "lookup" to "ada", "display_name" to "Ada Lovelace", "display_name_alt" to "Lovelace, Ada", "starred" to 0, "name_raw_contact_id" to 1L))
                "raw_contacts" -> if (path.size > 1) listOf(mapOf("contact_id" to 5L)) else owners.mapIndexed { i, owner ->
                    mapOf("_id" to i + 1L, "contact_id" to 5L, "account_type" to accountType, "account_name" to owner)
                }
                "data" -> data
                else -> emptyList()
            }
            return MatrixCursor(columns).apply { found.forEach { row -> addRow(columns.map { row[it] }.toTypedArray()) } }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            inserts += uri to ContentValues(values)
            return ContentUris.withAppendedId(uri, 7)
        }
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deletes += uri
            return 1
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            updates += uri to ContentValues(values)
            return 1
        }

        fun rows(mimetype: String) = inserts.map { it.second }.filter { it.getAsString("mimetype") == mimetype }
    }

    private fun book(accountType: String = "com.google", vararg owners: String = arrayOf("a@example.org")): Book {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        return Robolectric.setupContentProvider(Book::class.java, ContactsContract.AUTHORITY).also {
            it.accountType = accountType
            it.owners = owners.toList()
        }
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    // As the model's testTrimEmptyUntouched: a stored row left empty as it was still is a value, and is not deleted.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/tests/src/com/android/contacts/model/RawContactModifierTests.java#testTrimEmptyUntouched
    @Test
    fun anUntouchedEmptyRowStillCountsAsAValue() {
        val book = book()
        var saved: ContactWriter.Saved? = null
        editor(
            contactId = 5,
            shown = Details(
                id = 5, mainRaw = 1, raws = listOf(1),
                phones = listOf(Labelled(rowId = 11, rawId = 1, kind = Phone.TYPE_MOBILE, value = "123")),
                addresses = listOf(Address(rowId = 12, rawId = 1, kind = StructuredPostal.TYPE_HOME))
            ),
            onSaved = { saved = it }
        )
        scrolled(field("Mobile")).performTextClearance()
        settle()
        press("Save")
        until { saved != null }
        assertEquals(listOf("content://com.android.contacts/data/11"), book.deletes.map { it.toString() })
    }

    private fun membershipsAfter(switch: Boolean): Pair<Book, List<Long>> {
        val book = book("com.google", "a@example.org", "b@example.org")
        var saved: ContactWriter.Saved? = null
        editor(onSaved = { saved = it })
        groups(Group(1, "Chess", "com.google/a@example.org", 0), Group(2, "Go", "com.google/b@example.org", 0))
        type("First name", "Ada")
        tap("Chess")
        if (switch) {
            tap("Saved in Google, a@example.org")
            press("Google, b@example.org")
        }
        press("Save")
        until { saved != null }
        return book to book.rows(GroupMembership.CONTENT_ITEM_TYPE).map { it.getAsLong("data1") }
    }

    // A label ticked stays with its own account: none goes with the contact to another one.
    // As the model's account migration tests
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/tests/src/com/android/contacts/model/RawContactModifierTests.java#testMigrateNameFromGoogleToExchange
    @Test
    fun aLabelDoesNotGoWithTheContactToAnotherAccount() {
        val (book, memberships) = membershipsAfter(switch = true)
        assertEquals("b@example.org", book.inserts.first().second.getAsString("account_name"))
        assertEquals(emptyList<Long>(), memberships)
    }

    @Test
    fun aLabelOfTheChosenAccountIsWritten() {
        assertEquals(listOf(1L), membershipsAfter(switch = false).second)
    }

    private val readOnly = "com.example.readonly"

    // No raw contact takes changes: the new one holds the name and what was added, and is kept together with the old
    // ones in the same batch; nothing of theirs is written.
    // As the model's insert beside an existing contact
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/tests/src/com/android/contacts/model/RawContactDeltaListTests.java#testInsertUpdateInsert
    @Test
    fun aReadOnlyContactTakesANewRawContactJoinedToIt() {
        val book = book(readOnly)
        var saved: ContactWriter.Saved? = null
        editor(contactId = 5, prefill = Details(phones = listOf(Labelled(kind = Phone.TYPE_WORK, value = "+33700000000"))), onSaved = { saved = it })
        press("Save")
        until { saved != null }
        assertEquals("content://com.android.contacts/raw_contacts", book.inserts.first().first.toString())
        assertEquals(listOf("+33700000000"), book.rows(Phone.CONTENT_ITEM_TYPE).map { it.getAsString("data1") })
        assertEquals(listOf("Ada"), book.rows(StructuredName.CONTENT_ITEM_TYPE).map { it.getAsString("data2") })
        val (uri, rule) = book.updates.single()
        assertEquals("content://com.android.contacts/aggregation_exceptions", uri.toString())
        assertEquals(AggregationExceptions.TYPE_KEEP_TOGETHER, rule.getAsInteger("type"))
        assertEquals(1L, rule.getAsLong("raw_contact_id1"))
        assertEquals(7L, rule.getAsLong("raw_contact_id2"))
        assertEquals(emptyList<Uri>(), book.deletes)
    }

    @Test
    fun aReadOnlyContactLeftAsItIsWritesNothing() {
        val book = book(readOnly)
        var closed = 0
        editor(contactId = 5, onClose = { closed++ })
        until { shows("Save") && compose.onAllNodes(field("First name") and hasText("Ada")).fetchSemanticsNodes().isNotEmpty() }
        press("Save")
        assertEquals(1, closed)
        assertEquals(0, book.inserts.size + book.updates.size + book.deletes.size)
    }

    // The app as another app opens it, at [start]; what it finishes with is noted.
    private fun app(start: String): List<Intent?> {
        val finished = mutableListOf<Intent?>()
        compose.mainClock.autoAdvance = false
        compose.activity.setContent { Frame { ContactsApp(start, finish = { finished += it }) } }
        settle()
        return finished
    }

    private fun draft(details: Details) = GlobalContext.get().get<Drafts>().put(details)

    private val number = Details(phones = listOf(Labelled(kind = Phone.TYPE_MOBILE, value = "+33700000000")))

    // The editor the caller asked for finishes with the saved contact.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactEditorActivity.java#onSaveFinished
    @Test
    fun anInsertAskedForFinishesWithTheContact() {
        book()
        val finished = app(Routes.edit(null, draft(number)))
        press("Save")
        until { finished.isNotEmpty() }
        assertTrue(finished.single()?.data != null)
    }

    // Edit on our own page inside another app's window: Save goes back to the page, not out of the window.
    @Test
    fun savingAnEditFromOurPageStaysInTheWindow() {
        val book = book()
        val finished = app(Routes.contact(5))
        until { shows("Edit") }
        tap("Edit")
        scrolled(field("First name")).performTextReplacement("Augusta")
        settle()
        press("Save")
        until { book.updates.isNotEmpty() && !shows("Edit contact") }
        assertEquals(emptyList<Intent?>(), finished)
        assertTrue("Not back on the page", shows("Edit"))
    }

    private fun leave() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun savedFromTheChooser(person: String, finished: List<Intent?>) {
        tap(person)
        if (person == "Create a new contact") type("First name", "Grace")
        press("Save")
        until { shows("Edit") && !shows("New contact") && !shows("Edit contact") }
        assertEquals(emptyList<Intent?>(), finished)
        assertTrue("The chooser is back", !shows("Create a new contact"))
        assertTrue(!compose.activity.isFinishing)
        leave()
        assertTrue("Back does not leave", compose.activity.isFinishing)
    }

    // "Save this number": the saved contact is shown, and Back leaves to the caller, the chooser gone.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactSelectionActivity.java#startActivityAndForwardResult
    @Test
    fun aNumberSavedInANewContactShowsIt() {
        book()
        savedFromTheChooser("Create a new contact", app(Routes.choose(draft(number))))
    }

    @Test
    fun aNumberSavedInSomeoneShowsThem() {
        book()
        val finished = app(Routes.choose(draft(number)))
        until { shows("Ada Lovelace") }
        savedFromTheChooser("Ada Lovelace", finished)
    }

    // Cancel in the editor the chooser handed over to leaves to the caller: the chooser has finished.
    @Test
    fun cancelAfterTheChooserLeaves() {
        book()
        val finished = app(Routes.choose(draft(number)))
        tap("Create a new contact")
        press("Cancel")
        press("Leave")
        assertEquals(listOf<Intent?>(null), finished)
    }

    private fun asked(account: Any): Details {
        val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
        if (account is android.accounts.Account) intent.putExtra(ContactsContract.Intents.Insert.EXTRA_ACCOUNT, account)
        else intent.putExtra(ContactsContract.Intents.Insert.EXTRA_ACCOUNT, account.toString())
        return (HandOffs.of(intent) as HandOff.Insert).prefill
    }

    // The account another app asks the new contact to go to, when the store lists it, as AOSP's editor takes it.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#onActivityCreated
    @Test
    fun savedInStartsOnTheAccountAskedFor() {
        book("com.google", "a@example.org", "b@example.org")
        editor(prefill = asked(android.accounts.Account("b@example.org", "com.google")))
        assertTrue(shows("Saved in Google, b@example.org"))
    }

    @Test
    fun anAccountTheStoreDoesNotListIsIgnored() {
        book("com.google", "a@example.org", "b@example.org")
        editor(prefill = asked(android.accounts.Account("z@example.org", "com.google")))
        assertTrue(shows("Saved in Google, a@example.org"))
        assertEquals(null, asked("not an account").mainAccount)
    }

    // The disc of the mark takes the theme's primary colour, read from the pixels drawn.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ColorScheme.kt#lightColorScheme
    @Test
    fun theMarkTakesThePrimaryColour() {
        compose.activity.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color.Red)) { LoadingMark(size = 120.dp, running = false) }
        }
        compose.waitForIdle()
        val drawn = compose.onRoot().captureToImage().toPixelMap()
        var red = 0
        for (x in 0 until drawn.width step 4) for (y in 0 until drawn.height step 4) {
            val c = drawn[x, y]
            if (c.red > 0.3f && c.green < 0.15f && c.blue < 0.15f) red++
        }
        assertTrue("No red disc: $red", red > 200)
    }
}
