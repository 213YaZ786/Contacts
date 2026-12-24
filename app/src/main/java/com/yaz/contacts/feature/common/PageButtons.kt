package com.yaz.contacts.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.PageGutter

/**
 * A page's own buttons at the bottom of the window, within the thumb's reach: the editor's and the pickers' Cancel and
 * Save, where the bar's Close and tick were (Suite U10, ui-rules 26). Laid out as Material 3 lays a dialog's buttons:
 * a FlowRow whose direction is flipped, so the confirm button, the first child, ends the row when they sit side by side
 * and comes first when a long label or the 200 % font stacks them; here the row is centred in the window.
 * Ported from AlertDialogFlowRow, flip, ButtonsMainAxisSpacing and ButtonsCrossAxisSpacing of
 * https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/AlertDialog.kt#AlertDialogFlowRow
 * The row keeps clear of the navigation bar and of the keyboard (WindowInsets, navigationBars and ime, bottom side), so
 * Save stays in reach while a field is typed.
 * [room], when given, receives the row's measured height (the buttons and their 16 dp above and below, the insets
 * left out): the page above ends its content over it, so at rest its last row is never under a button, even when the
 * 200 % font makes them taller or a narrow window stacks them (Modifier.onSizeChanged, as Compose's layout docs measure
 * a child: https://developer.android.com/develop/ui/compose/layouts/custom).
 * not ported: AlertDialog, BasicAlertDialog, AlertDialogContent and the rest of AlertDialog.kt (the dialog itself; the
 * app's dialogs are the kit's ZoneAlertDialog), the cross axis spacing reduced by the minimum interactive size (the
 * kit's buttons are 48 dp tall already).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageButtons(
    modifier: Modifier = Modifier,
    mainAxisSpacing: Dp = ButtonsMainAxisSpacing,
    crossAxisSpacing: Dp = ButtonsCrossAxisSpacing,
    room: androidx.compose.runtime.MutableState<Dp>? = null,
    content: @Composable () -> Unit,
) {
    val originalLayoutDirection = LocalLayoutDirection.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    // Left-handed: the confirm button at the start of its row, on the thumb's side, so the row is not flipped; stacked,
    // the order is the same for both hands. FlorisBoard's ImeUi lays its row the same way round by OneHandedMode, and
    // gives its content the original layoutDirection back.
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
    // not ported: ImeUi's keyboard, IME window and OneHandedPanel (platform: an app, no keyboard)
    val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
    val rowDirection = if (oneHandedMode == OneHandedMode.START) originalLayoutDirection else originalLayoutDirection.flip()
    // The confirm button comes BEFORE the dismiss button when stacked vertically,
    // but AFTER the dismiss button when stacked horizontally.
    CompositionLocalProvider(LocalLayoutDirection provides rowDirection) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(mainAxisSpacing, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(crossAxisSpacing),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom))
                .then(
                    if (room == null) Modifier
                    else Modifier.onSizeChanged { size -> room.value = with(density) { size.height.toDp() } }
                )
                .padding(horizontal = PageGutter, vertical = 16.dp)
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides originalLayoutDirection,
                content = content,
            )
        }
    }
}

private fun LayoutDirection.flip(): LayoutDirection =
    when (this) {
        LayoutDirection.Ltr -> LayoutDirection.Rtl
        LayoutDirection.Rtl -> LayoutDirection.Ltr
    }

private val ButtonsMainAxisSpacing
    get() = 8.dp
private val ButtonsCrossAxisSpacing
    get() = 8.dp

/** The room [PageButtons] take before their first measure: a 48 dp button and its 16 dp above and below. */
val PageButtonsRoom = 80.dp
