package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.list.FavoritesAndContactsLoader
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.navigation.MovableAddButton
import com.yaz.contacts.ui.component.DockClearance
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.LocalGlassBackdrop
import com.yaz.contacts.ui.glass.glassSource
import com.yaz.contacts.ui.glass.rememberGlassBackdrop
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The list's three tabs, with the add button over them, drawn under the phone's own SPEC_2026 schemes (PhoneSchemes: a
 * dark wallpaper by day, a light one by night), where a container's ink is not what the app's own palette shows
 * (requests.md points 37 and 39). Phone size only, named scheme2026_*.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/Scheme2026ScreenshotTest.kt#Scheme2026ScreenshotTest
 * not ported: frames, openFilterMenu, recentsFilterMenu, settingsFilledButton, call, callButtonsOneOn, callKeypad (point 39)
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class Scheme2026ScreenshotTest : ScreenshotBase() {

    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/TabsScreenshotTest.kt#allowAndSeen
    @Before
    fun allowAndSeen() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val schemes: List<Triple<String, ColorScheme, Boolean>>
        get() = listOf(
            Triple("light_seed_night", Scheme2026LightSeedNight, true),
            Triple("dark_seed_day", Scheme2026DarkSeedDay, false)
        )

    // Each scheme in turn, the tab reached by the dock as the user reaches it (ListScreenshotTest's tab).
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/Scheme2026ScreenshotTest.kt#both
    private fun tabs(name: String, tab: String) = schemes.forEach { (scheme, colors, night) ->
        captureScheme("scheme2026_${name}_$scheme", colors, night, interact = {
            compose.onAllNodesWithContentDescription(tab).onFirst().performClick()
            if (tab == "For you") compose.waitUntil(5_000) { GlobalContext.get().get<FavoritesAndContactsLoader>().loaded.value != null }
        }) {
            // The add button in glass over the list, as ContactsApp lays it: the list recorded for it.
            val look = LocalGlass.current
            val backdrop = rememberGlassBackdrop()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(if (look != null) Modifier.glassSource(backdrop, look) else Modifier)) {
                    ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
                }
                CompositionLocalProvider(LocalGlassBackdrop provides backdrop.takeIf { look != null }) {
                    MovableAddButton(onClick = {}, above = DockClearance)
                }
            }
        }
        check(compose.onAllNodes(hasContentDescription("New contact")).fetchSemanticsNodes().size == 1)
    }

    @Test
    fun forYou() = tabs("list_for_you", "For you")

    @Test
    fun all() = tabs("list_all", "All")

    @Test
    fun favorites() = tabs("list_favorites", "Favorites")
}
