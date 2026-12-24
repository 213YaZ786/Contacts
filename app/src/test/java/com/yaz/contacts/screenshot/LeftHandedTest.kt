package com.yaz.contacts.screenshot

import android.Manifest
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.data.settings.Settings
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.UndoPill
import com.yaz.contacts.feature.common.UndoState
import com.yaz.contacts.feature.contact.PosterScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.feature.main.WelcomeContent
import com.yaz.contacts.feature.main.rememberSetupTiles
import com.yaz.contacts.feature.settings.SettingsScreen
import com.yaz.contacts.navigation.ContactsApp
import com.yaz.contacts.navigation.MovableAddButton
import com.yaz.contacts.navigation.Routes
import com.yaz.contacts.ui.component.DockClearance
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.theme.AppSurface
import org.junit.Assert.assertEquals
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
 * Left-handed both ways (requests.md point 27): off, every thumb button where it was; on, on the left. The screens are
 * the app's own, drawn in AppSurface, so what is read is the store's setting reaching them as in the app. A button's
 * side is read from its place and size in the root, as androidx's Scaffold tests read their button's by FabPosition
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/androidDeviceTest/kotlin/androidx/compose/material3/ScaffoldTest.kt#scaffold_insetsTests_FabRespectsHorizontalInsets_fabPosition_end
 * Then the list and Settings drawn with it on (ScreenshotBase).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class LeftHandedTest : ScreenshotBase() {

    @Before
    fun phone() {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        // The guide closed, so the app opens on its list.
        store().update { it.copy(welcomeSeen = true) }
    }

    private fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private fun store(): SettingsStore = GlobalContext.get().get()

    private fun leftHanded(on: Boolean) {
        store().update { it.copy(oneHandedMode = if (on) OneHandedMode.START else OneHandedMode.END) }
        compose.waitForIdle()
    }

    private fun setContent(content: @Composable () -> Unit) {
        compose.activity.setContent { compose.activity.AppSurface(content) }
        compose.waitForIdle()
    }

    private fun rootWidth() = compose.activity.resources.displayMetrics.widthPixels

    /** Where the node in view stands across the root, its middle: 0 at the left edge, 1 at the right one. */
    private fun fabPosition(matcher: SemanticsMatcher): Float {
        // The pager keeps its other pages composed off screen, to the side: their bounds in the root are empty.
        val node = compose.onAllNodes(matcher).fetchSemanticsNodes().first { !it.boundsInRoot.isEmpty }
        return (node.positionInRoot.x + node.size.width / 2f) / rootWidth()
    }

    private fun named(name: String) = hasContentDescription(name) and hasClickAction()

    private fun button(label: String) = hasText(label) and hasClickAction()

    @Test
    fun theAppsButtons() {
        allowContacts()
        setContent { ContactsApp(Routes.LIST) }
        assertTrue(fabPosition(named("New contact")) > 0.5f)
        assertTrue(fabPosition(named("Tidy up")) < 0.5f)
        assertTrue(fabPosition(named("Settings")) > 0.5f)
        leftHanded(true)
        assertTrue(fabPosition(named("New contact")) < 0.5f)
        // The kit's FloatingTop swaps the header's two buttons, as in Dialer.
        assertTrue(fabPosition(named("Tidy up")) > 0.5f)
        assertTrue(fabPosition(named("Settings")) < 0.5f)
    }

    @Test
    fun theLetterRailAndTheRowsRoom() {
        allowContacts()
        setContent { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet) }
        // The first row of the list in view.
        val row = hasText("Amazigh Ait Ali", substring = true) and hasClickAction()
        fun rowStart() = compose.onAllNodes(row).fetchSemanticsNodes().first { !it.boundsInRoot.isEmpty }.positionInRoot.x
        val rail = hasContentDescription("Jump to a letter")
        assertTrue(fabPosition(rail) > 0.5f)
        val before = rowStart()
        leftHanded(true)
        assertTrue(fabPosition(rail) < 0.5f)
        // The list makes its room on the rail's side: the rows start further from the left edge.
        assertTrue(rowStart() > before)
    }

    @Test
    fun thePagesSaveStandsOnTheThumbsSide() {
        setContent { PosterScreen(id = 1, onBack = {}, shown = People.longDetails.copy(look = Look())) }
        assertTrue(fabPosition(button("Save")) > fabPosition(button("Cancel")))
        leftHanded(true)
        assertTrue(fabPosition(button("Save")) < fabPosition(button("Cancel")))
    }

    @Test
    fun theChoosingRowsDone() {
        allowContacts()
        setContent { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone, chosenAtFirst = listOf(1L, 2L)) }
        assertTrue(fabPosition(button("Done")) > 0.5f)
        leftHanded(true)
        assertTrue(fabPosition(button("Done")) < 0.5f)
    }

    @Test
    fun theSetupCardsAllow() {
        setContent { ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone) }
        assertTrue(fabPosition(button("Allow")) > fabPosition(button("Don't allow")))
        leftHanded(true)
        assertTrue(fabPosition(button("Allow")) < fabPosition(button("Don't allow")))
    }

    @Test
    fun theUndoPillsButton() {
        val undo = UndoState()
        // The pill leaves by itself after five seconds, so the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.activity.setContent { compose.activity.AppSurface { Box(Modifier.fillMaxSize()) { UndoPill(undo) } } }
        compose.runOnUiThread { undo.show("Deleted") {} }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(fabPosition(button("Undo")) > fabPosition(hasText("Deleted")))
        store().update { it.copy(oneHandedMode = OneHandedMode.START) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(fabPosition(button("Undo")) < fabPosition(hasText("Deleted")))
    }

    // A tap, then what it changed read, as androidx's ClickableTest does:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidDeviceTest/kotlin/androidx/compose/foundation/ClickableTest.kt#click
    @Test
    fun click_leftHandedTileInSettings() {
        assertEquals(OneHandedMode.END, Settings().oneHandedMode)
        setContent { SettingsScreen(onBack = {}) }
        compose.onAllNodes(hasText("Appearance")).onFirst().performClick()
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription("Left-handed") or hasText("Left-handed")).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(OneHandedMode.START, store().current.oneHandedMode)
    }

    // The same tap on the guide's tile:
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidDeviceTest/kotlin/androidx/compose/foundation/ClickableTest.kt#click
    @Test
    fun click_leftHandedTileInTheGuide() {
        // The guide's mark moves for ever: the clock held, as WelcomeScreenshotTest draws it.
        compose.mainClock.autoAdvance = false
        compose.activity.setContent { compose.activity.AppSurface { WelcomeContent(rememberSetupTiles(), reopened = true, onStart = {}) } }
        compose.mainClock.advanceTimeBy(1000)
        compose.onAllNodes(hasContentDescription("Left-handed")).onFirst().assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(OneHandedMode.START, store().current.oneHandedMode)
    }

    // The list with its rail and the add button over it, and Settings' Appearance, with Left-handed on.
    @Test
    fun picturesOfTheList() {
        allowContacts()
        capture("list_left") {
            CompositionLocalProvider(LocalLeftHanded provides true) {
                Box(Modifier.fillMaxSize()) {
                    ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.alphabet)
                    MovableAddButton(onClick = {}, above = DockClearance)
                }
            }
        }
    }

    @Test
    fun picturesOfSettings() {
        leftHanded(true)
        capture("settings_appearance_left", interact = { compose.onAllNodes(hasText("Appearance")).onFirst().performClick() }) {
            CompositionLocalProvider(LocalLeftHanded provides true) { SettingsScreen(onBack = {}) }
        }
    }
}
