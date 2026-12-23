package com.yaz.contacts.core.security

import java.nio.ByteBuffer
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SealedTest {

    private val plain = "BEGIN:VCARD\nFN:Amélie\nEND:VCARD".toByteArray()

    @Test
    fun opensWithThePassphraseOnly() {
        val sealed = Sealed.seal(plain, "correct horse battery".toCharArray())
        assertArrayEquals(plain, Sealed.open(sealed, "correct horse battery".toCharArray()))
        assertNull(Sealed.open(sealed, "wrong horse battery".toCharArray()))
    }

    // The header holds the costs big-endian after the magic: memory, passes, lanes. New files ask for four lanes (RFC
    // 9106 section 4, second recommended option, https://www.rfc-editor.org/rfc/rfc9106.txt#section-4).
    @Test
    fun newFilesUseFourLanes() {
        val header = ByteBuffer.wrap(Sealed.seal(plain, "pass phrase here".toCharArray()), 6, 12)
        assertEquals(64 * 1024, header.getInt())
        assertEquals(3, header.getInt())
        assertEquals(4, header.getInt())
    }

    // A backup sealed by the one-lane version of this code (a known answer kept from before the change, as RFC 9106
    // section 5 keeps its vectors, https://www.rfc-editor.org/rfc/rfc9106.txt#section-5) still opens.
    @Test
    fun aOneLaneBackupStillOpens() {
        val old = Base64.getDecoder().decode(
            "WUFaQ0IxAAEAAAAAAAMAAAABVLeJ//Sdi74IJGCoOB/RWFgJxhi3+p5rnAaJEIVr4rcstGk64TRWe3D26aqe4kBdccjJcoakjyUDKBq3aw0JmwrYuJIv2A4mDXWUTw=="
        )
        assertEquals(1, ByteBuffer.wrap(old, 14, 4).getInt())
        assertArrayEquals(plain, Sealed.open(old, "correct horse battery".toCharArray()))
    }

    @Test
    fun aChangedByteOrHeaderIsRefused() {
        val sealed = Sealed.seal(plain, "pass phrase here".toCharArray())
        val body = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertNull(Sealed.open(body, "pass phrase here".toCharArray()))
        // The cost in the header is bound to the content: raising it breaks the seal.
        val header = sealed.copyOf().also { it[9] = (it[9] + 1).toByte() }
        assertNull(Sealed.open(header, "pass phrase here".toCharArray()))
        assertNull(Sealed.open("not a backup at all, just text".toByteArray(), "x".toCharArray()))
    }
}
