/*
 * The welcome guide as tiles, after FlorisBoard's SetupScreen: every step is read from the system (what is held,
 * allowed) and shown done or not, the tiles are Modules' SetupTiles. Laid out as Language's guide.
 * not ported: Flow.awaitTransition (waits for an IME state to change; the tiles are read again on each resume instead)
 * not ported: SetupLinks (FlorisBoard's help and privacy links; the guide of Contacts has no page for them)
 * not ported: SetupScreen (kept under another name: WelcomeScreen and WelcomeContent below, the steps being the tiles)
 * not ported: Language's microphone, engine, voice input, voice keyboard and languages tiles (Language's own steps)
 *
 * Copyright (C) 2021-2025 The FlorisBoard Contributors, Apache License 2.0
 * (http://www.apache.org/licenses/LICENSE-2.0), translated from
 * https://github.com/florisboard/florisboard/blob/main/app/src/main/kotlin/dev/patrickgold/florisboard/app/setup/SetupScreen.kt#SetupScreen
 */
package com.yaz.contacts.feature.main

import android.app.NotificationManager
import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.yaz.contacts.R
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.contacts.core.update.StoreLink
import com.yaz.contacts.core.update.Updates
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.SetupTile
import com.yaz.contacts.ui.component.SetupTileGrid
import com.yaz.contacts.ui.component.StartCookie
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import org.koin.compose.koinInject

/**
 * The few choices worth making, the best one already set, as tiles: each is read from the system again each time the
 * screen comes back (SetupScreen reads isFlorisBoardEnabled, isFlorisBoardSelected and hasNotificationPermission,
 * and sets the current step from them), and turns done by itself. Only a permission and what leaves the phone are
 * asked; everything else keeps its best default.
 * Ported from rememberSetupTiles of
 * https://github.com/213YaZ786/Language/blob/main/app/src/main/java/com/yaz/language/feature/welcome/WelcomeScreen.kt#rememberSetupTiles
 * Steps: the contacts permission (required), updates (only without Store: notifications, then installs), Left-handed.
 * [asked] tells that Android's question was put already (here or by the tile), so that a refusal Android no longer
 * asks again is told apart from a permission never asked; [onAsked] sets it. Not ported: the microphone, engine, voice
 * input, voice keyboard and languages tiles (Language's own steps, Contacts has none of them); the permission
 * launcher (Contacts' rememberSetup already holds it, with the opening of Android's app page after a refusal).
 */
@Composable
internal fun rememberSetupTiles(setup: Setup = rememberSetup(), asked: Boolean = false, onAsked: () -> Unit = {}): List<SetupTile> {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    val canInstall = remember(checks) { Updates.canInstall(context) }
    val notificationsAllowed = remember(checks) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    // When Store installs the app's updates, the app asks nothing about them.
    val viaStore = remember(checks) { StoreLink.viaStore(context) }
    // Contacts: read and write held, as Setup's own step says (it is CONTACTS while one is missing).
    val contactsAllowed = setup.step != SetupStep.CONTACTS
    // Refused with Android's "don't ask again": asked before, not granted, and no rationale to show
    // (as Language's rememberMicrophone, after Accompanist's permissions state).
    val contactsRefused = !contactsAllowed && asked && activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)

    // Left-handed, the one choice of the guide that asks nothing of Android: a tap switches FlorisBoard's one-handed
    // side, read by AppSurface and so by every screen.
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
    // not ported: ImeUi's keyboard, IME window and OneHandedPanel (platform: an app, no keyboard)
    val store: SettingsStore = koinInject()
    val settings by store.settings.collectAsState()
    val oneHandedMode = settings.oneHandedMode

    // A tile is a name, one short fact and its state in words, none required: Start never waits, and a refused
    // permission is said by the list's own page (Frontr's rememberSetupTiles, the user 2026-11-08).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/welcome/WelcomeScreen.kt#rememberSetupTiles
    return listOfNotNull(
        SetupTile(
            id = "contacts", name = "Contacts", title = "Contacts", icon = AppIcons.Contacts,
            state = if (contactsAllowed) "Allowed" else "Not allowed",
            summary = "The people on this phone",
            done = contactsAllowed, required = false, error = contactsRefused,
            onClick = {
                onAsked()
                setup.run(SetupStep.CONTACTS)
            }
        ),
        if (!viaStore) SetupTile(
            id = "updates", name = "Updates", title = "Updates", icon = AppIcons.Update,
            state = if (canInstall && notificationsAllowed) "Allowed" else "Not allowed",
            summary = "New versions from GitHub",
            done = canInstall && notificationsAllowed, required = false,
            onClick = {
                if (!notificationsAllowed) setup.run(SetupStep.NOTIFICATIONS)
                else if (!canInstall) Updates.allowInstalls(context)
            }
        ) else null,
        SetupTile(
            id = "leftHanded", name = "Left-handed", title = "Left-handed", icon = ImageVector.vectorResource(R.drawable.ic_swipe_left),
            state = if (oneHandedMode == OneHandedMode.START) "On" else "Off",
            summary = "Buttons on the left",
            done = oneHandedMode == OneHandedMode.START, required = false,
            onClick = {
                store.update { it.copy(oneHandedMode = if (it.oneHandedMode == OneHandedMode.START) OneHandedMode.END else OneHandedMode.START) }
            }
        )
    )
}

/**
 * The guide: the running mark, one line saying what the app is, the tiles, then the round Start (Done when reopened
 * from Settings), never waiting: a refused permission is said by the list's own page. [onStart] gets the button's
 * centre in the window, where the app opens from (ContactsApp's StartReveal).
 * Ported from WelcomeScreen of
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/welcome/WelcomeScreen.kt#WelcomeScreen
 * not ported: Frontr's followed accounts and openAccounts (Contacts has no tab to land on), its OpenDialog and the
 * UPDATES and NOTIFY choice dialogs (the Updates tile asks Android directly), onFinish (only Start closes the guide).
 */
@Composable
fun WelcomeScreen(reopened: Boolean = false, onStart: (origin: Offset) -> Unit) {
    val setup = rememberSetup()
    // Android's own question comes up by itself on arriving here, once;
    // the tile keeps its tap for whoever dismissed it.
    var asked by rememberSaveable { mutableStateOf(false) }
    val steps = rememberSetupTiles(setup, asked) { asked = true }

    LaunchedEffect(Unit) {
        if (!asked && setup.step == SetupStep.CONTACTS) {
            asked = true
            setup.run(SetupStep.CONTACTS)
        }
    }

    // A tile's long press does its tap (the kit's SetupTileGrid, 2026-12-02): no pane that only shows text.
    WelcomeContent(steps, reopened, onStart)
}

/**
 * What the guide draws from the tiles it is given, split from [WelcomeScreen] so that a picture can be taken with fixed
 * tiles, without the system checks: the mark, one line, the tiles, Start, as one block centred in the window.
 * Ported from WelcomeContent of
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/welcome/WelcomeScreen.kt#WelcomeContent
 * (after MTGA's WelcomeContent, Language's and FlorisBoard's SetupScreen, with WhatsNewKit's centred block).
 * not ported: leftText, requiredDone, requiredLeft and the BoldButton of the former guide (every tile shows its own
 * state, none is required, the round StartCookie is the one button).
 */
@Composable
internal fun WelcomeContent(tiles: List<SetupTile>, reopened: Boolean, onStart: (origin: Offset) -> Unit) {
    val steps = tiles
    // WhatsNewView's body: the scrolling content is a block centred in the window when shorter than it (the viewport is
    // the minimum height of the block). Drawn over the whole window, so it keeps clear of the system bars itself.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(max = 720.dp).fillMaxWidth().heightIn(min = screen)
                    .windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp)
            ) {
                // The icon's own animation, as the guide played it before the tiles (the user, 2026-11-07).
                LoadingMark(size = 160.dp)
                Spacer(Modifier.height(16.dp))
                // The model of every app's guide (the user, 2026-11-08): the mark, one line saying what the app is, the
                // tiles, Start. No title, no "Welcome", no "N left": each tile shows its own state, none is required.
                Text(
                    "Your phone's contacts",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = PageGutter)
                )
                Spacer(Modifier.height(24.dp))
                SetupTileGrid(steps)
                Spacer(Modifier.height(40.dp))
                // The panes kit's StartCookie: its morph is the library's MorphPolygonShape (start, end, progress).
                StartCookie(description = if (reopened) "Done" else "Start", onClick = onStart)
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}
