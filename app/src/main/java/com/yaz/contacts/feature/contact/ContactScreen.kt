package com.yaz.contacts.feature.contact

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.GlassCheck
import com.yaz.contacts.ui.component.GlassSwitch
import com.yaz.contacts.ui.component.QuietButton
import com.yaz.contacts.ui.component.ZoneAlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Dates
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.EventDate
import com.yaz.contacts.core.contacts.Field
import com.yaz.contacts.core.dial.NumberActions
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.dial.Sisters
import com.yaz.contacts.core.handoff.ChatDoor
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.core.handoff.Shortcuts
import com.yaz.contacts.core.handoff.Talks
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.contacts.Trash
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.DeleteQuestion
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.ContactPhotoManager
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.HeroGlow
import com.yaz.contacts.ui.component.PersonActions
import com.yaz.contacts.ui.component.PersonActionSpec
import com.yaz.contacts.ui.component.PersonBadge
import com.yaz.contacts.ui.component.PersonHeader
import com.yaz.contacts.ui.component.PillItem
import com.yaz.contacts.ui.component.PillMenu
import com.yaz.contacts.ui.component.PillMotion
import com.yaz.contacts.ui.component.rememberPillMenu
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.feature.common.ActionTile
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import com.yaz.contacts.ui.theme.AnswerGreen
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.koin.compose.koinInject

/**
 * A person's page: their face in glass over the light of their photo,
 * the ways to reach them, everything their contact holds, and what the
 * phone does for them (ringtone, voicemail, colour, vibration). Calling,
 * writing and the call history are the other apps': each button hands off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactScreen(id: Long, onBack: () -> Unit, onEdit: (Long) -> Unit, onDeleted: () -> Unit, onMoved: (Long) -> Unit = { onDeleted() }, onScan: () -> Unit = {}, onPoster: (Long) -> Unit = {}, onTap: () -> Unit = {}, onPrivate: (String) -> Unit = { onDeleted() }, onGive: (Long) -> Unit = {},
    // The contact as the store reads it; a screenshot test gives a fixed one, the phone's store being empty on the JVM.
    shown: Details? = null) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val trash: Trash = koinInject()
    val privateBook: com.yaz.contacts.data.contacts.PrivateBook = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val changes by store.changes.collectAsState()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val undo = rememberUndo()
    // The switches' saves run one after another, in the order tapped, as AOSP Contacts' ContactSaveService (an
    // IntentService, one intent at a time) runs setSendToVoicemail:
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-22.2/src/com/android/contacts/ContactSaveService.java
    val switchWrites = remember { kotlinx.coroutines.sync.Mutex() }
    LaunchedEffect(Unit) { store.refresh() }

    var loaded by remember { mutableStateOf(false) }
    val details by produceState<Details?>(shown, id, changes) {
        value = shown ?: store.details(id)
        loaded = true
    }
    var deleting by remember { mutableStateOf(false) }
    var hiding by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var choosingColour by remember { mutableStateOf(false) }
    var choosingVibration by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var separating by remember { mutableStateOf(false) }

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked: Uri? = if (Build.VERSION.SDK_INT >= 33) result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        else @Suppress("DEPRECATION") result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // The default sound is no ringtone of their own.
        val value = picked?.takeIf { it != Settings.System.DEFAULT_RINGTONE_URI }?.toString()
        scope.launch { writer.setRingtone(id, value) }
    }

    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val picked: Uri? = if (Build.VERSION.SDK_INT >= 33) result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        else @Suppress("DEPRECATION") result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val value = picked?.toString()?.takeIf { it.startsWith("content://media/") || it.startsWith("android.resource://") } ?: ""
        val d = details ?: return@rememberLauncherForActivityResult
        scope.launch { writer.save(d, d.copy(look = d.look.copy(tone = value)), null) }
    }

    // The page in the person's colours: the one chosen for them, else their photo's.
    val seed by produceState<Color?>(null, details?.photo, details?.thumbnail, details?.look?.color, ContactPhotoManager.refreshes) {
        val d = details
        value = d?.look?.color?.takeIf { it != 0 }?.let { Color(it) }
            ?: com.yaz.contacts.ui.theme.PersonColours.of(context, d?.thumbnail ?: d?.photo)
    }
    com.yaz.contacts.ui.theme.PersonTheme(seed) {
    val pageScroll = rememberScrollState()
    // No bar: the page has no title, the system back leaves it, and Edit is one of its action tiles (Frontr's pages
    // without chrome, point 54). The content still fades under the status bar (softEdge).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    FloatingFrame(
        bottom = 24.dp,
        scroll = pageScroll,
        softEdge = true,
        top = {}
    ) { padding ->
        val d = details
        when {
            d == null && !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            d == null -> EmptyZone(
                title = "This contact is gone",
                message = "",
                icon = AppIcons.Person,
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            else -> Box(Modifier.fillMaxSize()) {
                HeroGlow(d.photo ?: d.thumbnail, 380.dp, color = d.look.color.takeIf { it != 0 }?.let { Color(it) })
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = PageGutter)
                ) {
                    Spacer(Modifier.height(padding.calculateTopPadding() + 8.dp))
                    Header(d)
                    // Which of their numbers have SMS's chat; nothing is asked for one's own card.
                    val reachable by reachableNumbersAsStateWithLifecycle(if (android.provider.ContactsContract.isProfileId(d.id)) emptyList() else d.phones.map { it.value })
                    Verified(reachable)
                    SharedCard(d)
                    Spacer(Modifier.height(20.dp))
                    Actions(d, reachable, onQr = { showQr = true }, onScan = onScan, onTap = onTap, onGive = { onGive(d.id) }, onEdit = { onEdit(id) })
                    Spacer(Modifier.height(16.dp))
                    // Set default and Clear default from a field's menu, as AOSP's ContactSaveService runs setSuperPrimary
                    // (IS_SUPER_PRIMARY and IS_PRIMARY to 1, the others of its kind left to the provider, here set to 0)
                    // and clearPrimary (both to 0), one save after another as the switches, on the contact stored now.
                    // https://android.googlesource.com/platform/packages/apps/Contacts/+/refs/heads/main/src/com/android/contacts/ContactSaveService.java#clearPrimary
                    Fields(d, onDefault = if (d.readOnly) null else { info, on ->
                        scope.launch {
                            switchWrites.withLock {
                                val now = store.details(id) ?: return@withLock
                                val edited = if (info.mimeType == Phone.CONTENT_ITEM_TYPE) now.copy(phones = now.phones.map { if (it.rowId == info.id) it.copy(primary = on) else if (on) it.copy(primary = false) else it })
                                else now.copy(emails = now.emails.map { if (it.rowId == info.id) it.copy(primary = on) else if (on) it.copy(primary = false) else it })
                                if (writer.save(now, edited, null) != null) haptics.done() else haptics.reject()
                            }
                        }
                    })
                    if (!android.provider.ContactsContract.isProfileId(d.id)) OnThisPhone(
                        d,
                        onRingtone = {
                            ringtonePicker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_RINGTONE_URI)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, d.ringtone?.let(Uri::parse) ?: Settings.System.DEFAULT_RINGTONE_URI)
                            )
                        },
                        onVoicemail = { on ->
                            haptics.toggle(on)
                            scope.launch { switchWrites.withLock { writer.setVoicemail(id, on) } }
                        },
                        onColour = { choosingColour = true },
                        onPoster = { onPoster(id) },
                        onVibration = { choosingVibration = true },
                        onTone = {
                            tonePicker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_NOTIFICATION_URI)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, d.look.tone.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: Settings.System.DEFAULT_NOTIFICATION_URI)
                            )
                        },
                        onBypass = { on ->
                            haptics.toggle(on)
                            // Compared with the contact as stored now, not the page's copy: a tap before the page
                            // read the last one back would else look like no change and never be written.
                            scope.launch {
                                switchWrites.withLock {
                                    val now = store.details(id) ?: return@withLock
                                    if (now.look.bypass != on) writer.save(now, now.copy(look = now.look.copy(bypass = on)), null)
                                }
                            }
                        },
                        settled = { !switchWrites.isLocked }
                    )
                    Elsewhere(d, onDelete = { deleting = true }, onMove = { moving = true }, onPrivate = { hiding = true }, onSeparate = { separating = true })
                    Spacer(Modifier.height(24.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }

    }
    val d = details ?: return
    if (separating) SplitContactConfirmationDialog(
        d.raws.size,
        onSplitContactConfirmed = {
            separating = false
            scope.launch {
                if (writer.separate(d)) {
                    haptics.done()
                    onBack()
                }
            }
        },
        onSplitContactCanceled = { separating = false }
    )
    if (deleting) {
        DeleteQuestion(d.display.ifBlank { "this contact" }, settings.trashDays, onDismiss = { deleting = false }) {
            deleting = false
            scope.launch {
                if (trash.delete(d, d.accounts.firstOrNull())) {
                    undo.show("${d.display.ifBlank { "Contact" }} deleted") {
                        scope.launch { trash.entries.value.firstOrNull { it.details.id == d.id }?.let { trash.restore(it, store.accounts()) } }
                    }
                    onDeleted()
                }
            }
        }
    }
    if (hiding) ZoneAlertDialog(
        onDismissRequest = { hiding = false },
        icon = { Icon(AppIcons.Lock, null) },
        title = { Text("Keep ${d.display.ifBlank { "them" }} private?") },
        text = {
            // One short line: where they go, and the synced account they leave when they have one.
            Text("Sealed in Contacts, out of " + (d.accounts.firstOrNull { it.type != null }?.let { accountLabel(it) } ?: "other apps"))
        },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                hiding = false
                scope.launch {
                    val person = privateBook.hide(context, d, writer)
                    if (person != null) {
                        haptics.done()
                        onPrivate(person.id)
                    } else haptics.reject()
                }
            }) { Text("Keep private") }
        },
        dismissButton = { QuietButton(onClick = { hiding = false }) { Text("Cancel") } }
    )
    if (showQr) QrDialog(d, onDismiss = { showQr = false })
    if (moving) MoveDialog(d, onDismiss = { moving = false }) { account ->
        moving = false
        scope.launch {
            // A copy in the other account, photo included, then the old one goes.
            val photo = d.photo?.let { com.yaz.contacts.core.security.SafeImages.decode(context, android.net.Uri.parse(it)) }
            val fresh = com.yaz.contacts.core.contacts.Snapshot.fresh(d).copy(groups = emptySet())
            val saved = writer.save(null, fresh, account, photo)
            if (saved != null && writer.delete(listOf(d.id)) > 0) {
                haptics.done()
                undo.show("Moved to ${accountLabel(account)}", null)
                onMoved(saved.contactId)
            } else haptics.reject()
        }
    }
    if (choosingColour) MonogramDialog(d.display, d.look, onDismiss = { choosingColour = false }) { look ->
        choosingColour = false
        scope.launch { writer.save(d, d.copy(look = look), null) }
    }
    if (choosingVibration) VibrationDialog(d.look.vibration, onDismiss = { choosingVibration = false }) { vibration ->
        choosingVibration = false
        scope.launch { writer.save(d, d.copy(look = d.look.copy(vibration = vibration)), null) }
    }
}

/** The face popping in, the name, what they are called and where they work. */
@Composable
private fun Header(d: Details) {
    val pop = remember { Animatable(0.6f) }
    val popSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(Unit) { pop.animateTo(1f, popSpec) }
    val ring = d.look.color.takeIf { it != 0 }?.let { Color(it) }
    val context = LocalContext.current
    val phonetic = listOf(d.name.phoneticGiven, d.name.phoneticMiddle, d.name.phoneticFamily).filter { it.isNotBlank() }.joinToString(" ")
    val display = d.display.ifBlank { "No name" }
    val writer: ContactWriter = koinInject()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val say = rememberSayName(phonetic.ifBlank { d.display })
    // The shared person header (ui/component/PersonHeader): the face, then the name and the number, as AOSP Contacts'
    // QuickContactActivity.bindContactData (photo, display name, phonetic name only when there and different, setPhoneticName):
    // https://android.googlesource.com/platform/packages/apps/Contacts/+/refs/heads/main/src/com/android/contacts/quickcontact/QuickContactActivity.java
    PersonHeader(
        name = display,
        number = d.phones.firstOrNull()?.let { Numbers.format(context, it.value) },
        modifier = Modifier.widthIn(max = 640.dp),
        face = { size ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = ((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
            }) {
                // The ring lies 7 dp outside the face on each side (146 dp round 132 dp before), drawn past the box.
                if (ring != null) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(ring.copy(alpha = 0.55f), radius = (size + 14.dp).toPx() / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx()))
                }
                ContactAvatar(d.display, d.photo ?: d.thumbnail, size, look = d.look.forAvatar())
            }
        },
        extra = {
            if (phonetic.isNotBlank() && phonetic != display) Text(phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
            ContactLines(d)
        },
        // Capsules of the header (PersonBadge): how their name is said, as written to be heard (phonetic), else as written,
        // by the phone's own voice; and the favourite, which moved here from the tiles. My card has no favourite.
        badges = {
            PersonBadge(AppIcons.VolumeUp, "Say name", onClick = say)
            if (!android.provider.ContactsContract.isProfileId(d.id)) {
                PersonBadge(if (d.starred) AppIcons.Star else AppIcons.StarOutline, "Favorite", accent = d.starred, tint = MaterialTheme.colorScheme.primary) {
                    haptics.toggle(!d.starred)
                    scope.launch { writer.star(d.id, !d.starred) }
                }
            }
        }
    )
}

/** What they are called and where they work, under the name. */
@Composable
private fun ContactLines(d: Details) {
    val also = listOfNotNull(d.nickname?.value?.let { "“$it”" }, d.look.pronouns.takeIf { it.isNotBlank() }).joinToString(", ") // as AOSP Dialer's CallLogEntryText.java joinSecondaryTextComponents (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java)
    if (also.isNotBlank()) Text(also, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
    val work = listOf(d.organization.title, d.organization.department, d.organization.company).filter { it.isNotBlank() }.joinToString(", ") // as AOSP Dialer's CallLogEntryText.java joinSecondaryTextComponents (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java)
    if (work.isNotBlank()) Text(work, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
}

/**
 * The numbers of [numbers] that have SMS's encrypted chat (ChatDoor), asked off the main thread and again each time the
 * page resumes, never on a timer: AndroidX's collectAsStateWithLifecycle, its value read from the door each time the
 * lifecycle reaches [minActiveState] instead of collected from a flow.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/lifecycle/lifecycle-runtime-compose/src/commonMain/kotlin/androidx/lifecycle/compose/FlowExt.kt#L178-L199
 */
@Composable
internal fun reachableNumbersAsStateWithLifecycle(
    numbers: List<String>,
    lifecycle: Lifecycle = LocalLifecycleOwner.current.lifecycle,
    minActiveState: Lifecycle.State = Lifecycle.State.RESUMED
): State<List<String>> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(numbers, lifecycle, minActiveState) {
        lifecycle.repeatOnLifecycle(minActiveState) {
            val links = if (numbers.isEmpty()) null else ChatDoor.links(context, numbers)
            state.value = numbers.filterIndexed { i, _ -> links?.getOrNull(i) == true }
        }
    }
    return state
}

/**
 * AndroidX's collectAsStateWithLifecycle, its value read by [collect] each time the lifecycle reaches [minActiveState]
 * instead of collected from a flow: asked again as the page resumes, never on a timer, held in memory only.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/lifecycle/lifecycle-runtime-compose/src/commonMain/kotlin/androidx/lifecycle/compose/FlowExt.kt#L178-L199
 */
@Composable
internal fun <T> readAsStateWithLifecycle(
    initialValue: T,
    key: Any?,
    lifecycle: Lifecycle = LocalLifecycleOwner.current.lifecycle,
    minActiveState: Lifecycle.State = Lifecycle.State.RESUMED,
    collect: suspend () -> T
): State<T> {
    val state = remember { mutableStateOf(initialValue) }
    LaunchedEffect(key, lifecycle, minActiveState) {
        lifecycle.repeatOnLifecycle(minActiveState) {
            state.value = collect()
        }
    }
    return state
}

/**
 * AOSP's PhoneNumberInteraction once the numbers are read: the same number twice counted once (Collapser.collapseList),
 * a single one acted on at once, several asked first. Its shortcut to the default number is not taken: the pages ask.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L322-L331
 */
internal fun startInteraction(phoneList: List<String>, performAction: (String) -> Unit, showDisambiguationDialog: () -> Unit) {
    val collapsed = phoneList.distinctBy { it.filter(Char::isDigit).takeLast(9) }
    if (collapsed.size == 1) performAction(collapsed[0]) else if (collapsed.size > 1) showDisambiguationDialog()
}

/** SMS's activity that places an encrypted call, kept here as the model keeps TACHYON_CALL_ACTION. */
private const val ENCRYPTED_CALL_ACTION = "com.yaz.sms.action.ENCRYPTED_CALL"

/**
 * The model's thirdIntent for a number another app reaches (dataItemToEntry's Tachyon branch): that app's action with the
 * number as its data, "Do not set the intent is there are no resolves". Here the app is our own SMS alone (Sisters), and
 * its video call is the same request with "video".
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1806-L1818
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1995-L2000
 */
internal fun encryptedCallIntent(context: Context, number: String, video: Boolean): Intent? {
    val thirdIntent = Intent(ENCRYPTED_CALL_ACTION)
    thirdIntent.setData(Uri.fromParts("smsto", number, null))
    thirdIntent.putExtra("video", video)
    return Sisters.explicit(context, thirdIntent)
}

/**
 * "Encrypted call" and "Video call", appended to PersonActions' tiles for the [phoneList] that has the chat: the model's
 * thirdIcon, thirdContentDescription and thirdIntent, none without an app that resolves it. The carrier's video call and
 * the call with a note, its other third actions, are the phone app's. [showDisambiguationDialog] asks which number.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1806-L1818
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L322-L331
 */
internal fun encryptedCallTiles(context: Context, phoneList: List<String>, showDisambiguationDialog: (isVideoCall: Boolean) -> Unit): List<PersonActionSpec> {
    val number = phoneList.firstOrNull() ?: return emptyList()
    return listOf(false, true).mapNotNull { isVideoCall ->
        if (encryptedCallIntent(context, number, isVideoCall) == null) return@mapNotNull null
        val thirdIcon = if (isVideoCall) AppIcons.Videocam else AppIcons.Lock
        val thirdContentDescription = if (isVideoCall) "Video call" else "Encrypted call"
        PersonActionSpec(thirdIcon, thirdContentDescription) {
            startInteraction(phoneList, performAction = { performAction(context, it, INTERACTION_CALL, isVideoCall) }) { showDisambiguationDialog(isVideoCall) }
        }
    }
}

/** What is done with the number picked, as the model's ContactDisplayUtils interaction types. */
internal const val INTERACTION_CALL = 0
internal const val INTERACTION_CALLS_WITH = 1
internal const val INTERACTION_BLOCK = 2
internal const val INTERACTION_MESSAGES_WITH = 3

/**
 * The model's performAction: by the interaction type, Dialer's page of the number (its calls, or to block it), the
 * messaging app's conversation with it, else the encrypted call, video or not, whose intent is built then started.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L169-L190
 */
internal fun performAction(context: Context, phoneNumber: String, interactionType: Int, isVideoCall: Boolean) {
    when (interactionType) {
        INTERACTION_CALLS_WITH -> Reach.calls(context, phoneNumber)
        INTERACTION_BLOCK -> Reach.block(context, phoneNumber)
        INTERACTION_MESSAGES_WITH -> Reach.message(context, listOf(phoneNumber))
        else -> {
            val intent = encryptedCallIntent(context, phoneNumber, isVideoCall) ?: return
            Reach.open(context, intent)
        }
    }
}

/**
 * Which number: the model's PhoneDisambiguationDialogFragment, its onCreateDialog the page's own NumberChoice over the
 * [phoneList] (for a call of the chat, the numbers that have it), its onClick performing the interaction asked on the
 * number picked, its onDismiss telling the page. Its title names what was tapped. "Set as default" is not offered.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L515-L571
 */
@Composable
internal fun PhoneDisambiguationDialog(d: Details, phoneList: List<String>, interactionType: Int, isVideoCall: Boolean, onDisambigDialogDismissed: () -> Unit) {
    val context = LocalContext.current
    fun onDismiss() = onDisambigDialogDismissed()
    fun onClick(phoneNumber: String) {
        performAction(context, phoneNumber, interactionType, isVideoCall)
        onDismiss()
    }

    @Composable
    fun onCreateDialog() {
        val (title, icon) = when {
            interactionType == INTERACTION_CALLS_WITH -> "Calls with" to AppIcons.History
            interactionType == INTERACTION_BLOCK -> "Block" to AppIcons.Block
            interactionType == INTERACTION_MESSAGES_WITH -> "Messages with" to AppIcons.Message
            isVideoCall -> "Video call" to AppIcons.Videocam
            else -> "Encrypted call" to AppIcons.Lock
        }
        NumberChoice(d, title, ::onDismiss, icon = icon, phoneList = phoneList, onPick = ::onClick)
    }
    onCreateDialog()
}

/**
 * Their chat key was checked face to face in the messaging app. What SMS told is never taken back, so it shows only
 * while SMS's door also says one of the numbers has the chat ([reachable]), and the keys asked are that number's.
 */
@Composable
private fun Verified(reachable: List<String>) {
    val offers: com.yaz.contacts.data.contacts.Offers = koinInject()
    val verified by offers.verified.collectAsState()
    val context = LocalContext.current
    val number = remember(verified, reachable) {
        reachable.firstOrNull { offers.isVerified(listOf(it)) == true } ?: reachable.firstOrNull { offers.isVerified(listOf(it)) != null }
    } ?: return
    val state = offers.isVerified(listOf(number)) == true
    Spacer(Modifier.height(8.dp))
    ZoneSurface(shape = CircleShape, onClick = { Reach.keys(context, number) }) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            // The green is the calls' alone: a checked key shows in the accent.
            Icon(if (state) AppIcons.Verified else AppIcons.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (state) "Encrypted chat, verified" else "Encrypted chat", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** What they shared of themselves through the encrypted chat, waiting for the user's tap. */
@Composable
private fun SharedCard(d: Details) {
    val offers: com.yaz.contacts.data.contacts.Offers = koinInject()
    val all by offers.offers.collectAsState()
    val writer: ContactWriter = koinInject()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offer = remember(all, d.phones) { offers.offerFor(d.phones.map { it.value }) } ?: return
    val card = remember(offer) { com.yaz.contacts.core.vcard.VCard.parse(offer.card, max = 1).firstOrNull()?.details } ?: return
    val changes = remember(card, d) { com.yaz.contacts.core.contacts.Shared.changes(d, card, offer.photo != null) }
    if (changes.isEmpty()) {
        LaunchedEffect(offer) { offers.drop(offer.number) }
        return
    }
    Spacer(Modifier.height(14.dp))
    // A card on the page: Material 3's extra large corner, 28 dp (ShapeDefaults,
    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, accent = true, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Update, null)
                Spacer(Modifier.width(10.dp))
                Text("${d.name.given.ifBlank { d.display }} shared their card", style = MaterialTheme.typography.titleSmall)
            }
            Text("New: " + changes.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            EvenRows(minSlot = 96.dp) {
                ActionTile(AppIcons.Done, "Apply", accent = true) {
                    scope.launch {
                        val photo = offer.photo?.let { runCatching { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }.getOrNull() }
                            ?.let { com.yaz.contacts.core.security.SafeImages.decode(context, it) }
                        if (writer.save(d, com.yaz.contacts.core.contacts.Shared.apply(d, card), null, photo) != null) {
                            haptics.done()
                            offers.drop(offer.number)
                        } else haptics.reject()
                    }
                }
                ActionTile(AppIcons.Close, "Ignore") {
                    haptics.tick()
                    offers.drop(offer.number)
                }
            }
        }
    }
}

// The former SayName of this file, now the tap of a capsule: the same TextToSpeech calls, made on the first tap and shut down
// with the page (https://developer.android.com/reference/android/speech/tts/TextToSpeech, init listener, speak, shutdown).
@Composable
private fun rememberSayName(spoken: String): () -> Unit {
    val context = LocalContext.current
    var voice by remember { mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    DisposableEffect(Unit) { onDispose { voice?.shutdown() } }
    return {
        val ready = voice
        if (ready != null) ready.speak(spoken, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "name")
        else {
            var made: android.speech.tts.TextToSpeech? = null
            made = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) made?.speak(spoken, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "name")
                else {
                    // No voice on this phone: said, and Android's page to add one.
                    voice = null
                    android.widget.Toast.makeText(context, "No voice to read names", android.widget.Toast.LENGTH_LONG).show()
                    runCatching { context.startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            voice = made
        }
    }
}

/** What the user's own card gives when shared: each number, email, website and their work, ticked on or off. */
@Composable
private fun KeepBackDialog(d: Details, onDismiss: () -> Unit) {
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val S = com.yaz.contacts.core.contacts.Shareable
    @Composable
    fun Choice(key: String, title: String, note: String?) {
        val on = key !in settings.keptBack
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).combinedClickableCompat {
                haptics.toggle(!on)
                settingsStore.update { it.copy(keptBack = if (on) it.keptBack + key else it.keptBack - key) }
            }.padding(vertical = 6.dp)
        ) {
            GlassCheck(checked = on, onCheckedChange = null)
            Column(Modifier.padding(start = 10.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    com.yaz.contacts.ui.component.ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Share, null) },
        title = { Text("What your card gives") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Your name always goes", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                d.phones.distinctBy { S.key("tel", it.value) }.forEach { Choice(S.key("tel", it.value), Numbers.format(context, it.value), Field.PHONE.label(context.resources, it.kind, it.custom)) }
                d.emails.forEach { Choice(S.key("mail", it.value), it.value, Field.EMAIL.label(context.resources, it.kind, it.custom)) }
                d.websites.forEach { Choice(S.key("web", it.value), it.value, null) }
                if (!d.organization.isEmpty) Choice(S.WORK, listOf(d.organization.title, d.organization.company).filter { it.isNotBlank() }.joinToString(", "), "Work")
            }
        },
        confirmButton = { BoldButton(filled = true, onClick = onDismiss) { Text("Done") } }
    )
}

/** The ways to reach them, each a round pane of glass, wrapping onto a second line on a narrow screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(d: Details, reachable: List<String>, onQr: () -> Unit, onScan: () -> Unit, onTap: () -> Unit, onGive: () -> Unit, onEdit: () -> Unit) {
    var choosingFields by remember { mutableStateOf(false) }
    // The user's own card: sharing it, and changing it (Edit came down from the bar, as on anyone's page).
    if (android.provider.ContactsContract.isProfileId(d.id)) {
        val context = LocalContext.current
        EvenRows(minSlot = 96.dp, modifier = Modifier.widthIn(max = 640.dp)) {
            if (!d.readOnly) ActionTile(AppIcons.Edit, "Edit") { onEdit() }
            // Drop (NFC), show mine, scan theirs: two phones swap cards face to face.
            if (com.yaz.contacts.BuildConfig.DEBUG || context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)) ActionTile(AppIcons.Nfc, "Drop", accent = true) { onTap() }
            ActionTile(AppIcons.QrCode, "My QR code") { onQr() }
            ActionTile(AppIcons.PhotoCamera, "Scan theirs") { onScan() }
            ActionTile(AppIcons.Share, "Share") { Reach.share(context, listOf(d.lookup), d.display) }
            ActionTile(AppIcons.Edit, "What it gives") { choosingFields = true }
        }
        if (choosingFields) KeepBackDialog(d) { choosingFields = false }
        return
    }
    val context = LocalContext.current
    var choosing by remember { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }
    // Video or not, while the number of an encrypted call is asked.
    var askingVideo by remember { mutableStateOf<Boolean?>(null) }
    val numbers = d.phones.map { it.value }.distinctBy { it.filter(Char::isDigit).takeLast(9) }
    // Contacts' own tiles, appended to the shared flow (PersonActions' `extra`, as Dialer's Block and SMS's calls),
    // so all the rows are balanced together.
    val own = buildList {
        // Edit, which the bar held, first of the page's own tiles; an account that takes no changes has none.
        if (!d.readOnly) add(PersonActionSpec(AppIcons.Edit, "Edit") { onEdit() })
        if (d.emails.isNotEmpty() && Reach.canEmail(context)) add(PersonActionSpec(AppIcons.Email, "Email") {
            Reach.email(context, listOf(d.emails.first().value))
        })
        if (d.addresses.isNotEmpty()) add(PersonActionSpec(AppIcons.Place, "Directions") { Reach.map(context, d.addresses.first().lines) })
        add(PersonActionSpec(AppIcons.Share, "Share") { sharing = true })
        // Their card to a phone right here: by a touch, or shown as a QR code.
        add(PersonActionSpec(AppIcons.QrCode, "QR code") { onQr() })
        if (com.yaz.contacts.BuildConfig.DEBUG || context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)) add(PersonActionSpec(AppIcons.Nfc, "Drop") { onGive() })
        addAll(encryptedCallTiles(context, reachable) { askingVideo = it })
    }
    askingVideo?.let { PhoneDisambiguationDialog(d, reachable, INTERACTION_CALL, it) { askingVideo = null } }
    // The row shared with Dialer and SMS (ui/component/PersonActions): the person's own page has no Contact tile.
    // Several numbers: the choice dialog asks which one.
    PersonActions(
        number = numbers.firstOrNull(),
        contactId = d.id,
        contact = false,
        onCall = { if (numbers.size == 1) Reach.call(context, numbers[0]) else choosing = "call" },
        onMessage = if (Reach.canMessage(context)) ({ if (numbers.size == 1) Reach.message(context, numbers) else choosing = "message" }) else null,
        modifier = Modifier.widthIn(max = 640.dp),
        extra = own
    )
    // No number: PersonActions shows nothing, the own tiles stand alone.
    if (numbers.isEmpty()) EvenRows(minSlot = 64.dp, modifier = Modifier.widthIn(max = 640.dp)) {
        own.forEach { ActionTile(it.icon, it.label) { it.onClick() } }
    }
    if (sharing) {
        com.yaz.contacts.ui.component.ZoneAlertDialog(
            onDismissRequest = { sharing = false },
            icon = { Icon(AppIcons.Share, null) },
            title = { Text("Share ${d.display}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareChoice(AppIcons.ContactPage, "As a contact card", "To any app") {
                        sharing = false
                        Reach.share(context, listOf(d.lookup), d.display)
                    }
                    ShareChoice(AppIcons.QrCode, "As a QR code", "For a phone nearby") {
                        sharing = false
                        onQr()
                    }
                }
            },
            confirmButton = { QuietButton(onClick = { sharing = false }) { Text("Cancel") } }
        )
    }
    choosing?.let { what ->
        NumberChoice(d, title = if (what == "call") "Call" else "Message", onDismiss = { choosing = null }) { number ->
            choosing = null
            if (what == "call") Reach.call(context, number) else Reach.message(context, listOf(number))
        }
    }
}

@Composable
private fun ShareChoice(icon: ImageVector, title: String, note: String, onClick: () -> Unit) {
    ZoneSurface(shape = ShapeDefaults.Large, onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Everything the contact holds, a zone per kind, only the kinds it has. A long press on a value opens its menu
 * (onCreateContextMenu); [onDefault] saves a phone or an email as the default (true) or clears it (false), given by a
 * page whose contact can be edited: without it (the private page, a read-only contact) the menus hold no default.
 * [reminders] adds "Remind me every year" to a date's menu, which names the person to the calendar: not for a private
 * one.
 */
@Composable
internal fun Fields(d: Details, onDefault: ((EntryContextMenuInfo, Boolean) -> Unit)? = null, reminders: Boolean = true) {
    val context = LocalContext.current
    val res = context.resources
    val haptics = rememberHaptics()
    val undo = rememberUndo()
    // The same number in two merged accounts is shown once.
    val phones = d.phones.distinctBy { it.value.filter(Char::isDigit).takeLast(9) }

    // AOSP's onContextItemSelected: Copy puts the entry on the clipboard, here with its haptic and the word Copied;
    // Set default and Clear default go to the page that saves them, as AOSP hands them to its ContactSaveService.
    // https://android.googlesource.com/platform/packages/apps/Contacts/+/refs/heads/main/src/com/android/contacts/quickcontact/QuickContactActivity.java#onContextItemSelected
    // not ported: the ClassCastException catch of item.getMenuInfo() (the info is typed here), the default branch's
    // IllegalArgumentException (the ids are an enum).
    fun onContextItemSelected(item: ContextMenuIds, menuInfo: EntryContextMenuInfo) {
        when (item) {
            ContextMenuIds.COPY_TEXT -> {
                haptics.firm()
                Reach.copy(context, menuInfo.copyLabel, menuInfo.copyText)
                undo.show("Copied", null)
            }
            ContextMenuIds.SET_DEFAULT -> onDefault?.invoke(menuInfo, true)
            ContextMenuIds.CLEAR_DEFAULT -> onDefault?.invoke(menuInfo, false)
        }
    }

    // An entry's menu: its own [actions], then Copy and the defaults. Only a phone or an email carries its data row
    // ([entry]): the defaults are theirs alone (onCreateContextMenu's "Only allow primary support for Phone and Email").
    fun menuOf(copyText: String, copyLabel: String?, mimeType: String? = null, entry: com.yaz.contacts.core.contacts.Labelled? = null, actions: List<PillItem> = emptyList()) =
        onCreateContextMenu(
            EntryContextMenuInfo(copyText, copyLabel ?: "Contact", mimeType, entry?.primary == true, entry?.rowId ?: 0L),
            actions,
            isContactEditable = onDefault != null,
            onlyOnePhoneNumber = phones.size == 1,
            onlyOneEmail = d.emails.size == 1,
            onContextItemSelected = ::onContextItemSelected
        )
    if (phones.isNotEmpty()) InfoZone("Phone") {
        phones.forEach { p ->
            InfoRow(
                icon = AppIcons.Call,
                value = Numbers.format(context, p.value),
                label = Field.PHONE.label(res, p.kind, p.custom) + if (p.primary) ", default" else "", // joined with a comma, as AOSP Dialer's CallLogEntryText.java (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java)
                onClick = { Reach.call(context, p.value) },
                // A number's menu: Call and Message, as the list's menu of a person gives them, then Copy and the default.
                menu = menuOf(p.value, Field.PHONE.label(res, p.kind, p.custom), Phone.CONTENT_ITEM_TYPE, p, listOfNotNull(
                    PillItem(AppIcons.Call, "Call", PillMotion.BOUNCE, AnswerGreen) { Reach.call(context, p.value) },
                    if (Reach.canMessage(context)) PillItem(AppIcons.Message, "Message", PillMotion.WIGGLE) { Reach.message(context, listOf(p.value)) } else null
                )),
                trailing = if (Reach.canMessage(context)) ({
                    IconButton(onClick = { Reach.message(context, listOf(p.value)) }) { Icon(AppIcons.Message, "Message", tint = MaterialTheme.colorScheme.primary) }
                }) else null
            )
        }
    }
    if (d.emails.isNotEmpty()) InfoZone("Email") {
        d.emails.forEach { e ->
            val label = Field.EMAIL.label(res, e.kind, e.custom)
            InfoRow(AppIcons.Email, e.value, label, onClick = { Reach.email(context, listOf(e.value)) }, menu = menuOf(e.value, label, Email.CONTENT_ITEM_TYPE, e, listOf(
                PillItem(AppIcons.Email, "Email", PillMotion.WIGGLE) { Reach.email(context, listOf(e.value)) }
            )))
        }
    }
    if (d.addresses.isNotEmpty()) InfoZone("Address") {
        d.addresses.forEach { a ->
            val label = Field.POSTAL.label(res, a.kind, a.custom)
            InfoRow(AppIcons.Place, a.lines, label, freeText = true, onClick = { Reach.map(context, a.lines) }, menu = menuOf(a.lines, label, actions = listOf(
                PillItem(AppIcons.Place, "Open in maps", PillMotion.BOUNCE) { Reach.map(context, a.lines) }
            )))
        }
    }
    val events = d.events.mapNotNull { e -> Dates.parse(e.value)?.let { e to it } }
    if (events.isNotEmpty()) InfoZone("Dates") {
        // Today by the phone's clock (System.currentTimeMillis, which a test holds still).
        val today = java.time.Instant.ofEpochMilli(System.currentTimeMillis()).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val who = d.display.ifBlank { d.name.display() }.ifBlank { "Contact" }
        events.forEach { (e, date) ->
            val days = date.daysUntil(today)
            val age = date.ageNext(today)
            val note = when {
                days == 0L && e.kind == android.provider.ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY -> if (age != null) "Today, $age years" else "Today"
                days == 0L -> "Today"
                days == 1L -> "Tomorrow" + (age?.let { ", $it" } ?: "")
                days < 31 -> "In $days days" + (age?.let { ", $it" } ?: "")
                else -> null
            }
            InfoRow(
                icon = if (e.kind == android.provider.ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY) AppIcons.Cake else AppIcons.Event,
                value = Dates.spoken(date),
                label = listOfNotNull(Field.EVENT.label(res, e.kind, e.custom), note).joinToString(", "),
                onClick = { NumberActions.startActivityWithErrorToast(context, eventIntent(date, e.kind), NO_CALENDAR) },
                menu = menuOf(Dates.spoken(date), Field.EVENT.label(res, e.kind, e.custom), actions = listOfNotNull(
                    if (reminders) PillItem(AppIcons.Event, "Remind me every year", PillMotion.BOUNCE) {
                        val title = when (e.kind) {
                            android.provider.ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY -> "Birthday of $who"
                            android.provider.ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY -> "Anniversary of $who"
                            else -> Field.EVENT.label(res, e.kind, e.custom)
                        }
                        NumberActions.startActivityWithErrorToast(context, remindIntent(title, date), NO_CALENDAR)
                    } else null
                )),
                // On the day, a word to them goes through the messaging app.
                trailing = if (days == 0L && d.phones.isNotEmpty() && Reach.canMessage(context)) ({
                    IconButton(onClick = { Reach.message(context, listOf(d.phones.first().value)) }) { Icon(AppIcons.Message, "Write to them", tint = MaterialTheme.colorScheme.primary) }
                }) else null
            )
        }
    }
    if (d.websites.isNotEmpty()) InfoZone("Website") {
        d.websites.forEach { w -> InfoRow(AppIcons.Link, w.value, Field.WEBSITE.label(res, w.kind, w.custom), onClick = { Reach.web(context, w.value) }, menu = menuOf(w.value, Field.WEBSITE.label(res, w.kind, w.custom))) }
    }
    if (d.relations.isNotEmpty()) InfoZone("Relationships") {
        d.relations.forEach { r -> InfoRow(AppIcons.Group, r.value, Field.RELATION.label(res, r.kind, r.custom), freeText = true, onClick = null, menu = menuOf(r.value, Field.RELATION.label(res, r.kind, r.custom))) }
    }
    if (d.messengers.isNotEmpty() || d.sips.isNotEmpty()) InfoZone("Chat") {
        d.messengers.forEach { m -> InfoRow(AppIcons.Message, m.value, m.custom?.takeIf { it.isNotBlank() } ?: "Chat", onClick = null, menu = menuOf(m.value, m.custom?.takeIf { it.isNotBlank() } ?: "Chat")) }
        d.sips.forEach { s -> InfoRow(AppIcons.Call, s.value, "SIP, " + Field.SIP.label(res, s.kind, s.custom), onClick = null, menu = menuOf(s.value, "SIP")) }
    }
    if (d.others.isNotEmpty()) InfoZone("In other apps") {
        d.others.forEach { o ->
            InfoRow(AppIcons.Link, o.label, o.app.takeIf { it.isNotBlank() && it != o.label }, onClick = { Reach.other(context, o.rowId, o.mimetype) })
        }
    }
    d.note?.value?.let { note -> InfoZone("Notes") { InfoRow(AppIcons.Edit, note, null, freeText = true, onClick = null, menu = menuOf(note, "Notes")) } }
    val store: ContactStore = koinInject()
    val groups by store.groups.collectAsState()
    val mine = groups.filter { it.id in d.groups }
    if (mine.isNotEmpty()) InfoZone("Labels") {
        InfoRow(AppIcons.Label, mine.joinToString(", ") { it.title }, null, onClick = null)
    }
}

/** What the phone does when they call or write, kept in their contact for Dialer and SMS. */
@Composable
private fun OnThisPhone(d: Details, onRingtone: () -> Unit, onVoicemail: (Boolean) -> Unit, onColour: () -> Unit, onPoster: () -> Unit, onVibration: () -> Unit, onTone: () -> Unit, onBypass: (Boolean) -> Unit, settled: () -> Boolean) {
    val context = LocalContext.current
    val ringtone by produceState("Default", d.ringtone) {
        value = when (val r = d.ringtone) {
            null -> "Default"
            "" -> "Silent"
            else -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(r))?.getTitle(context) }.getOrNull() ?: "Their own"
        }
    }
    val tone by produceState("Default", d.look.tone) {
        value = d.look.tone.takeIf { it.isNotBlank() }?.let { t -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(t))?.getTitle(context) }.getOrNull() ?: "Their own" } ?: "Default"
    }
    if (d.readOnly) return
    InfoZone("On this phone") {
        InfoRow(AppIcons.Photo, "Poster", "When they call", onClick = onPoster)
        // Keep in touch: a reminder on the list when too long has passed since a call or a message.
        var choosingEvery by remember { mutableStateOf(false) }
        val writer: ContactWriter = koinInject()
        val scope = rememberCoroutineScope()
        InfoRow(
            AppIcons.History,
            when (d.look.every) { 0 -> "Off"; 7 -> "Every week"; 14 -> "Every 2 weeks"; 30 -> "Every month"; 90 -> "Every 3 months"; else -> "Every ${d.look.every} days" },
            "Keep in touch",
            onClick = { choosingEvery = true }
        )
        // Glass capsules: Modules' ChoiceDialog (SMS's commit 8de995b is the model); a tap picks and closes.
        if (choosingEvery) com.yaz.contacts.ui.component.ChoiceDialog(
            title = "Keep in touch",
            icon = AppIcons.History,
            options = listOf(0 to "Off", 7 to "Every week", 14 to "Every 2 weeks", 30 to "Every month", 90 to "Every 3 months"),
            selected = d.look.every,
            onPick = { days -> scope.launch { writer.save(d, d.copy(look = d.look.copy(every = days)), null) } },
            onDismiss = { choosingEvery = false }
        )
        InfoRow(AppIcons.Ringtone, ringtone, "Ringtone", onClick = onRingtone)
        InfoRow(AppIcons.Message, tone, "Sound of their messages", onClick = onTone)
        InfoRow(AppIcons.Vibration, d.look.vibration.ifBlank { "As the phone" }, "Vibration", onClick = onVibration)
        InfoRow(AppIcons.Palette, if (d.look.color == 0 && d.look.letters.isBlank() && d.look.emoji.isBlank()) "Your wallpaper's colour" else "Their own", "Colour and monogram", onClick = onColour, trailing = d.look.color.takeIf { it != 0 }?.let { c ->
            { Box(Modifier.padding(end = 12.dp).size(22.dp)) { androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawCircle(Color(c)) } } }
        })
        // As AOSP Contacts' QuickContactActivity (menu_send_to_voicemail): the switch flips at once and the save runs
        // behind it, never waiting for the whole book to be read back; it follows the store again when that comes.
        // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-22.2/src/com/android/contacts/quickcontact/QuickContactActivity.java
        // The user's last choice is shown until the store holds it and no save waits: a read back in the middle of
        // several taps would else show a value already left behind.
        var chosenVoicemail by remember { mutableStateOf<Boolean?>(null) }
        var chosenBypass by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(d.toVoicemail, d.look.bypass) {
            if (settled()) {
                if (chosenVoicemail == d.toVoicemail) chosenVoicemail = null
                if (chosenBypass == d.look.bypass) chosenBypass = null
            }
        }
        val toVoicemail = chosenVoicemail ?: d.toVoicemail
        val bypass = chosenBypass ?: d.look.bypass
        val flipVoicemail = { on: Boolean -> chosenVoicemail = on; onVoicemail(on) }
        val flipBypass = { on: Boolean -> chosenBypass = on; onBypass(on) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).combinedClickableCompat { flipVoicemail(!toVoicemail) }.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
            Icon(AppIcons.Voicemail, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text("Send their calls to voicemail", style = MaterialTheme.typography.bodyLarge)
            }
            GlassSwitch(checked = toVoicemail, onCheckedChange = flipVoicemail)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).combinedClickableCompat { flipBypass(!bypass) }.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
            Icon(AppIcons.Call, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text("Ring even in Do Not Disturb", style = MaterialTheme.typography.bodyLarge)
            }
            GlassSwitch(checked = bypass, onCheckedChange = flipBypass)
        }
    }
}

/**
 * Separating is asked first, as AOSP's SplitContactConfirmationDialogFragment: Cancel or Separate answer it, Back and a
 * tap outside leave it standing (setCancelable(false)). It is not destructive (the two can be merged again), so no error
 * colour.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/SplitContactConfirmationDialogFragment.java#onCreateDialog
 */
@Composable
private fun SplitContactConfirmationDialog(contacts: Int, onSplitContactConfirmed: () -> Unit, onSplitContactCanceled: () -> Unit) {
    // The negative button.
    fun onClick() = onSplitContactCanceled()

    @Composable
    fun onCreateDialog() {
        ZoneAlertDialog(
            onDismissRequest = { onClick() },
            properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("Separate into $contacts contacts?") },
            confirmButton = { BoldButton(filled = true, onClick = onSplitContactConfirmed) { Text("Separate") } },
            dismissButton = { QuietButton(onClick = { onClick() }) { Text("Cancel") } }
        )
    }
    onCreateDialog()
}

/**
 * The model's PhoneNumberInteraction for a person's page, with the rows that start it: "Calls with them" (Dialer's page
 * of a number), "Messages with them" (the conversation, only with our SMS there) and "Block" (Dialer's page, else
 * Android's blocked list), the same on a person's page and a private one. With Settings' "Last call and message" on,
 * the two first say when the last one was, else where it leads; the rows stand from the first frame.
 * The model lists each phone number as an entry of its own with its own actions (dataItemToEntry's PhoneDataItem), so
 * with several numbers a tap asks which: the interactionType is performed at once with one number (collapseList), else
 * after the PhoneDisambiguationDialogFragment's onClick picked one.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1720-L1769
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L169-L190
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L322-L331
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Dialer/lineage-23.0/java/com/android/dialer/interactions/PhoneNumberInteraction.java#L515-L571
 * not ported: performAction (in app/src/main/java/com/yaz/contacts/feature/contact/ContactScreen.kt#performAction)
 * not ported: onCreateDialog, onDismiss (in app/src/main/java/com/yaz/contacts/feature/contact/ContactScreen.kt#PhoneDisambiguationDialog)
 */
@Composable
internal fun PhoneNumberInteraction(d: Details) {
    val context = LocalContext.current
    val phoneList = d.phones.map { it.value }
    if (phoneList.isEmpty()) return
    // The interaction while its number is asked.
    var interactionType by remember { mutableStateOf<Int?>(null) }
    val canShowCalls = Reach.canShowCalls(context)
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val smsDoor = remember { Sisters.usable(context, Talks.SMS).isNotEmpty() }
    val talked by readAsStateWithLifecycle(0L to 0L, phoneList to settings.lastTalks) {
        if (!settings.lastTalks) 0L to 0L
        else (Talks.last(context, phoneList, listOf(Talks.DIALER))?.maxOrNull() ?: 0L) to
            (Talks.last(context, phoneList, listOf(Talks.SMS))?.maxOrNull() ?: 0L)
    }
    fun onClick(type: Int) {
        // Android's blocked list takes no number: without Dialer it opens at once, with nothing to pick.
        val numbers = if (type == INTERACTION_BLOCK && !canShowCalls) phoneList.take(1) else phoneList
        startInteraction(numbers, performAction = { phoneNumber -> performAction(context, phoneNumber, type, isVideoCall = false) }) {
            interactionType = type
        }
    }

    val (lastCall, lastMessage) = talked
    if (canShowCalls) InfoRow(AppIcons.History, "Calls with them", if (lastCall > 0) "Last call " + Talks.getCallDate(lastCall) else "In Dialer", onClick = { onClick(INTERACTION_CALLS_WITH) })
    if (settings.lastTalks && smsDoor) InfoRow(AppIcons.Message, "Messages with them", if (lastMessage > 0) "Last message " + Talks.getCallDate(lastMessage) else "In SMS", onClick = { onClick(INTERACTION_MESSAGES_WITH) })
    InfoRow(AppIcons.Block, "Block", if (canShowCalls) "In Dialer" else "Android's blocked numbers", onClick = { onClick(INTERACTION_BLOCK) })
    interactionType?.let { PhoneDisambiguationDialog(d, phoneList, it, isVideoCall = false, onDisambigDialogDismissed = { interactionType = null }) }
}

/** The calls (Dialer), blocking (Dialer), where the contact is saved, separating, deleting. */
@Composable
private fun Elsewhere(d: Details, onDelete: () -> Unit, onSeparate: () -> Unit, onMove: () -> Unit, onPrivate: () -> Unit) {
    val context = LocalContext.current
    InfoZone("More") {
        if (!android.provider.ContactsContract.isProfileId(d.id)) PhoneNumberInteraction(d)
        val accent = MaterialTheme.colorScheme.primary.toArgb()
        val haptics = rememberHaptics()
        // On the home screen, the model's three shortcuts: contact, direct dial, direct message.
        // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactSelectionActivity.java#configureListFragment
        var adding by remember { mutableStateOf(false) }
        var choosing by remember { mutableStateOf<String?>(null) }
        // What to pin, "page", "call" or "message" ("dial" when calls are refused), and the number.
        var wanted by remember { mutableStateOf<Pair<String, String>?>(null) }
        var toCall by rememberSaveable { mutableStateOf("") }
        val numbers = d.phones.map { it.value }.distinctBy { it.filter(Char::isDigit).takeLast(9) }
        val surface = MaterialTheme.colorScheme.surface.toArgb()
        // A shortcut that calls needs the permission to call, asked first; refused, it leaves the number ready in the
        // phone app, as Reach.call does.
        val askToCall = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            wanted = (if (allowed) "call" else "dial") to toCall
        }
        LaunchedEffect(wanted) {
            val (what, number) = wanted ?: return@LaunchedEffect
            if (what == "call" && ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                toCall = number
                askToCall.launch(Manifest.permission.CALL_PHONE)
            } else {
                val action = when (what) { "call" -> Intent.ACTION_CALL; "dial" -> Intent.ACTION_DIAL; else -> Intent.ACTION_SENDTO }
                val tint = if (what == "message") accent else AnswerGreen.toArgb()
                val pinned = if (what == "page") Shortcuts.pin(context, d, accent)
                else Shortcuts.pin(context, d, accent, number, action, surface, tint)
                if (pinned) haptics.done() else haptics.reject()
            }
            wanted = null
        }
        InfoRow(AppIcons.Add, "Add to the home screen", null, onClick = { if (numbers.isEmpty()) wanted = "page" to "" else adding = true })
        if (adding) com.yaz.contacts.ui.component.ChoiceDialog(
            title = "Add to the home screen",
            icon = AppIcons.Add,
            options = listOfNotNull(
                "page" to "Their page",
                "call" to "Call",
                ("message" to "Message").takeIf { Reach.canMessage(context) }
            ),
            onPick = { what ->
                if (what == "page") wanted = what to ""
                else if (numbers.size == 1) wanted = what to numbers[0]
                else choosing = what
            },
            onDismiss = { adding = false }
        )
        choosing?.let { what ->
            NumberChoice(d, title = if (what == "call") "Call" else "Message", onDismiss = { choosing = null }) { number ->
                choosing = null
                wanted = what to number
            }
        }
        InfoRow(AppIcons.Account, d.accounts.joinToString(", ") { accountLabel(it) }, "Saved in", onClick = if (d.readOnly || android.provider.ContactsContract.isProfileId(d.id)) null else onMove)
        if (d.raws.size > 1) InfoRow(AppIcons.PersonRemove, "Separate", "Back into ${d.raws.size} contacts", onClick = onSeparate)
        if (!d.readOnly && !android.provider.ContactsContract.isProfileId(d.id)) InfoRow(AppIcons.Lock, "Keep private", "Only in Contacts", onClick = onPrivate)
        if (!d.readOnly) InfoRow(AppIcons.Delete, "Delete", null, onClick = onDelete, tint = MaterialTheme.colorScheme.error)
    }
}

/** The accounts a contact can move to: the others that take changes. */
@Composable
private fun MoveDialog(d: Details, onDismiss: () -> Unit, onPick: (Account) -> Unit) {
    val store: ContactStore = koinInject()
    val accounts by produceState(emptyList<Account>()) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.accounts() } }
    val others = accounts.filter { a -> d.accounts.none { it.key == a.key } }
    com.yaz.contacts.ui.component.ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(AppIcons.Account, null) },
        title = { Text("Move ${d.display} to") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (others.isEmpty()) Text("No other account")
                others.forEach { a ->
                    ZoneSurface(shape = ShapeDefaults.Large, onClick = { onPick(a) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Text(accountLabel(a), style = MaterialTheme.typography.titleMedium)
                            if (a.type == null) Text("Not backed up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Labels stay behind", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** "Google · name@gmail.com", "This phone". */
fun accountLabel(a: Account): String = when {
    a.type == null -> "This phone"
    // Type and account joined with a comma, as AOSP Dialer's CallLogEntryText.java (https://android.googlesource.com/platform/packages/apps/Dialer/+/refs/heads/main/java/com/android/dialer/calllogutils/CallLogEntryText.java).
    a.type == "com.google" -> "Google, ${a.name}"
    a.type.contains("davdroid") || a.type.contains("davx5") -> "CardDAV, ${a.name}"
    a.type.contains("sim", ignoreCase = true) -> "SIM"
    else -> a.label
}

@Composable
fun InfoZone(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
        // On the line of its rows' icons (InfoRow's 16 dp).
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
    )
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

/**
 * One value: a tap does what it is for, a long press opens [menu], the row's long press menu (requests.md point 6), the
 * row lifted over the blurred page as the list's line is: the kit's PillMenu tracker on the row, its open() on the long
 * press. The lifted row takes a container of its own while the menu is open, so its words stand on the blur.
 * [freeText] is a value someone wrote (a note, an address, a name): it takes its direction from its own first strong
 * letter and the row's width, so a right-to-left one starts at the right. A number, an address of the net or a word of
 * ours keeps the page's direction.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/TextDirection.kt#Content
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InfoRow(
    icon: ImageVector,
    value: String,
    label: String?,
    onClick: (() -> Unit)?,
    menu: List<PillItem>? = null,
    tint: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    freeText: Boolean = false
) {
    val haptics = rememberHaptics()
    val held = rememberPillMenu()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (menu != null) held.tracker else Modifier)
            .clip(ShapeDefaults.Large)
            .then(if (menu != null && held.shown) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
            .combinedClickable(
                enabled = onClick != null || menu != null,
                onClick = {
                    if (onClick != null) {
                        haptics.tick()
                        onClick()
                    }
                },
                onLongClickLabel = if (menu != null) "More" else null,
                // A lambda, not held::open: open has a default argument, and an adapted reference in an if does not
                // compile (Kotlin's ADAPTED_CALLABLE_REFERENCE_AGAINST_REFLECTION_TYPE).
                onLongClick = if (menu != null) ({ held.open() }) else null
            )
            .padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            val style = MaterialTheme.typography.bodyLarge
            Text(
                value,
                modifier = if (freeText) Modifier.fillMaxWidth() else Modifier,
                style = if (freeText) style.copy(textDirection = TextDirection.Content) else style,
                color = tint ?: MaterialTheme.colorScheme.onSurface
            )
            label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        trailing?.invoke()
    }
    if (menu != null) PillMenu(held, menu)
}

// What a field's menu holds besides the field's own actions: AOSP Contacts' quick contact's ContextMenuIds.
// https://android.googlesource.com/platform/packages/apps/Contacts/+/refs/heads/main/src/com/android/contacts/quickcontact/QuickContactActivity.java#ContextMenuIds
internal enum class ContextMenuIds { COPY_TEXT, CLEAR_DEFAULT, SET_DEFAULT }

/**
 * What the menu of an entry knows of it, as AOSP's EntryContextMenuInfo carries it: the text Copy puts on the clipboard
 * and its label, the entry's mime type, whether it is the contact's default of its kind, and its data row's id.
 */
internal class EntryContextMenuInfo(
    val copyText: String,
    val copyLabel: String,
    val mimeType: String?,
    val isSuperPrimary: Boolean,
    val id: Long
)

/**
 * The long press menu of a field row, built as AOSP Contacts' quick contact builds the context menu of an entry:
 * Copy for every entry; then, only on a contact that can be edited, Clear default on the entry that is the default,
 * else Set default on one of several phones or emails. The row's own [actions] come first (a number's Call and
 * Message, an email's Email, an address's Open in maps; requests.md point 6), each answered by
 * [onContextItemSelected] for Copy and the defaults, as AOSP's onContextItemSelected answers its ids.
 * Ported from https://android.googlesource.com/platform/packages/apps/Contacts/+/refs/heads/main/src/com/android/contacts/quickcontact/QuickContactActivity.java#onCreateContextMenu
 * not ported: menu.setHeaderTitle(info.getCopyText()) (the row itself is lifted over the menu, its value its header),
 * the menuInfo null check (a row with no menu keeps its long press to itself).
 */
internal fun onCreateContextMenu(
    info: EntryContextMenuInfo,
    actions: List<PillItem>,
    isContactEditable: Boolean,
    onlyOnePhoneNumber: Boolean,
    onlyOneEmail: Boolean,
    onContextItemSelected: (ContextMenuIds, EntryContextMenuInfo) -> Unit
): List<PillItem> {
    val menu = actions.toMutableList()
    menu += PillItem(AppIcons.Copy, "Copy", PillMotion.BOUNCE) { onContextItemSelected(ContextMenuIds.COPY_TEXT, info) }

    // Don't allow setting or clearing of defaults for non-editable contacts
    if (!isContactEditable) {
        return menu
    }

    val selectedMimeType = info.mimeType

    // Defaults to true will only enable the detail to be copied to the clipboard.
    var onlyOneOfMimeType = true

    // Only allow primary support for Phone and Email content types
    if (Phone.CONTENT_ITEM_TYPE == selectedMimeType) {
        onlyOneOfMimeType = onlyOnePhoneNumber
    } else if (Email.CONTENT_ITEM_TYPE == selectedMimeType) {
        onlyOneOfMimeType = onlyOneEmail
    }

    // Checking for previously set default
    if (info.isSuperPrimary) {
        menu += PillItem(AppIcons.Close, "Clear default", PillMotion.DROP) { onContextItemSelected(ContextMenuIds.CLEAR_DEFAULT, info) }
    } else if (!onlyOneOfMimeType) {
        menu += PillItem(AppIcons.Done, "Set default", PillMotion.BOUNCE) { onContextItemSelected(ContextMenuIds.SET_DEFAULT, info) }
    }
    return menu
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.then(Modifier.combinedClickable(onClick = onClick))

/**
 * A date row's tap: the calendar at the date, as the model makes an event entry's intent: the year set to 0 for a
 * birthday or an anniversary so that the click opens the coming one, another date keeping its own year.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/quickcontact/QuickContactActivity.java#L1666-L1681
 */
internal fun eventIntent(date: EventDate, eventType: Int): Intent {
    // The model's parseDate: the date in UTC, the year 0 when none is stored.
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
    cal.clear()
    cal.set(date.year ?: 0, date.month - 1, date.day)
    if (eventType == Event.TYPE_ANNIVERSARY || eventType == Event.TYPE_BIRTHDAY) {
        // setting the year to 0 makes a click open the coming birthday
        cal.set(Calendar.YEAR, 0)
    }
    val nextAnniversary = getNextAnnualDate(cal)
    val builder = CalendarContract.CONTENT_URI.buildUpon()
    builder.appendPath("time")
    ContentUris.appendId(builder, nextAnniversary.time)
    return Intent(Intent.ACTION_VIEW).setData(builder.build())
}

/**
 * "Remind me every year": the calendar app opens a new event filled in, all day from the date's coming day, repeating
 * each year, and the user saves it there; no permission. The docs' insert intent.
 * https://developer.android.com/identity/providers/calendar-provider#intent-insert
 * A 29 February is kept every year, on February's last day: BYMONTHDAY counted from the month's end, RFC 5545 3.3.10,
 * from the coming February's.
 * https://www.rfc-editor.org/rfc/rfc5545.txt
 */
internal fun remindIntent(title: String, date: EventDate): Intent {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
    cal.clear()
    cal.set(0, date.month - 1, date.day)
    val leapDay = date.month == 2 && date.day == 29
    val startMillis: Long = Calendar.getInstance().run {
        if (leapDay) {
            timeInMillis = System.currentTimeMillis()
            // This February's while it is January or February, next year's after.
            if (get(Calendar.MONTH) > Calendar.FEBRUARY) add(Calendar.YEAR, 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.MONTH, Calendar.FEBRUARY)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        } else {
            time = getNextAnnualDate(cal)
        }
        // Midday, so the day is the same read in the phone's zone or in UTC.
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis
    }
    return Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis)
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        .putExtra(CalendarContract.Events.TITLE, title)
        .putExtra(CalendarContract.Events.RRULE, if (leapDay) "FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=-1" else "FREQ=YEARLY")
}

/** The words for a phone with no calendar app, said as any app missing is. */
private const val NO_CALENDAR = "No calendar app"

/**
 * Given a calendar (possibly holding only a day of the year), the earliest anniversary of it that is today or later when
 * it has no year, else the date itself, in the phone's time zone.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/util/DateUtils.java#getNextAnnualDate
 */
internal fun getNextAnnualDate(target: Calendar): Date {
    val today = Calendar.getInstance()
    today.timeInMillis = System.currentTimeMillis()

    // Round the current time to the exact start of today so that when we compare
    // today against the target date, both dates are set to exactly 0000H.
    today.set(Calendar.HOUR_OF_DAY, 0)
    today.set(Calendar.MINUTE, 0)
    today.set(Calendar.SECOND, 0)
    today.set(Calendar.MILLISECOND, 0)

    // The model's isYearSet: the YEAR field tracks whether the year is set.
    val isYearSet = target.get(Calendar.YEAR) > 1
    val targetYear = target.get(Calendar.YEAR)
    val targetMonth = target.get(Calendar.MONTH)
    val targetDay = target.get(Calendar.DAY_OF_MONTH)
    val isFeb29 = targetMonth == Calendar.FEBRUARY && targetDay == 29
    val anniversary = GregorianCalendar()
    anniversary.timeInMillis = System.currentTimeMillis()
    // Convert from the UTC date to the local date. Set the year to today's year if there is no provided year
    anniversary.set(if (!isYearSet) today.get(Calendar.YEAR) else targetYear, targetMonth, targetDay)
    // If the anniversary's date is before the start of today and there is no year set, increment the year by 1. If the
    // day is 29 February, keep going until the next leap year.
    if (!isYearSet) {
        var anniversaryYear = today.get(Calendar.YEAR)
        if (anniversary.before(today) || (isFeb29 && !anniversary.isLeapYear(anniversaryYear))) {
            do {
                anniversaryYear += 1
            } while (isFeb29 && !anniversary.isLeapYear(anniversaryYear))
            anniversary.set(anniversaryYear, targetMonth, targetDay)
        }
    }
    return anniversary.time
}

/** A contact with several numbers: which one, on a pane of glass. [phoneList] keeps those alone; [icon] says what a tap does. */
@Composable
fun NumberChoice(
    d: Details,
    title: String,
    onDismiss: () -> Unit,
    icon: ImageVector = if (title == "Call") AppIcons.Call else AppIcons.Message,
    phoneList: List<String>? = null,
    onPick: (String) -> Unit
) {
    val context = LocalContext.current
    com.yaz.contacts.ui.component.ZoneAlertDialog(
        onDismissRequest = onDismiss,
        icon = { ContactAvatar(d.display, d.thumbnail, 56.dp) },
        title = { Text("$title ${d.display}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                d.phones.filter { phoneList == null || it.value in phoneList }.distinctBy { it.value.filter(Char::isDigit).takeLast(9) }.forEach { p ->
                    ZoneSurface(shape = ShapeDefaults.Large, onClick = { onPick(p.value) }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(Numbers.format(context, p.value), style = MaterialTheme.typography.titleMedium)
                                Text(Field.PHONE.label(context.resources, p.kind, p.custom), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(icon, null, tint = if (title == "Call") AnswerGreen else MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { QuietButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
