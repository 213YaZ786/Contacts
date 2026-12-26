package com.yaz.contacts.screenshot

import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yaz.contacts.di.appModule
import com.yaz.contacts.navigation.ReadableScroll
import com.yaz.contacts.ui.checkScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

// The one instant every screenshot test draws at: 2026-12-03T12:00:00Z, the day the pictures were first recorded.
// Ported from Frontr's ScreenshotBase
// https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#FIXED_NOW
const val FIXED_NOW = 1_796_299_200_000L

/**
 * What every screenshot test of Contacts shares: a screen drawn on a phone and a tablet, by day and by night, and
 * compared with the pictures kept in src/test/screenshots. Ported from Frontr's ScreenshotBase
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#ScreenshotBase
 * which takes it from Now in Android's captureMultiDevice and captureForDevice
 * https://github.com/android/nowinandroid/blob/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureMultiDevice
 * (the screen's size set through Robolectric's qualifiers, inspection mode on, one picture each, pixel for pixel).
 * The frame around the screen is MainActivity's AppSurface (AppTheme, the quiet glass look, the ground), which reads
 * the settings store and the activity's bars, so it is rebuilt here from the same calls.
 * not ported: captureMultiTheme and generateDescription (Now in Android's dynamic colour and Android theme pairs;
 * Contacts draws the dynamic scheme only, as AppSurface), DefaultTestDevices' foldable (none of the suite's variants), and
 * captureForDevice's checkRoboAccessibility, accessibilitySuppressions and viewImage files
 * (in app/src/test/java/com/yaz/contacts/ui/ScreenChecks.kt#checkScreen)
 */
// The clock, as Frontr's: Robolectric's ShadowSystem#currentTimeMillis answers SystemClock's time in the classes it
// instruments (com.yaz.contacts here), and SystemClock.setCurrentTimeMillis moves the paused looper's clock.
// Not intercepted: java.time's now() reads the JDK's own clock, so the people drawn carry no birthday.
@OptIn(ExperimentalRoborazziApi::class)
@Config(instrumentedPackages = ["com.yaz.contacts"])
abstract class ScreenshotBase {

    // Outer to the compose rule (order 0 runs first), so the clock and the zone are set before the activity starts.
    @get:Rule(order = 0)
    val fixedClock = object : ExternalResource() {
        private var zone: TimeZone? = null

        override fun before() {
            zone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            SystemClock.setCurrentTimeMillis(FIXED_NOW)
        }

        override fun after() {
            // Compose's GlobalSnapshotManager sends apply notifications from one coroutine for the whole JVM. A message
            // it left in the main looper as a test ended was thrown away by the looper's reset, and from then on a
            // write made outside composition could go unseen (NothingJumpsTest's undo pill). So the looper is run while
            // it still lives, the compose rule (order 1) having disposed its content.
            shadowOf(Looper.getMainLooper()).idle()
            TimeZone.setDefault(zone)
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    // The screens read their stores through Koin, so it is started with the app's own module, as Frontr's
    // SettingsScreenshotTest starts it: the stores read an empty files folder, which gives the defaults.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt#startKoinOnce
    @Before
    fun startKoinOnce() {
        startKoin {
            androidContext(compose.activity.applicationContext)
            modules(appModule)
        }
    }

    @After
    fun stopKoinAgain() = stopKoin()

    // Now in Android's DefaultTestDevices, phone and tablet, as Frontr's.
    private val devices = listOf(
        "phone" to "w411dp-h914dp-420dpi",
        "tablet" to "w1280dp-h800dp-320dpi"
    )

    private var pictures = 0

    private val options = RoborazziOptions(
        // Pixel-perfect, as Now in Android's DefaultRoborazziOptions: a word changed is a change.
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
        recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)
    )

    // The frame of every picture: AppSurface's theme (the wallpaper's colours, its default), look and ground, then the
    // readable column where ContactsApp's route has it ([readable] false for the poster, Drop and the two scans).
    // [plain] is Settings' "Glass effects" off, as AppSurface passes settings.glass to rememberGlassLook.
    // [scheme], when given, stands for the phone's wallpaper scheme (PhoneSchemes), laid by MaterialTheme over AppTheme so
    // its type and motion stay the app's; without one, the frame as it always was, so no recorded picture moves.
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ScreenshotBase.kt#Frame
    @Composable
    private fun Frame(night: Boolean, plain: Boolean, picture: Int, readable: Boolean, scheme: ColorScheme? = null, body: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            AppTheme(darkTheme = night) {
                val inner: @Composable () -> Unit = {
                    val look = rememberGlassLook(MaterialTheme.colorScheme, !plain, quiet = true)
                    CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        key(picture) {
                            Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                                if (readable) ReadableScroll { body() } else body()
                            }
                        }
                    }
                }
                if (scheme == null) inner()
                else MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = MaterialTheme.typography, content = inner)
            }
        }
    }

    // capture's own steps for one picture on the phone at [night], under [scheme] (the phone's own, PhoneSchemes).
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/test/java/com/yaz/dialer/screenshot/ScreenshotBase.kt#captureScheme
    protected fun captureScheme(
        name: String,
        scheme: ColorScheme,
        night: Boolean,
        interact: () -> Unit = {},
        body: @Composable () -> Unit
    ) {
        val (device, qualifiers) = devices.first()
        check(device == "phone")
        RuntimeEnvironment.setQualifiers(qualifiers)
        val picture = pictures++
        compose.mainClock.autoAdvance = true
        compose.activity.setContent { Frame(night, plain = false, picture = picture, readable = true, scheme = scheme, body = body) }
        settle(false)
        interact()
        settle(false)
        val path = "src/test/screenshots/$name.png"
        compose.onRoot().captureRoboImage(path, roborazziOptions = options)
        checkScreen(path)
    }

    // As captureForDevice: the qualifiers first, then the content set on the activity again; [interact] taps what the
    // picture should show opened, once the screen has settled. The screen of each picture is then checked
    // (checkScreen, ui/ScreenChecks.kt), a finding failing the test once its picture is taken, as captureForDevice
    // rethrows the accessibility exception once the screenshot has passed.
    // https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureForDevice
    // [window] takes the picture with Roborazzi's captureScreenRoboImage, which draws a dialog's window too.
    // [plain] draws the phone only, as `<name>_plain_phone_*`.
    // [held] stops the test clock for a page whose mark or field never rests (an infinite animation keeps
    // waitForIdle busy for ever): the clock is moved by hand, half a second, so the page is drawn once settled.
    protected fun capture(
        name: String,
        interact: () -> Unit = {},
        window: Boolean = false,
        plain: Boolean = false,
        held: Boolean = false,
        readable: Boolean = true,
        body: @Composable () -> Unit
    ) {
        (if (plain) devices.take(1) else devices).forEach { (device, qualifiers) ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            listOf(false, true).forEach { night ->
                // The activity keeps the saved state of the screen drawn before (a section opened, a scroll): a key per
                // picture gives each its own, so a tap in one does not decide the next.
                val picture = pictures++
                compose.mainClock.autoAdvance = !held
                compose.activity.setContent { Frame(night, plain, picture, readable, body = body) }
                settle(held)
                interact()
                settle(held)
                val path = "src/test/screenshots/${name}${if (plain) "_plain" else ""}_${device}_${if (night) "dark" else "light"}.png"
                if (window) {
                    captureScreenRoboImage(path, roborazziOptions = options)
                } else {
                    compose.onRoot().captureRoboImage(path, roborazziOptions = options)
                }
                checkScreen(path)
            }
        }
    }

    // Edge pictures, phone and day only: the screen at 200 % text and on a 360 dp phone. The font scale is set
    // before the content and put back after, as Frontr's captureEdge.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#captureEdge
    protected fun captureEdge(
        name: String,
        interact: () -> Unit = {},
        window: Boolean = false,
        held: Boolean = false,
        readable: Boolean = true,
        body: @Composable () -> Unit
    ) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            listOf(
                Triple("font200", "w411dp-h914dp-420dpi", 2f),
                Triple("narrow", "w360dp-h760dp-xhdpi", 1f)
            ).forEach { (edge, qualifiers, fontScale) ->
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
                val picture = pictures++
                compose.mainClock.autoAdvance = !held
                compose.activity.setContent { Frame(night = false, plain = false, picture = picture, readable = readable, body = body) }
                settle(held)
                interact()
                settle(held)
                val path = "src/test/screenshots/${name}_edge_${edge}.png"
                if (window) {
                    captureScreenRoboImage(path, roborazziOptions = options)
                } else {
                    compose.onRoot().captureRoboImage(path, roborazziOptions = options)
                }
                checkScreen(path)
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
            if (RuntimeEnvironment.getFontScale() != savedFontScale) RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    // A short phone, 411 by 640 dp, by day and by night, as `<name>_short_light` and `_dark`: what gives way when the
    // height runs short (the letter rail, requests.md point 7). Taken as captureEdge above, from Frontr's captureEdge
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/ScreenshotBase.kt#captureEdge
    protected fun captureShort(
        name: String,
        interact: () -> Unit = {},
        body: @Composable () -> Unit
    ) {
        val savedQualifiers = RuntimeEnvironment.getQualifiers()
        try {
            RuntimeEnvironment.setQualifiers("w411dp-h640dp-420dpi")
            listOf(false, true).forEach { night ->
                val picture = pictures++
                compose.mainClock.autoAdvance = true
                compose.activity.setContent { Frame(night = night, plain = false, picture = picture, readable = true, body = body) }
                settle(false)
                interact()
                settle(false)
                val path = "src/test/screenshots/${name}_short_${if (night) "dark" else "light"}.png"
                compose.onRoot().captureRoboImage(path, roborazziOptions = options)
                checkScreen(path)
            }
        } finally {
            RuntimeEnvironment.setQualifiers(savedQualifiers)
        }
    }

    private fun settle(held: Boolean) {
        if (held) compose.mainClock.advanceTimeBy(500L) else compose.waitForIdle()
    }
}
