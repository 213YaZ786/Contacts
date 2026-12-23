package com.yaz.contacts.core.nfc

import android.app.Application
import android.nfc.cardemulation.HostApduService
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * The card service once the sharing screen is left (Sharing.stop()): a phone that touches this one gets nothing, the
 * selection made before included. The service as MeDrop's, whose onDeactivated only forgets the selection
 * (https://github.com/sameerasw/MeDrop/blob/main/app/src/main/java/com/sameerasw/medrop/services/MeDropHceService.kt#onDeactivated);
 * what is offered is Sharing's to decide. Under Robolectric (https://robolectric.org/), as Type4TagTest.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class CardTagServiceTest {

    private fun hex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val selectApp = hex("00 A4 04 00 07 D2760000850101 00")
    private val selectNdef = hex("00 A4 00 0C 02 E104")
    private val readLength = hex("00 B0 0000 02")

    @After
    fun stopSharing() = Sharing.stop()

    @Test
    fun `once sharing stops the card service answers nothing`() {
        val service = Robolectric.buildService(CardTagService::class.java).create().get()
        fun answer(command: ByteArray) = service.processCommandApdu(command, null)
        Sharing.start(Ndef.mime("text/vcard", "BEGIN:VCARD\r\nFN:Amélie\r\nEND:VCARD\r\n".toByteArray()))
        assertArrayEquals(Type4Tag.OK, answer(selectApp))
        assertArrayEquals(Type4Tag.OK, answer(selectNdef))
        val reads = Sharing.reads

        Sharing.stop()
        // The file already selected gives nothing more, nor does a new selection, before or after the phones part.
        assertArrayEquals(Type4Tag.NOT_FOUND, answer(readLength))
        assertArrayEquals(Type4Tag.NOT_FOUND, answer(selectApp))
        service.onDeactivated(HostApduService.DEACTIVATION_LINK_LOSS)
        assertArrayEquals(Type4Tag.NOT_FOUND, answer(selectApp))
        assertArrayEquals(Type4Tag.NOT_FOUND, answer(selectNdef))
        assertArrayEquals(Type4Tag.NOT_FOUND, answer(readLength))
        assertEquals(reads, Sharing.reads)
    }
}
