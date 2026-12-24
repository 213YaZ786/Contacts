package com.yaz.contacts.feature.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.text.InputFilter
import android.text.SpannedString
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.ChoiceDialog
import com.yaz.contacts.ui.component.GlassCheck
import com.yaz.contacts.ui.component.GlassRadio
import com.yaz.contacts.ui.component.QuietButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Account
import com.yaz.contacts.core.contacts.Address
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.contacts.Dates
import com.yaz.contacts.core.contacts.Details
import com.yaz.contacts.core.contacts.EventDate
import com.yaz.contacts.core.contacts.Field
import com.yaz.contacts.core.contacts.Labelled
import com.yaz.contacts.core.contacts.Look
import com.yaz.contacts.core.contacts.Name
import com.yaz.contacts.core.contacts.Organization
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.LineWidth
import com.yaz.contacts.feature.common.PageButtons
import com.yaz.contacts.feature.common.PageButtonsRoom
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.contact.accountLabel
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingPane
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.softBottomEdge
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.glass.LocalGlass
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

/**
 * Making or changing a contact, every field Android keeps, in the order
 * people fill them. Opened by the app or by another one with fields
 * already filled; nothing is written until Save, and only what changed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    contactId: Long?, prefill: Details?, onClose: () -> Unit, onSaved: (ContactWriter.Saved) -> Unit, me: Boolean = false, onCard: () -> Unit = {},
    // The contact as the store reads it; a screenshot test gives a fixed one, the phone's store being empty on the JVM.
    shown: Details? = null,
    // A business card read by the camera, handed back to this editor, and told once taken.
    // https://developer.android.com/guide/navigation/use-graph/programmatic
    card: Details? = null,
    onCardTaken: () -> Unit = {},
    // A person already saved, tapped under the name: their editor takes this one's place, with what was typed and the
    // photo chosen, a file of the cache.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/activities/ContactEditorActivity.java#onEditOtherRawContactRequested
    onEditOtherRawContactRequested: (Long, Details, String?) -> Unit = { _, _, _ -> },
    // That photo, in the person's editor: shown there, written only on Save.
    mUpdatedPhotos: String? = null
) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    // The typed form outlives the screen (a rotation, the app lock, Android ending the process): AOSP's editor keeps its
    // state in the saved state, its photos as files (mUpdatedPhotos), and reads the store only when it has none.
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#L497-L522
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#updatePhoto
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#removePhoto
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/runtime/runtime-saveable/src/commonMain/kotlin/androidx/compose/runtime/saveable/RememberSaveable.kt#rememberSaveable
    // not ported: rememberSaveable (platform: Compose runtime ships it)
    var original by rememberSaveable(stateSaver = kept(Details.serializer())) { mutableStateOf<Details?>(null) }
    var draft by rememberSaveable(stateSaver = kept(Details.serializer())) { mutableStateOf<Details?>(null) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var account by rememberSaveable(stateSaver = kept(Account.serializer())) { mutableStateOf<Account?>(null) }
    LaunchedEffect(contactId) {
        accounts = store.accounts()
        // A new contact goes where the asking app said (the prefill's account, only one the store lists), else where
        // the user said, else to the first synced account, so it is backed up.
        if (account == null) account = accounts.firstOrNull { it.key == prefill?.mainAccount?.key }
            ?: accounts.firstOrNull { it.key == settingsStore.current.defaultAccount }
            ?: accounts.firstOrNull { it.type != null } ?: accounts.firstOrNull()
        // Back from the saved state: what was typed wins over the store.
        if (draft != null) return@LaunchedEffect
        val base = shown ?: contactId?.let { store.details(it) }
        original = base
        // Labels chosen for a contact then left for this person go to them, those of their account only: a label is one
        // account's, the account of the raw contact edited.
        // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/RawContactEditorView.java#L554-L590
        val own = base?.takeUnless { it.readOnly }?.let { it.mainAccount?.key ?: it.accounts.firstOrNull()?.key.orEmpty() } ?: if (me) "" else account?.key.orEmpty()
        val given = prefill?.copy(groups = prefill.groups.filter { g -> store.groups.value.any { it.id == g && it.account == own } }.toSet())
        // Rows of accounts that take no changes stay out of the editor, untouched.
        draft = merge(base?.let { withoutLocked(it) } ?: Details(), given)
    }
    LaunchedEffect(card, draft != null) {
        val read = card ?: return@LaunchedEffect
        draft = merge(draft ?: return@LaunchedEffect, read)
        onCardTaken()
    }

    var updatedPhotos by rememberSaveable { mutableStateOf(mUpdatedPhotos) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoRemoved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val path = updatedPhotos ?: return@LaunchedEffect
        if (photo == null) photo = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
    }
    // The picture chosen, kept beside as a file, written whole or not at all.
    fun updatePhoto(bitmap: Bitmap) {
        updatedPhotos?.let { File(it).delete() }
        photo = bitmap
        photoRemoved = false
        val path = pathForTempPhoto(context, "editor-" + UUID.randomUUID() + ".png")
        updatedPhotos = path
        scope.launch(Dispatchers.IO) {
            val part = File("$path.part")
            part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            part.renameTo(File(path))
        }
    }
    fun removePhoto() {
        updatedPhotos?.let { File(it).delete() }
        updatedPhotos = null
        photo = null
    }
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    var choosingPicture by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var choosingAccount by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    // A new contact starts on the first name, once: a return to the editor leaves the focus where it was.
    var started by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bitmap = com.yaz.contacts.core.security.SafeImages.decode(context, uri)
            if (bitmap == null) haptics.reject() else cropping = bitmap
        }
    }

    val d = draft
    // AOSP's save and its answer: with no pending changes the editor only closes; a save that fails says so in words.
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#hasPendingChanges
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#L911-L944
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#L1491-L1563
    // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#updatePhoto
    // not ported: updatePhoto (in app/src/main/java/com/yaz/contacts/feature/edit/EditorScreen.kt#updatePhoto)
    // The draft is read at the press, not at the last drawing: a button may still hold an earlier closure.
    fun hasPendingChanges() = draft.let { it != null && (it != (original?.let { o -> withoutLocked(o) } ?: Details()) || updatedPhotos != null || photoRemoved) }
    fun close() {
        if (hasPendingChanges()) leaving = true else onClose()
    }
    BackHandler(enabled = hasPendingChanges()) { leaving = true }

    fun onSaveCompleted(saveSucceeded: ContactWriter.Saved?) {
        saving = false
        if (saveSucceeded == null) {
            haptics.reject()
            Toast.makeText(context, "Could not save", Toast.LENGTH_LONG).show()
        } else {
            haptics.done()
            removePhoto()
            onSaved(saveSucceeded)
        }
    }

    fun save() {
        val state = draft ?: return
        if (saving) return
        // Where no raw contact takes changes, what is written is a new one: as it is before this save, holding nothing.
        val before = original?.let { if (it.readOnly) copyReadOnlyName(it).copy(name = Name(), photo = null, thumbnail = null) else it }
        // That new one is not made for nothing: with no pending changes the editor only closes.
        if (original?.readOnly == true && !hasPendingChanges()) {
            onClose()
            return
        }
        // The photo counts: a new one chosen, or the stored one kept.
        val trimmed = trimEmpty(state, before ?: Details(), updatedPhotos != null || (!photoRemoved && before?.photo != null))
        // A new contact holding nothing has nothing pending: the editor closes and nothing is written.
        if (trimmed == null && original == null) {
            onClose()
            return
        }
        // A stored contact emptied of everything: AOSP would delete it; here it stays, and the editor says so.
        if (trimmed == null && hasPendingChanges()) {
            onSaveCompleted(null)
            return
        }
        saving = true
        scope.launch {
            val bitmap = photo ?: updatedPhotos?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it) } }
            val isUserProfile = me || (contactId != null && android.provider.ContactsContract.isProfileId(contactId))
            val saveSucceeded = writer.save(before, trimmed ?: state, account, bitmap, photoRemoved, me = isUserProfile)
            // The answer is given on the main thread, as AOSP's ContactSaveService posts its callback.
            withContext(Dispatchers.Main.immediate) { onSaveCompleted(saveSucceeded) }
        }
    }

    val pageScroll = rememberScrollState()
    // The page's full scroll when "More fields" was tapped, -1 when nothing is held in place.
    val heldAt = remember { intArrayOf(-1) }

    // People already saved whose name is like the one typed, for a new contact only.
    var mAggregationSuggestions by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var nameFocused by remember { mutableStateOf(false) }
    val changes by store.changes.collectAsState()
    val mSuggestionsUri = if (contactId == null && !me) draft?.let { store.buildAggregationSuggestionUri(it.name) } else null
    // AOSP's onAggregationSuggestionChange: nothing once the editor saves or finishes (no longer EDITING), else the rows
    // shown are replaced, by none when there is none. They grow under the name: while a field below them is typed, the
    // page scrolls by what they add, as for "More fields", so that field stays where it is.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#onAggregationSuggestionChange
    // not ported: onItemClick (in app/src/main/java/com/yaz/contacts/feature/edit/EditorScreen.kt#AggregationSuggestionAdapter)
    fun onAggregationSuggestionChange(suggestions: List<Contact>) {
        val activity = context as? android.app.Activity
        if (activity?.isFinishing == true || draft == null || saving) return
        if (!nameFocused && suggestions.size > mAggregationSuggestions.size) {
            heldAt[0] = pageScroll.maxValue
            scope.launch {
                kotlinx.coroutines.delay(1_000)
                heldAt[0] = -1
            }
        }
        mAggregationSuggestions = suggestions
    }
    // The model's engine waits a short pause after the last change of the name, and looks again when the contacts change.
    LaunchedEffect(mSuggestionsUri, changes) {
        if (mSuggestionsUri == null) {
            onAggregationSuggestionChange(emptyList())
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(ContactStore.SUGGESTION_LOOKUP_DELAY_MILLIS)
        onAggregationSuggestionChange(store.loadAggregationSuggestions(mSuggestionsUri))
    }
    // AOSP's doEditSuggestedContact: the contact being typed is left, nothing of it saved, and the chosen person's editor
    // takes what was typed, merged into theirs as for a number another app gives, and the photo chosen.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#doEditSuggestedContact
    fun doEditSuggestedContact(contactId: Long) {
        val values = draft?.let { trimEmpty(it, Details(), false) } ?: Details()
        onEditOtherRawContactRequested(contactId, values, updatedPhotos)
    }
    // AOSP's onEditAction: a person tapped is asked about before anything is left; asked again after a recreation.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#onEditAction
    val openDialog = rememberSaveable { mutableStateOf<Pair<Long, String>?>(null) }
    fun onEditAction(contactId: Long, name: String) {
        openDialog.value = contactId to name
    }
    // The title bare and pinned, no Close or tick in a bar: Cancel and Save are two buttons at the bottom, above the
    // keyboard, in the thumb's reach, Save filled (Frontr's point 55, Suite U10). Cancel asks before losing a change,
    // as Close did; the system back asks nothing more than before.
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    // The buttons' measured height (PageButtons' room): the last field ends above them, at any font size.
    val buttonsRoom = remember { mutableStateOf(PageButtonsRoom) }
    FloatingFrame(
        bottom = 24.dp,
        scroll = pageScroll,
        softEdge = true,
        overlay = {
            PageButtons(Modifier.align(Alignment.BottomCenter), room = buttonsRoom) {
                BoldButton(filled = true, onClick = ::save) { Text("Save") }
                BoldButton(onClick = ::close) { Text("Cancel") }
            }
        },
        top = {
            FloatingTop(
                title = when {
                    me && contactId == null -> "My card"
                    contactId == null -> "New contact"
                    else -> "Edit contact"
                }
            )
        }
    ) { padding ->
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            return@FloatingFrame
        }
        fun edit(change: (Details) -> Details) {
            draft = change(draft ?: return)
        }
        // The keyboard, and the buttons over it, leave the viewport: the focused field is scrolled above both.
        // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/MoreContactUtils.java#setupEdgeToEdge
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation-layout/src/androidMain/kotlin/androidx/compose/foundation/layout/WindowInsetsPadding.android.kt#imePadding
        val keyboardUp = WindowInsets.isImeVisible
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().imePadding().padding(bottom = if (keyboardUp) buttonsRoom.value else 0.dp)
                // "More fields" arrive above the reader's place: the page scrolls by what they add, within the same
                // measure, so what is under the finger stays; the reader's own scroll ends it.
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/Scroll.kt#dispatchRawDelta
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    if (pageScroll.isScrollInProgress) heldAt[0] = -1
                    if (heldAt[0] >= 0) androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                        pageScroll.dispatchRawDelta((pageScroll.maxValue - heldAt[0]).toFloat())
                        heldAt[0] = pageScroll.maxValue
                    }
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                // Fields fade while more lie below, gone from the top edge of Cancel and Save down (their room less the
                // 16 dp above them): the kit's softBottomEdge. With the keyboard up the viewport already ends above the
                // buttons, so the fade is at its own edge.
                // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
                .softBottomEdge({ if (keyboardUp) 0.dp else buttonsRoom.value - 16.dp + navBottom }, { if (pageScroll.canScrollForward) 1f else 0f })
                .verticalScroll(pageScroll).padding(horizontal = PageGutter)
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding() + 8.dp))
            // The photo: tap to choose one, the Photo Picker asks no permission.
            Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {
                haptics.tick()
                choosingPicture = true
            }) {
                val shown = photo
                if (shown != null) Image(shown.asImageBitmap(), "Photo", contentScale = ContentScale.Crop, modifier = Modifier.size(120.dp).clip(CircleShape))
                else ContactAvatar(d.name.display(), if (photoRemoved) null else d.photo ?: d.thumbnail, 120.dp)
                // Material's large badge (16 dp, BadgeTokens.LargeSize), set in from the corner to sit on the face's edge.
                Badge(
                    modifier = Modifier.padding(end = 10.dp, bottom = 10.dp).testTag("photo-badge"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) { Icon(AppIcons.AddPhoto, "Choose a picture", modifier = Modifier.size(12.dp)) }
            }
            // A read only raw contact's photo is shown, never taken away. With nothing to take away the button keeps
            // its room, hidden: a photo chosen or removed never moves the fields.
            val removable = updatedPhotos != null || (!photoRemoved && d.photo != null && !d.readOnly)
            QuietButton(
                onClick = {
                    removePhoto()
                    photoRemoved = original?.photo != null && !d.readOnly
                },
                enabled = removable,
                modifier = if (removable) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}
            ) { Text("Remove photo") }
            Spacer(Modifier.height(8.dp))
            // Where a new contact is saved; an existing one stays where it is.
            if (original == null && accounts.size > 1 && !me) {
                FloatingPane(shape = CircleShape, onClick = { choosingAccount = true }) {
                    // At least Material's 48 dp target.
                    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/InteractiveComponentSize.kt#minimumInteractiveComponentSize
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.minimumInteractiveComponentSize().padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Icon(AppIcons.Account, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Saved in " + (account?.let(::accountLabel) ?: "This phone"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // A new contact from a paper card: read by the camera, the fields filled in for checking.
            if (contactId == null && !me && prefill == null) QuietButton(onClick = onCard) {
                // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Button.kt#ButtonDefaults
                Icon(AppIcons.ContactPage, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("Scan a business card")
            }
            // An optional field shows with "More fields", or once it holds something; a new contact starts on the first name.
            // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/TextFieldsEditorView.java#L416-L421
            // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/RawContactEditorView.java#L521-L531
            Column(Modifier.onFocusChanged { nameFocused = it.hasFocus }) { Group("Name") {
                if (!willHide(d.name.prefix, !more)) Input(d.name.prefix, "Title (Dr, Mrs)") { v -> edit { it.copy(name = it.name.copy(prefix = v)) } }
                Input(d.name.given, "First name", capital = true, focus = contactId == null && !started, onFocused = { started = true }) { v -> edit { it.copy(name = it.name.copy(given = v)) } }
                if (!willHide(d.name.middle, !more)) Input(d.name.middle, "Middle name", capital = true) { v -> edit { it.copy(name = it.name.copy(middle = v)) } }
                Input(d.name.family, "Last name", capital = true) { v -> edit { it.copy(name = it.name.copy(family = v)) } }
                if (!willHide(d.name.suffix, !more)) Input(d.name.suffix, "Suffix (Jr, III)") { v -> edit { it.copy(name = it.name.copy(suffix = v)) } }
                if (!willHide(d.name.phoneticGiven, !more)) Input(d.name.phoneticGiven, "First name as it sounds") { v -> edit { it.copy(name = it.name.copy(phoneticGiven = v)) } }
                if (!willHide(d.name.phoneticMiddle, !more)) Input(d.name.phoneticMiddle, "Middle name as it sounds") { v -> edit { it.copy(name = it.name.copy(phoneticMiddle = v)) } }
                if (!willHide(d.name.phoneticFamily, !more)) Input(d.name.phoneticFamily, "Last name as it sounds") { v -> edit { it.copy(name = it.name.copy(phoneticFamily = v)) } }
                if (!willHide(d.nickname?.value.orEmpty(), !more)) Input(d.nickname?.value.orEmpty(), "Nickname", capital = true) { v -> edit { it.copy(nickname = (it.nickname ?: Labelled(kind = 1, value = "")).copy(value = v)) } }
                if (!willHide(d.look.pronouns, !more)) Input(d.look.pronouns, "Pronouns (she/her, he/him, they/them…)", max = 40) { v -> edit { it.copy(look = it.look.copy(pronouns = v)) } }
            } }
            // The people already saved, under the name: the page under them moves down, nothing is covered, on the theme's
            // scheme as Dialer's 2G notice opens in its column; nothing when there is none, the last rows kept as they leave.
            // https://raw.githubusercontent.com/213YaZ786/Dialer/main/app/src/main/java/com/yaz/dialer/feature/call/CallNetwork.kt#NetworkAlertBanner
            var shownSuggestions by remember { mutableStateOf(mAggregationSuggestions) }
            if (mAggregationSuggestions.isNotEmpty()) shownSuggestions = mAggregationSuggestions
            val motionScheme = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = mAggregationSuggestions.isNotEmpty(),
                modifier = Modifier.widthIn(max = LineWidth).fillMaxWidth(),
                enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Top),
                exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.defaultSpatialSpec())
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Already saved", style = MaterialTheme.typography.titleSmall, color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp, top = 16.dp))
                    AggregationSuggestionAdapter(
                        { id -> shownSuggestions.firstOrNull { it.id == id }?.let { onEditAction(id, Contacts.shown(it, settings.lastNameFirst)) } },
                        shownSuggestions, settings.lastNameFirst
                    )
                }
            }
            Group("Work") {
                Input(d.organization.company, "Company", capital = true) { v -> edit { it.copy(organization = it.organization.copy(company = v)) } }
                Input(d.organization.title, "Job title", capital = true) { v -> edit { it.copy(organization = it.organization.copy(title = v)) } }
                if (!willHide(d.organization.department, !more)) Input(d.organization.department, "Department", capital = true) { v -> edit { it.copy(organization = it.organization.copy(department = v)) } }
            }
            Rows("Phone", Field.PHONE, d.phones, KeyboardType.Phone, newKind = { if (it.isEmpty()) Phone.TYPE_MOBILE else Phone.TYPE_HOME }) { list -> edit { it.copy(phones = list) } }
            Rows("Email", Field.EMAIL, d.emails, KeyboardType.Email, newKind = { if (it.isEmpty()) Email.TYPE_HOME else Email.TYPE_WORK }) { list -> edit { it.copy(emails = list) } }
            Addresses(d.addresses) { list -> edit { it.copy(addresses = list) } }
            DatesGroup(d.events) { list -> edit { it.copy(events = list) } }
            if (more || d.websites.isNotEmpty()) Rows("Website", Field.WEBSITE, d.websites, KeyboardType.Uri, newKind = { Website.TYPE_HOMEPAGE }) { list -> edit { it.copy(websites = list) } }
            if (more || d.relations.isNotEmpty()) Rows("Relationship", Field.RELATION, d.relations, KeyboardType.Text, newKind = { Relation.TYPE_SPOUSE }, capital = true) { list -> edit { it.copy(relations = list) } }
            if (more || d.sips.isNotEmpty()) Rows("SIP", Field.SIP, d.sips, KeyboardType.Email, newKind = { android.provider.ContactsContract.CommonDataKinds.SipAddress.TYPE_HOME }) { list -> edit { it.copy(sips = list) } }
            // The labels of the contact's own account (the raw contact edited), not of where new ones go.
            // https://github.com/LineageOS/android_packages_apps_Contacts/blob/lineage-24.0/src/com/android/contacts/editor/RawContactEditorView.java#L554-L590
            // Beside read only raw contacts the one written is new, in the account new contacts go to.
            val own = original?.takeUnless { it.readOnly }?.let { it.mainAccount?.key ?: it.accounts.firstOrNull()?.key.orEmpty() }
                ?: if (me) "" else account?.key.orEmpty()
            Labels(d.groups, own) { set -> edit { it.copy(groups = set) } }
            Group("Notes") {
                Input(d.note?.value.orEmpty(), "Notes", single = false, sentences = true) { v -> edit { it.copy(note = (it.note ?: Labelled(kind = 0, value = "")).copy(value = v)) } }
            }
            // Once tapped it keeps its room, hidden: nothing under it closes up.
            QuietButton(
                onClick = {
                    haptics.tick()
                    heldAt[0] = pageScroll.maxValue
                    more = true
                    // The fields are in within a second: after it, a keyboard or a longer note scrolls as ever.
                    scope.launch {
                        kotlinx.coroutines.delay(1_000)
                        heldAt[0] = -1
                    }
                },
                enabled = !more,
                modifier = Modifier.padding(top = 8.dp).then(if (more) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier)
            ) { Text("More fields") }
            // The last field stays above Cancel and Save (with the keyboard up the viewport already ends above them).
            Spacer(Modifier.height(32.dp + if (keyboardUp) 0.dp else buttonsRoom.value))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }

    if (choosingPicture) PictureChoice(
        onPhotos = {
            choosingPicture = false
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onPicked = { ready ->
            choosingPicture = false
            updatePhoto(ready)
        },
        onDismiss = { choosingPicture = false }
    )
    cropping?.let { bitmap ->
        CropDialog(bitmap, onDismiss = { cropping = null }) { framed ->
            cropping = null
            updatePhoto(framed)
        }
    }
    if (choosingAccount) {
        // Glass capsules: Modules' ChoiceDialog (SMS's commit 8de995b is the model); a tap picks and closes.
        ChoiceDialog(
            title = "Save in",
            icon = AppIcons.Account,
            options = accounts.map { a -> a.key to (accountLabel(a) + if (a.type == null) ", not backed up" else "") },
            selected = account?.key,
            onPick = { key ->
                accounts.firstOrNull { it.key == key }?.let { picked ->
                    draft = draft?.let { migrateStateForNewContact(it, account, picked) }
                    account = picked
                }
            },
            onDismiss = { choosingAccount = false }
        )
    }
    if (leaving) {
        ZoneAlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text("Leave without saving?") },
            text = { Text("Your changes will be lost.") },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    leaving = false
                    removePhoto()
                    onClose()
                }) { Text("Leave", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { QuietButton(onClick = { leaving = false }) { Text("Keep editing") } }
        )
    }
    SuggestionEditConfirmationDialog(openDialog, ::doEditSuggestedContact)
}

/**
 * AOSP's SuggestionEditConfirmationDialogFragment, asked before the contact being typed is left for the chosen person's
 * editor, Cancel changing nothing, written as Material 3's alert dialog sample with the kit's dialog and buttons.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/SuggestionEditConfirmationDialogFragment.java#onCreateDialog
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/samples/src/main/java/androidx/compose/material3/samples/AlertDialogSamples.kt#L54-L71
 * not ported: onCreateDialog (platform: a composable, no DialogFragment)
 * not ported: onClick (platform: a Compose lambda, no listener class)
 */
@Composable
private fun SuggestionEditConfirmationDialog(openDialog: MutableState<Pair<Long, String>?>, doEditSuggestedContact: (Long) -> Unit) {
    val (contactId, name) = openDialog.value ?: return
    ZoneAlertDialog(
        onDismissRequest = { openDialog.value = null },
        title = { Text(text = "Edit $name?") },
        text = { Text(text = "Their name, work, nickname and pronouns stay. Another account's labels are left out") },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                openDialog.value = null
                doEditSuggestedContact(contactId)
            }) { Text("Edit") }
        },
        dismissButton = {
            QuietButton(onClick = { openDialog.value = null }) { Text("Cancel") }
        },
    )
}

/**
 * AOSP's trimEmpty on the one state this editor writes: it walks through the entries of each well-known kind, skips
 * the values that have not been touched (a stored row left as it was is a value), removes a touched one that is empty,
 * and trims the whole state (null) when no kind has values. The photo counts, as an entry of its kind. The overload for
 * a set is this one on each of its states: the editor writes one. Rows of other apps are of no well-known kind.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#trimEmpty
 */
private fun trimEmpty(state: Details, before: Details, isPhoto: Boolean): Details? {
    var hasValues = isPhoto
    fun <T> trimmed(entries: List<T>, stored: List<T>, isEmpty: (T) -> Boolean): List<T> = entries.filter { entry ->
        // Skip any values that haven't been touched.
        val touched = entry !in stored
        // Test and remove this row if empty.
        val markDeleted = touched && isEmpty(entry)
        if (!markDeleted) hasValues = true
        !markDeleted
    }
    val blank = { entry: Labelled -> entry.value.isBlank() }
    val kept = state.copy(
        name = trimmed(listOf(state.name), listOfNotNull(before.name.takeIf { it.rowId != 0L })) { it.isEmpty && !it.hasPhonetic }.firstOrNull() ?: Name(),
        organization = trimmed(listOf(state.organization), listOfNotNull(before.organization.takeIf { it.rowId != 0L })) { it.isEmpty }.firstOrNull() ?: Organization(),
        nickname = trimmed(listOfNotNull(state.nickname), listOfNotNull(before.nickname), blank).firstOrNull(),
        note = trimmed(listOfNotNull(state.note), listOfNotNull(before.note), blank).firstOrNull(),
        phones = trimmed(state.phones, before.phones, blank),
        emails = trimmed(state.emails, before.emails, blank),
        addresses = trimmed(state.addresses, before.addresses) { it.isEmpty },
        websites = trimmed(state.websites, before.websites, blank),
        events = trimmed(state.events, before.events, blank),
        relations = trimmed(state.relations, before.relations, blank),
        messengers = trimmed(state.messengers, before.messengers, blank),
        sips = trimmed(state.sips, before.sips, blank),
        look = trimmed(listOf(state.look), listOfNotNull(before.look.takeIf { before.lookRow != 0L })) { it.isDefault }.firstOrNull() ?: Look()
    )
    // A membership entry always holds its group.
    if (state.groups.isNotEmpty()) hasValues = true
    // Trim overall entity if no children exist.
    return kept.takeIf { hasValues }
}

/**
 * AOSP's migrateStateForNewContact, for "Saved in" changed while a new contact is typed: the same account keeps all of
 * oldState; another one takes every kind the editor has, its values as they are, but not the group memberships, each a
 * group of one account.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#L960-L1008
 */
private fun migrateStateForNewContact(oldState: Details, oldAccountType: Account?, newAccountType: Account): Details {
    // Just copying all data in oldState is enough.
    if (newAccountType == oldAccountType) return oldState
    // Migrate the data the new account supports; all the other data inside oldState are silently dropped.
    val newState = oldState.copy(groups = emptySet(), groupRows = emptyMap())
    return newState
}

/**
 * AOSP's copyReadOnlyName: a contact none of whose raw contacts takes changes is edited as a new writable one, to be
 * attached to the read only ones, holding only their name (its photo shown, never written). The star, the ringtone
 * and voicemail are the whole contact's.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#copyReadOnlyName
 */
private fun copyReadOnlyName(readOnly: Details): Details {
    val writable = Details(
        id = readOnly.id, lookup = readOnly.lookup, display = readOnly.display, accounts = readOnly.accounts,
        readOnly = true, readOnlyRaws = readOnly.readOnlyRaws, raws = readOnly.raws, starred = readOnly.starred,
        ringtone = readOnly.ringtone, toVoicemail = readOnly.toVoicemail
    )
    val readNameDelta = readOnly.name.copy(rowId = 0L)
    return writable.copy(name = readNameDelta, photo = readOnly.photo, thumbnail = readOnly.thumbnail)
}

private fun withoutLocked(d: Details): Details {
    // No raw contact takes changes: the form is the new one beside them.
    if (d.readOnly) return copyReadOnlyName(d)
    val locked = d.readOnlyRaws
    if (locked.isEmpty()) return d
    return d.copy(
        phones = d.phones.filter { it.rawId !in locked },
        emails = d.emails.filter { it.rawId !in locked },
        addresses = d.addresses.filter { it.rawId !in locked },
        websites = d.websites.filter { it.rawId !in locked },
        events = d.events.filter { it.rawId !in locked },
        relations = d.relations.filter { it.rawId !in locked },
        messengers = d.messengers.filter { it.rawId !in locked },
        sips = d.sips.filter { it.rawId !in locked }
    )
}

/**
 * AOSP's parseValues for a kind of many entries: check for duplicates, and add each of [values] that [entries] does not
 * hold by then.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#L677-L784
 */
private fun <T> parseValues(entries: List<T>, values: List<T>, areEqual: (T, T) -> Boolean): List<T> {
    var state = entries
    for (entry in values) {
        var addEntry = true
        for (delta in state) {
            if (areEqual(delta, entry)) {
                addEntry = false
                break
            }
        }
        if (addEntry) state = state + entry
    }
    return state
}

/**
 * AOSP's areEqual on a row of a label and a value: every field the same, the type too, a date being a birthday or an
 * anniversary, a relation a spouse or a parent.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#L499-L511
 */
private fun areEqual(values1: Labelled, values2: Labelled): Boolean =
    values1.value == values2.value && values1.kind == values2.kind && values1.custom.orEmpty() == values2.custom.orEmpty()

/**
 * What another app gave, added to a contact: its name only when the contact
 * has none, its numbers, addresses and other entries only when not there
 * already, its note after the contact's own, as AOSP's parseValues.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/RawContactModifier.java#L677-L784
 */
fun merge(base: Details, add: Details?): Details {
    add ?: return base
    fun digits(s: String) = s.filter(Char::isDigit).takeLast(9)
    return base.copy(
        name = if (base.name.isEmpty) add.name else base.name,
        organization = if (base.organization.isEmpty) add.organization else base.organization,
        nickname = base.nickname ?: add.nickname,
        // Note is most likely to contain large amounts of text that we don't want to drop on the ground.
        note = base.note?.let { delta -> delta.copy(value = listOfNotNull(delta.value, add.note?.value).filter { it.isNotBlank() }.joinToString("\n")) } ?: add.note,
        groups = base.groups + add.groups,
        look =if (base.look.pronouns.isEmpty()) base.look.copy(pronouns = add.look.pronouns) else base.look,
        // Check for duplicates.
        phones = parseValues(base.phones, add.phones) { delta, entry -> digits(delta.value) == digits(entry.value) },
        emails = parseValues(base.emails, add.emails) { delta, entry -> delta.value.equals(entry.value, true) },
        addresses = parseValues(base.addresses, add.addresses) { delta, entry ->
            delta.copy(rowId = 0, rawId = 0, kind = 0, custom = null) == entry.copy(rowId = 0, rawId = 0, kind = 0, custom = null)
        },
        websites = parseValues(base.websites, add.websites) { delta, entry -> delta.value == entry.value },
        events = parseValues(base.events, add.events, ::areEqual),
        relations = parseValues(base.relations, add.relations, ::areEqual),
        messengers = parseValues(base.messengers, add.messengers, ::areEqual),
        sips = parseValues(base.sips, add.sips) { delta, entry -> delta.value == entry.value }
    )
}

/**
 * A value of the form kept in the saved state as JSON, for rememberSaveable's stateSaver.
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/runtime/runtime-saveable/src/commonMain/kotlin/androidx/compose/runtime/saveable/RememberSaveable.kt#rememberSaveable
 * not ported: rememberSaveable (platform: Compose runtime ships it)
 */
private fun <T : Any> kept(serializer: KSerializer<T>) = Saver<T?, String>(
    save = { value -> value?.let { Json.encodeToString(serializer, it) } },
    restore = { Json.decodeFromString(serializer, it) }
)

/**
 * A file of the app's cache for the chosen picture, too big for the saved state, as AOSP's editor keeps its own.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/util/ContactPhotoUtils.java#pathForTempPhoto
 */
private fun pathForTempPhoto(context: Context, fileName: String): String {
    val dir = context.cacheDir
    dir.mkdirs()
    val f = File(dir, fileName)
    return f.absolutePath
}

/**
 * AOSP's willHide: an optional field hides only while it holds nothing (couldHide); one that held something stays,
 * so it does not leave from under the fingers that empty it.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/TextFieldsEditorView.java#L416-L421
 */
@Composable
private fun willHide(value: String, hideOptional: Boolean): Boolean {
    var held by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(value.isNotBlank()) { if (value.isNotBlank()) held = true }
    val couldHide = value.isBlank() && !held
    return hideOptional && couldHide
}

/**
 * A value is never cut: typing is held to [max], or to the length already there, by Android's LengthFilter.
 * https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/text/InputFilter.java#L175-L193
 */
private fun filter(source: String, dest: String, max: Int): String {
    val start = source.commonPrefixWith(dest).length
    val tail = source.substring(start).commonSuffixWith(dest.substring(start)).length
    val inserted = source.substring(start, source.length - tail)
    val dend = dest.length - tail
    val keep = InputFilter.LengthFilter(maxOf(max, dest.length)).filter(inserted, 0, inserted.length, SpannedString(dest), start, dend)
    return if (keep == null) source else dest.substring(0, start) + keep + dest.substring(dend)
}

/**
 * AOSP's AggregationSuggestionAdapter: each suggestion at its position bound to a row (AggregationSuggestionView's face
 * and name, as the app's lists draw a person), whose listener is asked to edit that person on a tap.
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/ContactEditorFragment.java#AggregationSuggestionAdapter
 * not ported: getView, getItemId, getItem, getCount (platform: Compose draws each row, no adapter)
 */
@Composable
private fun AggregationSuggestionAdapter(mListener: (Long) -> Unit, mSuggestions: List<Contact>, lastNameFirst: Boolean) {
    for (position in mSuggestions.indices) {
        val suggestion = mSuggestions[position]
        key(suggestion.id) {
            PersonLine(
                name = Contacts.shown(suggestion, lastNameFirst),
                photo = suggestion.photo,
                subtitle = null,
                starred = suggestion.starred,
                look = suggestion.look,
                onOpen = { mListener(suggestion.id) }
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = LocalGlass.current?.headingTint ?: MaterialTheme.colorScheme.primary,
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 12.dp, top = 16.dp, bottom = 6.dp)
    )
    // The size animates inside the zone: around it, animateContentSize would clip the soft shadow square.
    // A group on the page: Material 3's extra large corner, 28 dp (ShapeDefaults,
    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
    ZoneSurface(shape = ShapeDefaults.ExtraLarge, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        // On the theme's spatial spring, as every animation here.
        // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MaterialTheme.kt#motionScheme
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Input(
    value: String,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    single: Boolean = true,
    capital: Boolean = false,
    focus: Boolean = false,
    sentences: Boolean = false,
    max: Int = if (single) 300 else 5000,
    onFocused: () -> Unit = {},
    onChange: (String) -> Unit
) {
    // A row just added, and a new contact's first name, take the keyboard at once.
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/search/impl/src/main/kotlin/com/google/samples/apps/nowinandroid/feature/search/impl/SearchScreen.kt#SearchTextField
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/RawContactEditorView.java#L521-L531
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    if (focus) LaunchedEffect(Unit) {
        runCatching {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
        onFocused()
    }
    // As AOSP's fields: capitals on the words of names and the sentences of notes, Next on a line of its own.
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/model/account/BaseAccountType.java#L63-L85
    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/editor/TextFieldsEditorView.java#L314-L337
    // Free text takes its direction from its own first strong letter; a number, an email or a link keeps the page's.
    // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/ui/ui-text/src/commonMain/kotlin/androidx/compose/ui/text/style/TextDirection.kt#Content
    val style = LocalTextStyle.current
    OutlinedTextField(
        value = value,
        textStyle = if (keyboard == KeyboardType.Text) style.copy(textDirection = TextDirection.Content) else style,
        onValueChange = { onChange(filter(it, value, max)) },
        label = { Text(label) },
        singleLine = single,
        minLines = if (single) 1 else 3,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = when {
                sentences -> KeyboardCapitalization.Sentences
                capital -> KeyboardCapitalization.Words
                else -> KeyboardCapitalization.None
            },
            imeAction = if (single) ImeAction.Next else ImeAction.Default
        ),
        shape = ShapeDefaults.Large,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = modifier.focusRequester(focusRequester)
    )
}

/** A kind with a label and a value, many of it: a label pill, the field, a way to take it out. */
@Composable
private fun Rows(
    title: String,
    field: Field,
    items: List<Labelled>,
    keyboard: KeyboardType,
    newKind: (List<Labelled>) -> Int,
    capital: Boolean = false,
    onChange: (List<Labelled>) -> Unit
) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var labelling by remember { mutableStateOf<Int?>(null) }
    var added by remember { mutableStateOf(-1) }
    Group(title) {
        items.forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Input(item.value, field.label(context.resources, item.kind, item.custom), Modifier.weight(1f), keyboard, capital = capital, focus = i == added) { v ->
                    onChange(items.toMutableList().also { it[i] = item.copy(value = v) })
                }
                IconButton(onClick = { labelling = i }) { Icon(AppIcons.Label, "Label") }
                IconButton(onClick = {
                    haptics.tick()
                    onChange(items.toMutableList().also { it.removeAt(i) })
                }) { Icon(AppIcons.Close, "Remove") }
            }
        }
        AddRow("Add ${title.lowercase()}") {
            haptics.tick()
            added = items.size
            onChange(items + Labelled(kind = newKind(items), value = ""))
        }
    }
    labelling?.let { i ->
        val item = items.getOrNull(i) ?: return@let
        KindDialog(field, item.kind, item.custom, onDismiss = { labelling = null }) { kind, custom ->
            labelling = null
            onChange(items.toMutableList().also { it[i] = item.copy(kind = kind, custom = custom) })
        }
    }
}

@Composable
private fun AddRow(label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Icon(AppIcons.Add, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

/** Android's kinds in the phone's language, or the user's own word. */
@Composable
private fun KindDialog(field: Field, kind: Int, custom: String?, onDismiss: () -> Unit, onPick: (Int, String?) -> Unit) {
    val context = LocalContext.current
    var own by remember { mutableStateOf(if (kind == field.custom) custom.orEmpty() else "") }
    ZoneAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Label") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                field.kinds.forEach { k ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(ShapeDefaults.Large).clickable { onPick(k, null) }.padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        GlassRadio(selected = k == kind, onClick = null)
                        Text(field.label(context.resources, k, null), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Input(own, "Your own label", max = 40) { own = it }
            }
        },
        confirmButton = { BoldButton(filled = own.isNotBlank(), onClick = { if (own.isNotBlank()) onPick(field.custom, own.trim()) else onDismiss() }) { Text(if (own.isNotBlank()) "Use" else "Cancel") } }
    )
}

@Composable
private fun Addresses(items: List<Address>, onChange: (List<Address>) -> Unit) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var labelling by remember { mutableStateOf<Int?>(null) }
    var added by remember { mutableStateOf(-1) }
    Group("Address") {
        items.forEachIndexed { i, a ->
            fun set(change: (Address) -> Address) = onChange(items.toMutableList().also { it[i] = change(a) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Field.POSTAL.label(context.resources, a.kind, a.custom), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).padding(start = 4.dp))
                IconButton(onClick = { labelling = i }) { Icon(AppIcons.Label, "Label") }
                IconButton(onClick = {
                    haptics.tick()
                    onChange(items.toMutableList().also { it.removeAt(i) })
                }) { Icon(AppIcons.Close, "Remove") }
            }
            Input(a.street, "Street", single = false, capital = true, focus = i == added) { v -> set { it.copy(street = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input(a.postcode, "Postcode", Modifier.weight(0.4f)) { v -> set { it.copy(postcode = v) } }
                Input(a.city, "City", Modifier.weight(0.6f), capital = true) { v -> set { it.copy(city = v) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input(a.region, "Region", Modifier.weight(1f), capital = true) { v -> set { it.copy(region = v) } }
                Input(a.country, "Country", Modifier.weight(1f), capital = true) { v -> set { it.copy(country = v) } }
            }
        }
        AddRow("Add address") {
            haptics.tick()
            added = items.size
            onChange(items + Address(kind = if (items.isEmpty()) StructuredPostal.TYPE_HOME else StructuredPostal.TYPE_WORK))
        }
    }
    labelling?.let { i ->
        val a = items.getOrNull(i) ?: return@let
        KindDialog(Field.POSTAL, a.kind, a.custom, onDismiss = { labelling = null }) { kind, custom ->
            labelling = null
            onChange(items.toMutableList().also { it[i] = a.copy(kind = kind, custom = custom) })
        }
    }
}

/** Birthdays and other dates, picked on a calendar; the year may be left out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesGroup(items: List<Labelled>, onChange: (List<Labelled>) -> Unit) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var picking by remember { mutableStateOf<Int?>(null) }
    var labelling by remember { mutableStateOf<Int?>(null) }
    Group("Dates") {
        items.forEachIndexed { i, e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(ShapeDefaults.Large).clickable { picking = i }.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Text(Field.EVENT.label(context.resources, e.kind, e.custom), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Dates.parse(e.value)?.let { Dates.spoken(it) } ?: "Choose a date", style = MaterialTheme.typography.bodyLarge)
                }
                IconButton(onClick = { labelling = i }) { Icon(AppIcons.Label, "Label") }
                IconButton(onClick = {
                    haptics.tick()
                    onChange(items.toMutableList().also { it.removeAt(i) })
                }) { Icon(AppIcons.Close, "Remove") }
            }
        }
        AddRow(if (items.none { it.kind == Event.TYPE_BIRTHDAY }) "Add birthday" else "Add date") {
            haptics.tick()
            val kind = if (items.none { it.kind == Event.TYPE_BIRTHDAY }) Event.TYPE_BIRTHDAY else Event.TYPE_ANNIVERSARY
            onChange(items + Labelled(kind = kind, value = ""))
            picking = items.size
        }
    }
    picking?.let { i ->
        val e = items.getOrNull(i) ?: return@let
        val current = Dates.parse(e.value)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = current?.let { LocalDate.of(it.year ?: 2000, it.month, it.day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        )
        var noYear by remember { mutableStateOf(current != null && current.year == null) }
        ZoneAlertDialog(
            onDismissRequest = { picking = null },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DatePicker(state = state, showModeToggle = true, title = null, headline = null)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { noYear = !noYear }) {
                        GlassCheck(checked = noYear, onCheckedChange = { noYear = it })
                        Text("Without the year")
                    }
                }
            },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    val millis = state.selectedDateMillis
                    picking = null
                    if (millis != null) {
                        val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val date = EventDate(if (noYear) null else day.year, day.monthValue, day.dayOfMonth)
                        onChange(items.toMutableList().also { it[i] = e.copy(value = date.stored()) })
                    }
                }) { Text("Done") }
            },
            dismissButton = { QuietButton(onClick = { picking = null }) { Text("Cancel") } }
        )
    }
    labelling?.let { i ->
        val e = items.getOrNull(i) ?: return@let
        KindDialog(Field.EVENT, e.kind, e.custom, onDismiss = { labelling = null }) { kind, custom ->
            labelling = null
            onChange(items.toMutableList().also { it[i] = e.copy(kind = kind, custom = custom) })
        }
    }
}

/** The labels of the account the contact is in, ticked on and off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Labels(chosen: Set<Long>, account: String, onChange: (Set<Long>) -> Unit) {
    val store: ContactStore = koinInject()
    val groups by store.groups.collectAsState()
    val haptics = rememberHaptics()
    val mine = groups.filter { it.account == account }
    if (mine.isEmpty()) return
    Group("Labels") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            mine.forEach { g ->
                val on = g.id in chosen
                ZoneSurface(shape = CircleShape, accent = on, onClick = {
                    haptics.toggle(!on)
                    onChange(if (on) chosen - g.id else chosen + g.id)
                }) {
                    Text(g.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
    }
}

