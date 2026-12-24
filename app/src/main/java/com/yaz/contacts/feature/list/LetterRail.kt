package com.yaz.contacts.feature.list

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.glass.LocalGlass
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The letters of the list on a slim pane of glass at the edge: the finger
 * slides along it and the list jumps from letter to letter, a tick each,
 * the letter large beside the finger. The letters keep their 14 sp: when the
 * room is shorter than all of them, letters are hidden by halves from the
 * middle, no divider drawn in their place, the first and last kept, and the
 * finger's place maps onto every letter, hidden ones included (requests.md point 7).
 *
 * Ported from index-scrollbar (MIT, Copyright (c) 2018),
 * https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#checkVisibleLetters
 * with its getNumHiddenHalves, isValid, setLetterFromCoordinates, getClosestValidLetterIndex, focusEvent and focusEnd
 * below, and its stylesheet's container (the items spread with space-between, each label centred on its place) in the
 * Layout at the end:
 * https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.scss
 * not ported: componentDidLoad, disconnectedCallback, focusEventHandler, focusEndHandler (the DOM's resize observer
 * and listeners: BoxWithConstraints gives the room and pointerInput the touches, both gone with the rail)
 * not ported: onAlphabetChange, onOverflowDividerChange, onValidLettersChange, onDisableInvalidLettersChange
 * not ported: onPrioritizeHidingInvalidLettersChange, onMagnificationMultiplierChange, onMagnificationCurveChange
 * not ported: onLetterSpacingChange, onExactXChange (Stencil's prop watchers, above and here: the remember keys
 * below compute the letters again when the room or the letters change, which also stands for _lastHeight and force)
 * not ported: alphabetContainer (the DOM query of the container), stringToNumber (CSS sizes read from text: the
 * letter is measured by Compose's TextMeasurer), getLetterStyle (the magnification near the finger, with magIndex,
 * magnificationMultiplier and magnificationCurve: the rail shows the letter large beside the finger instead, and the
 * nearest one bold), exactX (its default, false, kept: x is never read)
 * not ported: render (Stencil's JSX method: the Layout at the end of LetterRail draws its items)
 */
@Composable
fun LetterRail(
    letters: List<String>,
    onLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
    validLetters: List<String> = letters,
    disableInvalidLetters: Boolean = false
) {
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val jump by rememberUpdatedState(onLetter)
    val style = MaterialTheme.typography.labelSmall
    val motion = MaterialTheme.motionScheme
    val textMeasurer = rememberTextMeasurer()
    var railHeight by remember { mutableFloatStateOf(1f) }
    var touched by remember { mutableStateOf<String?>(null) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    // The item nearest the finger, drawn bold: the source's visualLetterIndex.
    var visualLetterIndex by remember { mutableStateOf<Int?>(null) }

    BoxWithConstraints(modifier) {
        // The chip's padding and each letter's 1 dp above and below, in whole pixels as the padding modifier lays them.
        val padding = with(density) { 8.dp.roundToPx() }
        val letterSpacing = with(density) { 1.dp.roundToPx() * 2 }
        // One letter's height at its 14 sp (the source's font-size): the mean of the alphabet's, measured, so the
        // letters fit whole exactly when their heights add up within the room (a letter of another script, Arabic,
        // stands taller through Android's fallback line spacing).
        val letterSize = remember(letters, style, textMeasurer) {
            if (letters.isEmpty()) 0f else letters.sumOf { textMeasurer.measure(it, style).size.height }.toFloat() / letters.size
        }
        // The container's room: the source's clientHeight.
        val height = if (constraints.hasBoundedHeight) (constraints.maxHeight - 2 * padding).toFloat() else Float.POSITIVE_INFINITY
        // The source's overflowDivider set to null: hidden letters leave no mark (no middle dot on a page).
        val shown = remember(letters, validLetters, height, letterSize, letterSpacing) {
            checkVisibleLetters(letters, height, letterSize, letterSpacing.toFloat(), validLetters, prioritizeHidingInvalidLetters = true, overflowDivider = null)
        }
        val visibleLetters = shown.visibleLetters
        val lettersShortened = shown.lettersShortened

        // Left-handed: the rail stands at the list's left edge, so its large letter comes after the chip, away from the
        // edge, as FlorisBoard's ImeUi lays its OneHandedPanel before or after the keyboard by OneHandedMode.
        // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
        // not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
        val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
        // The letter under the finger, large, level with it.
        val letter: @Composable () -> Unit = {
            Box(Modifier.width(64.dp)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = touched != null,
                    // The theme's springs: the scale on its spatial spec, the fade on its effects spec.
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#motionScheme
                    // The scale Material's menu pops from and to:
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Menu.kt#ClosedScaleTarget
                    enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.8f) + fadeIn(motion.fastEffectsSpec()),
                    exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f) + fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier.offset { IntOffset(0, (fingerY - with(density) { 28.dp.toPx() }).roundToInt()) }
                ) {
                    var last by remember { mutableStateOf("") }
                    touched?.let { last = it }
                    // The letter does nothing, so it is large plain text, no zone.
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Text(
                            last,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.Top) {
            if (oneHandedMode == OneHandedMode.END) letter()
            ZoneSurface(
                // The rail's chip: Material 3's large corner, 16 dp (ShapeDefaults,
                // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                shape = ShapeDefaults.Large,
                modifier = Modifier
                    // TalkBack: the rail's name, and every letter as an action, the hidden ones too.
                    .semantics {
                        contentDescription = "Jump to a letter"
                        customActions = validLetters.map { letter -> CustomAccessibilityAction(letter) { jump(letter); true } }
                    }
                    .pointerInput(letters, validLetters, visibleLetters, lettersShortened, letterSize) {
                        // The source's container: from the first item's centre to the last one's.
                        val letterHeight = letterSize + letterSpacing
                        var lastEmittedLetter: String? = null
                        // focusEvent: the letter under the finger set, then sent each time it changes.
                        fun focusEvent(y: Float) {
                            fingerY = y.coerceIn(0f, railHeight)
                            val (index, letterSelected) = letterFromCoordinates(
                                y, padding + letterHeight / 2f, (railHeight - 2 * padding - letterHeight).coerceAtLeast(1f),
                                visibleLetters, letters, validLetters, lettersShortened
                            )
                            visualLetterIndex = index
                            if (letterSelected != null && lastEmittedLetter != letterSelected) {
                                lastEmittedLetter = letterSelected
                                touched = letterSelected
                                haptics.tick()
                                jump(letterSelected)
                            }
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            // The chip stands centred in its target: a touch is read from the chip's own top.
                            val top = (size.height - railHeight) / 2f
                            focusEvent(down.position.y - top)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                focusEvent(change.position.y - top)
                            }
                            // focusEnd: the rail no longer active. Changed: the last letter sent is forgotten, so a
                            // touch on the same letter after the list moved jumps there again.
                            touched = null
                            visualLetterIndex = null
                            lastEmittedLetter = null
                        }
                    }
                    // Material's 48 dp target around the slim chip; above it, TalkBack and the touches take all of it.
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                    .minimumInteractiveComponentSize()
                    // A minimum width, never a fixed one: its letters are labelSmall, 14 sp since point 5, and grow with the font.
                    .widthIn(min = 28.dp)
                    .onSizeChanged { railHeight = it.height.toFloat().coerceAtLeast(1f) }
            ) {
                Layout(
                    content = {
                        visibleLetters.forEachIndexed { i, letter ->
                            val disabled = disableInvalidLetters && !isValid(letter, validLetters, null)
                            Text(
                                letter,
                                style = style,
                                fontWeight = if (i == visualLetterIndex) FontWeight.Bold else FontWeight.Medium,
                                color = if (i == visualLetterIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 1.dp)
                                    // The stylesheet's .letter-disabled.
                                    .then(if (disabled) Modifier.alpha(0.3f) else Modifier)
                            )
                        }
                    },
                    modifier = Modifier.padding(vertical = 8.dp)
                ) { measurables, constraints ->
                    val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                    val width = max(constraints.minWidth, placeables.maxOfOrNull { it.width } ?: 0)
                    // Shortened, the container takes the whole room and spreads its items with space-between (the
                    // stylesheet's .container); else the letters stack as a Column lays them.
                    val containerHeight = if (lettersShortened && constraints.hasBoundedHeight) constraints.maxHeight else placeables.sumOf { it.height }
                    layout(width, containerHeight) {
                        // The same letter's height as the touch reads, so the finger and the items agree.
                        val letterHeight = letterSize + letterSpacing
                        val between = if (placeables.size > 1) (containerHeight - letterHeight) / (placeables.size - 1) else 0f
                        var top = 0
                        placeables.forEachIndexed { i, placeable ->
                            val left = Alignment.CenterHorizontally.align(placeable.width, width, layoutDirection)
                            if (lettersShortened) {
                                placeable.place(left, (letterHeight / 2f + i * between - placeable.height / 2f).roundToInt())
                            } else {
                                placeable.place(left, top)
                                top += placeable.height
                            }
                        }
                    }
                }
            }
            if (oneHandedMode == OneHandedMode.START) letter()
        }
    }
}

/** The divider put where letters are hidden: index-scrollbar's overflowDivider. */
internal const val OVERFLOW_DIVIDER = "·"

/** What the rail shows, letters and dividers, and whether letters were hidden: the source's visibleLetters and _lettersShortened. */
internal data class VisibleLetters(val visibleLetters: List<String>, val lettersShortened: Boolean)

/**
 * The letters that fit in [height] pixels, each [letterSize] tall plus [letterSpacing]: all of them, or, when the room
 * is short, the letters without people dropped first (when [prioritizeHidingInvalidLetters]), then letters hidden by
 * halves from the middle, a divider in their place, the first and last kept.
 * https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#checkVisibleLetters
 * The source's letterSize is its font size, times magnificationMultiplier * 0.6 when letters magnify (not taken here);
 * its letterSpacing a number or a percentage of the height, here pixels.
 */
internal fun checkVisibleLetters(
    alphabet: List<String>,
    height: Float,
    letterSize: Float,
    letterSpacing: Float = 0f,
    validLetters: List<String>? = alphabet,
    prioritizeHidingInvalidLetters: Boolean = false,
    overflowDivider: String? = OVERFLOW_DIVIDER
): VisibleLetters {
    var newAlphabet = alphabet
    val size = letterSize + letterSpacing

    // Remove invalid letters (if set and necessary)
    if (prioritizeHidingInvalidLetters && validLetters != null && height / size < newAlphabet.size) {
        newAlphabet = validLetters
    }

    // Check if there is enough free space for letters
    val lettersShortened = height / size < newAlphabet.size
    if (lettersShortened) {
        val numHiddenLetters = newAlphabet.size - floor(height / size).toInt()

        // determine how many letters to hide
        val hiddenHalves = getNumHiddenHalves(numHiddenLetters.toDouble(), newAlphabet.size.toDouble()) + 1

        // split alphabet into two halves
        var alphabet1 = newAlphabet.subList(0, ceil(newAlphabet.size / 2.0).toInt())
        var alphabet2 = newAlphabet.subList(newAlphabet.size / 2, newAlphabet.size).reversed()

        repeat(hiddenHalves) {
            alphabet1 = alphabet1.filterIndexed { i, _ -> i % 2 == 0 }
            alphabet2 = alphabet2.filterIndexed { i, _ -> i % 2 == 0 }
        }

        // Changed: an odd alphabet has its middle letter in both halves, kept by both when its place is a multiple of
        // 2^hiddenHalves, which the source then shows twice (and, the middle hidden, it sets no divider between the
        // halves): here the middle letter is shown once, and the divider between the halves set for an odd alphabet
        // as for an even one. The source reads this.alphabet's parity; here that of the alphabet split, newAlphabet.
        if (newAlphabet.size % 2 == 1 && (newAlphabet.size / 2) % (1 shl hiddenHalves) == 0) alphabet2 = alphabet2.dropLast(1)

        // insert dots between letters
        alphabet1 = alphabet1.foldIndexed(mutableListOf<String>()) { i, prev, curr ->
            if (i > 0) {
                if (!overflowDivider.isNullOrEmpty()) prev.add(overflowDivider)
            }
            prev.add(curr)
            prev
        }
        alphabet2 = alphabet2.foldIndexed(mutableListOf<String>()) { i, prev, curr ->
            if (i > 0) {
                if (!overflowDivider.isNullOrEmpty()) prev.add(overflowDivider)
            }
            prev.add(curr)
            prev
        }

        if (alphabet2.isNotEmpty() && !overflowDivider.isNullOrEmpty()) alphabet1 = alphabet1 + overflowDivider
        newAlphabet = alphabet1 + alphabet2.reversed()
    }

    return VisibleLetters(newAlphabet, lettersShortened)
}

/** How many times the alphabet is halved again to hide [numHiddenLetters] of [total]. */
// https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#getNumHiddenHalves
internal fun getNumHiddenHalves(numHiddenLetters: Double, total: Double): Int {
    if (numHiddenLetters > total / 2) {
        return 1 + getNumHiddenHalves(numHiddenLetters % (total / 2), ceil(total / 2))
    }
    return 0
}

/** A letter with people, or the divider: what the rail may choose. */
// https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#isValid
internal fun isValid(letter: String, validLetters: List<String>?, overflowDivider: String? = OVERFLOW_DIVIDER): Boolean =
    validLetters?.contains(letter) != false || letter == overflowDivider

/**
 * The item nearest the finger and the letter chosen, from [y] in the rail's pixels: the container runs from [containerTop]
 * over [height]; shortened, the place maps onto every valid letter, so a hidden letter is chosen between its neighbours.
 * https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#setLetterFromCoordinates
 */
internal fun letterFromCoordinates(
    y: Float,
    containerTop: Float,
    height: Float,
    visibleLetters: List<String>,
    alphabet: List<String>,
    validLetters: List<String>?,
    lettersShortened: Boolean
): Pair<Int?, String?> {
    // Letters drawn outside the container may give values outside its height (min/max)
    val top = min(max(0f, y - containerTop), height)

    var topRelative = (top / height) * (visibleLetters.size - 1)
    val preferNext = topRelative.roundToInt() < topRelative
    topRelative = topRelative.roundToInt().toFloat()

    // Set visualLetterIndex to the closest valid letter
    val visualLetterIndex = getClosestValidLetterIndex(visibleLetters, validLetters ?: alphabet, topRelative.toInt(), preferNext)

    val letterSelected = if (lettersShortened) {
        if (validLetters != null) {
            validLetters.getOrNull(((top / height) * (validLetters.size - 1)).roundToInt())
        } else {
            getClosestValidLetterIndex(alphabet, alphabet, topRelative.toInt(), preferNext)?.let { alphabet.getOrNull(it) }
        }
    } else {
        visualLetterIndex?.let { visibleLetters.getOrNull(it) }
    }
    return visualLetterIndex?.takeIf { it >= 0 } to letterSelected
}

/** The index in [alphabet] of the valid letter nearest [visualLetterIndex], the next one on a tie when [preferNext]. */
// https://github.com/mooalot/index-scrollbar/blob/main/src/components/index-scrollbar/index-scrollbar.tsx#getClosestValidLetterIndex
internal fun getClosestValidLetterIndex(alphabet: List<String>, validLetters: List<String>, visualLetterIndex: Int, preferNext: Boolean): Int? {
    val lowercaseAlphabet = alphabet.map { it.lowercase() }
    val lowercaseValidLetters = validLetters.map { it.lowercase() }
    val validLettersAsNumbers = lowercaseValidLetters.map { lowercaseAlphabet.indexOf(it) }

    return if (validLettersAsNumbers.isNotEmpty()) {
        validLettersAsNumbers.reduce { prev, curr ->
            if (preferNext) {
                if (abs(curr - visualLetterIndex) > abs(prev - visualLetterIndex)) prev else curr
            } else {
                if (abs(curr - visualLetterIndex) < abs(prev - visualLetterIndex)) curr else prev
            }
        }
    } else {
        null
    }
}
