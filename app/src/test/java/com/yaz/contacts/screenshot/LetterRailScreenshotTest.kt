package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.activity.compose.setContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.list.LetterRail
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The All tab with a person for every letter, the rail holding the 26 letters, the Arabic one and # (requests.md
 * point 7): whole on a tall phone, letters hidden by halves from the middle on a tablet, at 200 %, at 360 dp and on a
 * short phone; a finger held on the short phone's rail. Drawn as ListScreenshotTest draws the list, after Frontr's
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 * The rail's actions read as Compose's testing guide reads a node's semantics
 * (https://developer.android.com/develop/ui/compose/testing/apis).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class LetterRailScreenshotTest : ScreenshotBase() {

    private val az = ('A'..'Z').map { it.toString() }

    private fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val list: @Composable () -> Unit = {
        ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet)
    }

    @Test
    fun everyLetter() {
        allowContacts()
        capture("list_rail", body = list)
    }

    @Test
    fun everyLetterEdge() {
        allowContacts()
        captureEdge("list_rail", body = list)
    }

    @Test
    fun everyLetterShort() {
        allowContacts()
        captureShort("list_rail", body = list)
    }

    // A finger held a tenth of the way down the short rail: the letter it chose large beside it, the nearest shown bold.
    @Test
    fun heldShort() {
        allowContacts()
        captureShort("list_rail_held", interact = {
            compose.onNodeWithContentDescription("Jump to a letter").performTouchInput {
                if (currentPosition() != null) up()
                down(Offset(centerX, height * 0.1f))
            }
        }, body = list)
    }

    // A jump to M on the short phone (requests.md point 9): the heading lands whole under the search pill, its top at
    // or below the pill's bottom (the field's bottom and the 14 dp under it inside the pill, SearchPill.kt), read as
    // Compose's testing guide reads a node's bounds (https://developer.android.com/develop/ui/compose/testing/apis).
    @Test
    fun jumpShort() {
        allowContacts()
        captureShort("list_rail_jump", interact = {
            val rail = compose.onNodeWithContentDescription("Jump to a letter").fetchSemanticsNode()
            compose.runOnUiThread { rail.config[SemanticsActions.CustomActions].first { it.label == "M" }.action() }
            compose.waitForIdle()
            // The heading is the one node whose only text is "M" on the page shown (the pager keeps For you and Favorites
            // beside it, a face's letter merges into its line); the rail's letters are left out.
            val notRail = hasContentDescription("Jump to a letter")
            val onlyM = SemanticsMatcher("only the text M") { node -> node.config.getOrNull(SemanticsProperties.Text)?.map { it.text } == listOf("M") }
            val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
            val heading = compose.onAllNodes(onlyM and !hasAnyAncestor(notRail)).fetchSemanticsNodes()
                .map { it.boundsInRoot }.single { it.left >= 0f && it.left < width }
            val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
            val pillBottom = field.bottom + with(compose.density) { 14.dp.toPx() }
            assertTrue("heading at ${heading.top}, pill ends at $pillBottom", heading.top >= pillBottom)
        }, body = list)
    }

    // Letters hidden on a short rail leave no mark: no node of the drawn rail says a middle dot. The nodes are found as
    // Compose's testing guide finds them, in the unmerged tree (https://developer.android.com/develop/ui/compose/testing/apis).
    @Test
    fun noMiddleDotOnTheRail() {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                LetterRail(letters = az, onLetter = {}, modifier = Modifier.height(300.dp))
            }
        }
        compose.waitForIdle()
        assertEquals("Not shortened", 0, compose.onAllNodesWithText("B").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("·", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // TalkBack: a rail of 300 dp shows A, E, I, M, N, R, V and Z, and still offers every letter as an action, which
    // jumps to it.
    @Test
    fun everyLetterForTalkBack() {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        val jumped = mutableListOf<String>()
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                LetterRail(letters = az, onLetter = { jumped += it }, modifier = Modifier.height(300.dp))
            }
        }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("B").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("E").fetchSemanticsNodes().size)
        val rail = compose.onNodeWithContentDescription("Jump to a letter").fetchSemanticsNode()
        val actions = rail.config[SemanticsActions.CustomActions]
        assertEquals(az, actions.map { it.label })
        compose.runOnUiThread { actions.first { it.label == "B" }.action() }
        assertEquals(listOf("B"), jumped)
    }
}
