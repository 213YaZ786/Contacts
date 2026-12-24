package com.yaz.contacts.core.handoff

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A card to import and a contact's photo, taken from another app's address alone, a user written in it or not.
 * https://developer.android.com/privacy-and-security/risks/content-resolver#belongsToCurrentApplication
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class HandOffTest {

    private fun card(uri: Uri) = HandOffs.of(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/x-vcard"))
    private fun photo(uri: Uri) = HandOffs.of(Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, "image/png"))

    private fun refused(address: String) {
        val uri = Uri.parse(address)
        assertNull("card $address", card(uri))
        assertNull("photo $address", photo(uri))
    }

    private fun taken(address: String) {
        val uri = Uri.parse(address)
        assertEquals("card $address", HandOff.Import(uri), card(uri))
        assertEquals("photo $address", HandOff.AttachPhoto(uri), photo(uri))
    }

    @Test
    fun `our own address is refused`() {
        refused("content://com.yaz.contacts/1")
        refused("content://com.yaz.contacts.private/1")
        refused("content://com.yaz.contacts.debug.cards/1")
    }

    @Test
    fun `our own address with a user is refused`() {
        refused("content://0@com.yaz.contacts.private/1")
        refused("content://10@com.yaz.contacts.cards/1")
        refused("content://0%40com.yaz.contacts.cards/1")
    }

    @Test
    fun `a package that only looks like ours is another app`() = taken("content://com.yaz.contactsx.files/1")

    @Test
    fun `another app's address is taken`() = taken("content://com.example.files/1")

    @Test
    fun `another app's card with a user is taken, its photo is not`() {
        val uri = Uri.parse("content://10@com.example.files/1")
        assertEquals(HandOff.Import(uri), card(uri))
        assertNull(photo(uri))
    }

    @Test
    fun `no authority is refused`() {
        refused("content:///1")
        refused("content:/1")
        refused("content://0@/1")
    }
}
