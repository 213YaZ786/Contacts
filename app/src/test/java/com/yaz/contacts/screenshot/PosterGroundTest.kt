package com.yaz.contacts.screenshot

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.feature.contact.PERSON_COLOURS
import com.yaz.contacts.feature.contact.Poster
import com.yaz.contacts.feature.contact.PosterScreen
import com.yaz.contacts.ui.component.calculateContrast
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The poster's white words read on every colour of the picker (requests.md point 26), measured on the drawn ground at
 * its lightest, the gradient's middle, over a white page; a poster with no name and no photo draws its ground alone.
 * Every entry verified as androidx's own ColorUtils test verifies its minimum alphas
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/androidTest/java/androidx/core/graphics/ColorUtilsTest.java#testMinAlphas
 * and the yellow poster drawn as the other pages (ScreenshotBase).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class PosterGroundTest : ScreenshotBase() {

    @Test
    fun testMinAlphas() {
        var colour by mutableIntStateOf(0)
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.background(Color.White)) {
                    Poster("", null, Look(color = colour), Modifier.size(200.dp, 400.dp).testTag("poster"))
                }
            }
        }
        for (entry in PERSON_COLOURS) {
            compose.runOnIdle { colour = entry }
            compose.waitForIdle()
            val drawn = compose.onNodeWithTag("poster").captureToImage()
            val ground = drawn.toPixelMap()[drawn.width / 2, drawn.height / 2]
            val ratio = calculateContrast(Color.White, ground)
            assertTrue("White on #${Integer.toHexString(entry)} drawn #${Integer.toHexString(ground.toArgb())}: $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun yellow() {
        val yellow = People.longDetails.copy(look = Look(color = 0xFFFDD835.toInt()))
        capture("poster_yellow", held = true, readable = false) { PosterScreen(id = 1, onBack = {}, shown = yellow) }
    }
}
