package com.yaz.contacts.feature.contact

import android.provider.ContactsContract
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.core.contacts.POSTER_STYLES
import com.yaz.contacts.core.security.SafeImages
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.feature.common.ContentOverChoices
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.feature.common.PageButtons
import com.yaz.contacts.feature.common.PageButtonsRoom
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.ContactPhotoManager
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LABEL_CONTRAST
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.calculateContrast
import com.yaz.contacts.ui.component.WholeText
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * How a person fills the screen when they call: their photo framed by the
 * fingers (pinch to zoom, drag to place), their name in a style, their
 * colour; their monogram when there is no photo. Dialer shows it; this
 * screen shows it the same way, at the phone's own proportions.
 */
@Composable
fun PosterScreen(
    id: Long, onBack: () -> Unit,
    // The contact as the store reads it; a screenshot test gives a fixed one, the phone's store being empty on the JVM.
    shown: Details? = null
) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<Details?>(null) }
    var look by remember { mutableStateOf(Look()) }
    LaunchedEffect(id) {
        details = (shown ?: store.details(id))?.also { look = it.look }
    }
    val photo by produceState<ImageBitmap?>(null, details?.id, ContactPhotoManager.refreshes) {
        val d = details ?: return@produceState
        value = withContext(Dispatchers.IO) {
            // The large photo, decoded away from the app like any picture from a sync.
            val bytes = runCatching {
                ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, ContactsContract.Contacts.getLookupUri(d.id, d.lookup), true)?.use { it.readBytes() }
            }.getOrNull()
            bytes?.let { SafeImages.decode(context, it, 2048) }?.asImageBitmap()
        }
    }
    var saving by remember { mutableStateOf(false) }

    val pageScroll = rememberScrollState()
    // The title bare and pinned, no Close or tick in a bar: Cancel and Save are two buttons at the bottom, in the
    // thumb's reach, Save filled (Frontr's point 55, Suite U10); the system back leaves as before.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    // The buttons' measured height (PageButtons' room): the poster and its choices end above them, at any font size.
    val buttonsRoom = remember { mutableStateOf(PageButtonsRoom) }
    FloatingFrame(
        bottom = 24.dp,
        scroll = pageScroll,
        softEdge = true,
        overlay = {
            PageButtons(Modifier.align(Alignment.BottomCenter), room = buttonsRoom) {
                BoldButton(filled = true, onClick = {
                        val d = details ?: return@BoldButton
                        if (saving) return@BoldButton
                        saving = true
                        scope.launch {
                            val ok = writer.save(d, d.copy(look = look), null) != null
                            saving = false
                            if (ok) {
                                haptics.done()
                                onBack()
                            } else haptics.reject()
                        }
                }) { Text("Save") }
                BoldButton(onClick = onBack) { Text("Cancel") }
            }
        },
        top = { FloatingTop(title = "Poster") }
    ) { padding ->
        val d = details
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            return@FloatingFrame
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxHeight
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/Scroll.kt#verticalScroll
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = PageGutter)
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding()))
            // At the phone's own proportions, as large as the window lets it be
            // while the styles and colours stay in sight below it.
            // The ratio is the screen's own, held upright, so Dialer's call screen (drawn on the whole screen,
            // bars included) shows exactly the frame set here: WindowManager.getMaximumWindowMetrics, whose
            // bounds include the system bars (https://developer.android.com/reference/android/view/WindowMetrics).
            val ratio = remember(context) {
                val bounds = context.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
                val short = minOf(bounds.width(), bounds.height()).toFloat()
                val long = maxOf(bounds.width(), bounds.height()).toFloat()
                if (short > 0f && long > 0f) short / long else 9f / 19.5f
            }
            // The 14 dp above the poster are not its own; the choices hold the gap under it and Cancel and Save's room.
            ContentOverChoices(room = room - padding.calculateTopPadding() - 14.dp, floor = 240.dp, choices = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
            ) {
            // The name's styles, each shown in its own letters.
            EvenRows(minSlot = 56.dp, gap = 8.dp, modifier = Modifier.widthIn(max = 520.dp)) {
                POSTER_STYLES.forEach { style ->
                    // A small choice, 16 dp: Material 3's large corner (ShapeDefaults,
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                    ZoneSurface(shape = ShapeDefaults.Large, accent = look.posterStyle == style, onClick = {
                        haptics.tick()
                        look = look.copy(posterStyle = style)
                    }) {
                        Text("Aa", style = nameStyle(style, 20f), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                    }
                }
            }
            // Each colour a 48 dp target, its disc in the middle; the chosen one marked in a colour that reads on it.
            // One group, one of its colours selected, as MonogramDialog's swatches:
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/selection/Selectable.kt#selectable
            EvenRows(minSlot = 48.dp, gap = 4.dp, modifier = Modifier.widthIn(max = 400.dp).selectableGroup()) {
                val accent = MaterialTheme.colorScheme.primary
                PERSON_COLOURS.forEachIndexed { index, c ->
                    val colour = if (c == 0) accent else Color(c)
                    val chosen = c == look.color
                    Box(
                        Modifier.clip(CircleShape)
                            .selectable(selected = chosen, role = Role.RadioButton) {
                                haptics.tick()
                                look = look.copy(color = c)
                            }
                            .semantics { setSwatchDescription(index, PERSON_COLOUR_DESCRIPTIONS) }
                            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                            .minimumInteractiveComponentSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(colour), contentAlignment = Alignment.Center) {
                            if (chosen) Box(Modifier.size(12.dp).clip(CircleShape).background(Color(contrast(colour.toArgb()))))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp + buttonsRoom.value))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
            }) {
                Poster(d.display, photo, look, Modifier.widthIn(max = 360.dp).aspectRatio(ratio, matchHeightConstraintsFirst = true)) { look = it }
            }
        }
        }
    }
}

/** The poster as Dialer draws it full screen: photo framed, dark fade, name on top. */
@Composable
fun Poster(name: String, photo: ImageBitmap?, look: Look, modifier: Modifier, onFrame: ((Look) -> Unit)? = null) {
    val pop = remember { Animatable(0.94f) }
    val popSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { pop.animateTo(1f, popSpec) }
    // With no colour chosen, Material's fixed dark shade of the primary, the same day and night: the words are white,
    // and the night's primary is a light tone they cannot be read on.
    val tone = if (look.color != 0) Color(look.color) else MaterialTheme.colorScheme.onPrimaryFixedVariant
    // A light chosen colour is deepened under a black scrim, only as far as the white words need. Read where the ground
    // is at its lightest: the gradient's middle, its colour at 0.95 over a white page. A photo covers ground and scrim.
    val testAlpha = remember(tone) {
        calculateMinimumAlpha(Color.Black, tone.copy(alpha = 0.95f).compositeOver(Color.White), Color.White, LABEL_CONTRAST)
    }
    // The gesture reads the framing as it is now, not as it was when the finger came down.
    val current by androidx.compose.runtime.rememberUpdatedState(look)
    val frame by androidx.compose.runtime.rememberUpdatedState(onFrame)
    Box(
        modifier
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .clip(ShapeDefaults.ExtraLarge)
            .background(Brush.radialGradient(listOf(tone.copy(alpha = 0.95f), darker(tone)), radius = 900f))
            .background(Color.Black.copy(alpha = testAlpha / 255f))
    ) {
        if (photo != null) {
            Canvas(
                Modifier.fillMaxSize().then(
                    if (onFrame == null) Modifier else Modifier.pointerInput(photo) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val look = current
                            val z = (look.posterZoom * zoom).coerceIn(1f, 4f)
                            val fit = max(this.size.width.toFloat() / photo.width, this.size.height.toFloat() / photo.height) * z
                            val w = photo.width * fit
                            val h = photo.height * fit
                            // The point of the photo at the centre moves against the finger, never leaving a gap.
                            val minX = this.size.width / 2f / w
                            val minY = this.size.height / 2f / h
                            val x = (look.posterX - pan.x / w).coerceIn(minX, 1f - minX)
                            val y = (look.posterY - pan.y / h).coerceIn(minY, 1f - minY)
                            frame?.invoke(look.copy(posterZoom = z, posterX = x, posterY = y))
                        }
                    }
                )
            ) {
                val fit = max(this.size.width / photo.width, this.size.height / photo.height) * look.posterZoom
                val w = photo.width * fit
                val h = photo.height * fit
                val minX = this.size.width / 2f / w
                val minY = this.size.height / 2f / h
                val cx = look.posterX.coerceIn(minX, 1f - minX)
                val cy = look.posterY.coerceIn(minY, 1f - minY)
                val left = this.size.width / 2f - cx * w
                val top = this.size.height / 2f - cy * h
                drawImage(photo, dstOffset = IntOffset(left.roundToInt(), top.roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f)))
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.25f to Color.Transparent))
            }
        }
        // The name on top; with no photo, their monogram under it, in the middle of the poster until a long name
        // reaches it, then lower and smaller, never across it: the name is measured first and never cut.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val above = (maxHeight - with(density) { (MonogramSize * MonogramLine).toDp() }) / 2
            // The kit's WholeText fits widths only, so on a short poster the name starts smaller: a twelfth of the
            // height as drawn, whatever the text size, room for many words.
            val most = with(density) { (maxHeight / 12).toSp() }.value.coerceIn(14f, 34f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // The name whole, at most 34 sp, never under 14 sp, on the lines it needs.
                WholeText(
                    if (look.posterStyle == "bold") name.uppercase() else name,
                    style = nameStyle(look.posterStyle, most).copy(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 12f)),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = above).padding(top = 48.dp, start = 16.dp, end = 16.dp)
                )
                if (photo == null) {
                    // No photo: their monogram, large, on their colour, as large as what the name leaves lets it be.
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/text/BasicText.kt#BasicText
                    // not ported: BasicText (called as it is)
                    val letters = look.letters.ifBlank { name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() } }
                    BasicText(
                        look.emoji.ifBlank { letters },
                        style = TextStyle(lineHeight = MonogramLine.em, fontWeight = FontWeight.Light, color = Color.White.copy(alpha = 0.92f)),
                        autoSize = TextAutoSize.StepBased(maxFontSize = MonogramSize),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

private const val MIN_ALPHA_SEARCH_MAX_ITERATIONS = 10
private const val MIN_ALPHA_SEARCH_PRECISION = 1

/**
 * The least alpha, 0 to 255, of the scrim [foreground] over the opaque [background] at which [words] reach
 * [minContrastRatio] on it: 0 when they already do, -1 when even the opaque scrim would not give it. ColorUtils' binary
 * search (its calculateMinimumAlpha), step for step; the contrast is read of the words over the scrimmed ground.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/core/core/src/main/java/androidx/core/graphics/ColorUtils.java#L199-L237
 * not ported: setAlphaComponent, compositeColors (platform: Compose's Color has copy and compositeOver)
 */
internal fun calculateMinimumAlpha(foreground: Color, background: Color, words: Color, minContrastRatio: Double): Int {
    require(background.alpha >= 1f) { "background can not be translucent: #" + Integer.toHexString(background.toArgb()) }
    // First lets check that a fully opaque foreground has sufficient contrast
    var testForeground = foreground.copy(alpha = 1f)
    var testRatio = calculateContrast(words, testForeground.compositeOver(background))
    if (testRatio < minContrastRatio) {
        // Fully opaque foreground does not have sufficient contrast, return error
        return -1
    }
    // The ground as it is reads already: no scrim.
    if (calculateContrast(words, background) >= minContrastRatio) return 0
    // Binary search to find a value with the minimum value which provides sufficient contrast
    var numIterations = 0
    var minAlpha = 0
    var maxAlpha = 255
    while (numIterations <= MIN_ALPHA_SEARCH_MAX_ITERATIONS && (maxAlpha - minAlpha) > MIN_ALPHA_SEARCH_PRECISION) {
        val testAlpha = (minAlpha + maxAlpha) / 2
        testForeground = foreground.copy(alpha = testAlpha / 255f)
        testRatio = calculateContrast(words, testForeground.compositeOver(background))
        if (testRatio < minContrastRatio) minAlpha = testAlpha else maxAlpha = testAlpha
        numIterations++
    }
    // Conservatively return the max of the range of possible alphas, which is known to pass.
    return maxAlpha
}

/** A poster's monogram, and the height of its line in that size. */
private val MonogramSize = 96.sp
private const val MonogramLine = 1.17f

/** The name's look for a poster style, at [size]. */
fun nameStyle(style: String, size: Float): TextStyle = when (style) {
    "bold" -> TextStyle(fontSize = (size * 1.15f).sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
    "light" -> TextStyle(fontSize = size.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = 1.sp)
    "serif" -> TextStyle(fontSize = size.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
    "round" -> TextStyle(fontSize = size.sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold)
    else -> TextStyle(fontSize = size.sp, fontWeight = FontWeight.Medium)
}

private fun darker(c: Color) = Color(c.red * 0.45f, c.green * 0.45f, c.blue * 0.55f, 1f)

