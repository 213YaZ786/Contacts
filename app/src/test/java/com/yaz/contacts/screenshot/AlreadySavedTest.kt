package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.content.SyncAdapterType
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Group
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.navigation.ContactsApp
import com.yaz.contacts.navigation.Routes
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.util.ReflectionHelpers

/**
 * The people already saved, offered while a new contact is typed (AOSP's AggregationSuggestionEngine), on the real
 * editor over a stand-in contacts store that notes what is asked and written. The provider and the clock moved by hand
 * are EditorFormTest's.
 * https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlreadySavedTest : ScreenshotBase() {

    /** Ada Lovelace (contact 5) is saved; [alike] are the contacts Android answers with for a name. */
    class Saved : ContentProvider() {
        var alike = listOf(5L)
        var answered = CountDownLatch(0)
        val asked = mutableListOf<Uri>()
        val inserts = mutableListOf<Pair<Uri, ContentValues>>()
        /** The account of Ada's raw contact and of the one a new contact goes to; null is the phone. */
        var savedType: String? = null
        var newType: String? = null
        /** The files opened to be written: a contact's photo. */
        val opened = mutableListOf<String>()
        private val names = mapOf(5L to "Ada Lovelace", 6L to "Ada King")

        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            val path = uri.pathSegments
            val found: List<Map<String, Any?>> = when {
                path.lastOrNull() == "suggestions" -> {
                    synchronized(asked) { asked += uri }
                    answered.await(5, TimeUnit.SECONDS)
                    alike.map { mapOf("_id" to it) }
                }
                path == listOf("data") && selection.orEmpty().startsWith("mimetype IN ('") -> alike.map { id ->
                    mapOf("contact_id" to id, "lookup" to "key$id", "mimetype" to StructuredName.CONTENT_ITEM_TYPE, "data1" to names[id], "display_name" to names[id], "starred" to 0)
                }
                path == listOf("data") && selection == "contact_id = ?" -> listOf(
                    mapOf("_id" to 10L, "raw_contact_id" to 1L, "mimetype" to StructuredName.CONTENT_ITEM_TYPE, "data1" to "Ada Lovelace", "data2" to "Ada", "data3" to "Lovelace"),
                    mapOf("_id" to 11L, "raw_contact_id" to 1L, "mimetype" to Phone.CONTENT_ITEM_TYPE, "data1" to "+33612345678", "data2" to Phone.TYPE_MOBILE)
                )
                path == listOf("contacts") && selection == "_id = ?" -> listOf(mapOf("lookup" to "key5", "display_name" to "Ada Lovelace", "starred" to 0, "send_to_voicemail" to 0, "name_raw_contact_id" to 1L))
                path == listOf("raw_contacts") && selectionArgs != null -> listOf(mapOf("_id" to 1L, "account_type" to savedType, "account_name" to savedType?.let { "a@example.org" }))
                path == listOf("raw_contacts") -> listOfNotNull(newType?.let { mapOf("account_type" to it, "account_name" to "a@example.org") })
                path.firstOrNull() == "raw_contacts" -> listOf(mapOf("contact_id" to 5L))
                else -> emptyList()
            }
            return MatrixCursor(columns).apply { found.forEach { row -> addRow(columns.map { row[it] }.toTypedArray()) } }
        }

        // As AttachPhotoTest's stand-in takes a photo.
        // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            opened += uri.path.orEmpty()
            val file = File(context!!.cacheDir, "display_photo").apply { delete() }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE)
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            inserts += uri to ContentValues(values)
            return ContentUris.withAppendedId(uri, 7)
        }
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 1
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 1

        fun rows(mimetype: String) = inserts.map { it.second }.filter { it.getAsString("mimetype") == mimetype }
    }

    private lateinit var saved: Saved

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        saved = Robolectric.setupContentProvider(Saved::class.java, ContactsContract.AUTHORITY)
    }

    private fun draw(content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
            }
        }
        settle()
    }

    private fun newContact() = draw { EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {}) }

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

    // Long enough for an answer on its way to be drawn, where nothing is expected to show.
    private fun linger() = repeat(6) {
        Thread.sleep(50)
        settle()
    }

    private fun field(label: String) = hasSetTextAction() and hasText(label)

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

    private fun tap(text: String) {
        scrolled(hasText(text)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun top(label: String) = compose.onNode(field(label)).fetchSemanticsNode().positionInRoot.y

    private fun asked() = synchronized(saved.asked) { saved.asked.toList() }

    @Test
    fun aSavedPersonAlikeIsOfferedAfterAShortPause() {
        newContact()
        compose.onNode(field("First name")).performTextInput("Ada")
        compose.mainClock.advanceTimeBy(100)
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(100)
        assertTrue("Asked without a pause", asked().isEmpty())
        until { shows("Already saved") }
        assertTrue(shows("Ada Lovelace"))
        assertEquals("3", asked().last().getQueryParameter("limit"))
        assertEquals(listOf("name:Ada"), asked().last().getQueryParameters("query"))
        compose.onNode(field("First name")).performTextClearance()
        until { !shows("Already saved") && !shows("Ada Lovelace") }
    }

    @Test
    fun nothingShowsWhenNobodyIsAlike() {
        saved.alike = emptyList()
        newContact()
        type("First name", "Grace")
        until { asked().isNotEmpty() }
        linger()
        assertTrue(!shows("Already saved"))
    }

    @Test
    fun nobodyIsOfferedWhileASavedContactIsEdited() {
        draw { EditorScreen(contactId = 5, prefill = null, onClose = {}, onSaved = {}) }
        until { compose.onAllNodes(field("First name") and hasText("Ada")).fetchSemanticsNodes().isNotEmpty() }
        type("Last name", " King")
        linger()
        assertEquals(emptyList<Uri>(), asked())
        assertTrue(!shows("Already saved"))
    }

    // AOSP's doEditSuggestedContact: the person's editor, with what was typed; nothing written before Save.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#doEditSuggestedContact
    @Test
    fun aTapOpensThatPersonWithWhatWasTyped() {
        draw { ContactsApp(Routes.edit(), finish = {}) }
        type("First name", "Ada")
        type("Company", "Engines")
        tap("Add phone")
        type("Mobile", "+33700000000")
        until { shows("Already saved") }
        tap("Ada Lovelace")
        assertTrue("Left without asking", shows("Edit Ada Lovelace?") && !shows("Edit contact"))
        compose.onNode(hasText("Edit") and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { shows("Edit contact") && shows("+33612345678") }
        assertTrue("The typed number is lost", shows("+33700000000"))
        scrolled(field("Company")).assertTextContains("Engines")
        assertTrue("Written before Save", saved.inserts.isEmpty())
        // Save stands under the page, outside its scroll.
        compose.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { saved.rows(Phone.CONTENT_ITEM_TYPE).isNotEmpty() }
        assertEquals("+33700000000", saved.rows(Phone.CONTENT_ITEM_TYPE).single().getAsString("data1"))
        assertEquals("Engines", saved.rows(Organization.CONTENT_ITEM_TYPE).single().getAsString("data1"))
        assertTrue("A second contact", saved.inserts.none { it.first.lastPathSegment == "raw_contacts" })
    }

    // AOSP's SuggestionEditConfirmationDialogFragment: Cancel changes nothing.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/SuggestionEditConfirmationDialogFragment.java#onCreateDialog
    @Test
    fun cancellingKeepsTheNewContactAsItWas() {
        draw { ContactsApp(Routes.edit(), finish = {}) }
        type("First name", "Ada")
        until { shows("Already saved") }
        tap("Ada Lovelace")
        assertTrue(shows("Edit Ada Lovelace?") && shows("What you typed is added"))
        compose.onNode(hasText("Cancel") and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        linger()
        assertTrue("The dialog stayed", !shows("Edit Ada Lovelace?"))
        assertTrue("The new contact was left", shows("New contact") && shows("Already saved") && !shows("+33612345678"))
        compose.onNode(field("First name")).assertTextContains("Ada")
        assertTrue(saved.inserts.isEmpty())
    }

    // Ready pictures are chosen as EditorFormTest's chooseReadyPicture does.
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt#chooseReadyPicture
    @Test
    fun theChosenPhotoGoesToThatPerson() {
        draw { ContactsApp(Routes.edit(), finish = {}) }
        type("First name", "Ada")
        compose.onNode(hasContentDescription("Choose a picture")).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNode(SemanticsMatcher("the butterflies") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "butterflies" }).performClick()
        settle()
        until { shows("Already saved") }
        tap("Ada Lovelace")
        compose.onNode(hasText("Edit") and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { shows("Edit contact") && compose.onAllNodesWithContentDescription("Photo").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("Written before Save", saved.opened.isEmpty())
        compose.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { saved.opened.isNotEmpty() }
        assertEquals(listOf("/raw_contacts/1/display_photo"), saved.opened)
    }

    @Test
    fun aChosenLabelOfThatPersonsAccountGoesToThem() {
        saved.savedType = "com.google"
        labelledThenSaved()
        assertEquals("3", saved.rows(GroupMembership.CONTENT_ITEM_TYPE).single().getAsString("data1"))
    }

    @Test
    fun aChosenLabelOfAnotherAccountStaysBehind() {
        labelledThenSaved()
        assertTrue(saved.rows(GroupMembership.CONTENT_ITEM_TYPE).isEmpty())
    }

    // A new contact of a Google account given its label "Family", then left for Ada and saved; the labels given to the
    // store as EditorFormTest's groups does.
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt#groups
    private fun labelledThenSaved() {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        saved.newType = "com.google"
        draw { ContactsApp(Routes.edit(), finish = {}) }
        val store = GlobalContext.get().get<ContactStore>()
        ReflectionHelpers.getField<MutableStateFlow<List<Group>>>(store, "_groups").value = listOf(Group(3, "Family", "com.google/a@example.org", 1))
        settle()
        type("First name", "Ada")
        type("Company", "Engines")
        tap("Family")
        until { shows("Already saved") }
        tap("Ada Lovelace")
        compose.onNode(hasText("Edit") and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { shows("Edit contact") && shows("+33612345678") }
        compose.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
        settle()
        until { saved.rows(Organization.CONTENT_ITEM_TYPE).isNotEmpty() }
        linger()
    }

    @Test
    fun theNameBeingTypedStaysWhereItIs() {
        saved.alike = listOf(5L, 6L)
        newContact()
        saved.answered = CountDownLatch(1)
        type("First name", "Ada")
        until { asked().isNotEmpty() }
        val before = top("First name")
        saved.answered.countDown()
        until { shows("Already saved") }
        linger()
        assertEquals(before, top("First name"), 0.5f)
    }

    @Test
    fun aFieldTypedUnderTheNameStaysWhereItIs() {
        saved.alike = listOf(5L, 6L)
        newContact()
        saved.answered = CountDownLatch(1)
        type("First name", "Ada")
        until { asked().isNotEmpty() }
        scrolled(field("Company")).performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        val before = top("Company")
        saved.answered.countDown()
        until { shows("Already saved") }
        linger()
        assertEquals(before, top("Company"), 1f)
    }

    @Test
    fun alreadySaved() {
        saved.alike = listOf(5L, 6L)
        val body: @Composable () -> Unit = {
            EditorScreen(contactId = null, prefill = Details(name = Name(given = "Ada")), onClose = {}, onSaved = {})
        }
        // The new picture composed first (the one before still says "Already saved"), then the rows waited for and given
        // the time to grow to their full height, with EditorFormTest's settle and until.
        // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt#until
        val offered = {
            settle()
            until { shows("Already saved") }
            linger()
        }
        capture("already_saved", interact = offered, held = true, body = body)
        captureEdge("already_saved", interact = offered, held = true, body = body)
    }

    // The dialog, in its own window, taken as ScreenshotBase's capture takes a window.
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/ScreenshotBase.kt#capture
    @Test
    fun editSuggested() {
        val body: @Composable () -> Unit = {
            EditorScreen(contactId = null, prefill = Details(name = Name(given = "Ada")), onClose = {}, onSaved = {})
        }
        val asked = {
            settle()
            until { shows("Already saved") }
            linger()
            tap("Ada Lovelace")
        }
        capture("edit_suggested", interact = asked, window = true, held = true, body = body)
        captureEdge("edit_suggested", interact = asked, window = true, held = true, body = body)
    }
}
