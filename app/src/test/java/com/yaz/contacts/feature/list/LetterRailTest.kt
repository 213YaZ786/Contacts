package com.yaz.contacts.feature.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rail's collapse and touch, the functions LetterRail.kt ports from index-scrollbar's checkVisibleLetters,
 * getNumHiddenHalves, isValid and setLetterFromCoordinates
 * https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#checkVisibleLetters
 * tested as Android's local unit tests, plain JUnit on the JVM (https://developer.android.com/training/testing/local-tests).
 * In dp at a density of 1, with the request's figures (requests.md point 7): a letter row of 22 dp (labelSmall's 20 sp
 * line plus 1 dp above and below; on the JVM's Roboto the rail measures about 18.6 dp, the line trimmed to the font),
 * the chip 8 dp of padding above and below.
 */
class LetterRailTest {

    private val az = ('A'..'Z').map { it.toString() }
    private val letterSize = 20f
    private val letterSpacing = 2f
    private val row = letterSize + letterSpacing
    private val padding = 8f

    private fun inRoom(room: Float, alphabet: List<String> = az, valid: List<String>? = alphabet, prioritize: Boolean = true) =
        checkVisibleLetters(alphabet, room - 2 * padding, letterSize, letterSpacing, valid, prioritize)

    private fun items(text: String) = text.map { it.toString() }

    // The rail's container as LetterRail lays it: from the first item's centre to the last one's.
    private fun containerTop() = padding + row / 2
    private fun span(room: Float, shown: VisibleLetters) =
        if (shown.lettersShortened) room - 2 * padding - row else (shown.visibleLetters.size - 1) * row

    @Test
    fun everyLetterIn590() {
        val shown = inRoom(590f)
        assertFalse(shown.lettersShortened)
        assertEquals(az, shown.visibleLetters)
    }

    @Test
    fun everyOtherLetterIn400() {
        val shown = inRoom(400f)
        assertTrue(shown.lettersShortened)
        assertEquals(items("A·C·E·G·I·K·M·N·P·R·T·V·X·Z"), shown.visibleLetters)
    }

    @Test
    fun oneLetterInFourIn200() {
        val shown = inRoom(200f)
        assertTrue(shown.lettersShortened)
        assertEquals(items("A·E·I·M·N·R·V·Z"), shown.visibleLetters)
    }

    // From 100 dp to a tall tablet: the first and last letters kept, letters in order and once each, a divider never
    // beside another, and two letters never closer than their 14 sp once spread over the room.
    @Test
    fun everyRoomKeepsTheEndsAndRoomForEachLetter() {
        var room = 100f
        while (room <= 700f) {
            val shown = inRoom(room)
            val letters = shown.visibleLetters.filter { it != OVERFLOW_DIVIDER }
            assertEquals("first at $room", "A", letters.first())
            assertEquals("last at $room", "Z", letters.last())
            assertEquals("once each at $room", letters.distinct(), letters)
            assertEquals("in order at $room", letters.sorted(), letters)
            assertFalse("two dividers at $room", shown.visibleLetters.zipWithNext().any { (a, b) -> a == OVERFLOW_DIVIDER && b == OVERFLOW_DIVIDER })
            if (shown.lettersShortened) {
                val between = span(room, shown) / (shown.visibleLetters.size - 1)
                val places = shown.visibleLetters.indices.filter { shown.visibleLetters[it] != OVERFLOW_DIVIDER }.map { it * between }
                assertTrue("letters apart at $room", places.zipWithNext().all { (a, b) -> b - a >= 14f })
            }
            room += 2f
        }
    }

    // An odd alphabet: its middle letter shown once, a divider where letters are hidden.
    @Test
    fun oddAlphabetShowsItsMiddleOnce() {
        val ay = az.take(25)
        assertEquals(items("A·E·I·M·Q·U·Y"), checkVisibleLetters(ay, 8 * row + 5, letterSize, letterSpacing).visibleLetters)
        assertEquals(items("A·C·E·G·I·K·M·O·Q·S·U·W"), checkVisibleLetters(az.take(23), 20 * row, letterSize, letterSpacing).visibleLetters)
    }

    @Test
    fun hiddenHalves() {
        assertEquals(0, getNumHiddenHalves(9.0, 26.0))
        assertEquals(1, getNumHiddenHalves(18.0, 26.0))
        assertEquals(2, getNumHiddenHalves(22.0, 26.0))
        assertEquals(1, getNumHiddenHalves(26.0, 26.0))
    }

    // Letters without people go first: twelve of them fit whole where the full alphabet would be halved.
    @Test
    fun lettersWithoutPeopleHiddenFirst() {
        val valid = items("ABDFHKMPRTWZ")
        val room = 20 * row + 2 * padding
        val first = inRoom(room, valid = valid)
        assertFalse(first.lettersShortened)
        assertEquals(valid, first.visibleLetters)
        assertTrue(inRoom(room, valid = valid, prioritize = false).lettersShortened)
    }

    @Test
    fun validLetters() {
        assertFalse(isValid("Q", items("ABC"), OVERFLOW_DIVIDER))
        assertTrue(isValid("B", items("ABC"), OVERFLOW_DIVIDER))
        assertTrue(isValid(OVERFLOW_DIVIDER, items("ABC"), OVERFLOW_DIVIDER))
        assertTrue(isValid("Q", null, OVERFLOW_DIVIDER))
    }

    // Whole, a touch on a letter's centre chooses that letter.
    @Test
    fun touchOnAWholeRail() {
        val shown = inRoom(590f)
        az.indices.forEach { i ->
            val (index, letter) = letterFromCoordinates(containerTop() + i * row, containerTop(), span(590f, shown), shown.visibleLetters, az, az, false)
            assertEquals(i, index)
            assertEquals(az[i], letter)
        }
    }

    // Shortened, the divider between C and E chooses D, hidden; the ends choose A and Z; a drag along the rail
    // passes every letter, in order.
    @Test
    fun touchReachesHiddenLetters() {
        val shown = inRoom(400f)
        val span = span(400f, shown)
        val between = span / (shown.visibleLetters.size - 1)
        assertEquals(OVERFLOW_DIVIDER, shown.visibleLetters[3])
        assertFalse("D" in shown.visibleLetters)
        val (index, letter) = letterFromCoordinates(containerTop() + 3 * between, containerTop(), span, shown.visibleLetters, az, az, true)
        assertEquals("D", letter)
        assertNotNull(index)
        assertTrue(shown.visibleLetters[index!!] in setOf("C", "E"))
        assertEquals("A", letterFromCoordinates(-40f, containerTop(), span, shown.visibleLetters, az, az, true).second)
        assertEquals("Z", letterFromCoordinates(1000f, containerTop(), span, shown.visibleLetters, az, az, true).second)
        val passed = mutableListOf<String>()
        var y = 0f
        while (y <= 400f) {
            val chosen = letterFromCoordinates(y, containerTop(), span, shown.visibleLetters, az, az, true).second!!
            if (passed.lastOrNull() != chosen) passed += chosen
            y += 1f
        }
        assertEquals(az, passed)
    }
}
