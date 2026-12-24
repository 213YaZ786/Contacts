package com.yaz.contacts.feature.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.LocalLeftHanded
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.glass.LocalGlass

/** What Contacts needs before it can show and keep people. */
internal enum class SetupStep(val title: String, val action: String, val refuse: String) {
    CONTACTS("Allow contacts", "Allow", "Don't allow"),
    NOTIFICATIONS("Allow notifications", "Allow", "Don't allow")
}

/**
 * The step still missing, or null when Contacts can work, read again each
 * time the app comes back, since it can be changed in Android at any
 * time; and [run] to start it. [cardStep] is [step] without the steps the
 * user refused; [refuse] sets one aside for good.
 */
internal class Setup(
    val step: SetupStep?,
    val run: (SetupStep) -> Unit,
    val cardStep: SetupStep? = step,
    val refuse: (SetupStep) -> Unit = {}
)

@Composable
internal fun rememberSetup(): Setup {
    val context = LocalContext.current
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // Refused before: Android will not ask again, its own page is the
        // only way left, and the user decides there.
        if (granted.values.any { !it }) openAppSettings(context)
        checks++
    }
    // Read here so that every card on screen follows a refusal made on another at once.
    val refusals = refusalCount.intValue
    val step = remember(checks) { nextStep(context, skipRefused = false) }
    val cardStep = remember(checks, refusals) { nextStep(context, skipRefused = true) }
    return Setup(step, cardStep = cardStep, refuse = { refusedStep ->
        refuse(context, refusedStep)
        checks++
    }, run = { wanted ->
        when (wanted) {
            SetupStep.CONTACTS -> ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
            SetupStep.NOTIFICATIONS -> ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    })
}

/**
 * The step still missing, on the main screen, when the first launch page was skipped or a permission taken back,
 * laid straight on the page (a zone means a tap) with a button to refuse it: Element X's opt-in card, "Not now"
 * beside the confirm button, the refusal stored so the card never comes back (element-hq/element-x-android,
 * AGPL-3.0, behaviour only:
 * https://github.com/element-hq/element-x-android/blob/develop/features/ftue/impl/src/main/kotlin/io/element/android/features/ftue/impl/notifications/NotificationsOptInView.kt
 * and NotificationsOptInPresenter.kt, NotNowClicked), stored as our SMS's SetupZone.skip stores its "Not now"
 * (https://github.com/213YaZ786/SMS/blob/main/app/src/main/java/com/yaz/sms/feature/main/SetupZone.kt).
 */
@Composable
fun SetupZone(modifier: Modifier = Modifier) {
    val setup = rememberSetup()
    val step = setup.cardStep ?: return

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        // Laid on the page, so its words start at the page's one gutter.
        modifier = modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = PageGutter, vertical = 22.dp)
    ) {
        // Every title in the accent (the user, 2026-10-31), as Modules' SettingsSectionTitle.
        Text(step.title, style = MaterialTheme.typography.titleMedium, color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        // Left-handed: the step's action on the thumb's side, the refusal after it, as FlorisBoard's ImeUi lays its
        // OneHandedPanel before or after the keyboard by OneHandedMode.
        // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
        // not ported: ImeUi's keyboard, IME window and OneHandedPanel's weight (platform: an app, no keyboard)
        val oneHandedMode = if (LocalLeftHanded.current) OneHandedMode.START else OneHandedMode.END
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (oneHandedMode == OneHandedMode.START) BoldButton(filled = true, onClick = { setup.run(step) }) { Text(step.action) }
            BoldButton(filled = false, onClick = { setup.refuse(step) }) { Text(step.refuse) }
            if (oneHandedMode == OneHandedMode.END) BoldButton(filled = true, onClick = { setup.run(step) }) { Text(step.action) }
        }
    }
}

/** Steps refused so far: read by every card on screen, so that all follow a refusal at once. */
private val refusalCount = mutableIntStateOf(0)

/** The step set aside for good, one key per step (SMS's SetupZone.skip, SharedPreferences.Editor.putBoolean). */
private fun refuse(context: Context, step: SetupStep) {
    context.getSharedPreferences(SETUP, Context.MODE_PRIVATE).edit().putBoolean(REFUSED + step.name, true).apply()
    refusalCount.intValue++
}

private fun refused(context: Context, step: SetupStep): Boolean =
    context.getSharedPreferences(SETUP, Context.MODE_PRIVATE).getBoolean(REFUSED + step.name, false)

private const val SETUP = "setup"
private const val REFUSED = "refused_"

private fun nextStep(context: Context, skipRefused: Boolean): SetupStep? {
    fun open(step: SetupStep) = !(skipRefused && refused(context, step))
    val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
    if ((!read || !write) && open(SetupStep.CONTACTS)) return SetupStep.CONTACTS
    // Notifications serve the updates alone: asked by the guide's Updates tile and Settings, never by this card
    // (requests.md point 10).
    return null
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
