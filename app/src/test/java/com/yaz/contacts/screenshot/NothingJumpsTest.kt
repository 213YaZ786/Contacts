package com.yaz.contacts.screenshot

import android.Manifest
import android.content.SyncAdapterType
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.ContactsContract
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.core.ocr.OcrModels
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.data.settings.ThemeMode
import com.yaz.contacts.feature.common.UndoState
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.edit.PictureChoice
import com.yaz.contacts.feature.list.FirstImport
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.nfc.NfcSwitchStep
import com.yaz.contacts.feature.scan.CardScanScreen
import com.yaz.contacts.feature.scan.ScanScreen
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.feature.tidy.TidyScreen
import com.yaz.contacts.navigation.ContactsApp
import com.yaz.contacts.navigation.Routes
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowDialog

/**
 * Nothing moves under the finger when something appears or leaves, and nothing lies over something else: each screen is
 * the app's own, driven as PagesBehaviourTest drives one (Compose's testing guide,
 * https://developer.android.com/develop/ui/compose/testing/apis). A place is read before and held after with androidx's
 * own bounds assertions:
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/BoundsAssertions.kt#assertTopPositionInRootIsEqualTo
 * and the bars' insets are sent as its WindowInsetsPaddingTest sends them:
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidDeviceTest/kotlin/androidx/compose/foundation/layout/WindowInsetsPaddingTest.kt#dispatchApplyWindowInsets
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NothingJumpsTest : ScreenshotBase() {

    // A contacts provider whose answers wait for a start signal, as the worker of CountDownLatch's sample usage does,
    // until the test lets them go (PagesBehaviourTest's Slow holds its writes so).
    // https://developer.android.com/reference/java/util/concurrent/CountDownLatch
    class Held : EditorFormTest.Writes() {
        @Volatile var holding = false
        val gate = CountDownLatch(1)
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
            if (holding) gate.await(10, TimeUnit.SECONDS)
            return null
        }
    }

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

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

    // As PagesBehaviourTest#settle: the clock and the looper moved by hand, a dialog's window measured by Compose's hook.
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            val dialog = ShadowDialog.getLatestDialog()?.window?.decorView?.findViewById<ViewGroup>(android.R.id.content)
            ((dialog?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? androidx.compose.ui.platform.ViewRootForTest)?.measureAndLayoutForTest()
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

    private fun press(node: SemanticsNodeInteraction) {
        node.performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()

    private fun height() = compose.onRoot().getUnclippedBoundsInRoot().bottom

    // A three button navigation bar of 48 dp, sent to the window's content as the window would send it.
    private fun dispatchApplyWindowInsets() {
        val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
        val pixels = (48 * compose.activity.resources.displayMetrics.density).toInt()
        val type = WindowInsetsCompat.Type.navigationBars()
        val insets = WindowInsetsCompat.Builder().setInsets(type, Insets.of(0, 0, 0, pixels)).setVisible(type, true).build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(content.getChildAt(0), insets) }
        settle()
    }

    private fun list(all: List<Contact>) =
        setContent { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = all) }

    @Test
    fun choosingLeavesTheListWhereItIs() {
        list(People.everyone)
        val row = { compose.onNode(hasText("Amazigh Ait Ali") and hasClickAction()) }
        val before = bounds(row())
        compose.onNode(hasText("Bob") and hasSetTextAction().not()).performSemanticsAction(SemanticsActions.OnLongClick)
        settle()
        press(compose.onNode(hasText("Select") and hasClickAction() and hasAnyAncestor(isDialog())))
        row().assertTopPositionInRootIsEqualTo(before.top)
        press(button("Done"))
        row().assertTopPositionInRootIsEqualTo(before.top)
    }

    @Test
    fun aSearchNeverMovesTheLinesSideways() {
        list(People.alphabet)
        val row = { compose.onNode(hasText("Bob") and hasClickAction() and hasSetTextAction().not()) }
        val before = bounds(row())
        compose.onNode(hasSetTextAction()).performTextReplacement("Bob")
        settle()
        row().assertLeftPositionInRootIsEqualTo(before.left)
        row().assertWidthIsEqualTo(before.width)
    }

    @Test
    fun theLastLineEndsAboveTheDockWithAThreeButtonBar() {
        list(People.alphabet)
        dispatchApplyWindowInsets()
        val lists = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val width = compose.activity.findViewById<ViewGroup>(android.R.id.content).width
        val inView = lists.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x < width && it.positionInRoot.x + it.size.width > 0f }
        repeat(3) {
            lists[inView].performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 100_000f) }
            settle()
        }
        val list = lists[inView].fetchSemanticsNode()
        val ends = list.children.filter { it.layoutInfo.isPlaced }.maxOf { it.positionInRoot.y + it.size.height }
        // The dock is 96 dp with its gap (DockClearance), standing on the 48 dp bar.
        val dockTop = list.positionInRoot.y + list.size.height - (48 + 96) * compose.activity.resources.displayMetrics.density
        assertTrue("$ends under $dockTop", ends <= dockTop + 1)
    }

    @Test
    fun removePhotoKeepsItsRoom() {
        val name = { compose.onNode(hasSetTextAction() and hasText("Marie-Christine")) }
        setContent { EditorScreen(contactId = 1, prefill = null, onClose = {}, onSaved = {}, shown = People.longDetails) }
        val without = bounds(name())
        setContent { key("photo") { EditorScreen(contactId = 1, prefill = null, onClose = {}, onSaved = {}, shown = People.longDetails.copy(photo = "content://nobody/1")) } }
        compose.onNodeWithText("Remove photo").assertExists()
        name().assertTopPositionInRootIsEqualTo(without.top)
    }

    @Test
    fun moreFieldsLeaveTheReaderInPlace() {
        setContent { EditorScreen(contactId = 1, prefill = null, onClose = {}, onSaved = {}, shown = People.longDetails) }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("More fields").performScrollTo()
        compose.mainClock.autoAdvance = false
        settle()
        val note = { compose.onNode(hasSetTextAction() and hasText("Atelier ouvert le samedi")) }
        val before = bounds(note())
        press(button("More fields"))
        compose.onNodeWithText("Title (Dr, Mrs)").assertExists()
        note().assertTopPositionInRootIsEqualTo(before.top, 1.dp)
    }

    @Test
    fun aCardTurnedOffKeepsTheDrawingInPlace() {
        var done by mutableStateOf(false)
        setContent { NfcSwitchStep(turnOn = false, done = done, title = "NFC is off", action = "Turn off NFC" to {}, modifier = Modifier.fillMaxSize(), other = "Leave it on" to {}) }
        val before = bounds(compose.onNodeWithText("NFC is off"))
        done = true
        settle()
        compose.onNodeWithText("NFC is off").assertTopPositionInRootIsEqualTo(before.top)
        assertTrue(!shows("Leave it on"))
    }

    @Test
    fun tidyUpHasItsAccountRowsAtOnce() {
        // One account app that syncs both ways, so the accounts are read from the store too (as PagesBehaviourTest sets it).
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        val book = Robolectric.setupContentProvider(Held::class.java, ContactsContract.AUTHORITY)
        val store = GlobalContext.get().get<ContactStore>()
        store.refresh()
        until { store.lastAccounts.isNotEmpty() }
        // From here the store answers no more: what the page shows, it had at once.
        book.holding = true
        setContent { TidyScreen(onBack = {}, onOpen = {}, onTrash = {}, onUndo = {}, onScan = {}, onTap = {}, onCard = {}, onLabel = {}, onImport = {}, onImportText = {}, everyone = People.everyone, labels = emptyList()) }
        val shown = shows("This phone")
        book.gate.countDown()
        assertTrue(shown)
    }

    @Test
    fun aStepOpensDownwards() {
        setContent { Box(Modifier.fillMaxSize()) { FirstImport(PaddingValues(0.dp), onImportFile = {}, onImportSim = {}) } }
        val sim = bounds(compose.onNodeWithText("From the SIM card"))
        val step = bounds(button("Android, Google Contacts"))
        press(button("Android, Google Contacts"))
        compose.onNodeWithText("Fix & manage").assertExists()
        compose.onNodeWithText("From the SIM card").assertTopPositionInRootIsEqualTo(sim.top)
        button("Android, Google Contacts").assertTopPositionInRootIsEqualTo(step.top)
    }

    @Test
    fun theDownloadBarTakesTheButtonsPlace() {
        setContent { CardScanScreen(onBack = {}, onDetails = {}, fetch = { _, _ -> awaitCancellation() }) }
        val before = bounds(compose.onNodeWithText("Read business cards"))
        press(button("Get it"))
        assertTrue(!shows("Get it"))
        compose.onNodeWithText("Read business cards").assertTopPositionInRootIsEqualTo(before.top)
    }

    @Test
    fun theReadyPicturesKeepOneHeight() {
        setContent { PictureChoice(onPhotos = {}, onPicked = {}, onDismiss = {}) }
        val before = bounds(button("Close"))
        press(button("Patterns"))
        button("Close").assertTopPositionInRootIsEqualTo(before.top)
    }

    @Test
    fun pureBlackLeavingMovesNoTileBeforeIt() {
        setContent { SettingsScreen(onBack = {}) }
        press(button("Appearance"))
        val before = bounds(button("Theme"))
        GlobalContext.get().get<SettingsStore>().update { it.copy(themeMode = ThemeMode.LIGHT) }
        settle()
        assertTrue(!shows("Pure black"))
        button("Theme").assertTopPositionInRootIsEqualTo(before.top)
        button("Theme").assertLeftPositionInRootIsEqualTo(before.left)
    }

    // Without Store the app updates itself, so Updates shows: it stands after the tiles that stay (Robolectric has no
    // hasSigningCertificate, so no Store can be seen here to show and hide it). Their places read as androidx's tests do:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/BoundsAssertions.kt#getUnclippedBoundsInRoot
    @Test
    fun updatesStandsAfterTheTilesThatStay() {
        setContent { SettingsScreen(onBack = {}) }
        press(button("About"))
        val source = bounds(button("Source code"))
        val updates = bounds(button("Updates"))
        assertTrue("$updates before $source", updates.top > source.top || updates.top == source.top && updates.left > source.left)
    }

    private fun app() {
        GlobalContext.get().get<SettingsStore>().update { it.copy(welcomeSeen = true) }
        setContent { ContactsApp(start = Routes.LIST) }
    }

    @Test
    fun theUndoPillStaysAboveTheDock() {
        app()
        GlobalContext.get().get<UndoState>().show("Merged into one", null)
        settle()
        val pill = bounds(compose.onNodeWithText("Merged into one")).bottom
        assertTrue("$pill of ${height()}", pill <= height() - 80.dp)
    }

    // Dialer's people door as MaterialSizesTest's Calls answers it, its answers held by the start signal as Held's.
    // https://developer.android.com/reference/java/util/concurrent/CountDownLatch
    class HeldDoor : EditorFormTest.Writes() {
        @Volatile var gate = CountDownLatch(1)
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            gate.await(10, TimeUnit.SECONDS)
            return MaterialSizesTest.Calls().call(method, arg, extras)
        }
    }

    // For you has every section at its first frame of rows and nothing moves after, coming back to it too. The places
    // are androidx's own bounds, as above:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-test/src/commonMain/kotlin/androidx/compose/ui/test/BoundsAssertions.kt#getUnclippedBoundsInRoot
    @Test
    fun forYouComesWholeAndStays() {
        val pm = shadowOf(compose.activity.packageManager)
        val ours = Signature("0102")
        pm.getInternalMutablePackageInfo(compose.activity.packageName).signatures = arrayOf(ours)
        pm.installPackage(PackageInfo().apply {
            packageName = "com.yaz.dialer"
            signatures = arrayOf(ours)
        })
        pm.addOrUpdateProvider(ProviderInfo().apply {
            packageName = "com.yaz.dialer"
            authority = "com.yaz.dialer.people"
            name = "com.yaz.dialer.core.people.PeopleDoor"
        })
        val door = Robolectric.setupContentProvider(HeldDoor::class.java, "com.yaz.dialer.people")
        val people = People.everyone.map { if (it.id == People.company.id) it.copy(look = Look(every = 1)) else it }
        val titles = listOf("Keep in touch", "9 calls and messages lately", "Talked with or added lately")
        val page: @Composable () -> Unit = { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = people) }
        fun whole() = titles.all { shows(it) }
        fun places() = titles.map { bounds(compose.onNodeWithText(it)).top }

        setContent(page)
        assertTrue("Rows before their sections", !shows("My card") || whole())
        door.gate.countDown()
        repeat(200) {
            if (!shows("My card")) {
                Thread.sleep(10)
                compose.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idle()
            }
        }
        assertTrue("First rows without a section", whole())
        val first = places()
        settle()
        assertTrue("Moved: $first then ${places()}", first == places())

        // Coming back, the door held again: the last delivery is there before any new one.
        door.gate = CountDownLatch(1)
        compose.activity.setContent { }
        settle()
        setContent(page)
        assertTrue("Back without a section", shows("My card") && whole())
        assertTrue("Back elsewhere: $first then ${places()}", first == places())
        door.gate.countDown()
    }

    private fun addButton() = bounds(compose.onNodeWithContentDescription("New contact"))

    @Test
    fun theAddButtonLeavesTheLettersFree() {
        app()
        val right = addButton().right
        val width = compose.onRoot().getUnclippedBoundsInRoot().right
        assertTrue("$right of $width", right <= width - 40.dp + 1.dp)
    }

    @Test
    fun sideBySideTheAddButtonStaysOverTheList() {
        RuntimeEnvironment.setQualifiers("w1280dp-h800dp-320dpi")
        app()
        val right = addButton().right
        val width = compose.onRoot().getUnclippedBoundsInRoot().right
        assertTrue("$right of $width", right <= width * 0.42f)
    }

    // The reading data, there as the fetch leaves it: each file at its pinned size.
    private fun dataThere() {
        val folder = File(compose.activity.filesDir, "ocr/tessdata").apply { mkdirs() }
        OcrModels.wanted().forEach { pin -> RandomAccessFile(File(folder, "${pin.code}.traineddata"), "rw").use { it.setLength(pin.bytes) } }
    }

    private fun colourOf(text: String): Color {
        val laid = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
        return laid.first().layoutInput.style.color
    }

    @Test
    fun withNoPictureYetTheCardHintIsInTheSchemesColours() {
        dataThere()
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.CAMERA)
        setContent { CardScanScreen(onBack = {}, onDetails = {}) }
        assertNotEquals(Color.White, colourOf("Fit the card in the frame"))
        dispatchApplyWindowInsets()
        val tile = bounds(button("From photos")).bottom
        assertTrue("$tile of ${height()}", tile <= height() - 48.dp)
    }

    @Test
    fun withNoPictureYetTheCodeHintIsInTheSchemesColours() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.CAMERA)
        setContent { ScanScreen(onBack = {}, onCard = {}) }
        assertNotEquals(Color.White, colourOf("Point at their QR code"))
        dispatchApplyWindowInsets()
        val hint = bounds(compose.onNodeWithText("Point at their QR code")).bottom
        assertTrue("$hint of ${height()}", hint <= height() - 48.dp)
    }

    @Test
    fun aRefusedCameraIsSaidOnTheCardPageAsOnScan() {
        dataThere()
        setContent { CardScanScreen(onBack = {}, onDetails = {}) }
        compose.onNodeWithText("Camera not allowed").assertExists()
        compose.onNodeWithText("Allow the camera").assertExists()
        compose.onNodeWithText("From photos").assertExists()
        assertTrue(!shows("Fit the card in the frame"))
    }
}
