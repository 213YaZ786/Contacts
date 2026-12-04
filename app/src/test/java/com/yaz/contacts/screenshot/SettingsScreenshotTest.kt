package com.yaz.contacts.screenshot

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.settings.SettingsScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Settings as drawn on a phone and a tablet, by day and by night, with the settings a first run has (the store reads
 * an empty files folder). Written as Frontr's SettingsScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 * as it opens (the sections folded on a phone, the first one's page beside the list on a tablet), then each section
 * opened by a tap on its row, as Compose's testing guide taps a node found by its text.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class SettingsScreenshotTest : ScreenshotBase() {

    // A row is found by its text: on a tablet the open section's name is on its row and on its page, so the first.
    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
    }

    private fun screen(name: String, open: String? = null, plain: Boolean = false) =
        capture(name, interact = { if (open != null) tap(open) }, plain = plain) { SettingsScreen(onBack = {}) }

    @Test
    fun folded() = screen("settings")

    // Glass effects off, as Frontr's SettingsScreenshotTest draws its _plain pictures
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
    @Test
    fun foldedPlain() = screen("settings", plain = true)

    @Test
    fun contacts() = screen("settings_contacts", open = "Contacts")

    @Test
    fun privacy() = screen("settings_privacy", open = "Privacy")

    @Test
    fun appearance() = screen("settings_appearance", open = "Appearance")

    @Test
    fun appearancePlain() = screen("settings_appearance", open = "Appearance", plain = true)

    @Test
    fun about() = screen("settings_about", open = "About")

    // "Contacts to show" open over the page, the accounts then "Only with a number" (requests.md point 10), the
    // dialog's window drawn too as ScreenshotBase's `window` takes it; a dialog opened by a tap, as Frontr's
    // SettingsScreenshotTest opens its sections
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
    @Test
    fun shown() = capture("settings_shown", interact = {
        tap("Contacts")
        compose.waitForIdle()
        tap("Contacts to show")
    }, window = true) { SettingsScreen(onBack = {}) }

    // The first section at 200 % and on a 360 dp phone.
    @Test
    fun contactsEdge() = captureEdge("settings_contacts", interact = { tap("Contacts") }) { SettingsScreen(onBack = {}) }
}
