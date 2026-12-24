package com.yaz.contacts.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A contact page is not built again when its colour arrives or is chosen (requests.md point 11): the page under
 * PersonTheme keeps its scroll from no colour to one, from one to another and back. A scroll position held as
 * androidx's own scroll test holds it
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidDeviceTest/kotlin/androidx/compose/foundation/ScrollTest.kt#scroller_restoresScrollerPosition
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36])
class PersonThemeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun scrollerKeepsItsPositionWhenTheSeedChanges() {
        var seed by mutableStateOf<Color?>(null)
        var scrollState: ScrollState? = null
        lateinit var scope: CoroutineScope
        rule.setContent {
            scope = rememberCoroutineScope()
            AppTheme(darkTheme = false, dynamicColor = false) {
                PersonTheme(seed) {
                    val actualState = rememberScrollState()
                    SideEffect { scrollState = actualState }
                    Column(Modifier.height(400.dp).verticalScroll(actualState)) { repeat(50) { Box(Modifier.size(100.dp)) } }
                }
            }
        }
        rule.waitForIdle()
        scope.launch { scrollState!!.scrollBy(300f) }
        rule.waitForIdle()
        for (next in listOf(Color.Yellow, Color.Blue, null)) {
            rule.runOnIdle { seed = next }
            rule.runOnIdle { assertEquals("Scroll under $next", 300, scrollState!!.value) }
        }
    }
}
