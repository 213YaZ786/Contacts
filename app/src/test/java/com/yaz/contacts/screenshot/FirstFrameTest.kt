package com.yaz.contacts.screenshot

import android.Manifest
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.yaz.contacts.core.contacts.Group
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.feature.tidy.LabelScreen
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.checkScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Each page built on the kit's FloatingFrame at its FIRST frame: the test clock is stopped before the content is set,
 * so no frame of Compose runs after the first layout (a state written by onSizeChanged would wait for one), and the
 * layout is asserted, not only pictured: the topmost row of the page starts at or below the bottom of its top. Then the
 * same once settled. The list's three tabs are laid out side by side in the pager from the first frame (all three kept
 * alive), so each is read in its own third of the pager. Then a label whose title takes three lines at 200 % and on a
 * 360 dp phone, its rows clear of the title. The clock held as Compose's testing guide stops it to look at a frame
 * (ComposeTestRule.mainClock, autoAdvance off, https://developer.android.com/develop/ui/compose/testing/synchronization),
 * the bounds read as that guide reads a node's (SemanticsNode.positionInRoot).
 * not ported: ScreenshotBase's devices, night and plain loops (one phone by day is the case that showed the fault).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class FirstFrameTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // The page drawn with the clock stopped: only the first composition and the first layout have run. The frame is
    // ScreenshotBase's (AppSurface's theme, look, ground and readable column).
    private fun firstFrame(qualifiers: String = "w411dp-h914dp-420dpi", fontScale: Float = 1f, body: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = false, dynamicColor = false) {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                            ReadableScroll { body() }
                        }
                    }
                }
            }
        }
    }

    // Read in the merged tree, where a title's heading and its text are one node.
    private fun bottomOf(matchers: List<SemanticsMatcher>): Float =
        matchers.flatMap { compose.onAllNodes(it).fetchSemanticsNodes() }
            .filter { it.size.height > 0 }
            .maxOf { it.positionInRoot.y + it.size.height }

    // The top of the highest of the rows named whose left edge lies in [page]'s third of the pager (page 1 on the window,
    // 0 to its start, 2 to its end). Read unclipped (positionInRoot): boundsInRoot clips an off-screen page to nothing.
    // A heading is the page's title, not a row (a label named after a person matches that person's name).
    private fun firstRowTop(rows: List<SemanticsMatcher>, page: Int = 1): Float {
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val from = (page - 1) * width
        return rows.flatMap { compose.onAllNodes(it and !SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).fetchSemanticsNodes() }
            .filter { it.positionInRoot.x >= from && it.positionInRoot.x < from + width && it.size.height > 0 }
            .minOf { it.positionInRoot.y }
    }

    // [aside] is the top of the pages beside the one in view, when it is not the same as its own.
    private fun assertClear(moment: String, header: List<SemanticsMatcher>, pages: Map<Int, List<SemanticsMatcher>>, aside: List<SemanticsMatcher> = header) {
        pages.forEach { (page, rows) ->
            val bottom = bottomOf(if (page == 1) header else aside)
            val first = firstRowTop(rows, page)
            println("FirstFrameTest $moment page $page: first row top $first, top's bottom $bottom")
            assertTrue("$moment, page $page: the first row's top $first is above the top's bottom $bottom", first >= bottom)
        }
    }

    private fun check(name: String, header: List<SemanticsMatcher>, pages: Map<Int, List<SemanticsMatcher>>, aside: List<SemanticsMatcher> = header) {
        assertClear("first frame", header, pages, aside)
        val path = "src/test/screenshots/${name}_first_frame.png"
        compose.onRoot().captureRoboImage(path)
        checkScreen(path)
        compose.mainClock.advanceTimeBy(500L)
        assertClear("settled", header, pages, aside)
        compose.mainClock.autoAdvance = true
    }

    private val names = listOf(
        "Marie-Christine", "يوسف", "Joëlle", "Bob", "Wolfeschlegel", "Valentina", "Kenji", "Amazigh", "Sofia", "Lukas"
    ).map { hasText(it, substring = true) }

    // The list's top: its Settings button, and on All the search field under it.
    private val sideTop = listOf(hasContentDescription("Settings"))
    private val listTop = sideTop + hasSetTextAction()

    // For you (page 0) opens on My card, All (page 1) on the people, Favorites (page 2) on the starred ones' cards. The
    // two beside All start under its buttons, its search bar being All's (TabSearchTest holds where).
    @Test
    fun tabs() {
        firstFrame { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone) }
        check("list", listTop, mapOf(0 to names + hasText("My card"), 1 to names, 2 to names), aside = sideTop)
    }

    // Settings: its bare title, then the sections' rows.
    @Test
    fun settings() {
        firstFrame { SettingsScreen(onBack = {}) }
        val sections = listOf("Contacts", "Privacy", "Appearance", "About").map { hasText(it) }
        check("settings", listOf(hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)), mapOf(1 to sections))
    }

    // A label named with the longest name: its title takes three lines at 200 % and on a 360 dp phone, and the people
    // of the label start under it, first frame and settled.
    private val longTitle = Group(id = 3, title = "Marie-Christine Delacroix-Beaumont de la Tour-d'Auvergne", account = "", count = 5)
    private val longLabel: @Composable () -> Unit = {
        LabelScreen(
            id = 3, onBack = {}, onOpen = {},
            everyone = People.everyone.map { if (it.id in setOf(1L, 2L, 4L, 8L, 13L)) it.copy(groups = setOf(3L)) else it },
            labels = People.labels + longTitle
        )
    }
    private val labelTitle = listOf(hasText(longTitle.title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    @Test
    fun longTitleFont200() {
        try {
            firstFrame(fontScale = 2f, body = longLabel)
            check("label_long_title_font200", labelTitle, mapOf(1 to names))
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    fun longTitleNarrow() {
        firstFrame(qualifiers = "w360dp-h760dp-xhdpi", body = longLabel)
        check("label_long_title_narrow", labelTitle, mapOf(1 to names))
    }

    // The label page's pictures at rest, phone and tablet, day and night, then 200 % and 360 dp.
    @Test
    fun longTitle() = capture("label_long_title", body = longLabel)

    @Test
    fun longTitleEdge() = captureEdge("label_long_title", body = longLabel)
}
