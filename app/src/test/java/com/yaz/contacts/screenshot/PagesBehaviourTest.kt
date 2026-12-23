package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentUris
import android.content.ContentValues
import android.content.OperationApplicationException
import android.content.SyncAdapterType
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.handoff.PickKind
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.pick.ChooseScreen
import com.yaz.contacts.feature.pick.ImportScreen
import com.yaz.contacts.feature.pick.PickScreen
import com.yaz.contacts.feature.tidy.LabelScreen
import com.yaz.contacts.feature.tidy.TidyScreen
import com.yaz.contacts.feature.tidy.TrashScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * What the pages do when used, each on the real screen: room under the keyboard, system Back, an import left behind,
 * who the address picker offers, a label's name, a read only label, and the two actions asked first.
 * Each is driven as androidx's own tests drive a screen through the compose rule: set the content, act, assert.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PagesBehaviourTest : ScreenshotBase() {

    /** A contacts provider with the rows a test gives it, its writes counted. */
    class Book : EditorFormTest.Writes() {
        var groups: List<Map<String, Any?>> = emptyList()
        var created = mutableListOf<String>()
        val renamed = AtomicInteger()
        val namesRead = AtomicInteger()

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            val rows = MatrixCursor(columns)
            fun add(row: Map<String, Any?>) = rows.addRow(columns.map { row[it] }.toTypedArray())
            when (uri.pathSegments.joinToString("/")) {
                // The one person with a postal address.
                "data/postals" -> add(mapOf(StructuredPostal.CONTACT_ID to 6L))
                "raw_contacts" -> add(mapOf(RawContacts.ACCOUNT_TYPE to "com.google", RawContacts.ACCOUNT_NAME to "a@example.org"))
                "groups_summary" -> {
                    // Asked for one account, its labels alone, as the provider's selection gives them.
                    val oneAccount = selection?.contains(Groups.ACCOUNT_NAME) == true
                    groups.filter { !oneAccount || it[Groups.ACCOUNT_NAME] == selectionArgs?.firstOrNull() }.forEach(::add)
                    if (oneAccount) namesRead.incrementAndGet()
                }
            }
            return rows
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            created += "${values?.getAsString(Groups.TITLE)} in ${values?.getAsString(Groups.ACCOUNT_NAME)}"
            return ContentUris.withAppendedId(uri, 7)
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            renamed.incrementAndGet()
            return 1
        }
    }

    /** A provider whose batches wait until the test lets them go, and can be refused. */
    class Slow : EditorFormTest.Writes() {
        val gate = CountDownLatch(1)
        val batches = AtomicInteger()
        var refuses = false

        override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> {
            gate.await(10, TimeUnit.SECONDS)
            batches.incrementAndGet()
            if (refuses) throw OperationApplicationException("refused")
            return Array(operations.size) { ContentProviderResult(ContentUris.withAppendedId(RawContacts.CONTENT_URI, 7)) }
        }
    }

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private fun <T : android.content.ContentProvider> provider(type: Class<T>): T =
        Robolectric.setupContentProvider(type, ContactsContract.AUTHORITY)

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

    // The clock moved by hand (a field's cursor never rests), and the looper's time with it, so a window is laid out.
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            // A dialog's window draws no frame on the JVM, and Compose measures in the draw: its view is measured here
            // by Compose's own test hook, https://developer.android.com/reference/kotlin/androidx/compose/ui/platform/ViewRootForTest
            val dialog = ShadowDialog.getLatestDialog()?.window?.decorView?.findViewById<ViewGroup>(android.R.id.content)
            ((dialog?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? androidx.compose.ui.platform.ViewRootForTest)?.measureAndLayoutForTest()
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

    // The dialog's account has had its names read [times], and they have reached the page: work outside the test's clock
    // is waited for, as Compose's testing guide says of what it does not see,
    // https://developer.android.com/develop/ui/compose/testing/synchronization
    private fun namesArrive(book: Book, times: Int) {
        until { book.namesRead.get() >= times }
        Thread.sleep(200)
        settle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun press(node: SemanticsNodeInteraction) {
        node.performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun press(text: String) = press(compose.onNodeWithText(text))

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))

    private fun field() = compose.onNode(hasSetTextAction())

    private fun typed(text: String) {
        field().performTextReplacement(text)
        settle()
    }

    private fun composeView() = (compose.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#sendInsets
    private fun sendInsets(type: Int, sentInsets: Insets) {
        val insets = WindowInsetsCompat.Builder().setInsets(type, sentInsets).setVisible(type, true).build()
        dispatchApplyWindowInsets(insets)
    }

    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#dispatchApplyWindowInsets
    private fun dispatchApplyWindowInsets(insets: WindowInsetsCompat) {
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(composeView(), insets) }
        settle()
    }

    private fun keyboard() = sendInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD))

    // The list in view scrolled to its end by its own scroll action; where its last row then ends.
    private fun lastRowEnds(): Float {
        val lists = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val width = composeView().width
        val inView = lists.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x < width && it.positionInRoot.x + it.size.width > 0f }
        repeat(3) {
            lists[inView].performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 100_000f) }
            settle()
        }
        // The rows scrolled away stay in the tree, not placed.
        return lists[inView].fetchSemanticsNode().children.filter { it.layoutInfo.isPlaced }.maxOf { it.positionInRoot.y + it.size.height }
    }

    private fun endsAboveKeyboardAndCancel() {
        keyboard()
        val end = lastRowEnds()
        val cancel = compose.onNodeWithText("Cancel").fetchSemanticsNode().boundsInRoot
        assertTrue("Cancel under the keyboard", cancel.bottom <= composeView().height - KEYBOARD)
        assertTrue("The last row ends at $end, Cancel starts at ${cancel.top}", end <= cancel.top)
    }

    // Contacts not allowed: while the setup card asks, the page says nothing more; once refused there, "Allow" asks.
    // The request read as Robolectric's own test reads it:
    // https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowActivityTest.java#getPermission_shouldReturnRequestedPermissions
    private fun refusedThenAllow(page: @Composable () -> Unit) {
        shadowOf(compose.activity.application).denyPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        setContent(page)
        assertTrue("No setup card", shows("Allow contacts"))
        assertFalse("A second title beside the card", shows("Contacts not allowed"))
        assertFalse("A heading over people who cannot be read", shows("Someone already saved"))
        press("Don't allow")
        assertTrue("No way back after the refusal", shows("Contacts not allowed"))
        // The list's pager keeps a page on each side, each saying it: any of them asks.
        press(compose.onAllNodesWithText("Allow").onFirst())
        val request = shadowOf(compose.activity).lastRequestedPermission
        assertTrue("Allow asked nothing", Manifest.permission.READ_CONTACTS in request.requestedPermissions)
    }

    @Test
    fun theRefusedListHasItsWayBack() = refusedThenAllow { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}) }

    @Test
    fun theRefusedPickerHasItsWayBack() = refusedThenAllow { PickScreen(kind = PickKind.CONTACT, title = "Choose a contact", onClose = {}, onPicked = {}) }

    @Test
    fun theRefusedChooserHasItsWayBack() = refusedThenAllow { ChooseScreen(adding = null, onClose = {}, onNew = {}, onExisting = {}) }

    // The import page has no setup card: Save itself asks. Read as above:
    // https://github.com/robolectric/robolectric/blob/master/robolectric/src/test/java/org/robolectric/shadows/ShadowActivityTest.java#getPermission_shouldReturnRequestedPermissions
    @Test
    fun aRefusedImportAsksOnSave() {
        shadowOf(compose.activity.application).denyPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        setContent { ImportScreen(source = null, text = People.cards, onClose = {}, onDone = {}) }
        until { shows("Save 3 contacts") }
        press("Save 3 contacts")
        val request = shadowOf(compose.activity).lastRequestedPermission
        assertTrue("Save asked nothing", Manifest.permission.WRITE_CONTACTS in request.requestedPermissions)
    }

    // A contact with no name is still named on its line, as the model's own test asks of its list:
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/tests/src/com/android/contacts/list/ContactListItemViewTest.java#testShowDisplayName_Unknown
    @Test
    fun aPersonWithNoNameIsSaidSo() {
        setContent { PickScreen(kind = PickKind.PHONE, title = "Choose a number", onClose = {}, onPicked = {}, everyone = listOf(People.noName)) }
        assertTrue(shows("No name"))
    }

    @Test
    fun theChooserEndsAboveTheKeyboard() {
        setContent { ChooseScreen(adding = null, onClose = {}, onNew = {}, onExisting = {}, everyone = People.alphabet) }
        endsAboveKeyboardAndCancel()
    }

    @Test
    fun thePickerEndsAboveTheKeyboard() {
        setContent { PickScreen(kind = PickKind.CONTACT, title = "Choose a contact", onClose = {}, onPicked = {}, everyone = People.alphabet) }
        endsAboveKeyboardAndCancel()
    }

    private fun list() = setContent { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet) }

    @Test
    fun theSearchedListEndsAboveTheKeyboard() {
        list()
        typed("a")
        keyboard()
        val end = lastRowEnds()
        assertTrue("The last row ends at $end, under the keyboard", end <= composeView().height - KEYBOARD)
    }

    // Back ends the choosing mode, then clears the search, and only then leaves.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/activity/activity-compose/src/androidTest/java/androidx/activity/compose/BackHandlerTest.kt#testBackHandler
    @Test
    fun testBackHandler() {
        list()
        val dispatcher = compose.activity.onBackPressedDispatcher
        fun onBackPressed() {
            compose.runOnUiThread { dispatcher.onBackPressed() }
            settle()
        }
        typed("Bob")
        assertFalse(shows("Sofia Rossi"))
        compose.onNode(hasText("Bob") and hasSetTextAction().not()).performSemanticsAction(SemanticsActions.OnLongClick)
        settle()
        press(inDialog("Select"))
        assertTrue("Not choosing", shows("Done"))

        onBackPressed()
        assertFalse("Back left the app while choosing", compose.activity.isFinishing)
        assertFalse("Still choosing", shows("Done"))
        field().assertTextContains("Bob")

        onBackPressed()
        assertFalse("Back left the app with a search typed", compose.activity.isFinishing)
        assertTrue("The search was kept", shows("Amazigh Ait Ali"))

        // At rest nothing takes Back: it goes out. (Asked, not pressed: the finished activity would stay for the next test.)
        assertFalse("Back at rest is held", dispatcher.hasEnabledCallbacks())
    }

    // The import page as the app keeps it: taken away (Back to another page, the app lock) and brought back with what it saved.
    private var there by mutableStateOf(true)
    private var imported: Int? = null

    private fun importThenLeave(slow: Slow) {
        setContent {
            val kept = rememberSaveableStateHolder()
            if (there) kept.SaveableStateProvider("import") { ImportScreen(source = null, text = People.cards, onClose = {}, onDone = { imported = it }) }
        }
        until { shows("Save 3 contacts") }
        press("Save 3 contacts")
        compose.runOnUiThread { there = false }
        settle()
        slow.gate.countDown()
    }

    @Test
    fun anImportRunsToItsEndAfterThePageIsLeft() {
        val slow = provider(Slow::class.java)
        importThenLeave(slow)
        until { slow.batches.get() == 3 && ShadowToast.getTextOfLatestToast() == "3 contacts imported" }
        assertEquals(null, imported)
        // The page back (the lock opened): it hands over what was saved.
        compose.runOnUiThread { there = true }
        settle()
        until { imported == 3 }
    }

    @Test
    fun anImportThatFailsSaysSoAfterThePageIsLeft() {
        val slow = provider(Slow::class.java).apply { refuses = true }
        importThenLeave(slow)
        until { slow.batches.get() == 3 && ShadowToast.getTextOfLatestToast() == "Could not import the contacts" }
    }

    @Test
    fun theAddressPickerOffersOnlyThoseWithAnAddress() {
        provider(Book::class.java)
        setContent { PickScreen(kind = PickKind.POSTAL, title = "Choose an address", onClose = {}, onPicked = {}, everyone = People.everyone) }
        until { shows("Valentina Ivanova") }
        assertFalse(shows("Amazigh Ait Ali"))
        assertFalse(shows("Bob"))
    }

    private fun label(id: Long, title: String, account: String? = null, readOnly: Int = 0): Map<String, Any?> = mapOf(
        Groups._ID to id, Groups.TITLE to title, Groups.ACCOUNT_TYPE to account?.let { "com.google" }, Groups.ACCOUNT_NAME to account,
        Groups.SUMMARY_COUNT to 0, Groups.GROUP_IS_READ_ONLY to readOnly
    )

    private fun keyboardAsked() {
        field().assertIsFocused()
        val mode = ShadowDialog.getLatestDialog().window!!.attributes.softInputMode
        assertEquals(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE, mode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE)
    }

    @Test
    fun aNewLabelNeedsANameTheAccountDoesNotHave() {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        val book = provider(Book::class.java).apply { groups = listOf(label(1, "Family"), label(2, "Work", account = "a@example.org")) }
        setContent { TidyScreen(onBack = {}, onOpen = {}, onTrash = {}, onUndo = {}, onScan = {}, onTap = {}, onCard = {}, onLabel = {}, onImport = {}, onImportText = {}, everyone = People.everyone, labels = People.labels) }
        compose.mainClock.autoAdvance = true
        val row = compose.onNodeWithText("New label").performScrollTo()
        compose.mainClock.autoAdvance = false
        press(row)
        // The accounts are read off the main thread: the dialog's choice of them says they are there.
        until { compose.onAllNodes(hasText("Google, a@example.org") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        keyboardAsked()
        namesArrive(book, 1)

        compose.onNodeWithText("Create").assertIsNotEnabled()
        typed("   ")
        compose.onNodeWithText("Create").assertIsNotEnabled()
        // The account new contacts go to already has it.
        typed(" Work ")
        press("Create")
        compose.onNodeWithText("That label already exists").assertExists()
        compose.onNodeWithText("Create").assertIsNotEnabled()
        assertEquals(emptyList<String>(), book.created)
        // The phone does not: there it is made.
        press(inDialog("This phone"))
        namesArrive(book, 2)
        compose.onNodeWithText("Create").assertIsEnabled()
        press("Create")
        until { book.created == listOf("Work in null") }
        assertFalse(shows("Create"))
    }

    @Test
    fun aRenamedLabelNeedsANameTheAccountDoesNotHave() {
        val book = provider(Book::class.java).apply { groups = listOf(label(1, "Atelier"), label(2, "Family")) }
        val labels = listOf(com.yaz.contacts.core.contacts.Group(1, "Atelier", "", 0), com.yaz.contacts.core.contacts.Group(2, "Family", "", 0))
        setContent { LabelScreen(id = 1, onBack = {}, onOpen = {}, everyone = People.everyone, labels = labels) }
        press("Rename")
        keyboardAsked()
        namesArrive(book, 1)
        // Unchanged, it only closes.
        press("Save")
        assertFalse(shows("Save"))
        assertEquals(0, book.renamed.get())

        press("Rename")
        namesArrive(book, 2)
        field().performTextClearance()
        settle()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        typed("Family")
        press("Save")
        compose.onNodeWithText("That label already exists").assertExists()
        assertEquals(0, book.renamed.get())
        typed("Friends")
        press("Save")
        until { book.renamed.get() == 1 }
        assertFalse(shows("Save"))
    }

    // Read only is the provider's column, through the store's own reading of the labels.
    @Test
    fun aReadOnlyLabelOffersNoRenameNorDelete() {
        provider(Book::class.java).groups = listOf(label(1, "Coworkers", account = "a@example.org", readOnly = 1), label(2, "Mine"))
        var id by mutableStateOf(1L)
        setContent { key(id) { LabelScreen(id = id, onBack = {}, onOpen = {}, everyone = People.everyone) } }
        until { shows("Coworkers") }
        compose.onNodeWithText("Add people").assertExists()
        assertFalse(shows("Rename"))
        assertFalse(shows("Delete label"))
        compose.runOnUiThread { id = 2L }
        settle()
        until { shows("Mine") }
        assertTrue(shows("Rename"))
        assertTrue(shows("Delete label"))
    }

    @Test
    fun deletingForGoodIsAskedFirst() {
        val dir = File(compose.activity.filesDir, "trash").apply { mkdirs() }
        val file = File(dir, "$FIXED_NOW-bob").apply { writeText("kept") }
        val entry = Trash.Entry(id = file.name, deletedAt = FIXED_NOW, name = "Bob", details = Details(id = 5, display = "Bob"), account = null)
        setContent { TrashScreen(onBack = {}, onRestored = {}, shown = listOf(entry)) }
        val close = compose.onNodeWithContentDescription("Delete for good")
        press(close)
        compose.onNodeWithText("Delete Bob for good?").assertExists()
        Thread.sleep(200)
        assertTrue("Deleted before the answer", file.exists())
        press("Cancel")
        Thread.sleep(200)
        assertTrue("Cancel deleted", file.exists())
        press(close)
        press(inDialog("Delete"))
        until { !file.exists() }
    }

    @Test
    fun separatingIsAskedFirst() {
        val slow = provider(Slow::class.java)
        slow.gate.countDown()
        var left = 0
        setContent { ContactScreen(id = 1, onBack = { left++ }, onEdit = {}, onDeleted = {}, shown = People.longDetails.copy(raws = listOf(1L, 2L))) }
        compose.mainClock.autoAdvance = true
        val row = compose.onNodeWithText("Separate").performScrollTo()
        compose.mainClock.autoAdvance = false
        press(row)
        compose.onNodeWithText("Separate into 2 contacts?").assertExists()
        Thread.sleep(200)
        assertEquals(0, slow.batches.get())
        press("Cancel")
        Thread.sleep(200)
        assertEquals(0, slow.batches.get())
        press(row)
        press(inDialog("Separate"))
        until { slow.batches.get() == 1 && left == 1 }
    }

    private companion object {
        const val KEYBOARD = 1000
    }
}
