package com.yaz.contacts.feature.main

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yaz.contacts.feature.pick.edgeToEdgeBottom
import com.yaz.contacts.ui.component.FloatingAction
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.icon.AppIcons

/**
 * The main screen's frame. The content takes the whole screen, top to
 * bottom; its name, the way to tidy up and to Settings, the setup step
 * while it is missing and its own [controls] (search, filters) float over
 * it in glass.
 */
@Composable
fun TabFrame(
    title: String,
    onOpenSettings: () -> Unit,
    onTitle: (() -> Unit)? = null,
    onOpenTidy: (() -> Unit)? = null,
    /** Something waits in Tidy up (people saved twice): a red dot on its button. */
    tidyWaiting: Boolean = false,
    controls: (@Composable () -> Unit)? = null,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    /** The content's own scroll state: a drag on the header scrolls it (FloatingFrame's `scroll`). */
    scroll: androidx.compose.foundation.gestures.ScrollableState? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    // Room for the dock at rest, the dock itself standing on the navigation bar; with the keyboard up, the list ends
    // above it instead (the dock stays under it).
    val bottomInset = edgeToEdgeBottom()
    val navigationBar = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    FloatingFrame(
        scroll = scroll,
        bottom = maxOf(120.dp, navigationBar + com.yaz.contacts.ui.component.DockClearance + 8.dp, bottomInset + 8.dp),
        top = {
            FloatingTop(
                title = title,
                center = onTitle?.let { open -> { TitleChoice(title, open) } },
                leading = onOpenTidy?.let { tidy -> { TidyButton(tidyWaiting, tidy) } },
                trailing = { FloatingAction(AppIcons.Settings, "Settings", onOpenSettings) }
            )
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.TopCenter) { SetupZone() }
            controls?.invoke()
        },
        overlay = overlay
    ) { padding ->
        Box(Modifier.fillMaxSize()) { content(padding) }
    }
}

/** The name of what is shown, a tap away from the other views. */
@Composable
private fun TitleChoice(title: String, onClick: () -> Unit) {
    val haptics = com.yaz.contacts.ui.component.rememberHaptics()
    com.yaz.contacts.ui.component.FloatingPane(shape = androidx.compose.foundation.shape.CircleShape, onClick = { haptics.tick(); onClick() }) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            // At least Material's 48 dp target, its words in the middle.
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
            modifier = Modifier.minimumInteractiveComponentSize().padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        ) {
            // On the lines it needs, never cut, a word too wide shrinking last as the kit's title does (WholeText), the
            // chevron kept at its end; weight(fill = false) is how Row shares the width with a trailing icon.
            // Every title in the accent (the user, 2026-10-31), as Modules' SettingsSectionTitle.
            com.yaz.contacts.ui.component.WholeText(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f, fill = false))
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
    val jolt = androidx.compose.material3.MaterialTheme.motionScheme.fastSpatialSpec<Float>()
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
