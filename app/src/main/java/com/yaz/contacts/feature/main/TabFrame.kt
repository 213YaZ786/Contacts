package com.yaz.contacts.feature.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clipScrollableContainer
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yaz.contacts.feature.pick.edgeToEdgeBottom
import com.yaz.contacts.navigation.LocalReadableInset
import com.yaz.contacts.ui.component.FloatingAction
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LocalFrameScroll
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.component.ProvideBounce
import com.yaz.contacts.ui.component.SoftEdgeLength
import com.yaz.contacts.ui.component.TopActionSize
import com.yaz.contacts.ui.component.WholeText
import com.yaz.contacts.ui.component.easedVerticalGradient
import com.yaz.contacts.ui.component.rememberGroupLabelSize
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.LocalGlassBackdrop
import com.yaz.contacts.ui.glass.glassSource
import com.yaz.contacts.ui.glass.rememberGlassBackdrop
import com.yaz.contacts.ui.icon.AppIcons
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The main screen's frame. The content takes the whole screen, top to
 * bottom; its name, the way to tidy up and to Settings and the setup step
 * while it is missing float over it in glass. A page with a bar of its own
 * ([controls]: All's search) has it under them, moving with that page; the
 * others open theirs ([search]) from a magnifier, in the name's place.
 */
@Composable
fun TabFrame(
    title: String,
    onOpenSettings: () -> Unit,
    onTitle: (() -> Unit)? = null,
    onOpenTidy: (() -> Unit)? = null,
    /** Something waits in Tidy up (people saved twice): a red dot on its button. */
    tidyWaiting: Boolean = false,
    /** The names of all the tabs, [title] being one: on one line and at one size, so the header keeps its height from tab to tab. Empty: a view of its own, its name on the lines it needs. */
    tabTitles: List<String> = emptyList(),
    /** Whether the [search] is open; closed, the magnifier ([onSearch]) stands beside Settings. */
    searchOpen: Boolean = false,
    onSearch: (() -> Unit)? = null,
    search: (@Composable () -> Unit)? = null,
    controls: (@Composable () -> Unit)? = null,
    controlsRow: ControlsRowHeights = remember { ControlsRowHeights() },
    /** How many pages after the one in view the page of [controls] is, less than 0 before it; read when placing. */
    controlsPage: () -> Float = { 0f },
    overlay: @Composable BoxScope.() -> Unit = {},
    /** The content's own scroll state: a drag on the header scrolls it (FloatingFrame's `scroll`). */
    scroll: ScrollableState? = null,
    /** The pages on screen, each with its own list's state, read when drawing the top fade; null: one span, [scroll]. */
    fadeSpans: (() -> List<FadeSpan>)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    // Room for the dock at rest, the dock itself standing on the navigation bar; with the keyboard up, the list ends
    // above it instead (the dock stays under it).
    val bottomInset = edgeToEdgeBottom()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The magnifier beside Settings in the top bar's trailing slot, wrapped in a Row as a top app bar's actionsRow
    // (Arrangement.End: Settings at the edge, the magnifier toward the title). Left-handed the kit lays the slot at the
    // start, so the row turns to Arrangement.Start with Settings first, still at the edge. The slot is one action wide:
    // the row overflows it toward the title (wrapContentWidth unbounded), and the title keeps clear of that room.
    // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/TabFrame.kt#TabFrame
    // not ported: ongoingCall, islandSmall, ReturnToCallPill (platform: calls belong to Dialer alone)
    val leftHanded = LocalLeftHanded.current
    val magnifier = onSearch != null && !searchOpen
    val actionsRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.wrapContentWidth(align = if (leftHanded) Alignment.Start else Alignment.End, unbounded = true),
            horizontalArrangement = Arrangement.spacedBy(ActionsSpacing, if (leftHanded) Alignment.Start else Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leftHanded) FloatingAction(AppIcons.Settings, "Settings", onOpenSettings)
            if (magnifier) FloatingAction(AppIcons.Search, "Search", { onSearch() })
            if (!leftHanded) FloatingAction(AppIcons.Settings, "Settings", onOpenSettings)
        }
    }
    TabFrameLayout(
        bottom = maxOf(120.dp, navigationBar + com.yaz.contacts.ui.component.DockClearance + 8.dp, bottomInset + 8.dp),
        scroll = scroll,
        fadeSpans = fadeSpans,
        controls = controls,
        controlsRow = controlsRow,
        controlsPage = controlsPage,
        overlay = overlay,
        top = {
            FloatingTop(
                title = title,
                center = when {
                    tabTitles.isNotEmpty() -> { { TabTitle(title, tabTitles, onTitle, searchOpen, if (magnifier) TopActionSize + ActionsSpacing else 0.dp, search) } }
                    onTitle != null -> { { TitleChoice(title, onTitle) } }
                    else -> null
                },
                leading = onOpenTidy?.let { tidy -> { TidyButton(tidyWaiting, tidy) } },
                trailing = actionsRow
            )
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.TopCenter) { SetupZone() }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize()) { content(padding) }
    }
}

/**
 * The tab's name, or the search in its place. All the names are drawn at the one size at which the longest fits on one
 * line beside the magnifier (its spaces measured as no place to break), and the row is as tall as the tallest of them
 * (one line, but for the largest font on a narrow phone, where a name breaks at the smallest size), so the header is as
 * tall on every tab. The names are measured as the kit's groupLabelSize measures a group.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/ui/component/GroupLabelSize.kt#groupLabelSize
 * not ported: groupLabelSize (in app/src/main/java/com/yaz/contacts/ui/component/GroupLabelSize.kt#groupLabelSize)
 */
@Composable
private fun TabTitle(title: String, tabTitles: List<String>, onTitle: (() -> Unit)?, searchOpen: Boolean, actionsRoom: Dp, search: (@Composable () -> Unit)?) {
    val typography = MaterialTheme.typography
    val style = if (onTitle != null) typography.titleMedium else typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The room the title always has, the magnifier shown or not: the size does not change with it.
        val textWidth = maxWidth - TopActionSize - ActionsSpacing - 1.dp - if (onTitle != null) TitleChoiceSides else 0.dp
        val size = rememberGroupLabelSize(remember(tabTitles) { tabTitles.map { it.replace(' ', '\u00A0') } }, style, textWidth)
        val sized = style.copy(fontSize = size, lineHeight = style.lineHeight * (size.value / style.fontSize.value))
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val titleHeight = remember(tabTitles, sized, textWidth, measurer, density) {
            val limit = with(density) { textWidth.roundToPx().coerceAtLeast(0) }
            // Broken as the kit's WholeText breaks a word too wide at the smallest size.
            val drawn = sized.copy(lineBreak = LineBreak.Simple, hyphens = Hyphens.Auto)
            with(density) { tabTitles.maxOf { measurer.measure(it, drawn, constraints = Constraints(maxWidth = limit)).size.height }.toDp() }
        }
        ListTopRow(
            open = searchOpen && search != null,
            rowHeight = maxOf(TopActionSize, if (onTitle != null) titleHeight + TitleChoicePadding * 2 else titleHeight),
            field = { search?.invoke() }
        ) {
            TopAppBarLayout(actionsRoom) {
                if (onTitle != null) TitleChoice(title, onTitle, sized)
                // FloatingTop's own title: the accent, the screen's heading.
                else WholeText(
                    title,
                    style = sized,
                    color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
            }
        }
    }
}

/**
 * The header's middle, SMS's ListTopRow: what the list is named ([capsule]), or the search field ([field]) in its place
 * while the search is [open], each centred in one row's height, so the top never changes height when the search opens or
 * closes and nothing under it moves. The swap on the theme's motion scheme: the fade on defaultEffectsSpec, the size on
 * defaultSpatialSpec. The field, taller than the row, lies over FloatingTop's own room above and below it.
 * https://raw.githubusercontent.com/213YaZ786/SMS/main/app/src/main/java/com/yaz/sms/feature/conversations/ConversationsScreen.kt#ListTopRow
 */
@Composable
private fun ListTopRow(open: Boolean, rowHeight: Dp, field: @Composable () -> Unit, capsule: @Composable () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedContent(
        open,
        transitionSpec = {
            (fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.defaultEffectsSpec()))
                .using(SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> motionScheme.defaultSpatialSpec() }))
        },
        contentAlignment = Alignment.Center,
        label = "search"
    ) { isVisible ->
        // fixed size: the tallest of the tabs' names at any font scale, the same for the three and with the search open
        Box(Modifier.fillMaxWidth().height(rowHeight).wrapContentHeight(unbounded = true), contentAlignment = Alignment.Center) {
            if (isVisible) field() else capsule()
        }
    }
}

/**
 * The title as Material's centred top bar places it: in the middle of the whole width, moved toward the start only as far
 * as the actions ([actionIconsWidth]) would overlap it. Left-handed the actions stand at the start, so it moves the other
 * way.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AppBar.kt#TopAppBarLayout
 * not ported: navigationIcon, actionIcons, subtitle, titleBaseline (in app/src/main/java/com/yaz/contacts/ui/component/FloatingPane.kt#FloatingTop)
 */
@Composable
private fun TopAppBarLayout(actionIconsWidth: Dp, title: @Composable () -> Unit) {
    val leftHanded = LocalLeftHanded.current
    Layout(content = title, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val end = actionIconsWidth.roundToPx()
        val titlePlaceable = measurables.first().measure(constraints.copy(minWidth = 0, maxWidth = (constraints.maxWidth - end).coerceAtLeast(0)))
        layout(constraints.maxWidth, titlePlaceable.height) {
            // Align using the maxWidth. We will adjust the position later according to the start and end.
            var titleX = (constraints.maxWidth - titlePlaceable.width) / 2
            // Reposition the title based on the end (i.e. the action widths).
            if (titleX + titlePlaceable.width > constraints.maxWidth - end) {
                titleX += (constraints.maxWidth - end) - (titleX + titlePlaceable.width)
            }
            titlePlaceable.placeRelative(x = if (leftHanded) constraints.maxWidth - titleX - titlePlaceable.width else titleX, y = 0)
        }
    }
}

/** The name of what is shown, a tap away from the other views. */
@Composable
private fun TitleChoice(title: String, onClick: () -> Unit, style: TextStyle = MaterialTheme.typography.titleMedium) {
    val haptics = com.yaz.contacts.ui.component.rememberHaptics()
    com.yaz.contacts.ui.component.FloatingPane(shape = androidx.compose.foundation.shape.CircleShape, onClick = { haptics.tick(); onClick() }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            // At least Material's 48 dp target, its words in the middle.
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
            // not ported: minimumInteractiveComponentSize (platform: material3's own, called as it is)
            modifier = Modifier.minimumInteractiveComponentSize().padding(start = 18.dp, end = 12.dp, top = TitleChoicePadding, bottom = TitleChoicePadding)
        ) {
            // On the lines it needs, never cut, a word too wide shrinking last as the kit's title does (WholeText), the
            // chevron kept at its end; weight(fill = false) is how Row shares the width with a trailing icon.
            // Every title in the accent (the user, 2026-10-31), as Modules' SettingsSectionTitle.
            WholeText(title, style = style, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f, fill = false))
            androidx.compose.material3.Icon(AppIcons.ExpandMore, null, modifier = Modifier.padding(start = 4.dp).size(20.dp))
        }
    }
}

/**
 * The way to Tidy up. While something waits there, a red dot sits on the
 * button's upper right, breathing softly, and the icon gives a small shake
 * every few seconds, enough to be noticed, never a bother.
 */
@Composable
private fun TidyButton(waiting: Boolean, onClick: () -> Unit) {
    // The shake on the theme's fast spatial spring (Suite U19); the dot rests as Material's small badge does.
    val jolt = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(waiting) {
        while (waiting) {
            kotlinx.coroutines.delay(4_000)
            for (angle in listOf(-14f, 12f, -9f, 6f, -3f, 0f)) shake.animateTo(angle, jolt)
        }
        shake.snapTo(0f)
    }
    Box(Modifier.graphicsLayer { rotationZ = shake.value }) {
        FloatingAction(AppIcons.Merge, if (waiting) "Tidy up, something to look at" else "Tidy up", onClick)
        // Material's small badge (6 dp, its error colour), with no ring around it (no border effect, Suite U19).
        if (waiting) androidx.compose.material3.Badge(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).testTag("tidy-dot"))
    }
}

/**
 * Dialer's TabFrameLayout: the header is subcomposed and measured first, the content's padding is set from its height,
 * and only then is the content subcomposed and measured, all in one layout pass, so no frame draws a row under the
 * header; the fade is drawn once per page on screen. Here the [controls]' row belongs to one page: it is measured
 * between the two and placed under the header, as far to the side as its page is ([controlsPage]), its height noted in
 * [controlsRow] for that page's padding alone. Off the screen it is not composed, its height kept.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/TabFrame.kt#TabFrameLayout
 * not ported: onTouch, onListTouch (platform: no dialpad floats here), contentTop (platform: no action mode row)
 */
@Composable
private fun TabFrameLayout(
    bottom: Dp,
    top: @Composable ColumnScope.() -> Unit,
    scroll: ScrollableState? = null,
    fadeSpans: (() -> List<FadeSpan>)? = null,
    controls: (@Composable () -> Unit)? = null,
    controlsRow: ControlsRowHeights,
    controlsPage: () -> Float,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val density = LocalDensity.current
    val look = LocalGlass.current
    val backdrop = rememberGlassBackdrop()
    // The header's own height, written while it is measured, read when drawing the soft edge.
    val headerState = remember { mutableStateOf(0.dp) }
    val headerNow: () -> Dp = { headerState.value }
    // Create the backing value for the content padding. These values will be updated during measurement, but before
    // subcomposing the body content. Remembering and updating a single PaddingValues avoids needing to recompose when
    // the values change (ScaffoldLayout's own words).
    val contentPadding = remember {
        object : PaddingValues {
            var paddingHolder by mutableStateOf(PaddingValues(0.dp))

            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                paddingHolder.calculateLeftPadding(layoutDirection)

            override fun calculateTopPadding(): Dp = paddingHolder.calculateTopPadding()

            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                paddingHolder.calculateRightPadding(layoutDirection)

            override fun calculateBottomPadding(): Dp = paddingHolder.calculateBottomPadding()
        }
    }
    // How far down a page fades: the header, and the row of controls on the page that has it.
    val fadeHeight: (FadeSpan) -> Float = { span -> with(density) { (headerNow() + if (span.controls) controlsRow.row else 0.dp).toPx() } }
    // The fade's strength read when drawing from the list of each page, its own state: a tab at rest shows no fade
    // whatever another tab scrolled, and a list a query shortens back to its top loses it.
    val edgeStrength: (FadeSpan) -> Float = { span -> topFadingEdgeStrength(span.scroll, fadeHeight(span)) }
    // A drag on the header drives the content's own state, as a drag on the content does (Scrollable.kt's
    // ScrollableDefaults.reverseDirection and flingBehavior, as FloatingFrame's dragScroll).
    val dragScroll: Modifier = if (scroll != null) {
        val fling = ScrollableDefaults.flingBehavior()
        Modifier.scrollable(
            state = scroll,
            orientation = Orientation.Vertical,
            overscrollEffect = null,
            bringIntoViewSpec = PinnedHeaderSpec,
            reverseDirection = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Vertical, false),
            flingBehavior = fling
        )
    } else Modifier
    val readableInset = LocalReadableInset.current
    val glassBackdrop = backdrop.takeIf { look != null }

    val topBar: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
            Column(Modifier.fillMaxWidth().padding(horizontal = readableInset).then(dragScroll)) {
                // The content runs under the status bar, the panes start below it.
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                top()
            }
        }
    }
    // The row of controls while any of it is on screen, and until its height is known. It stands inside the page's gutter,
    // so nothing of it shows until its page is in by more than that: the pager's spring, cut short at the first and the
    // last page, comes to rest a pixel off, and that page is not in view.
    val currentControlsPage by rememberUpdatedState(controlsPage)
    var frameWidth by remember { mutableIntStateOf(0) }
    val gutter = with(density) { PageGutter.roundToPx() }
    val controlsInView by remember(gutter) { derivedStateOf { abs((currentControlsPage() * frameWidth).roundToInt()) < frameWidth - gutter } }
    val controlsShown = controls != null && (controlsInView || controlsRow.row == 0.dp)
    // The row itself whether shown or not: taken away, it goes with its slot and never measures as empty before that.
    val controlsBar: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
            // Clipped at the sides as its page is, so on a wide window it never slides over the page beside the list.
            Box(Modifier.fillMaxSize().clipScrollableContainer(Orientation.Horizontal)) {
                Box(
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        controlsRow.row = placeable.height.toDp()
                        layout(placeable.width, placeable.height) {
                            placeable.placeRelative((currentControlsPage() * constraints.maxWidth).roundToInt(), 0)
                        }
                    }.fillMaxWidth().padding(horizontal = readableInset).then(dragScroll)
                ) { controls?.invoke() }
            }
        }
    }
    val body: @Composable () -> Unit = {
        // The fade is outside glassSource: the backdrop records the content whole.
        Box(
            Modifier.fillMaxSize()
                .softTopEdges(fadeHeight, edgeStrength, fadeSpans, scroll, controls != null)
                .then(if (look != null) Modifier.glassSource(backdrop, look) else Modifier)
        ) {
            ProvideBounce { content(contentPadding) }
        }
    }
    // What else floats over the content in glass; in a box of the frame's size, so its pieces align in it as they did
    // in the frame's own Box.
    val floating: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop, LocalFrameScroll provides dragScroll) {
            Box(Modifier.fillMaxSize()) { overlay() }
        }
    }

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val layoutWidth = constraints.maxWidth
        val layoutHeight = constraints.maxHeight
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val topBarPlaceables = subcompose(TabFrameContent.TopBar, topBar).map { it.measure(looseConstraints) }
        val topBarHeight = topBarPlaceables.maxOfOrNull { it.height } ?: 0

        // Update the backing state for the content padding before subcomposing the body, the controls' row before it too.
        frameWidth = layoutWidth
        headerState.value = topBarHeight.toDp()
        contentPadding.paddingHolder = PaddingValues(top = topBarHeight.toDp(), bottom = bottom)
        if (controls == null) controlsRow.row = 0.dp
        val controlsPlaceables = if (!controlsShown) emptyList()
        else subcompose(TabFrameContent.Controls, controlsBar).map { it.measure(looseConstraints) }

        val bodyContentPlaceables = subcompose(TabFrameContent.MainContent, body).map { it.measure(looseConstraints) }
        val overlayPlaceables = subcompose(TabFrameContent.Overlay, floating).map { it.measure(looseConstraints) }

        layout(layoutWidth, layoutHeight) {
            // Placed to keep the keyboard focus order (header first) and drawn by zIndex, the header over the content,
            // the overlay over both.
            topBarPlaceables.forEach { it.place(0, 0, zIndex = TopBarZIndex) }
            controlsPlaceables.forEach { it.place(0, topBarHeight, zIndex = TopBarZIndex) }
            bodyContentPlaceables.forEach { it.place(0, 0, zIndex = ContentZIndex) }
            overlayPlaceables.forEach { it.place(0, 0, zIndex = OverlayZIndex) }
        }
    }
}

/**
 * A header's children are pinned, never the list's content: when one takes focus, the scrollable that carries the
 * header's drag must not scroll the list to bring it into view (ContentInViewNode#bringChildIntoView asks the spec).
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/gestures/BringIntoViewSpec.kt#BringIntoViewSpec
 * not ported: scrollAnimationSpec (platform: deprecated by androidx, no longer supported)
 * not ported: defaultCalculateScrollDistance, DefaultBringIntoViewSpec (platform: internal to androidx, ours asks no scroll)
 */
private val PinnedHeaderSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

/**
 * The controls' row's measured height, written in the frame's measure pass before the content is subcomposed, read by the
 * padding and the fade of its page. Held by the screen, which gives it to that page ([ControlsPadding]).
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/TabFrame.kt#ControlsRowHeights
 */
@Stable
class ControlsRowHeights {
    var row by mutableStateOf(0.dp)
}

/**
 * The padding of the page that has the controls: the frame's, the controls' row added under the header, as the kit's
 * HeaderPadding gives a page its header's height now.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/ui/component/FloatingPane.kt#HeaderPadding
 */
@Stable
class ControlsPadding(private val padding: PaddingValues, private val controlsRow: ControlsRowHeights) : PaddingValues {
    override fun calculateTopPadding(): Dp = padding.calculateTopPadding() + controlsRow.row
    override fun calculateBottomPadding(): Dp = padding.calculateBottomPadding()
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = padding.calculateLeftPadding(layoutDirection)
    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = padding.calculateRightPadding(layoutDirection)
}

/**
 * One page on screen for the top fade: its [left] and [right] edge in px of the frame, its list's [scroll] state, and
 * whether it has the [controls]' row, under which it fades too.
 */
@Immutable
class FadeSpan(val left: Float, val right: Float, val scroll: ScrollableState?, val controls: Boolean)

/** What the last draw of [softTopEdges] used, for the tests: each span's left, right, height and strength. */
internal object FadeProbe {
    var drawn: List<List<Float>> = emptyList()
}

/**
 * The kit's softTopEdge drawn once per span: the same offscreen layer, the same eased gradient erased with DstOut, one
 * rect per span of the width, each with its own [height] and its own [strength] (its page's list), so two pages on screen
 * fade apart. No [spans] given: one span, the whole width, [scroll]'s.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/TabFrame.kt#softTopEdges
 */
private fun Modifier.softTopEdges(
    height: (FadeSpan) -> Float,
    strength: (FadeSpan) -> Float,
    spans: (() -> List<FadeSpan>)?,
    scroll: ScrollableState?,
    controls: Boolean
): Modifier =
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val shown = spans?.invoke() ?: listOf(FadeSpan(0f, size.width, scroll, controls))
            FadeProbe.drawn = shown.map { listOf(it.left, it.right, height(it), strength(it)) }
            shown.forEach { span ->
                val s = strength(span)
                if (s <= 0f) return@forEach
                val end = height(span)
                drawRect(
                    brush = Brush.easedVerticalGradient(
                        easing = EaseInOut,
                        startY = end,
                        endY = end + SoftEdgeLength.toPx()
                    ),
                    topLeft = Offset(span.left, 0f),
                    size = Size(span.right - span.left, size.height),
                    alpha = s,
                    blendMode = BlendMode.DstOut
                )
            }
        }

/**
 * How strong the top fade is over [scroll], 0 to 1: ScrollView's getTopFadingEdgeStrength, its steps kept, the scroll
 * read from the list's own state: nothing to fade (no list) 0; scrolled less than the fade's [length] the scroll over the
 * length; else 1. A lazy list past its first item has scrolled at least that item, counted as past the length, as
 * AbsListView's own strength is 1 once its first position is not the first item.
 * https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/main/TabFrame.kt#topFadingEdgeStrength
 */
private fun topFadingEdgeStrength(scroll: ScrollableState?, length: Float): Float {
    if (scroll == null || length <= 0f) {
        return 0.0f
    }
    val scrollY: Float = when (scroll) {
        is ScrollState -> scroll.value.toFloat()
        is LazyListState -> if (scroll.firstVisibleItemIndex > 0) length else scroll.firstVisibleItemScrollOffset.toFloat()
        // A state that gives no offset: under the top or not.
        else -> if (scroll.canScrollBackward) length else 0f
    }
    if (scrollY < length) {
        return scrollY / length
    }
    return 1.0f
}

// The gap between the two round actions of the top bar's trailing slot.
internal val ActionsSpacing = 8.dp

// The title's pill around its words: above and below them, and at their sides with the chevron.
private val TitleChoicePadding = 10.dp
private val TitleChoiceSides = 18.dp + 4.dp + 20.dp + 12.dp

// Z-indices for the different parts of the frame, as ScaffoldLayout's.
private const val ContentZIndex = 0f
private const val TopBarZIndex = 1f
private const val OverlayZIndex = 2f

private enum class TabFrameContent {
    TopBar,
    Controls,
    MainContent,
    Overlay,
}
