package com.yaz.contacts.ui.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every animation of the app's own screens on the theme's springs (MaterialTheme.motionScheme) and every colour from
 * the scheme, read in the sources as ManifestTest reads the manifest; plain JUnit on the JVM
 * (https://developer.android.com/training/testing/local-tests). The kit's copies (ui/component, ui/glass, core) are
 * Modules' own. A clock that runs evenly (a countdown, a script of phases) is no motion and keeps its tween.
 */
class MotionTest {

    private val sources: List<Pair<String, String>> by lazy {
        val root = File("src/main/java/com/yaz/contacts")
        listOf("feature", "navigation", "widget").flatMap { File(root, it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
            // Comments off: they name the calls they speak of.
            .map { file -> file.name to file.readLines().filterNot { it.trim().startsWith("//") || it.trim().startsWith("*") || it.trim().startsWith("/*") }.joinToString("\n") }
    }

    private val animations = Regex(
        "\\b(fadeIn|fadeOut|scaleIn|scaleOut|slideInVertically|slideOutVertically|expandVertically|shrinkVertically|" +
            "Crossfade|animateContentSize|animateItem|animateScrollToPage|animate[A-Za-z]*AsState)\\("
    )

    // The call's arguments: from its bracket to the one that closes it.
    private fun arguments(code: String, open: Int): String {
        var depth = 0
        for (i in open until code.length) {
            if (code[i] == '(') depth++
            if (code[i] == ')' && --depth == 0) return code.substring(open, i + 1)
        }
        return code.substring(open)
    }

    @Test
    fun everyAnimationTakesTheThemesSpring() {
        assertTrue("No source read", sources.size > 20)
        val bare = sources.flatMap { (name, code) ->
            animations.findAll(code).mapNotNull { match ->
                val given = arguments(code, match.range.last)
                if ("motion" in given || "Spec" in given) null else "$name: ${match.groupValues[1]}$given"
            }
        }
        assertEquals(emptyList<String>(), bare)
    }

    @Test
    fun noColourOutsideTheScheme() {
        assertEquals(emptyList<String>(), sources.filter { "Color.Gray" in it.second }.map { it.first })
    }
}
