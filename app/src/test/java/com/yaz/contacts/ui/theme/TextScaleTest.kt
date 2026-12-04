package com.yaz.contacts.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The text size steps, Frontr's
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/ui/theme/Display.kt#TEXT_SCALES
 * without 0.9, and a stored 0.9 read as 1 (requests.md point 7: no text under 14 sp); tested as Android's local unit
 * tests, plain JUnit on the JVM (https://developer.android.com/training/testing/local-tests).
 */
class TextScaleTest {

    @Test
    fun noStepUnderOne() {
        assertEquals(listOf(1f, 1.15f, 1.3f), TEXT_SCALES)
        assertTrue(TEXT_SCALES.all { it >= 1f })
    }

    @Test
    fun aStoredSmallReadsAsDefault() {
        assertEquals(1f, textScaleOf(0.9f))
        assertEquals("Default", textScaleLabel(textScaleOf(0.9f)))
    }

    @Test
    fun everyStepReadsAsItself() {
        TEXT_SCALES.forEach { assertEquals(it, textScaleOf(it)) }
        assertEquals("Large", textScaleLabel(textScaleOf(1.15f)))
        assertEquals("Largest", textScaleLabel(textScaleOf(1.3f)))
    }

    // Anything else stored, by hand or by an older version, reads as its nearest step.
    @Test
    fun otherValuesReadAsTheNearestStep() {
        assertEquals(1f, textScaleOf(0f))
        assertEquals(1f, textScaleOf(1.05f))
        assertEquals(1.15f, textScaleOf(1.2f))
        assertEquals(1.3f, textScaleOf(2f))
    }
}
