package com.yaz.contacts.screenshot

import android.Manifest
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.yaz.contacts.feature.pick.ImportScreen
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.feature.edit.EditorScreen
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The real editor's two buttons at the bottom answer: Cancel closes an unchanged contact at once and asks before a
 * change is lost, Save writes the contact and hands it back. Android's contacts provider is not on the JVM, so a
 * stand-in under its authority takes the writes, as Robolectric's own guide registers a provider for a test
 * (Robolectric.setupContentProvider, https://github.com/robolectric/robolectric/blob/master/robolectric/src/main/java/org/robolectric/Robolectric.java#setupContentProvider).
 * Written as Frontr's SettingsScreenshotTest taps a node found by its text
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36])
class EditorAnswerTest : ScreenshotBase() {

    /** Takes every write and answers every read with one row whose columns all read 7. */
    class StandInContacts : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            return MatrixCursor(columns).apply { addRow(columns.map { "7" }.toTypedArray()) }
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri = ContentUris.withAppendedId(uri, 7)
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 1
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 1
    }

    @Before
    fun allowContacts() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    private val filled = Details(
        name = Name(given = "Joëlle", family = "Martin"),
        phones = listOf(Labelled(kind = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, value = "+33698765432"))
    )

    private fun editor(contactId: Long?, prefill: Details?, shown: Details?, onClose: () -> Unit, onSaved: (ContactWriter.Saved) -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    EditorScreen(contactId = contactId, prefill = prefill, onClose = onClose, onSaved = onSaved, shown = shown)
                }
            }
        }
        settle()
    }

    // The clock moved by hand (a field's cursor never rests) and the main looper run, so the writer's answer comes back.
    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun cancelUnchangedCloses() {
        var closed = 0
        editor(contactId = 1, prefill = null, shown = People.longDetails, onClose = { closed++ }, onSaved = {})
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertEquals(1, closed)
    }

    @Test
    fun cancelChangedAsks() {
        var closed = 0
        editor(contactId = null, prefill = filled, shown = null, onClose = { closed++ }, onSaved = {})
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertEquals(0, closed)
        compose.onNodeWithText("Leave without saving?").assertExists()
        compose.onNodeWithText("Leave").performClick()
        settle()
        assertEquals(1, closed)
    }

    @Test
    fun saveWritesAndAnswers() {
        Robolectric.setupContentProvider(StandInContacts::class.java, ContactsContract.AUTHORITY)
        var saved: ContactWriter.Saved? = null
        editor(contactId = null, prefill = filled, shown = null, onClose = {}, onSaved = { saved = it })
        compose.onNodeWithText("Save").performClick()
        // The writer works on Dispatchers.IO: wait for its answer, a second at most.
        repeat(20) {
            if (saved == null) {
                Thread.sleep(50)
                settle()
            }
        }
        assertTrue("Save handed nothing back", saved != null)
        assertEquals(7L, saved!!.contactId)
    }

    // The import page's Save at the bottom writes the three cards and answers with their count; its Cancel closes.
    // Written as Frontr's SettingsScreenshotTest taps a node found by its text
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/test/java/com/frontr/app/screenshot/SettingsScreenshotTest.kt
    private fun importPage(onClose: () -> Unit, onDone: (Int) -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    ImportScreen(source = null, text = People.cards, onClose = onClose, onDone = onDone)
                }
            }
        }
        // The cards are read on Dispatchers.IO: wait for the list, a second at most.
        repeat(20) {
            if (compose.onAllNodesWithText("Save 3 contacts").fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(50)
                settle()
            }
        }
    }

    @Test
    fun importSaveWritesAndAnswers() {
        Robolectric.setupContentProvider(StandInContacts::class.java, ContactsContract.AUTHORITY)
        var count: Int? = null
        importPage(onClose = {}, onDone = { count = it })
        compose.onNodeWithText("Save 3 contacts").performClick()
        repeat(20) {
            if (count == null) {
                Thread.sleep(50)
                settle()
            }
        }
        assertEquals(3, count)
    }

    @Test
    fun importCancelCloses() {
        var closed = 0
        importPage(onClose = { closed++ }, onDone = {})
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertEquals(1, closed)
    }
}
