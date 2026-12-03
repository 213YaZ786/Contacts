package com.yaz.contacts.screenshot

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.feature.contact.ContactScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A contact's page, drawn by the app's own ContactScreen over a fixed contact (its `shown`, the store being empty on
 * the JVM): the longest one, every field filled, and an Arabic name. Written as Frontr's UserPageScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/UserPageScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class ContactScreenshotTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    @Test
    fun longest() = capture("contact_long") {
        ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails)
    }

    @Test
    fun longestPlain() = capture("contact_long", plain = true) {
        ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails)
    }

    @Test
    fun arabic() = capture("contact_arabic") {
        ContactScreen(id = 2, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.arabicDetails)
    }

    @Test
    fun longestEdge() = captureEdge("contact_long") {
        ContactScreen(id = 1, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longDetails)
    }

    // The Arabic page at 200 % and 360 dp, as Frontr's UserPageScreenshotTest:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/UserPageScreenshotTest.kt
    @Test
    fun arabicEdge() = captureEdge("contact_arabic") {
        ContactScreen(id = 2, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.arabicDetails)
    }

    // A name of one word, 40 letters: it shrinks, then breaks, never cut. As Frontr's UserPageScreenshotTest:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/UserPageScreenshotTest.kt
    @Test
    fun longWord() = capture("contact_long_word") {
        ContactScreen(id = 13, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longWordDetails)
    }

    // The same at 200 % and 360 dp:
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/UserPageScreenshotTest.kt
    @Test
    fun longWordEdge() = captureEdge("contact_long_word") {
        ContactScreen(id = 13, onBack = {}, onEdit = {}, onDeleted = {}, shown = People.longWordDetails)
    }
}
