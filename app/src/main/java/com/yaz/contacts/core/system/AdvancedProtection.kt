package com.yaz.contacts.core.system

import android.app.Activity
import android.content.Context
import android.os.Build
import android.security.advancedprotection.AdvancedProtectionManager
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Android's Advanced Protection (Android 16 and later), the switch for
 * people who may be targeted. When it is on, Contacts keeps the screen out of
 * screenshots and recordings, whatever its own settings say.
 */
object AdvancedProtection {

    fun isOn(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return runCatching {
            context.getSystemService(AdvancedProtectionManager::class.java)?.isAdvancedProtectionEnabled == true
        }.getOrDefault(false)
    }
}

/**
 * FLAG_SECURE on or off for the window: no screenshot, recording or casting while on.
 * Ported from Mihon (Apache-2.0):
 * https://github.com/mihonapp/mihon/blob/main/app/src/main/java/eu/kanade/tachiyomi/util/view/WindowExtensions.kt#setSecureScreen
 */
fun Window.setSecureScreen(enabled: Boolean) {
    if (enabled) {
        setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * While the calling screen is shown (the private people's page, the lock screen), its window is secure; when it
 * leaves, the window goes back to the app's own rule: secure for the whole app only under Advanced Protection
 * (MainActivity's hideWhenAsked). Compose's DisposableEffect, keyed and undone in onDispose, as the official snippet's:
 * https://github.com/android/snippets/blob/main/compose/snippets/src/main/java/com/example/compose/snippets/sideeffects/SideEffectsSnippets.kt#HomeScreen
 * not ported: HomeScreen (the snippet's screen and its analytics observer; only its DisposableEffect and onDispose
 * steps are taken, keyed on the activity instead of the lifecycleOwner)
 */
@Composable
fun SecureScreen(activity: Activity? = LocalActivity.current) {
    // If `activity` changes, dispose and reset the effect
    DisposableEffect(activity) {
        val window = activity?.window
        window?.setSecureScreen(true)
        // When the effect leaves the Composition, the window keeps the flag only under Advanced Protection
        onDispose {
            window?.setSecureScreen(activity != null && AdvancedProtection.isOn(activity))
        }
    }
}
