package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.feature.common.ListHeading
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.contact.InfoRow
import com.yaz.contacts.feature.contact.InfoZone
import com.yaz.contacts.feature.contact.MonogramDialog
import com.yaz.contacts.feature.contact.PERSON_COLOURS
import com.yaz.contacts.feature.contact.PERSON_COLOUR_DESCRIPTIONS
import com.yaz.contacts.feature.contact.Poster
import com.yaz.contacts.feature.contact.PosterScreen
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.edit.PictureChoice
import com.yaz.contacts.feature.list.BirthdayCardShown
import com.yaz.contacts.ui.component.CARD_CONTENT_START
import com.yaz.contacts.ui.component.CARD_WORDS_START
import com.yaz.contacts.ui.component.ItemLeadingAvatarSize
import com.yaz.contacts.feature.list.KeepInTouch
import com.yaz.contacts.feature.list.LetterRail
import com.yaz.contacts.feature.list.TalkedOften
import com.yaz.contacts.feature.main.TabFrame
import com.yaz.contacts.feature.nfc.NfcSwitchStep
import com.yaz.contacts.feature.nfc.TapScreen
import com.yaz.contacts.feature.pick.ChooseScreen
import com.yaz.contacts.feature.pick.ImportScreen
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.feature.tidy.TrashScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AppTheme
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowDialog

/**
 * Material's sizes read on the real pages: 48 dp targets, ButtonDefaults' icons, Badge's badges, headings on their
 * rows' line, and pages that measure what they hold and scroll in a short window. Driven as PagesBehaviourTest drives a
 * page through the compose rule (https://developer.android.com/develop/ui/compose/testing/apis): set, act, measure.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialSizesTest : ScreenshotBase() {

    /** Dialer's people door as it answers: each number last talked with a month ago, one number often, not saved. */
    class Calls : ContentProvider() {
        override fun onCreate() = true
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? = when (method) {
            "last" -> Bundle().apply { putLongArray("at", LongArray(extras?.getStringArrayList("numbers")?.size ?: 0) { FIXED_NOW - 30L * 24 * 3600 * 1000 }) }
            "frequent" -> Bundle().apply {
                putStringArrayList("numbers", arrayListOf("+33655555555"))
                putIntArray("counts", intArrayOf(9))
            }
            else -> null
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private fun show(content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
                }
            }
        }
        settle()
    }

    // As PagesBehaviourTest's settle: the clock moved by hand, a dialog's window measured by Compose's test hook.
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            val dialog = ShadowDialog.getLatestDialog()?.window?.decorView?.findViewById<ViewGroup>(android.R.id.content)
            ((dialog?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? androidx.compose.ui.platform.ViewRootForTest)?.measureAndLayoutForTest()
        }
    }

    // What works off the main thread is waited for, two seconds at most.
    private fun until(matcher: SemanticsMatcher) {
        repeat(40) {
            if (compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(50)
                settle()
            }
        }
        assertTrue("Still waiting", compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty())
    }

    private fun dp(px: Float) = px / compose.activity.resources.displayMetrics.density

    private fun dp(px: Int) = dp(px.toFloat())

    private fun button(label: String) = hasText(label, substring = true) and hasClickAction()

    private fun left(matcher: SemanticsMatcher, unmerged: Boolean = false) =
        compose.onNode(matcher, useUnmergedTree = unmerged).fetchSemanticsNode().positionInRoot.x

    private fun tall(matcher: SemanticsMatcher) {
        val height = dp(compose.onNode(matcher).fetchSemanticsNode().size.height)
        assertTrue("$height dp", height >= 47.5f)
    }

    // Scrolled to, the whole of it is in the window. The scroll is asked of what holds the node and the clock moved by
    // hand, as performScrollTo needs a clock running by itself, which the pages' own animations never leave idle.
    private fun reached(node: SemanticsNodeInteraction) {
        val target = node.fetchSemanticsNode()
        var holder = target.parent
        while (holder != null && SemanticsActions.ScrollBy !in holder.config) holder = holder.parent
        assertTrue("Nothing scrolls", holder != null)
        val window = holder!!.boundsInRoot
        val top = target.positionInRoot.y
        val bottom = top + target.size.height
        val by = if (bottom > window.bottom) bottom - window.bottom else if (top < window.top) top - window.top else 0f
        if (by != 0f) compose.runOnUiThread { holder.config[SemanticsActions.ScrollBy].action!!.invoke(0f, by) }
        settle()
        val found = node.fetchSemanticsNode()
        assertEquals(found.size.height.toFloat(), found.boundsInRoot.height, 1f)
    }

    @Test
    fun theLetterRailTakesA48DpTarget() {
        val jumped = mutableListOf<String>()
        show { Box(Modifier.height(500.dp)) { LetterRail(letters = ('A'..'Z').map { it.toString() }, onLetter = { jumped += it }) } }
        val rail = compose.onNodeWithContentDescription("Jump to a letter")
        val width = dp(rail.fetchSemanticsNode().size.width)
        assertTrue("$width dp", width >= 47.5f)
        // At the target's own edge, beside the chip.
        rail.performTouchInput {
            down(Offset(1f, height * 0.5f))
            up()
        }
        settle()
        assertEquals(1, jumped.size)
    }

    @Test
    @Config(qualifiers = "w360dp-h760dp-xhdpi")
    fun thePosterColoursTake48DpAndTheChosenOneReads() {
        show { PosterScreen(id = 1, onBack = {}, shown = People.longDetails) }
        val swatches = compose.onAllNodes(isSelectable()).fetchSemanticsNodes()
        assertEquals(PERSON_COLOURS.size, swatches.size)
        swatches.forEach { assertTrue("${dp(it.size.width)} x ${dp(it.size.height)} dp", dp(it.size.width) >= 47.5f && dp(it.size.height) >= 47.5f) }
        // Yellow chosen: its mark is black, as contrast() says, never white on a light colour.
        val yellow = compose.onNodeWithContentDescription("Yellow")
        yellow.performScrollTo()
        yellow.performClick()
        settle()
        val drawn = yellow.captureToImage()
        assertEquals(Color.Black, drawn.toPixelMap()[drawn.width / 2, drawn.height / 2])
    }

    // The monogram dialog's swatches in a narrow phone's dialog, each at least the minimum touch target:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/InteractiveComponentSizeTest.kt#minimumInteractiveComponentSize_applyWhenSmallerThanMinSize
    // not ported: createComposeRule, testTag, onNodeWithTag (in app/src/test/java/com/yaz/contacts/screenshot/MaterialSizesTest.kt#show)
    @Test
    @Config(qualifiers = "w360dp-h760dp-xhdpi")
    fun theMonogramColoursTake48Dp() {
        var minTouchTargetSize: DpSize = DpSize.Unspecified
        show {
            minTouchTargetSize = LocalViewConfiguration.current.minimumTouchTargetSize
            MonogramDialog("Marie Martin", Look(), onDismiss = {}, onPick = {})
        }
        val swatches = compose.onAllNodes(isSelectable())
        repeat(PERSON_COLOURS.size) {
            swatches[it].assertWidthIsAtLeast(minTouchTargetSize.width).assertHeightIsAtLeast(minTouchTargetSize.height)
        }
    }

    // Each swatch said by its colour's name and the chosen one as selected, in the dialog and on the poster:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidDeviceTest/kotlin/androidx/compose/foundation/selection/SelectableTest.kt#selectable_defaultClicks
    @Test
    fun theMonogramColoursAreNamedAndTheChosenOneSelected() {
        show { MonogramDialog("Marie Martin", Look(), onDismiss = {}, onPick = {}) }
        namedAndSelectable()
    }

    @Test
    fun thePosterColoursAreNamedAndTheChosenOneSelected() {
        show { PosterScreen(id = 1, onBack = {}, shown = People.longDetails) }
        namedAndSelectable()
    }

    private fun namedAndSelectable() {
        assertEquals(PERSON_COLOURS.size, PERSON_COLOUR_DESCRIPTIONS.toSet().size)
        PERSON_COLOUR_DESCRIPTIONS.forEach { compose.onNodeWithContentDescription(it).assert(isSelectable()) }
        val wallpaper = compose.onNodeWithContentDescription("Wallpaper colour")
        val red = compose.onNodeWithContentDescription("Red")
        wallpaper.assertIsSelected()
        red.assertIsNotSelected().performScrollTo().performClick()
        settle()
        red.assertIsSelected()
        wallpaper.assertIsNotSelected()
    }

    @Test
    fun theTitlePillTakes48DpAndTheDotIsMaterialsSmallBadge() {
        show { TabFrame(title = "Favorites", onOpenSettings = {}, onTitle = {}, onOpenTidy = {}, tidyWaiting = true) {} }
        tall(button("Favorites"))
        val dot = compose.onNodeWithTag("tidy-dot", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(6f, dp(dot.size.width), 0.5f)
        assertEquals(6f, dp(dot.size.height), 0.5f)
    }

    private fun twoAccounts() {
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        Robolectric.setupContentProvider(PagesBehaviourTest.Book::class.java, ContactsContract.AUTHORITY)
    }

    @Test
    fun savedInTakes48Dp() {
        twoAccounts()
        show { EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {}) }
        until(button("Saved in"))
        tall(button("Saved in"))
    }

    @Test
    fun saveInTakes48Dp() {
        twoAccounts()
        show { ImportScreen(source = null, text = People.cards, onClose = {}, onDone = {}, reading = EmptyCoroutineContext) }
        until(button("Save in"))
        tall(button("Save in"))
    }

    @Test
    fun theEditorsPhotoBadgeIsMaterialsLargeBadge() {
        show { EditorScreen(contactId = 1, prefill = null, onClose = {}, onSaved = {}, shown = People.longDetails) }
        val badge = compose.onNodeWithTag("photo-badge", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(16f, dp(badge.size.height), 0.5f)
    }

    // What a button holds before its words and not after them: the icon and the space to the words.
    private fun beforeTheWords(label: String): Float {
        val button = compose.onNode(button(label)).fetchSemanticsNode().boundsInRoot
        val words = compose.onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return dp((words.left - button.left) - (button.right - words.right))
    }

    // ButtonDefaults.IconSize, 18 dp, and IconSpacing, 8 dp.
    @Test
    fun theTrashsButtonIconIsMaterials() {
        show { TrashScreen(onBack = {}, onRestored = {}, shown = People.trash.take(1)) }
        assertEquals(26f, beforeTheWords("Empty the trash"), 1f)
    }

    @Test
    fun theEditorsButtonIconIsMaterials() {
        show { EditorScreen(contactId = null, prefill = null, onClose = {}, onSaved = {}) }
        assertEquals(26f, beforeTheWords("Scan a business card"), 1f)
    }

    @Test
    fun thePictureChoicesButtonIconIsMaterials() {
        show { PictureChoice(onPhotos = {}, onPicked = {}, onDismiss = {}) }
        assertEquals(26f, beforeTheWords("From your photos"), 1f)
    }

    @Test
    fun aLongNameOnThePosterIsWholeAndNeverUnder14Sp() {
        // One long word on a narrow poster, then many words on a tablet's.
        listOf(Triple(People.longWord.name, 160, 340), Triple(People.longDetails.display, 215, 345)).forEach { (shown, wide, high) ->
            show { Poster(shown, null, Look(), Modifier.width(wide.dp).height(high.dp).testTag("poster")) }
            val name = compose.onNodeWithText(shown).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            name.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            val layout = layouts.single()
            assertTrue("${layout.layoutInput.style.fontSize}", layout.layoutInput.style.fontSize.value >= 14f)
            assertFalse("$shown is cut", layout.hasVisualOverflow)
            val poster = compose.onNodeWithTag("poster").fetchSemanticsNode()
            assertTrue(name.positionInRoot.y + name.size.height <= poster.positionInRoot.y + poster.size.height)
        }
    }

    // A monogram's middle on the poster's, under a short name. Set, find by text, measure, as
    // https://developer.android.com/develop/ui/compose/testing/apis
    @Test
    fun aPostersMonogramStandsInItsMiddle() {
        show { Poster("Bob", null, Look(), Modifier.width(200.dp).height(440.dp)) }
        val monogram = compose.onNodeWithText("B").fetchSemanticsNode()
        assertEquals(220f, dp(monogram.positionInRoot.y + monogram.size.height / 2f), 4f)
    }

    // A long name at 200 % on a tablet's poster: the monogram under it and inside the poster.
    // https://developer.android.com/develop/ui/compose/testing/apis
    @Test
    @Config(fontScale = 2f)
    fun aPostersMonogramNeverCrossesALongName() {
        show { Poster(People.longDetails.display, null, Look(), Modifier.width(215.dp).height(345.dp)) }
        val name = compose.onNodeWithText(People.longDetails.display).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        name.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        assertFalse("Cut", layouts.single().hasVisualOverflow)
        val monogram = compose.onNodeWithText("MD").fetchSemanticsNode()
        assertTrue(name.positionInRoot.y + name.size.height <= monogram.positionInRoot.y + 1f)
        val bottom = dp(monogram.positionInRoot.y + monogram.size.height)
        assertTrue("$bottom dp, ${dp(monogram.size.height)} high", bottom <= 346f && monogram.size.height > 0)
    }

    // The poster in the middle of the page's width. https://developer.android.com/develop/ui/compose/testing/apis
    @Test
    fun thePosterStandsInTheMiddle() {
        show { PosterScreen(id = 1, onBack = {}, shown = People.longDetails) }
        val name = compose.onNodeWithText(People.longDetails.display).fetchSemanticsNode()
        assertEquals(411f / 2f, dp(name.positionInRoot.x + name.size.width / 2f), 1f)
    }

    @Test
    fun aListsHeadingStandsOnItsRowsLine() {
        show {
            Column {
                ListHeading("Favorites")
                PersonLine(name = "Bob", photo = null, subtitle = null, starred = false, onOpen = {})
            }
        }
        assertEquals(CARD_CONTENT_START.value, dp(left(hasText("Favorites")) - left(button("Bob"))), 0.5f)
    }

    @Test
    fun aZonesHeadingStandsOnItsRowsLine() {
        show { Column { InfoZone("Email") { InfoRow(AppIcons.Edit, "a@example.org", null, onClick = {}) } } }
        assertEquals(16f, dp(left(hasText("Email")) - left(button("a@example.org"))), 0.5f)
    }

    @Test
    fun theChoosersHeadingStandsOnItsRowsLine() {
        show { ChooseScreen(adding = null, onClose = {}, onNew = {}, onExisting = {}, everyone = People.others) }
        assertEquals(CARD_CONTENT_START.value, dp(left(hasText("Someone already saved")) - left(button("Create a new contact"))), 0.5f)
    }

    // A section's heading and lines start where a person's line starts its own: ListCapsule's 12 dp in.
    @Test
    fun theCardsOfTheListStartAsAPersonsRow() {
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
        Robolectric.setupContentProvider(Calls::class.java, "com.yaz.dialer.people")
        // The sections show what For you's loader delivered, one pass before the page is set.
        kotlinx.coroutines.runBlocking { org.koin.core.context.GlobalContext.get().get<com.yaz.contacts.feature.list.FavoritesAndContactsLoader>().loadInBackground(listOf(People.company.copy(look = Look(every = 1)))) }
        show {
            Column(Modifier.width(400.dp)) {
                BirthdayCardShown(listOf(Triple(People.rawNumber, 0L, null)), {})
                KeepInTouch(listOf(People.company.copy(look = Look(every = 1))), {})
                TalkedOften(emptyList(), {})
            }
        }
        until(hasText("Keep in touch"))
        until(hasText("9 calls and messages lately"))
        val card = left(button("Bob"))
        // The heading after its icon (24 dp) and 10 dp; the words after the face (40 dp) and 12 dp.
        val heading = CARD_CONTENT_START.value + 24f + 10f
        val words = (CARD_CONTENT_START + ItemLeadingAvatarSize + CARD_WORDS_START).value
        assertEquals(heading, dp(left(hasText("Birthdays")) - card), 0.5f)
        assertEquals(words, dp(left(hasText("Bob"), unmerged = true) - card), 0.5f)
        assertEquals(heading, dp(left(hasText("Keep in touch")) - card), 0.5f)
        assertEquals(words, dp(left(hasText("Joëlle Martin"), unmerged = true) - card), 0.5f)
        assertEquals(heading, dp(left(hasText("You talk with them often")) - card), 0.5f)
        assertEquals(words, dp(left(hasText("9 calls and messages lately")) - card), 0.5f)
    }

    private fun drop() = show {
        TapScreen(give = true, own = true, me = People.longDetails, mePhoto = null, card = "BEGIN:VCARD", onBack = {}, onCard = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h640dp-420dpi", fontScale = 2f)
    fun dropsTilesAreReachedInAShortWindow() {
        drop()
        reached(compose.onNodeWithText("Give mine"))
        reached(compose.onNodeWithText("Get theirs"))
    }

    @Test
    fun theNfcStepsButtonsAreReachedInAShortWindow() {
        show { NfcSwitchStep(turnOn = false, done = false, title = "Turn NFC back off", action = "Turn off NFC" to {}, other = "Leave it on" to {}, modifier = Modifier.width(360.dp).height(240.dp)) }
        reached(compose.onNodeWithText("Turn off NFC"))
        reached(compose.onNodeWithText("Leave it on"))
    }

    // On a phone the poster takes the room its styles and colours leave: no scroll, no gap above Save.
    @Test
    fun thePosterTakesTheRoomItsChoicesLeave() {
        show { PosterScreen(id = 1, onBack = {}, shown = People.longDetails) }
        val range = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, range.maxValue(), 1f)
        val lowest = compose.onAllNodes(isSelectable()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
        val gap = dp(compose.onNode(button("Save")).fetchSemanticsNode().boundsInRoot.top - lowest)
        assertTrue("$gap dp above Save", gap >= 0f && gap <= 66f)
    }

    @Test
    @Config(qualifiers = "w411dp-h640dp-420dpi", fontScale = 2f)
    fun thePostersChoicesAreAllReachedInAShortWindow() {
        show { PosterScreen(id = 1, onBack = {}, shown = People.longDetails) }
        val colours = compose.onAllNodes(isSelectable())
        repeat(PERSON_COLOURS.size) { reached(colours[it]) }
    }

    // The sections start 16 dp under the header's row (64 dp high, 8 of them under the row), phone and tablet.
    @Test
    fun settingsSectionsStart16DpUnderTheHeadersRow() {
        // The section's row by its whole title: the tablet's detail also says "Contacts to show".
        val section = hasText("Contacts") and hasClickAction()
        show { SettingsScreen(onBack = {}) }
        assertEquals(72f, dp(compose.onNode(section).fetchSemanticsNode().positionInRoot.y), 1f)
        RuntimeEnvironment.setQualifiers("w1280dp-h800dp-320dpi")
        show { SettingsScreen(onBack = {}) }
        assertEquals(72f, dp(compose.onNode(section).fetchSemanticsNode().positionInRoot.y), 1f)
    }
}
