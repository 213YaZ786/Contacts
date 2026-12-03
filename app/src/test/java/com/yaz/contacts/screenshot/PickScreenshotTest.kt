package com.yaz.contacts.screenshot

import android.Manifest
import androidx.compose.runtime.Composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.handoff.PickKind
import com.yaz.contacts.feature.pick.ChooseScreen
import com.yaz.contacts.feature.pick.ImportScreen
import com.yaz.contacts.feature.pick.PickScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pickers drawn by the app's own screens over fixed people (their `everyone`, the store being empty on the JVM):
 * Choose (a number another app gives, a new contact or someone already saved), Pick (a contact for another app) and the
 * import of three cards. The title bare and pinned, Cancel (and Save) at the bottom. Written as Frontr's
 * SettingsScreenshotTest
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [36])
class PickScreenshotTest : ScreenshotBase() {

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val number = Details(phones = listOf(Labelled(kind = android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, value = "+33611223344")))

    private val choose: @Composable () -> Unit = {
        ChooseScreen(adding = number, onClose = {}, onNew = {}, onExisting = {}, everyone = People.everyone)
    }

    private val pick: @Composable () -> Unit = {
        PickScreen(kind = PickKind.PHONE, title = "Choose a number", onClose = {}, onPicked = {}, everyone = People.everyone)
    }

    private val import: @Composable () -> Unit = {
        ImportScreen(source = null, text = People.cards, onClose = {}, onDone = {})
    }

    @Test
    fun choose() = capture("choose", body = choose)

    @Test
    fun chooseEdge() = captureEdge("choose", body = choose)

    @Test
    fun pick() = capture("pick", body = pick)

    @Test
    fun pickEdge() = captureEdge("pick", body = pick)

    @Test
    fun import() = capture("import", body = import)

    @Test
    fun importEdge() = captureEdge("import", body = import)
}
