package com.yaz.contacts.screenshot

import android.Manifest
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.list.FavoritesAndContactsLoader
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.main.FadeProbe
import com.yaz.contacts.feature.main.TabFrame
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.SearchPill
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The search of the three tabs (requests.md point 37): All has its bar, which goes with its page; For you and Favorites
 * open theirs from a magnifier, in the title's place, as SMS's list. Driven as NothingJumpsTest drives a page, the clock
 * by hand; the pager held between two pages by its own scroll action, as Dialer's ListsSettleBehaviourTest holds it.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ListsSettleBehaviourTest.kt#held
 * https://developer.android.com/develop/ui/compose/testing/apis
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabSearchTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private fun setContent(leftHanded: Boolean = false, direction: LayoutDirection = LayoutDirection.Ltr, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalLeftHanded provides leftHanded, LocalLayoutDirection provides direction) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
                }
            }
        }
        settle()
    }

    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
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

    private fun list(leftHanded: Boolean = false, direction: LayoutDirection = LayoutDirection.Ltr) {
        setContent(leftHanded, direction) { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone) }
        // For you's sections come from a loader, off the main thread.
        until { GlobalContext.get().get<FavoritesAndContactsLoader>().loaded.value != null && lists().size == 3 }
    }

    private fun press(node: SemanticsNodeInteraction) {
        node.performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun tab(name: String) = press(compose.onAllNodes(hasContentDescription(name)).onFirst())

    private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun rect(node: SemanticsNode) = Rect(node.positionInRoot.x, node.positionInRoot.y, node.positionInRoot.x + node.size.width, node.positionInRoot.y + node.size.height)

    private fun width() = compose.onRoot().fetchSemanticsNode().size.width.toFloat()

    private val field = hasSetTextAction()
    private val magnifier = hasContentDescription("Search") and hasClickAction() and hasSetTextAction().not()

    // Whether [text] stands in the page in view: the pager keeps the two others beside it.
    private fun seen(text: String) = nodes(hasText(text, substring = true) and hasSetTextAction().not()).any { rect(it).center.x in 0f..width() && it.size.height > 0 }

    // The three pages' lists, For you's first, wherever the pager holds them.
    private fun lists() = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).sortedBy { it.positionInRoot.x }

    // Where the first row of each page stands.
    private fun tops() = lists().map { list -> list.children.filter { it.layoutInfo.isPlaced }.minOf { it.positionInRoot.y } }

    private fun scrollPager(pages: Float) {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).onFirst()
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(pages * width(), 0f) }
        settle()
    }

    private fun opensTypesAndCloses(name: String, found: String, notHere: String) {
        list()
        tab(name)
        assertTrue(
            "$name keeps a search field: ${nodes(field).map { rect(it) }}, the pages at ${lists().map { it.positionInRoot.x }}, the pager at " +
                nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).map { it.config[SemanticsProperties.HorizontalScrollAxisRange].value() },
            nodes(field).isEmpty()
        )
        val before = tops()
        val settings = rect(nodes(hasContentDescription("Settings")).single())

        press(compose.onNode(magnifier))
        compose.onNode(field).assertIsFocused()
        assertTrue("The magnifier stays beside its open search", nodes(magnifier).isEmpty())
        assertEquals("Tidy up left", 1, nodes(hasContentDescription("Tidy up", substring = true)).size)
        assertEquals("Settings moved", settings, rect(nodes(hasContentDescription("Settings")).single()))
        assertEquals("The lists moved as the search opened", before, tops())
        assertFalse("The title is still there", nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText(name)).any { it.size.height > 0 })

        compose.onNode(field).performTextReplacement(found)
        settle()
        assertTrue("$found not found", seen(found))
        // The same search as before in each tab: its own people only.
        compose.onNode(field).performTextReplacement(notHere)
        settle()
        assertTrue("$notHere is not of this tab", seen("No one found"))

        // Its cross empties it, then closes it.
        press(compose.onNodeWithContentDescription("Clear"))
        compose.onNode(field).assertIsFocused()
        press(compose.onNodeWithContentDescription("Close search"))
        assertTrue("The search is still open", nodes(field).isEmpty())
        compose.onNode(magnifier).assertExists()
        assertEquals("The lists moved as the search closed", before, tops())

        // Back empties and closes it at once, and stays on the tab.
        press(compose.onNode(magnifier))
        compose.onNode(field).performTextReplacement(found)
        settle()
        back()
        assertTrue("Back left the search open", nodes(field).isEmpty())
        assertTrue("Back left the tab", seen(name))
        assertEquals(before, tops())
        // An empty one closes the same way; the next Back goes to All, where the bar is, empty.
        press(compose.onNode(magnifier))
        back()
        assertTrue("Back left the empty search open", nodes(field).isEmpty())
        back()
        assertEquals("All without its bar", 1, nodes(field).size)
        assertTrue("All with a magnifier", nodes(magnifier).isEmpty())
        assertFalse("Back at rest is held", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun forYou() = opensTypesAndCloses("For you", found = "Wolfe", notHere = "Valentina")

    @Test
    fun favorites() = opensTypesAndCloses("Favorites", found = "Valentina", notHere = "Bob")

    // One query for the three tabs, as before: typed in All's bar, it is there in the tab's field; an empty search left
    // open does not follow to All and back.
    @Test
    fun theQueryFollowsTheTabs() {
        list()
        compose.onNode(field).performTextReplacement("Valentina")
        settle()
        tab("Favorites")
        compose.onNode(field).assertTextContains("Valentina")
        assertTrue(seen("Valentina Ivanova"))
        // Erased to nothing while typing, the field stays.
        compose.onNode(field).performTextReplacement("")
        settle()
        assertEquals("The field left as it was emptied", 1, nodes(field).size)
        tab("All")
        assertEquals(1, nodes(field).size)
        tab("Favorites")
        assertTrue("An empty search came back", nodes(field).isEmpty())
    }

    // Held between two pages and at rest on each: every page's first row stays where it is on that page, and All's bar
    // stands over All alone, as far to the side as its page.
    private fun swiped(direction: LayoutDirection, toward: Float) {
        list(direction = direction)
        val rest = tops()
        val bar = rect(nodes(field).single())
        // The pager's own scroll counts from the first page in both directions; on screen the next page is at the left
        // when read right to left.
        val sign = if (direction == LayoutDirection.Rtl) -1 else 1
        val moved = listOf(0.25f, 0.45f, 0.55f, 0.75f)
        fun held(at: Float) {
            assertEquals("Rows moved at $at toward $toward", rest, tops())
            val now = nodes(field).filter { it.size.height > 0 }.map { rect(it) }.filter { it.right > 0f && it.left < width() }
            assertTrue("No bar at $at toward $toward: $now", now.isNotEmpty())
            val offset = now.minOf { kotlin.math.abs(it.left - (bar.left - at * toward * sign * width())) }
            assertTrue("The bar is $offset px off its page at $at toward $toward", offset <= 0.05f * width())
        }
        var at = 0f
        moved.forEach { f -> scrollPager((f - at) * toward); at = f; held(f) }
        scrollPager((1f - at) * toward)
        assertEquals("Rows moved on the side tab", rest, tops())
        assertTrue("The bar is on the side tab", nodes(field).isEmpty())
        at = 1f
        moved.reversed().forEach { f -> scrollPager((f - at) * toward); at = f; held(f) }
        scrollPager(-at * toward)
        assertEquals("Rows moved back on All", rest, tops())
        assertEquals("The bar is not back", bar, rect(nodes(field).single()))
    }

    @Test
    fun swipedToForYou() = swiped(LayoutDirection.Ltr, -1f)

    @Test
    fun swipedToFavorites() = swiped(LayoutDirection.Ltr, 1f)

    @Test
    fun swipedToFavoritesRightToLeft() = swiped(LayoutDirection.Rtl, 1f)

    // For you's first card stands 12 dp under the header's row (its buttons and 8 dp), All's first row under its bar.
    @Test
    fun theSideTabsStartUnderTheHeader() {
        list()
        val density = compose.activity.resources.displayMetrics.density
        val header = rect(nodes(hasContentDescription("Settings")).single()).bottom + 8 * density
        val tops = tops()
        assertEquals("For you", 12f, (tops[0] - header) / density, 1f)
        assertEquals("Favorites", 12f, (tops[2] - header) / density, 1f)
        assertTrue("All starts at ${tops[1]}", tops[1] > rect(nodes(field).single()).bottom)
    }

    // All scrolled, Favorites at rest, the pager held between them: each page fades by its own list and under its own
    // header, All's with the bar.
    @Test
    fun eachPageFadesUnderItsOwnHeader() {
        list()
        val page = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val all = nodes(page).indexOfFirst { it.positionInRoot.x in 0f..1f }
        compose.onAllNodes(page)[all].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        settle()
        scrollPager(0.4f)
        compose.onRoot().captureToImage()
        val drawn = FadeProbe.drawn.sortedBy { it[0] }
        assertEquals("$drawn", 2, drawn.size)
        assertEquals("All's fade: $drawn", 1f, drawn[0][3], 0.001f)
        assertEquals("Favorites' fade: $drawn", 0f, drawn[1][3], 0.001f)
        assertEquals("no gap nor overlap: $drawn", drawn[0][1], drawn[1][0], 1f)
        assertTrue("The bar counts for All alone: $drawn", drawn[0][2] > drawn[1][2] + 48 * compose.activity.resources.displayMetrics.density)
    }

    // The header from one tab to the next and with the search open: one height, the title on one line and clear of the
    // magnifier, at 100 and 200 %, on a wide and a narrow phone, the title plain or opening the other views, for both hands.
    @Test
    fun theHeaderKeepsOneHeight() {
        try {
            for (qualifiers in listOf("w411dp-h914dp-420dpi", "w360dp-h760dp-xhdpi")) for (scale in listOf(1f, 2f)) for (views in listOf(false, true)) for (leftHanded in listOf(false, true)) {
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(scale)
                val at = "$qualifiers, $scale, views $views, left-handed $leftHanded"
                val tops = mutableMapOf<String, Dp>()
                for (title in listOf("For you", "Contacts", "Favorites")) for (open in listOf(false, true)) {
                    if (open && title == "Contacts") continue
                    val name = "$title${if (open) ", open" else ""}"
                    setContent(leftHanded) {
                        key(at, name) {
                            TabFrame(
                                title = title, onOpenSettings = {}, onTitle = if (views) ({}) else null, onOpenTidy = {},
                                tabTitles = listOf("For you", "Contacts", "Favorites"),
                                searchOpen = open, onSearch = if (title == "Contacts") null else ({}),
                                search = { SearchPill("", {}, hint = "Search", modifier = Modifier.fillMaxWidth(), floating = true, onClose = {}) }
                            ) { padding -> tops[name] = padding.calculateTopPadding() }
                        }
                    }
                    val settings = rect(nodes(hasContentDescription("Settings")).single())
                    val tidy = rect(nodes(hasContentDescription("Tidy up")).single())
                    assertEquals("Settings on the wrong side, $at", leftHanded, settings.left < tidy.left)
                    if (open) continue
                    val word = compose.onAllNodes(hasText(title), useUnmergedTree = true).fetchSemanticsNodes().single()
                    val results = mutableListOf<TextLayoutResult>()
                    word.config[SemanticsActions.GetTextLayoutResult].action!!(results)
                    // At 200 % on the narrow phone, in its pill, the longest name does not fit at the smallest size: it breaks.
                    if (!(views && scale == 2f && qualifiers.startsWith("w360"))) assertEquals("$title on several lines, $at", 1, results.single().lineCount)
                    // Each line as wide as its own words: the paragraph itself is laid out over all the room it was given.
                    val drawn = results.single()
                    assertFalse("$title cut below, $at", drawn.didOverflowHeight)
                    for (line in 0 until drawn.lineCount) {
                        val words = drawn.getLineRight(line) - drawn.getLineLeft(line)
                        assertTrue("$title cut, $at: $words px in ${drawn.size}", words <= drawn.size.width + 1f)
                    }
                    val shown = rect(word)
                    val search = nodes(magnifier).map { rect(it) }
                    if (title == "Contacts") assertTrue(search.isEmpty())
                    else {
                        val glass = search.single()
                        assertTrue("$title over the magnifier, $at: $shown, $glass", if (leftHanded) glass.right <= shown.left else shown.right <= glass.left)
                        assertTrue("The magnifier is not beside Settings, $at", if (leftHanded) settings.right < glass.left else glass.right < settings.left)
                    }
                    assertTrue("$title over Tidy up, $at", if (leftHanded) shown.right <= tidy.left else tidy.right <= shown.left)
                }
                assertEquals("The header changes height, $at: $tops", 1, tops.values.distinct().size)
                assertTrue(tops.values.first() > 48.dp)
            }
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    // The search open on a tab, typed and empty, drawn for the eye.
    @Test
    fun searchOpenPicture() {
        compose.mainClock.autoAdvance = true
        capture("list_favorites_search", interact = {
            compose.onAllNodes(hasContentDescription("Favorites")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.onNode(magnifier).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }) {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
        }
    }
}
