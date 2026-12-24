package com.yaz.contacts.ui.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.data.settings.ThemeMode
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.glass.glassGround
import com.yaz.contacts.ui.glass.rememberGlassLook
import org.koin.compose.koinInject

/**
 * The frame every window of the app draws in: the user's theme, glass over
 * Material You, and the page's ground with its ambient light under
 * everything. The main screen and the call screen look like one app.
 */
@Composable
fun ComponentActivity.AppSurface(content: @Composable () -> Unit) {
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Status and navigation bar icons follow the app's theme, not only the
    // system's, so a forced light theme keeps dark icons.
    DisposableEffect(dark) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        )
        onDispose { }
    }

    AppTheme(darkTheme = dark, pureBlack = settings.pureBlack, textScale = settings.textScale) {
        // Quiet glass, as SMS's AppSurface: the long press menu's pane (dialogGlass) for every pane (the user, 2026-11-01).
        val look = rememberGlassLook(MaterialTheme.colorScheme, settings.glass, quiet = true)
        // Left-handed: the side the thumb's buttons sit on, read by every screen under this frame, its dialogs and
        // menus too (their windows inherit it), as FlorisBoard's ImeUi reads prefs.keyboard.oneHandedMode over its
        // keyboard. Every activity of the app draws in this frame. The layout direction stays the system's.
        // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
        // not ported: ImeUi's keyboard, IME window, OneHandedPanel and its scale factor (platform: an app, no keyboard)
        val oneHandedMode = settings.oneHandedMode
        // Text and icons take the theme's colour in every window: without it
        // Compose draws them black, unreadable on a dark ground.
        CompositionLocalProvider(
            LocalGlass provides look,
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            LocalLeftHanded provides (oneHandedMode == OneHandedMode.START)
        ) {
            Box(Modifier.fillMaxSize().glassGround(look, MaterialTheme.colorScheme.background)) {
                content()
            }
        }
    }
}
