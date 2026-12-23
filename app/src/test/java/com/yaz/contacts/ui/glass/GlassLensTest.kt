package com.yaz.contacts.ui.glass

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The quiet glass's lens held to half the pane's smaller side (lensRefraction, ui/glass/GlassBackdrop.kt), so a pane
 * under 48 dp shows no line through its middle; tested as Android's local unit tests, plain JUnit on the JVM
 * (https://developer.android.com/training/testing/local-tests). In px at a density of 1: Kyant0's 24 and 48.
 */
class GlassLensTest {

    @Test
    fun aPaneUnderTwiceTheLensHoldsItToHalfItsHeight() {
        assertEquals(22f to 44f, lensRefraction(24f, 48f, Size(200f, 44f)))
        // The smaller side, whichever it is.
        assertEquals(10f to 20f, lensRefraction(24f, 48f, Size(20f, 300f)))
    }

    @Test
    fun aBigPaneKeepsTheWholeLens() {
        assertEquals(24f to 48f, lensRefraction(24f, 48f, Size(300f, 48f)))
        assertEquals(24f to 48f, lensRefraction(24f, 48f, Size(360f, 200f)))
    }
}
