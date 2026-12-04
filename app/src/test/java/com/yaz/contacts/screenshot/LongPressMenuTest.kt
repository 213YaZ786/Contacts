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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The long press menu (requests.md point 6), on the real screens, as a finger does it: a favourite's card on the
 * Favorites tab opens the person's menu, the one of their line in All but without Select; a field row of the contact
 * page opens its own menu, built as AOSP's QuickContactActivity#onCreateContextMenu builds an entry's (Copy, Set or
 * Clear default on several phones or emails, only on a contact that can be edited) after the row's own actions.
 * Written as Frontr's FoldersScreenshotTest holds a folder (Compose's own longClick, then the menu's rows looked for):
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/FoldersScreenshotTest.kt#holdTech
 * the rows found in the menu's own window by Compose's isDialog, https://developer.android.com/develop/ui/compose/testing/interactions
 * No SMS app resolves on the JVM, so Message stays out of the menus here (Reach.canMessage).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class LongPressMenuTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // ScreenshotBase's frame: AppSurface's theme, the quiet glass look and its ground, the readable column.
    private fun show(body: @Composable () -> Unit) {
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
        compose.waitForIdle()
    }

    // A row of the open menu: the menu is a Dialog, its rows the only ones with a dialog above them.
    private fun inMenu(label: String) = compose.onNode(hasText(label) and hasAnyAncestor(isDialog()))

    // The node of [text] that takes a long press, in the page in view: the pager keeps its other pages composed beside
    // it, off screen to the side (a row below the fold is still taken: it is scrolled to before the press); the header
    // also writes the first number, but takes no long press.
    private fun shown(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val all = compose.onAllNodes(hasText(text, substring = substring) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        val i = all.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x < width && it.positionInRoot.x + it.size.width > 0f }
        return all[i]
    }

    private fun hold(node: SemanticsNodeInteraction) {
        node.performScrollTo()
        node.performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun favorites() {
        show { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone) }
        compose.onAllNodesWithContentDescription("Favorites").onFirst().performClick()
        compose.waitForIdle()
    }

    private fun page() = show { ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails) }

    @Test
    fun favoriteCardOpensThePersonsMenu() {
        favorites()
        hold(shown("Valentina Ivanova"))
        listOf("Call", "Unfavorite", "Share", "Delete").forEach { inMenu(it).assertExists() }
        inMenu("Select").assertDoesNotExist()
    }

    @Test
    fun aSecondNumberCanBecomeTheDefault() {
        page()
        hold(shown(Numbers.format(compose.activity, "+33140000000")))
        listOf("Call", "Copy", "Set default").forEach { inMenu(it).assertExists() }
        inMenu("Clear default").assertDoesNotExist()
    }

    @Test
    fun theDefaultNumberCanBeCleared() {
        page()
        hold(shown(Numbers.format(compose.activity, "+33612345678")))
        listOf("Call", "Copy", "Clear default").forEach { inMenu(it).assertExists() }
        inMenu("Set default").assertDoesNotExist()
    }

    @Test
    fun anEmailSendsAndCopies() {
        page()
        hold(shown("marie-christine.delacroix-beaumont@example.org"))
        listOf("Email", "Copy").forEach { inMenu(it).assertExists() }
        // Its only email: nothing to choose a default among.
        inMenu("Set default").assertDoesNotExist()
        inMenu("Clear default").assertDoesNotExist()
    }

    @Test
    fun anAddressOpensInMapsAndCopies() {
        page()
        hold(shown("12 rue de la Paix", substring = true))
        listOf("Open in maps", "Copy").forEach { inMenu(it).assertExists() }
        inMenu("Set default").assertDoesNotExist()
    }

    @Test
    fun aNoteOnlyCopies() {
        page()
        hold(shown("Atelier ouvert le samedi"))
        inMenu("Copy").assertExists()
        listOf("Call", "Email", "Open in maps", "Set default", "Clear default").forEach { inMenu(it).assertDoesNotExist() }
    }

    @Test
    fun aTapOpensNoMenu() {
        page()
        // A tap on a note does what it did, nothing, and opens no menu.
        shown("Atelier ouvert le samedi").performScrollTo().performClick()
        compose.waitForIdle()
        inMenu("Copy").assertDoesNotExist()
    }
}
