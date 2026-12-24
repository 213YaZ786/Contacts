package com.yaz.contacts.feature.contact

import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.core.security.SafeImages
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.contacts.PrivateBook
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.ActionTile
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.feature.common.rememberUndo
import com.yaz.contacts.ui.component.ContactAvatar
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.PersonActions
import com.yaz.contacts.ui.component.PersonActionSpec
import com.yaz.contacts.ui.component.PersonHeader
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * A person kept private: only in this app, sealed, out of Android's
 * contacts. Reached, read and shared like anyone; made visible again to
 * the other apps (and to be edited) in one tap.
 */
@Composable
fun PrivateScreen(
    id: String, onBack: () -> Unit, onPublic: (Long) -> Unit,
    // The private people as the sealed book reads them; a screenshot test gives a fixed one, the book being empty on the JVM.
    shown: List<PrivateBook.Person>? = null
) {
    val book: PrivateBook = koinInject()
    val stored by book.people.collectAsState()
    val people = shown ?: stored
    val person = people.firstOrNull { it.id == id }
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val undo = rememberUndo()
    val writer: ContactWriter = koinInject()
    val store: ContactStore = koinInject()
    val settings: SettingsStore = koinInject()
    var deleting by remember { mutableStateOf(false) }
    // No screenshot, recording or casting of a private person while the page is shown (requests.md point 8).
    com.yaz.contacts.core.system.SecureScreen()

    val pageScroll = rememberScrollState()
    // The title bare and pinned, no back arrow: the system back leaves (Frontr's point 55).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    FloatingFrame(bottom = 24.dp, scroll = pageScroll, softEdge = true, top = { FloatingTop(title = "Private") }) { padding ->
        if (person == null) {
            EmptyZone(title = "This contact is gone", message = "", icon = AppIcons.Lock, modifier = Modifier.fillMaxSize().padding(padding))
            return@FloatingFrame
        }
        val d = person.details
        val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, person.photo) {
            value = person.photo?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }?.let { SafeImages.decode(context, it, 720) }?.asImageBitmap()
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = PageGutter)
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding() + 8.dp))
            val numbers = d.phones.map { it.value }
            // The shared person header (ui/component/PersonHeader), as in Dialer's NumberScreen; the lock stays on the face.
            PersonHeader(
                name = d.display.ifBlank { d.name.display() },
                number = numbers.firstOrNull()?.let { Numbers.format(context, it) },
                modifier = Modifier.widthIn(max = 640.dp),
                face = { size ->
                    Box(contentAlignment = Alignment.BottomEnd) {
                        photo.let { p -> if (p != null) Image(p, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
                        else ContactAvatar(d.display, null, size, look = d.look.forAvatar()) }
                        // 28 dp on a 132 dp face before: the same share of the face now.
                        Icon(AppIcons.Lock, "Private", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size * 28 / 132))
                    }
                },
                extra = { Text("Only in Contacts", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start) }
            )
            Spacer(Modifier.height(16.dp))
            // Which numbers have SMS's chat, and, while the number of an encrypted call is asked, video or not.
            val reachable by reachableNumbersAsStateWithLifecycle(numbers)
            var askingVideo by remember { mutableStateOf<Boolean?>(null) }
            askingVideo?.let { PhoneDisambiguationDialog(d, reachable, INTERACTION_CALL, it) { askingVideo = null } }
            // The page's own tiles, appended to the shared flow (PersonActions' `extra`, as on the contact page).
            val own = buildList {
                if (d.emails.isNotEmpty() && Reach.canEmail(context)) add(PersonActionSpec(AppIcons.Email, "Email") { Reach.email(context, listOf(d.emails.first().value)) })
                add(PersonActionSpec(AppIcons.Contacts, "Make visible") {
                    scope.launch {
                        val id = book.show(context, person, writer, store, settings.current.defaultAccount)
                        if (id != null) {
                            haptics.done()
                            undo.show("${d.display} is visible again", null)
                            onPublic(id)
                        } else haptics.reject()
                    }
                })
                addAll(encryptedCallTiles(context, reachable) { askingVideo = it })
            }
            // A private person is not in Android's contacts: id -2 and no Contact or Add contact tile.
            PersonActions(
                number = numbers.firstOrNull(),
                contactId = -2L,
                contact = false,
                onCall = { Reach.call(context, numbers.first()) },
                onMessage = if (Reach.canMessage(context)) ({ Reach.message(context, numbers.take(1)) }) else null,
                modifier = Modifier.widthIn(max = 640.dp),
                extra = own
            )
            // No number: PersonActions shows nothing, the own tiles stand alone.
            if (numbers.isEmpty()) EvenRows(minSlot = 64.dp, modifier = Modifier.widthIn(max = 640.dp)) {
                own.forEach { ActionTile(it.icon, it.label) { it.onClick() } }
            }
            Spacer(Modifier.height(8.dp))
            // No yearly reminder: it would name a private person to the calendar app.
            Fields(d, reminders = false)
            Spacer(Modifier.height(8.dp))
            InfoZone("More") {
                PhoneNumberInteraction(d)
                InfoRow(AppIcons.Delete, "Delete for good", null, onClick = { deleting = true }, tint = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    if (deleting && person != null) ZoneAlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete ${person.details.display}?") },
        text = { Text("Gone for good") },
        confirmButton = {
            BoldButton(filled = true, onClick = {
                deleting = false
                haptics.reject()
                book.remove(person.id)
                onBack()
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { QuietButton(onClick = { deleting = false }) { Text("Cancel") } }
    )
}

