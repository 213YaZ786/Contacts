package com.yaz.contacts.screenshot

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.main.WelcomeContent
import com.yaz.contacts.feature.main.rememberSetupTiles
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The welcome guide as drawn on a phone and a tablet, by day and by night, its tiles read from the system as the app
 * reads them (rememberSetupTiles): the first run, nothing allowed, and everything allowed, reopened from Settings.
 * Written as Frontr's WelcomeScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/WelcomeScreenshotTest.kt
 * The guide's mark moves for ever, so the clock is held (ScreenshotBase's held).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class WelcomeScreenshotTest : ScreenshotBase() {

    private fun allowEverything() {
        val app = compose.activity.application
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
    }

    @Test
    fun firstRun() = capture("welcome_first_run", held = true) { WelcomeContent(rememberSetupTiles(), reopened = false, onStart = {}) }

    @Test
    fun firstRunPlain() = capture("welcome_first_run", plain = true, held = true) { WelcomeContent(rememberSetupTiles(), reopened = false, onStart = {}) }

    @Test
    fun firstRunEdge() = captureEdge("welcome_first_run", held = true) { WelcomeContent(rememberSetupTiles(), reopened = false, onStart = {}) }

    @Test
    fun allSet() {
        allowEverything()
        capture("welcome_all_set", held = true) { WelcomeContent(rememberSetupTiles(), reopened = true, onStart = {}) }
    }
}
