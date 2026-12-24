package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.feature.list.ListScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The list's three tabs, For you, All and Favorites, full and empty, drawn by the app's own ListScreen over People's
 * fixed people (its `all`, the store being empty on the JVM). Written as Frontr's SettingsScreenshotTest, a tab reached
 * by a tap on the dock as the user reaches it
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class ListScreenshotTest : ScreenshotBase() {

    private fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // The dock's items are icons named for TalkBack. For you comes once its loader delivered, off the main thread and
    // unseen by waitForIdle: waited for, as Compose's testing guide waits on work outside composition.
    // https://developer.android.com/develop/ui/compose/testing/synchronization
    private fun tab(name: String?) = {
        if (name != null) compose.onAllNodesWithContentDescription(name).onFirst().performClick()
        if (name == "For you") compose.waitUntil(5_000) { org.koin.core.context.GlobalContext.get().get<com.yaz.contacts.feature.list.FavoritesAndContactsLoader>().loaded.value != null }
    }

    private fun list(name: String, people: List<Contact>?, tab: String? = null, plain: Boolean = false) {
        allowContacts()
        capture(name, interact = tab(tab), plain = plain) {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = people)
        }
    }

    @Test
    fun all() = list("list_all", People.everyone)

    @Test
    fun allPlain() = list("list_all", People.everyone, plain = true)

    @Test
    fun forYou() = list("list_for_you", People.everyone, tab = "For you")

    // The week's card with a birthday and an anniversary, taken as forYou above.
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/ListScreenshotTest.kt#forYou
    @Test
    fun forYouDates() = list("list_for_you_dates", People.dated, tab = "For you")

    @Test
    fun favorites() = list("list_favorites", People.everyone, tab = "Favorites")

    // Nobody yet: the first import page, on every tab.
    @Test
    fun noOne() = list("list_empty", emptyList())

    @Test
    fun forYouEmpty() = list("list_for_you_empty", People.quiet, tab = "For you")

    @Test
    fun favoritesEmpty() = list("list_favorites_empty", People.quiet, tab = "Favorites")

    // Contacts not allowed yet: the setup card asks.
    @Test
    fun notAllowed() = capture("list_not_allowed") {
        ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
    }

    // "Don't allow" tapped on that card, the preference it writes set as Android's guide writes one
    // (https://developer.android.com/training/data-storage/shared-preferences): said on the page, with its way back.
    @Test
    fun refused() {
        compose.activity.getSharedPreferences("setup", android.content.Context.MODE_PRIVATE).edit().putBoolean("refused_CONTACTS", true).commit()
        capture("list_refused") {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
        }
    }

    @Test
    fun allEdge() {
        allowContacts()
        captureEdge("list_all") {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
        }
    }

    // Three people chosen, the long name, the Arabic one and the long word among them: the mode's actions and Done at
    // the bottom where the dock was, no Close in the top, the list ending above them. A state drawn as Frontr's
    // SettingsScreenshotTest draws its sections:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
    @Test
    fun choosing() {
        allowContacts()
        capture("list_choosing") {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone, chosenAtFirst = listOf(1L, 2L, 13L))
        }
    }

    // The same at 200 % and 360 dp, as Frontr's captureEdge:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
    @Test
    fun choosingEdge() {
        allowContacts()
        captureEdge("list_choosing") {
            ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone, chosenAtFirst = listOf(1L, 2L, 13L))
        }
    }
}
