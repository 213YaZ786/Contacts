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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.contacts.core.contacts.Dates
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.feature.contact.ContactScreen
import com.yaz.contacts.feature.list.ListScreen
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.checkScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The long press menu over the blurred page (requests.md point 6): over a favourite's card on the Favorites tab, and
 * over a field row of the contact page (the second number: Call, Copy, Set default). The menu is a Dialog, so the
 * picture is the window's (captureScreenRoboImage), as Frontr's FoldersScreenshotTest takes its folder's menu:
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/FoldersScreenshotTest.kt#holdTech
 * and https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/PostMenuScreenshotTest.kt
 * (the long press, then frames for the lift, the blur and the groups to settle; its own capture with its own options
 * for menuFont200). Phone and tablet by day and by night, then 200 % text and a 360 dp phone.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class LongPressMenuScreenshotTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    // The node of [text] that takes a long press in the page in view (the pager keeps its other pages composed off
    // screen to the side; the header also writes the first number), held as a finger.
    private fun hold(text: String) {
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val all = compose.onAllNodes(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        val i = all.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x < width && it.positionInRoot.x + it.size.width > 0f }
        all[i].performScrollTo()
        // The kit's PillMenu lifts the picture its tracker recorded when the item was last drawn; Robolectric draws no
        // frame of its own, so the screen is drawn once here, as a phone has drawn it before any finger lands.
        compose.onRoot().captureToImage()
        all[i].performTouchInput { longClick() }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun holdCard() {
        // The tab is chosen by its click action, with no finger on it: a touch leaves Material's ripple on the tab, a
        // RippleDrawable that Android times itself, outside the test's clock, and it showed under the menu's blur.
        // https://developer.android.com/reference/kotlin/androidx/compose/ui/test/package-summary#performSemanticsAction
        compose.onAllNodesWithContentDescription("Favorites").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        hold("Valentina Ivanova")
    }

    private fun holdSecondNumber() = hold(Numbers.format(compose.activity, "+33140000000"))

    // Pixel-perfect, as every other picture. https://github.com/takahirom/roborazzi/blob/main/README.md
    private val overDock = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    // ScreenshotBase's frame and capture loop, with [overDock]'s options: phone and tablet by day and by night, then
    // 200 % text and a 360 dp phone by day.
    private fun captureOverDock(name: String, interact: () -> Unit, body: @Composable () -> Unit) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        val shots = listOf(
            Triple("phone_light", "w411dp-h914dp-420dpi", false to 1f),
            Triple("phone_dark", "w411dp-h914dp-420dpi", true to 1f),
            Triple("tablet_light", "w1280dp-h800dp-320dpi", false to 1f),
            Triple("tablet_dark", "w1280dp-h800dp-320dpi", true to 1f),
            Triple("edge_font200", "w411dp-h914dp-420dpi", false to 2f),
            Triple("edge_narrow", "w360dp-h760dp-xhdpi", false to 1f)
        )
        try {
            shots.forEach { (suffix, qualifiers, look) ->
                val (night, fontScale) = look
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
                compose.mainClock.autoAdvance = true
                compose.activity.setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        AppTheme(darkTheme = night) {
                            val glass = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                            CompositionLocalProvider(LocalGlass provides glass, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                                androidx.compose.runtime.key(suffix) {
                                    Box(Modifier.fillMaxSize().glassGround(glass, MaterialTheme.colorScheme.background)) {
                                        ReadableScroll { body() }
                                    }
                                }
                            }
                        }
                    }
                }
                compose.waitForIdle()
                interact()
                compose.waitForIdle()
                val path = "src/test/screenshots/${name}_$suffix.png"
                captureScreenRoboImage(path, roborazziOptions = overDock)
                checkScreen(path)
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    @Test
    fun favoriteCard() = captureOverDock("menu_favorite", interact = ::holdCard) {
        ListScreen(onOpen = {}, onOpenPrivate = {}, onMakeMe = {}, onOpenSettings = {}, onOpenTidy = {}, all = People.everyone)
    }

    @Test
    fun fieldRow() = capture("menu_field", interact = ::holdSecondNumber, window = true) {
        ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails)
    }

    @Test
    fun fieldRowEdge() = captureEdge("menu_field", interact = ::holdSecondNumber, window = true) {
        ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails)
    }

    // A date's menu, with "Remind me every year", taken as fieldRow and fieldRowEdge above.
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/LongPressMenuScreenshotTest.kt#fieldRow
    // https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/LongPressMenuScreenshotTest.kt#fieldRowEdge
    private fun holdBirthday() = hold(Dates.spoken(Dates.parse("1990-03-12")!!))

    @Test
    fun dateRow() = capture("menu_date", interact = ::holdBirthday, window = true) {
        ContactScreen(id = 2, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.datedDetails)
    }

    @Test
    fun dateRowEdge() = captureEdge("menu_date", interact = ::holdBirthday, window = true) {
        ContactScreen(id = 2, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.datedDetails)
    }
}
