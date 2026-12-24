package com.yaz.contacts.screenshot

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.SyncAdapterType
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.provider.ContactsContract
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yaz.contacts.AttachPhotoActivity
import com.yaz.contacts.HandOffActivity
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.handoff.HandOff
import com.yaz.contacts.core.handoff.HandOffs
import com.yaz.contacts.core.security.DecoderService
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.rememberGlassLook
import com.yaz.contacts.ui.theme.AppTheme
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

/**
 * "Contact photo" for a picture another app gives (AttachPhotoActivity's steps), drawn by the app's own screens over a
 * stand-in contacts store that records every write. The picture goes through the real isolated decoder, its service
 * bound as Robolectric's test of real bound services stubs one (bindService_stubbedBinder_takesPrecedence).
 * https://raw.githubusercontent.com/robolectric/robolectric/master/robolectric/src/test/java/org/robolectric/shadows/RealBoundServicesTest.java
 * The stand-in provider as EditorFormTest's, registered with Robolectric.setupContentProvider.
 * https://github.com/213YaZ786/Contacts/blob/main/app/src/test/java/com/yaz/contacts/screenshot/EditorFormTest.kt
 */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AttachPhotoTest : ScreenshotBase() {

    /** The contacts store: Ada (7) on the phone, Bob (9) in Google; every write is recorded with what it was aimed at. */
    class Book : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = projection ?: arrayOf("_id")
            val rows = MatrixCursor(columns)
            val asked = selectionArgs?.firstOrNull()?.toLongOrNull()
            val contact = asked ?: uri.lastPathSegment?.toLongOrNull()
            fun add(row: Map<String, Any?>) = rows.addRow(columns.map { row[it] }.toTypedArray())
            when {
                uri.pathSegments.getOrNull(1) == "lookup" -> add(mapOf("_id" to contact))
                uri.pathSegments == listOf("contacts") && contact != null ->
                    add(mapOf("lookup" to "key$contact", "display_name" to "Person $contact", "starred" to 0, "send_to_voicemail" to 0, "name_raw_contact_id" to contact * 10))
                uri.pathSegments == listOf("raw_contacts") && asked != null ->
                    add(mapOf("_id" to asked * 10, "account_type" to if (asked == 9L) "com.google" else null, "account_name" to "a@example.org"))
                uri.pathSegments.firstOrNull() == "raw_contacts" -> add(mapOf("contact_id" to 9L))
            }
            return rows
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            written += uri.path.orEmpty()
            val file = File(context!!.cacheDir, "display_photo").apply { delete() }
            photo = file
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE)
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri = uri.also { written += "insert ${uri.path}" }
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 1.also { written += "delete ${uri.path}" }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 1.also { written += "update ${uri.path}" }

        companion object {
            val written = mutableListOf<String>()
            var photo: File? = null
        }
    }

    /** The other app's picture: the bytes a test puts in [bytes]. */
    class Pictures : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = "image/png"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = File(context!!.cacheDir, "given").apply { writeBytes(bytes) }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        companion object {
            var bytes = ByteArray(0)
        }
    }

    private val given: Uri = Uri.parse("content://org.example.pictures/1")
    private val results = mutableListOf<Int>()

    // Ada on the phone, Bob in an account that syncs back, Eve in one that does not (read only).
    private val people = listOf(
        Contact(7, "key7", "Ada Lovelace", "Lovelace, Ada", null, false, accounts = setOf("")),
        Contact(9, "key9", "Bob Martin", "Martin, Bob", null, false, accounts = setOf("com.google/a@example.org")),
        Contact(11, "key11", "Eve Readonly", "Readonly, Eve", null, false, accounts = setOf("org.example.readonly/e"))
    )

    private fun png(width: Int = 640, height: Int = 480): ByteArray = ByteArrayOutputStream().use { out ->
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }

    @Before
    fun standIns() {
        val app = compose.activity.application
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        Book.written.clear()
        Book.photo = null
        Pictures.bytes = png()
        ShadowContentResolver.setSyncAdapterTypes(arrayOf(SyncAdapterType(ContactsContract.AUTHORITY, "com.google", true, true)))
        Robolectric.setupContentProvider(Book::class.java, ContactsContract.AUTHORITY)
        Robolectric.setupContentProvider(Pictures::class.java, "org.example.pictures")
    }

    // Robolectric has no pipe to another process (both ends are one file), so the screen is given a decoder that reads
    // the other app's picture here; [isolated] leaves the screen's own, the decoder process.
    private fun attach(isolated: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.activity.setContent {
            AppTheme(darkTheme = false, dynamicColor = false) {
                val look = rememberGlassLook(MaterialTheme.colorScheme, true, quiet = true)
                CompositionLocalProvider(LocalGlass provides look, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    if (isolated) AttachPhotoActivity(given, finish = { results += it }, everyone = people)
                    else AttachPhotoActivity(given, finish = { results += it }, everyone = people, decode = { context, uri ->
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    })
                }
            }
        }
        settle()
    }

    private fun settle() {
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // What works off the main thread is waited for, four seconds at most.
    private fun until(done: () -> Boolean) {
        repeat(80) {
            if (!done()) {
                Thread.sleep(50)
                settle()
            }
        }
        assertTrue("Still waiting", done())
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tap(text: String) {
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun tapInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun attachIntent(uri: Uri) = Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, "image/png")

    @Test
    fun `only what another app shares is taken as a picture`() {
        assertEquals(HandOff.AttachPhoto(given), HandOffs.of(attachIntent(given)))
        assertNull(HandOffs.of(attachIntent(Uri.parse("file:///data/data/com.yaz.contacts/files/private"))))
        assertNull(HandOffs.of(attachIntent(Uri.parse("content://com.yaz.contacts.private/1"))))
        assertNull(HandOffs.of(attachIntent(Uri.parse("content://0@com.yaz.contacts.private/1"))))
        assertNull(HandOffs.of(Intent(Intent.ACTION_ATTACH_DATA)))
    }

    // The activity itself: a path on the phone ends it at once, with nothing done.
    @Test
    fun `a path on the phone is refused`() {
        val intent = attachIntent(Uri.parse("file:///sdcard/picture.png")).setClass(compose.activity, HandOffActivity::class.java)
        val activity = Robolectric.buildActivity(HandOffActivity::class.java, intent).create().get()
        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
    }

    @Test
    fun `only the people who can be changed are offered`() {
        attach()
        assertTrue(shows("Ada Lovelace"))
        assertTrue(shows("Bob Martin"))
        assertTrue("A read only contact offered", !shows("Eve Readonly"))
    }

    @Test
    fun `nothing is written before a person is chosen and the crop accepted`() {
        attach()
        Thread.sleep(300)
        settle()
        assertTrue("A crop before the choice", !shows("Frame the photo"))
        assertEquals(emptyList<String>(), Book.written)
        tap("Bob Martin")
        until { shows("Frame the photo") }
        assertEquals(emptyList<String>(), Book.written)
        tapInDialog("Cancel")
        assertEquals(listOf(Activity.RESULT_CANCELED), results)
        assertEquals(emptyList<String>(), Book.written)
    }

    @Test
    fun `leaving the list writes nothing`() {
        attach()
        tap("Cancel")
        assertEquals(listOf(Activity.RESULT_CANCELED), results)
        assertEquals(emptyList<String>(), Book.written)
    }

    @Test
    fun `the photo is written to the chosen contact`() {
        attach()
        tap("Bob Martin")
        until { shows("Frame the photo") }
        tapInDialog("Use")
        until { results.isNotEmpty() }
        assertEquals(listOf(Activity.RESULT_OK), results)
        // Bob's raw contact (90), through Android's door for the full photo.
        assertEquals(listOf("/raw_contacts/90/display_photo"), Book.written)
        val saved = BitmapFactory.decodeFile(Book.photo!!.path)
        assertNotNull(saved)
        assertEquals(saved.width, saved.height)
        assertTrue("Saved larger than a contact photo: ${saved.width}", saved.width <= 720)
    }

    private fun saidUnreadable(isolated: Boolean) {
        attach(isolated)
        tap("Ada Lovelace")
        until { shows("Can't read this picture") }
        assertTrue(!shows("Frame the photo"))
        assertEquals(emptyList<String>(), Book.written)
        tap("Close")
        assertEquals(listOf(Activity.RESULT_CANCELED), results)
    }

    @Test
    fun `a broken picture is said on the page`() {
        Pictures.bytes = png().copyOf(40)
        saidUnreadable(isolated = false)
    }

    // With the decoder process out of reach even a good picture is not read: the app never decodes it itself.
    @Test
    fun `the picture is decoded in the isolated process alone`() {
        val app = compose.activity.application
        shadowOf(app).declareComponentUnbindable(ComponentName(app, DecoderService::class.java))
        saidUnreadable(isolated = true)
    }

    // What the decoder process answers to one call, made as SafeImages' raw makes it, the picture a file of its own.
    // https://raw.githubusercontent.com/213YaZ786/Contacts/main/app/src/main/java/com/yaz/contacts/core/security/SafeImages.kt#raw
    private fun answers(bytes: ByteArray): Int {
        val decoder = Robolectric.setupService(DecoderService::class.java).onBind(Intent())
        val file = File(compose.activity.cacheDir, "asked").apply { writeBytes(bytes) }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            val input = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            data.writeInterfaceToken(DecoderService.DESCRIPTOR)
            data.writeFileDescriptor(input.fileDescriptor)
            data.writeInt(2048)
            data.setDataPosition(0)
            // A picture it takes is answered before its pipe is closed, which Robolectric's one file pipes refuse.
            runCatching { decoder.transact(DecoderService.DECODE, data, reply, 0) }
            reply.setDataPosition(0)
            reply.readInt()
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    @Test
    fun `the decoder takes a picture`() = assertEquals(1, answers(png()))

    // Cut short, no picture at all, and past the 40 MB of input a picture that would otherwise decode.
    @Test
    fun `the decoder refuses a broken or oversize picture`() {
        assertEquals("broken", 0, answers(png().copyOf(40)))
        assertEquals("no picture", 0, answers("<script>".repeat(100).encodeToByteArray()))
        assertEquals("oversize", 0, answers(png() + ByteArray(41 * 1024 * 1024)))
    }

    @Test
    fun choosing() = capture("attach_photo", held = true) {
        AttachPhotoActivity(given, finish = {}, everyone = People.everyone)
    }

    @Test
    fun choosingEdge() = captureEdge("attach_photo", held = true) {
        AttachPhotoActivity(given, finish = {}, everyone = People.everyone)
    }
}
