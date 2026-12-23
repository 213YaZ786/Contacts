package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.vcard.VCard
import com.yaz.contacts.feature.contact.PosterScreen
import com.yaz.contacts.feature.contact.PrivateScreen
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.feature.nfc.TapScreen
import com.yaz.contacts.feature.scan.CardScanScreen
import com.yaz.contacts.feature.scan.ScanScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The other pages drawn by the app's own screens: a private person (its `shown`, the sealed book being empty on the JVM),
 * the editor with a contact filled and the poster (their `shown`), the QR and business card scans at rest (no camera on
 * the JVM, so the camera's own page), Drop at rest (no NFC on the JVM: the debug build's demo). Each title bare and
 * pinned, no back arrow or Close; the editor's and the poster's Cancel and Save at the bottom. Drop's poster, the scans'
 * pages and the poster's mark never rest, so their clock is held. Written as Frontr's SettingsScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class PagesScreenshotTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val private: @Composable () -> Unit = {
        PrivateScreen(id = "p1", onBack = {}, onPublic = {}, shown = People.private)
    }

    private val edit: @Composable () -> Unit = {
        EditorScreen(contactId = 1, prefill = null, onClose = {}, onSaved = {}, shown = People.longDetails)
    }

    private val poster: @Composable () -> Unit = {
        PosterScreen(id = 1, onBack = {}, shown = People.longDetails)
    }

    private val scan: @Composable () -> Unit = { ScanScreen(onBack = {}, onCard = {}) }

    private val card: @Composable () -> Unit = { CardScanScreen(onBack = {}, onDetails = {}) }

    private val drop: @Composable () -> Unit = {
        TapScreen(
            give = true, own = true, me = People.longDetails, mePhoto = null,
            card = VCard.short(People.longDetails, look = true, chat = null), onBack = {}, onCard = {}
        )
    }

    @Test
    fun private() = capture("private", body = private)

    @Test
    fun privateEdge() = captureEdge("private", body = private)

    @Test
    fun edit() = capture("edit", body = edit)

    @Test
    fun editPlain() = capture("edit", plain = true, body = edit)

    @Test
    fun editEdge() = captureEdge("edit", body = edit)

    // The poster, the scans and Drop take the whole window: ContactsApp puts no readable column around these routes.
    @Test
    fun poster() = capture("poster", held = true, readable = false, body = poster)

    @Test
    fun posterEdge() = captureEdge("poster", held = true, readable = false, body = poster)

    @Test
    fun scan() = capture("scan", held = true, readable = false, body = scan)

    @Test
    fun scanEdge() = captureEdge("scan", held = true, readable = false, body = scan)

    @Test
    fun cardScan() = capture("card_scan", held = true, readable = false, body = card)

    @Test
    fun cardScanEdge() = captureEdge("card_scan", held = true, readable = false, body = card)

    @Test
    fun drop() = capture("drop", held = true, readable = false, body = drop)

    @Test
    fun dropEdge() = captureEdge("drop", held = true, readable = false, body = drop)
}
