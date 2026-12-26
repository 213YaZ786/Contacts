package com.yaz.contacts.feature.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirst
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.CARD_CONTENT_START
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.ItemLeadingAvatarSize
import com.yaz.contacts.ui.component.ListCapsule
import com.yaz.contacts.ui.component.QuietButton
import com.yaz.contacts.ui.component.FloatingPane
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.LABEL_CONTRAST
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.readableOver
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.washedGround
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The widest a line of the list grows on a tablet. */
val LineWidth = 640.dp

/**
 * The name of a contact that has none, as the model's list shows its missing_name; the contact's page says the same.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/list/ContactListAdapter.java#mUnknownNameText
 */
private const val mUnknownNameText = "No name"

/**
 * A person in a list: their face, their name, one line under it, the star;
 * a tap opens them, a long press offers the rest. [selected] marks it in a
 * choice of several.
 */
@Composable
fun PersonLine(
    name: String,
    photo: String?,
    subtitle: String?,
    starred: Boolean,
    /** Null: the line itself does nothing, its [trailing] buttons do. */
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accent: Boolean = selected,
    subtitleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onLongPress: (() -> Unit)? = null,
    look: com.yaz.contacts.core.contacts.Look? = null,
    // What stands at the line's start when it is not a person's face: Material 3's ListItem slot.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/ListItem.kt#ListItem
    leadingContent: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val haptics = rememberHaptics()
    // The quiet ink reads over the strongest halo behind the glass (the kit's readableOver), or gives way to onSurface.
    val glass = LocalGlass.current
    val subtitleInk = if (glass == null) subtitleColor
    else readableOver(washedGround(glass.haloGround ?: glass.ground, glass.zoneTint), subtitleColor, MaterialTheme.colorScheme.onSurface, LABEL_CONTRAST)
    // The capsule of every app's lists (the kit's ListCapsule).
    ListCapsule(
        accent = accent,
        modifier = modifier.widthIn(max = LineWidth).fillMaxWidth(),
        onClickLabel = "Open",
        onLongClickLabel = if (onLongPress != null) "More" else null,
        onClick = onOpen?.let {
            {
                haptics.tick()
                onOpen()
            }
        },
        onLongClick = onLongPress,
        face = {
            Box {
                if (leadingContent != null) leadingContent() else ContactAvatar(name, photo, ItemLeadingAvatarSize, look = look?.forAvatar())
                if (selected) {
                    Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).graphicsLayer { }, contentAlignment = Alignment.Center) {
                        Icon(AppIcons.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        end = trailing
    ) {
        // The name wraps and the line grows with it; the star keeps its room at the end of the first line.
        Row(verticalAlignment = Alignment.Top) {
            WrappedName(name.ifBlank { mUnknownNameText }, MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
            if (starred) {
                Spacer(Modifier.width(6.dp))
                Icon(AppIcons.Star, contentDescription = "Favorite", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp).size(16.dp))
            }
        }
        // A company or an address is never cut either: it wraps under the name. On the accent, it takes the line's
        // content colour, which ZoneSurface works out against its accent wash; onSurfaceVariant is made for
        // the plain ground and falls under 4.5 on the wash at night.
        subtitle?.let {
            WrappedName(it, MaterialTheme.typography.bodyMedium, color = if (accent) androidx.compose.ui.graphics.Color.Unspecified else subtitleInk)
        }
    }
}

/**
 * A name that wraps between words and is never cut: its one word too long for the line shrinks, last, to the size
 * at which it fits, never under ReadableMinSize (the kit's rememberGroupLabelSize asked of one label), and only then
 * breaks. Frontr's folder rows draw the folder's name as a Text with no maxLines, so a long name takes the lines it
 * needs and the row grows with it (FolderBody's name); the shrinking of a single long word is the kit's ladder.
 * Ported from https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FoldersScreen
 * not ported: FoldersScreen, FoldersContent, FolderZone and the rest of FolderBody (the chevron, the count of
 * subreddits, the folder's accounts), NameDialog (Reddit folders, which Contacts has none of).
 */
@Composable
fun WrappedName(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    textAlign: TextAlign? = null
) {
    // Drawn by the kit's WholeText: the same ladder, the line height following the size (em), and the layout allowed
    // to break after a hyphen, so "Delacroix-Beaumont" breaks after "Delacroix-" rather than inside a word.
    com.yaz.contacts.ui.component.WholeText(
        text,
        style = style,
        modifier = modifier,
        color = color,
        textAlign = textAlign ?: TextAlign.Unspecified
    )
}

/** A favourite as a face with the first name under it, a tile of a grid that wraps. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FaceTile(name: String, photo: String?, onOpen: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier, look: com.yaz.contacts.core.contacts.Look? = null) {
    val haptics = rememberHaptics()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeDefaults.ExtraLarge)
            .combinedClickable(
                onClick = {
                    haptics.tick()
                    onOpen()
                },
                onLongClick = onLongPress
            )
            .padding(vertical = 6.dp)
    ) {
        ContactAvatar(name, photo, 60.dp, look = look?.forAvatar())
        Spacer(Modifier.size(6.dp))
        // The first name whole: a long one shrinks, then breaks, never cut.
        WrappedName(
            name.substringBefore(' ').ifBlank { name },
            MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center
        )
    }
}

/** A heading over a part of a list: a letter, Favorites. */
@Composable
fun ListHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
        // On the line of its rows' content (ListCapsule's).
        modifier = modifier.widthIn(max = LineWidth).fillMaxWidth().padding(start = CARD_CONTENT_START, top = 10.dp)
    )
}

/**
 * [content] above [choices], sized in one pass so nothing jumps: the choices are measured first and the content takes
 * what [room] they leave, from [floor] to [ceiling]. The room is given, as under a scroll the height has no bound; a
 * short window then scrolls to all of it. [choices] is the source's navigation suite, placed under the content.
 */
// https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3-adaptive-navigation-suite/src/commonMain/kotlin/androidx/compose/material3/adaptive/navigationsuite/NavigationSuiteScaffold.kt#L394-L482
@Composable
fun ContentOverChoices(
    room: Dp,
    floor: Dp,
    choices: @Composable () -> Unit,
    ceiling: Dp = Dp.Infinity,
    content: @Composable () -> Unit,
) {
    Layout({
        // Wrap the choices and content composables each in a Box to not propagate the parent's min constraints to
        // its children.
        Box(Modifier.layoutId(NavigationSuiteLayoutIdTag)) { choices() }
        Box(Modifier.layoutId(ContentLayoutIdTag), contentAlignment = Alignment.TopCenter) { content() }
    }) { measurables, constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val navigationPlaceable =
            measurables.fastFirst { it.layoutId == NavigationSuiteLayoutIdTag }.measure(looseConstraints)
        val layoutWidth = constraints.maxWidth
        val contentHeight = (room.roundToPx() - navigationPlaceable.height)
            .coerceAtLeast(floor.roundToPx())
            .coerceAtMost(ceiling.roundToPx())
        // The whole width, so the content stands in its middle.
        val contentPlaceable =
            measurables
                .fastFirst { it.layoutId == ContentLayoutIdTag }
                .measure(constraints.copy(minWidth = layoutWidth, minHeight = contentHeight, maxHeight = contentHeight))
        layout(layoutWidth, contentHeight + navigationPlaceable.height) {
            // Place content above the choices.
            contentPlaceable.placeRelative(0, 0)
            navigationPlaceable.placeRelative(0, contentHeight)
        }
    }
}

private const val NavigationSuiteLayoutIdTag = "navigationSuite"
private const val ContentLayoutIdTag = "content"

/** What was just done, with a way to take it back while the ring empties. */
@Stable
class UndoState {
    var shown by mutableStateOf<Undo?>(null)
        private set
    fun show(message: String, undo: (() -> Unit)?) {
        shown = Undo(message, undo, System.nanoTime())
    }
    fun clear() {
        shown = null
    }
    data class Undo(val message: String, val undo: (() -> Unit)?, val at: Long)
}

/** The one undo of the app, so a delete on a page can be taken back from the list it returns to. */
@Composable
fun rememberUndo(): UndoState = org.koin.compose.koinInject()

/** The undo pill of glass at the bottom, gone after five seconds. */
@Composable
fun BoxScope.UndoPill(state: UndoState, bottom: androidx.compose.ui.unit.Dp = 24.dp) {
    val shown = state.shown
    val haptics = rememberHaptics()
    val ring = remember { Animatable(1f) }
    LaunchedEffect(shown?.at) {
        if (shown == null) return@LaunchedEffect
        ring.snapTo(1f)
        // A countdown, not a motion: the ring drains at an even pace over the undo's own time, so it keeps its tween.
        ring.animateTo(0f, tween(UNDO_MS, easing = LinearEasing))
        state.clear()
    }
    AnimatedVisibility(
        visible = shown != null,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = maxOf(bottom, com.yaz.contacts.ui.component.LocalDockPadding.current), start = PageGutter, end = PageGutter)
    ) {
        var last by remember { mutableStateOf<UndoState.Undo?>(null) }
        shown?.let { last = it }
        val current = last ?: return@AnimatedVisibility
        FloatingPane(shape = CircleShape) {
            // Left-handed: Undo before the message, on the thumb's side, as FlorisBoard's ImeUi lays its OneHandedPanel
            // before or after the keyboard by OneHandedMode. A pill with no button reads the same for both hands.
            // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
            // not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
            val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
            val panelSide = if (current.undo != null) oneHandedMode else OneHandedMode.END
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = if (panelSide == OneHandedMode.START) 6.dp else 20.dp,
                    end = if (panelSide == OneHandedMode.START) 20.dp else 6.dp,
                    top = 4.dp, bottom = 4.dp
                )
            ) {
                // The message names a person: it wraps rather than being cut.
                if (panelSide == OneHandedMode.END) Text(current.message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false).widthIn(max = 260.dp))
                current.undo?.let { undo ->
                    if (panelSide == OneHandedMode.END) Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        haptics.firm()
                        state.clear()
                        undo()
                    }) {
                        Box(contentAlignment = Alignment.Center) {
                            // The ring in the scheme's accent, Material's colour of a progress indicator.
                            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#colorScheme
                            val colour = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            androidx.compose.foundation.Canvas(Modifier.size(30.dp)) {
                                drawArc(
                                    color = colour,
                                    startAngle = -90f, sweepAngle = 360f * ring.value, useCenter = false,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                            }
                            Icon(AppIcons.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Undo")
                    }
                    if (panelSide == OneHandedMode.START) Spacer(Modifier.width(8.dp))
                } ?: Spacer(Modifier.width(14.dp))
                if (panelSide == OneHandedMode.START) Text(current.message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false).widthIn(max = 260.dp))
            }
        }
    }
}

private const val UNDO_MS = 5000

/** "Delete N?" with what happens: kept in the trash, so it can come back. */
@Composable
fun DeleteQuestion(what: String, days: Int, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val haptics = rememberHaptics()
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete $what?") },
        text = { Text("Kept $days days in the trash") },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                haptics.reject()
                onDelete()
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Runs [block] in a scope tied to the screen. */
@Composable
fun rememberLauncher(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { block -> scope.launch { block() } }
}

/** A short wait before a motion that follows another. */
suspend fun settle(ms: Long = 120) = delay(ms)

/** Space between items of a list. */
val ListGap = Arrangement.spacedBy(8.dp)
