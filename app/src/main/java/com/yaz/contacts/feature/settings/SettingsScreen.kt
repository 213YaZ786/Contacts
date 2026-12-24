package com.yaz.contacts.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.yaz.contacts.R
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.contacts.BuildConfig
import com.yaz.contacts.core.contacts.SortOrder
import com.yaz.contacts.core.update.StoreLink
import com.yaz.contacts.core.update.UpdateMode
import com.yaz.contacts.core.update.Updates
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.ThemeMode
import com.yaz.contacts.feature.contact.accountLabel
import com.yaz.contacts.navigation.LocalReadableInset
import com.yaz.contacts.navigation.WidthClass
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.ChoiceDialog
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.GlassCheck
import com.yaz.contacts.ui.component.OneHandedMode
import com.yaz.contacts.ui.component.SettingsActionTile
import com.yaz.contacts.ui.component.SettingsFoldedSections
import com.yaz.contacts.ui.component.SettingsHeaderSpacer
import com.yaz.contacts.ui.component.SettingsListDetail
import com.yaz.contacts.ui.component.SettingsSection
import com.yaz.contacts.ui.component.SettingsSectionTitle
import com.yaz.contacts.ui.component.SettingsSwitchTile
import com.yaz.contacts.ui.component.SettingsTile
import com.yaz.contacts.ui.component.SettingsTileGrid
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.TEXT_SCALES
import com.yaz.contacts.ui.theme.textScaleLabel
import com.yaz.contacts.ui.theme.textScaleOf
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

private enum class OpenDialog { NONE, THEME, TEXT_SIZE, UPDATES, SORT, ACCOUNT, TRASH, SHOWN, LOCK }

/** The groups of settings: folded one under another on a phone, a list and the open one's page on a wide window. */
private val CONTACTS = SettingsSection("contacts", "Contacts", AppIcons.Contacts)
private val PRIVACY = SettingsSection("privacy", "Privacy", AppIcons.Lock)
private val APPEARANCE = SettingsSection("appearance", "Appearance", AppIcons.Palette)
private val ABOUT = SettingsSection("about", "About", AppIcons.Info)
private val SECTIONS = listOf(CONTACTS, PRIVACY, APPEARANCE, ABOUT)

/**
 * A section's tiles: the switches first, then what opens something. About alone starts with Guide, then the update
 * source switch. A tile that another setting shows or hides (Pure black, Updates) comes last, so the ones before it
 * never move under the finger. The lock comes first, the switch or the tile that stands for it. Ported from Frontr's sectionTiles
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#sectionTiles
 */
private fun sectionTiles(
    which: SettingsSection,
    tiles: Map<SettingsSection, List<SettingsSwitchTile>>,
    actions: Map<SettingsSection, List<SettingsActionTile>>
): List<SettingsTile> {
    val all =
        if (which == ABOUT) actions[which].orEmpty().take(1) + tiles[which].orEmpty() + actions[which].orEmpty().drop(1)
        else tiles[which].orEmpty() + actions[which].orEmpty()
    return all.sortedBy { if (it.id == "lock") 0 else if (it.id == "black" || it.id == "updates") 2 else 1 }
}

/**
 * Settings as tiles, rebuilt on Modules' SettingsTiles the way SMS's SettingsScreen is (SettingsScreen.kt in
 * SMS, feature/settings; Quick Settings' tile, AOSP SystemUI QSTileViewImpl):
 * the title bare and pinned, every setting a tile with its value, a tap or a long press toggles or opens,
 * the sections side by side on a wide window and folded on a phone.
 * One name per setting, the same on its tile and in its dialog (requests.md point 10). Updates as Frontr's
 * SettingsScreen places them: the "Update by itself" tile is the logic of the update kit's UpdateSourceRow (Store
 * present, read again when the app comes back), the Updates choice only while the app updates itself.
 * https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
 * not ported: UpdateSourceRow (the kit's ListItem row does not fit a grid of tiles: its logic lives in the "self" tile,
 * as Frontr's), haptics.toggle in the self tile's onChange (the kit's SwitchTileView already gives the toggle's haptic),
 * storageBytes, imageCacheBytes, offlineBytes, offlineCount, measureStorage, exporter, importer, notifier,
 * notificationPermission, downloadNotificationPermission, askForDownloadNotifications, onNotifyChange, redditLinksOn,
 * mutedStore, message (Frontr's media, storage, subreddits, notifications and links: Contacts has none of them),
 * setup.leftText (no count on the guide's tile, the user 2026-11-08), tileId and SettingsTileDialogs (a tile's long
 * press does its tap, no pane of text), dockRoom and dockPadding (Settings is no tab of a dock here).
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var dialog by rememberSaveable { mutableStateOf(OpenDialog.NONE) }
    var sectionId by rememberSaveable { mutableStateOf(CONTACTS.id) }
    val section = SECTIONS.first { it.id == sectionId }
    // On a phone every section starts folded; the one open stays open across a turn of the screen.
    var openId by rememberSaveable { mutableStateOf("") }
    val openSection = SECTIONS.firstOrNull { it.id == openId }
    // The page's scroll, held here so a drag on the header drives it (FloatingFrame's `scroll`): the folded
    // list on a phone, the chosen section's page on a wide window (it starts at the top again for each section).
    val compactScroll = rememberScrollState()
    val detailScroll = rememberSaveable(sectionId, saver = androidx.compose.foundation.ScrollState.Saver) {
        androidx.compose.foundation.ScrollState(0)
    }

    val store: ContactStore = koinInject()
    val accounts = remember { store.accounts() }
    // Read again when the page is resumed: a screen lock can be set on Android's page meanwhile.
    var canLock by remember { mutableStateOf(com.yaz.contacts.core.security.AppLock.possible(context)) }
    LifecycleResumeEffect(Unit) {
        canLock = com.yaz.contacts.core.security.AppLock.possible(context)
        onPauseOrDispose {}
    }
    // Store can be installed while the app is away, so both are read again when the app comes back.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
    var present by remember { mutableStateOf(StoreLink.present(context)) }
    var own by remember { mutableStateOf(StoreLink.selfUpdates(context)) }
    DisposableEffect(Unit) {
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                present = StoreLink.present(context)
                own = StoreLink.selfUpdates(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val savedIn = (accounts.firstOrNull { it.key == settings.defaultAccount } ?: accounts.firstOrNull { it.type != null } ?: accounts.firstOrNull())
        ?.let(::accountLabel) ?: "This phone"
    // "Only with a number" is a choice of Contacts to show: one tile says both.
    val shown = (if (settings.shownAccounts.isEmpty()) "All accounts" else accounts.filter { it.key in settings.shownAccounts }.joinToString(", ") { accountLabel(it) })
        .let { if (settings.onlyWithNumbers) "$it, with a number" else it }
    val sortLabel = if (settings.sortOrder == SortOrder.FIRST_NAME) "First name" else "Last name"
    val lockAfter = when (settings.lockAfterSeconds) {
        0 -> "As soon as you leave"
        60 -> "1 minute after you leave"
        else -> "${settings.lockAfterSeconds / 60} minutes after you leave"
    }

    // Each tile a name and one short fact, no sentence and no final period (requests.md point 5, as Frontr's tiles).
    val tiles: Map<SettingsSection, List<SettingsSwitchTile>> = mapOf(
        CONTACTS to listOf(
            SettingsSwitchTile(
                id = "lastFirst", name = "Last name first", title = "Last name first", icon = AppIcons.Person,
                summary = "Martin, Joëlle",
                checked = settings.lastNameFirst, onChange = viewModel::setLastNameFirst
            ),
            SettingsSwitchTile(
                id = "lastTalks", name = "Last call and message", title = "Last call and message", icon = AppIcons.History,
                summary = "On a person's page",
                checked = settings.lastTalks, onChange = { on -> viewModel.store.update { it.copy(lastTalks = on) } }
            )
        ),
        PRIVACY to listOfNotNull(
            if (canLock) SettingsSwitchTile(
                id = "lock", name = "Lock Contacts", title = "Lock Contacts", icon = AppIcons.Lock,
                summary = "Fingerprint, face or PIN",
                checked = settings.lock, onChange = viewModel::setLock
            ) else null,
            SettingsSwitchTile(
                id = "recents", name = "Hide in recents", title = "Hide in recents", icon = AppIcons.Hidden,
                summary = "Blank preview in recent apps",
                checked = settings.hideInRecents, onChange = viewModel::setHideInRecents
            )
        ),
        APPEARANCE to listOf(
            SettingsSwitchTile(
                id = "black", name = "Pure black", title = "Pure black", icon = AppIcons.Night,
                summary = "Deeper blacks at night",
                // Only at night: the Light theme hides it, as Frontr's appearanceTiles (a dependent setting hidden).
                // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#appearanceTiles
                checked = settings.pureBlack, enabled = settings.themeMode != ThemeMode.LIGHT,
                onChange = viewModel::setPureBlack
            ),
            SettingsSwitchTile(
                id = "glass", name = "Glass effects", title = "Glass effects", icon = AppIcons.AutoAwesome,
                summary = "Liquid glass panes",
                checked = settings.glass, onChange = viewModel::setGlass
            ),
            // FlorisBoard's one-handed side as a switch: on, the thumb's buttons sit on the left (AppSurface).
            // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
            // not ported: ImeUi's keyboard, IME window and OneHandedPanel (platform: an app, no keyboard)
            SettingsSwitchTile(
                id = "leftHanded", name = "Left-handed", title = "Left-handed", icon = ImageVector.vectorResource(R.drawable.ic_swipe_left),
                summary = "Buttons on the left",
                checked = settings.oneHandedMode == OneHandedMode.START, onChange = viewModel::setLeftHanded
            )
        ),
        ABOUT to listOf(
            // Without Store the app always updates itself: the tile is not drawn (enabled false hides it, the kit's
            // isVisible), the Updates choice below says how. Frontr's "self" tile:
            // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
            SettingsSwitchTile(
                id = "self", name = "Update by itself", title = "Update by itself", icon = AppIcons.Update,
                summary = when {
                    !present -> "Store is not installed"
                    !own -> "Store updates this app"
                    else -> "Turn off to let Store update Contacts"
                },
                checked = !present || own, enabled = present,
                onChange = { on ->
                    StoreLink.setSelfUpdates(context, on)
                    own = on
                }
            )
        )
    )

    // What opens a choice, a page or a link: tiles of the same grid, the value as the second line.
    val actions: Map<SettingsSection, List<SettingsActionTile>> = mapOf(
        CONTACTS to listOf(
            SettingsActionTile(
                id = "sort", name = "Sort by", title = "Sort by", icon = AppIcons.Sort,
                value = sortLabel, summary = sortLabel,
                onClick = { dialog = OpenDialog.SORT }
            ),
            SettingsActionTile(
                id = "savedIn", name = "Saved in", title = "Saved in", icon = AppIcons.Account,
                value = savedIn, summary = savedIn,
                onClick = { dialog = OpenDialog.ACCOUNT }
            ),
            SettingsActionTile(
                id = "shown", name = "Contacts to show", title = "Contacts to show", icon = AppIcons.Filter,
                value = shown, summary = shown,
                onClick = { dialog = OpenDialog.SHOWN }
            ),
            SettingsActionTile(
                id = "trash", name = "Trash", title = "Trash", icon = AppIcons.DeleteOutline,
                value = "${settings.trashDays} days", summary = "Kept ${settings.trashDays} days",
                onClick = { dialog = OpenDialog.TRASH }
            ),
            SettingsActionTile(
                id = "accounts", name = "Accounts", title = "Accounts", icon = AppIcons.PersonAdd,
                value = "Android's settings", summary = "Android's settings",
                onClick = { open(context, Intent(android.provider.Settings.ACTION_ADD_ACCOUNT).putExtra(android.provider.Settings.EXTRA_AUTHORITIES, arrayOf(android.provider.ContactsContract.AUTHORITY))) }
            ),
            SettingsActionTile(
                id = "blocked", name = "Blocked numbers", title = "Blocked numbers", icon = AppIcons.Block,
                value = "Android's list", summary = "Android's list",
                onClick = { open(context, context.getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent()) }
            )
        ),
        PRIVACY to listOfNotNull(
            if (!canLock) SettingsActionTile(
                // The kit leaves a disabled switch out: without a screen lock the tile opens Android's page to set one.
                id = "lock", name = "Lock Contacts", title = "Lock Contacts", icon = AppIcons.Lock,
                value = "Needs a screen lock", summary = "Needs a screen lock",
                onClick = { setScreenLock(context) }
            ) else null,
            if (settings.lock) SettingsActionTile(
                id = "lockAfter", name = "Lock again", title = "Lock again", icon = AppIcons.History,
                value = lockAfter, summary = lockAfter,
                onClick = { dialog = OpenDialog.LOCK }
            ) else null
        ),
        APPEARANCE to listOf(
            SettingsActionTile(
                id = "theme", name = "Theme", title = "Theme", icon = AppIcons.Brightness,
                value = themeLabel(settings.themeMode), summary = themeLabel(settings.themeMode),
                onClick = { dialog = OpenDialog.THEME }
            ),
            SettingsActionTile(
                id = "textSize", name = "Text size", title = "Text size", icon = AppIcons.FormatSize,
                value = textScaleLabel(textScaleOf(settings.textScale)),
                summary = textScaleLabel(textScaleOf(settings.textScale)),
                onClick = { dialog = OpenDialog.TEXT_SIZE }
            )
        ),
        ABOUT to listOfNotNull(
            // Dialer's Guide tile (https://github.com/213YaZ786/Dialer/blob/main/app/src/main/java/com/yaz/dialer/feature/settings/SettingsScreen.kt).
            // No count of steps left: each tile of the guide says its own state (Frontr, the user 2026-11-08).
            SettingsActionTile(
                id = "guide", name = "Guide", title = "Guide", icon = AppIcons.Play,
                // Its fact on the tile's second line, never an empty one (point 2 saw it blank).
                value = "See again", summary = "See again",
                onClick = {
                    viewModel.replayGuide()
                    onBack()
                }
            ),
            // Only while the app updates itself (no Store, or "Update by itself" on): with Store it does nothing.
            if (!present || own) SettingsActionTile(
                id = "updates", name = "Updates", title = "Updates", icon = AppIcons.Update,
                value = updatesLabel(settings.updates), summary = updatesLabel(settings.updates),
                onClick = { dialog = OpenDialog.UPDATES }
            ) else null,
            SettingsActionTile(
                id = "numbers", name = "Phone numbers", title = "Phone numbers", icon = AppIcons.ContactPhone,
                value = "libphonenumber", summary = "libphonenumber, Apache License 2.0",
                onClick = { uriHandler.openUri("https://github.com/google/libphonenumber") }
            ),
            SettingsActionTile(
                id = "qr", name = "QR codes", title = "QR codes", icon = AppIcons.QrCode,
                value = "ZXing", summary = "ZXing, Apache License 2.0",
                onClick = { uriHandler.openUri("https://github.com/zxing/zxing") }
            ),
            SettingsActionTile(
                id = "source", name = "Source code", title = "Source code", icon = AppIcons.Code,
                value = "github.com/213YaZ786/Contacts", summary = "github.com/213YaZ786/Contacts",
                onClick = { uriHandler.openUri("https://github.com/213YaZ786/Contacts") }
            ),
            // The version and Thanks open nothing, so they are no tiles: the kit's SettingsTileGrid draws them after the
            // tiles as plain centred text (SettingsTileText), as Frontr's About ends.
            // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
            SettingsActionTile(
                id = "version", name = "Contacts", title = "Contacts ${BuildConfig.VERSION_NAME}", icon = AppIcons.Info,
                value = BuildConfig.VERSION_NAME, summary = ""
            ),
            SettingsActionTile(
                id = "thanks", name = "Thanks", title = "Thanks", icon = AppIcons.Info,
                value = "", summary = "libphonenumber, ZXing, Tesseract, Chromium's pictures"
            )
        )
    )

    // One section's page: its name, then its tiles: the switches first, then what opens something.
    val page: @Composable ColumnScope.(SettingsSection) -> Unit = { which ->
        SettingsSectionTitle(which.title)
        val list: List<SettingsTile> = sectionTiles(which, tiles, actions)
        if (list.isNotEmpty()) SettingsTileGrid(list)
    }

    // The window decides: a list and a page side by side from Medium up, as a phone held upright
    // keeps folded sections. The panes take the whole width, so the readable inset is dropped.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = WidthClass.of(maxWidth) != WidthClass.COMPACT
        CompositionLocalProvider(LocalReadableInset provides if (wide) 0.dp else LocalReadableInset.current) {
            // The title never moves (no scroll behaviour), the sections fade under it (softEdge); no back arrow, the
            // system back leaves; no large title and no count line (Frontr's point 50).
            // Ported from https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#SettingsScreen
            FloatingFrame(
                bottom = 0.dp,
                scroll = if (wide) detailScroll else compactScroll,
                softEdge = true,
                // "Settings" small and centred on the top line: the sections start 16 dp under its row.
                top = { FloatingTop("Settings") }
            ) { padding ->
                // FloatingTop's 8 dp under its row are half of the 16: the header counts for 8 dp less.
                val underRow = (padding.calculateTopPadding() - 8.dp).coerceAtLeast(0.dp)
                if (wide) {
                    SettingsListDetail(
                        // SettingsListDetail adds its own 24 dp: 8 dp less again gives the 16.
                        padding = PaddingValues(top = (underRow - 8.dp).coerceAtLeast(0.dp)),
                        sections = SECTIONS,
                        section = section,
                        onSection = { sectionId = it.id },
                        detailScroll = detailScroll,
                        detail = { page(section) }
                    )
                } else {
                    // Scrolls at full width, rows pushed in by the readable inset, so the
                    // margins of a tablet scroll like the rest. See ReadableScroll.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(compactScroll)
                            .padding(horizontal = LocalReadableInset.current)
                    ) {
                        SettingsHeaderSpacer(PaddingValues(top = underRow))
                        Spacer(Modifier.height(16.dp))
                        SettingsFoldedSections(SECTIONS, open = openSection, onOpen = { openId = it?.id.orEmpty() }) { which ->
                            val list: List<SettingsTile> = sectionTiles(which, tiles, actions)
                            if (list.isNotEmpty()) SettingsTileGrid(list)
                        }
                        Spacer(Modifier.height(24.dp))
                        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    }
                }
            }
        }
    }

    // A tile's long press does its tap (the kit's SettingsTileGrid, 2026-12-02): no pane that only shows text.

    when (dialog) {
        OpenDialog.THEME -> ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.map { it to themeLabel(it) },
            selected = settings.themeMode,
            onPick = viewModel::setTheme,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.TEXT_SIZE -> ChoiceDialog(
            title = "Text size",
            options = TEXT_SCALES.map { it to textScaleLabel(it) },
            selected = textScaleOf(settings.textScale),
            onPick = viewModel::setTextScale,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.UPDATES -> ChoiceDialog(
            title = "Updates",
            options = UpdateMode.entries.map { it to updatesLabel(it) },
            selected = settings.updates,
            onPick = { mode ->
                viewModel.setUpdates(mode)
                // Installing needs Android's leave, asked when chosen.
                if (mode == UpdateMode.INSTALL && !Updates.canInstall(context)) Updates.allowInstalls(context)
            },
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.SORT -> ChoiceDialog(
            title = "Sort by",
            options = listOf(SortOrder.FIRST_NAME to "First name", SortOrder.LAST_NAME to "Last name"),
            selected = settings.sortOrder,
            onPick = viewModel::setSortOrder,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.ACCOUNT -> {
            val dialogStore: ContactStore = koinInject()
            val dialogAccounts = remember { dialogStore.accounts() }
            ChoiceDialog(
                title = "Saved in",
                options = dialogAccounts.map { it.key to accountLabel(it) },
                selected = settings.defaultAccount ?: (dialogAccounts.firstOrNull { it.type != null } ?: dialogAccounts.firstOrNull())?.key,
                onPick = viewModel::setDefaultAccount,
                onDismiss = { dialog = OpenDialog.NONE }
            )
        }
        OpenDialog.LOCK -> ChoiceDialog(
            title = "Lock again",
            options = listOf(0 to "As soon as you leave", 60 to "1 minute after you leave", 300 to "5 minutes after you leave"),
            selected = settings.lockAfterSeconds,
            onPick = viewModel::setLockAfter,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.SHOWN -> {
            val dialogStore: ContactStore = koinInject()
            val dialogAccounts = remember { dialogStore.accounts() }
            ZoneAlertDialog(
                onDismissRequest = { dialog = OpenDialog.NONE },
                title = { Text("Contacts to show") },
                text = {
                    Column {
                        dialogAccounts.forEach { a ->
                            val on = settings.shownAccounts.isEmpty() || a.key in settings.shownAccounts
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                // A row inside a dialog: Material 3's large corner, 16 dp (ShapeDefaults,
                                // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                                modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).clickable {
                                    val current = if (settings.shownAccounts.isEmpty()) dialogAccounts.map { it.key }.toSet() else settings.shownAccounts
                                    val next = if (on) current - a.key else current + a.key
                                    // Every account ticked, or none, is all.
                                    viewModel.setShownAccounts(if (next.size == dialogAccounts.size || next.isEmpty()) emptySet() else next)
                                }.padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                GlassCheck(checked = on, onCheckedChange = null)
                                Text(accountLabel(a), modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                        // Who is shown also by what they have: the same row as an account's, after a gap.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(ShapeDefaults.Large).clickable {
                                viewModel.setOnlyWithNumbers(!settings.onlyWithNumbers)
                            }.padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            GlassCheck(checked = settings.onlyWithNumbers, onCheckedChange = null)
                            Text("Only with a number", modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                },
                confirmButton = { BoldButton(filled = true, onClick = { dialog = OpenDialog.NONE }) { Text("Done") } }
            )
        }
        OpenDialog.TRASH -> ChoiceDialog(
            title = "Trash",
            options = listOf(7, 30, 90).map { it to "$it days" },
            selected = settings.trashDays,
            onPick = viewModel::setTrashDays,
            onDismiss = { dialog = OpenDialog.NONE }
        )
        OpenDialog.NONE -> Unit
    }
}

// Android's recipe when no credential is enrolled: its own page to create one, asked for what the app's lock accepts
// (AppLock), then canAuthenticate is read again when the page is resumed. The security settings where a phone has no
// such page.
// https://developer.android.com/identity/sign-in/biometric-auth#BIOMETRIC_ERROR_NONE_ENROLLED
private fun setScreenLock(context: Context) {
    val enrollIntent = Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
        putExtra(
            Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
    }
    try {
        context.startActivity(enrollIntent)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
    }
}

/** An Android settings screen; some phones leave one out, then nothing happens. */
private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Same as the system"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

// The tile's value and the dialog's choices, Frontr's words: "Install" fits a tile.
// https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/settings/SettingsScreen.kt#updatesLabel
private fun updatesLabel(mode: UpdateMode): String = when (mode) {
    UpdateMode.OFF -> "Off"
    UpdateMode.NOTIFY -> "Notify me"
    UpdateMode.INSTALL -> "Install"
}
