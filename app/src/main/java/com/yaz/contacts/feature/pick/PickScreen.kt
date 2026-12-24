package com.yaz.contacts.feature.pick

import android.content.ContentUris
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.yaz.contacts.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.contacts.Field
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.PickKind
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.PageButtons
import com.yaz.contacts.feature.common.PageButtonsRoom
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.feature.main.SetupStep
import com.yaz.contacts.feature.main.SetupZone
import com.yaz.contacts.feature.main.rememberSetup
import com.yaz.contacts.ui.component.softBottomEdge
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.ui.component.LoadingMark
import com.yaz.contacts.ui.component.SearchPill
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.ZoneSurface
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/** One row another app may receive: a number, an address, a postal address, with its label. */
data class PickRow(val uri: Uri, val value: String, val label: String)

/**
 * Choosing someone for another app: only those who have what it asked
 * for, and only the one row picked goes back to it.
 */
@Composable
fun PickScreen(
    kind: PickKind, title: String, onClose: () -> Unit, onPicked: (Uri) -> Unit,
    // Everyone, as the store reads them; a screenshot test gives fixed people here, the store being empty on the JVM.
    everyone: List<Contact>? = null,
    // Only the people who can be changed, for a picture that is to be written into the one picked.
    editable: Boolean = false
) {
    val store: ContactStore = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val stored by store.contacts.collectAsState()
    val all = everyone ?: stored
    // Read again on coming back, as the list does: the permission may have been given meanwhile.
    var canRead by remember { mutableStateOf(store.canRead()) }
    LifecycleResumeEffect(Unit) {
        canRead = store.canRead()
        store.refresh()
        onPauseOrDispose { }
    }
    val setup = rememberSetup()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var query by rememberSaveable { mutableStateOf("") }
    var choosing by remember { mutableStateOf<Contact?>(null) }

    // Who has an address, read when one is asked for; the numbers and emails are already in the list's own rows.
    val postal by produceState<Set<Long>?>(null, kind, all) { if (kind == PickKind.POSTAL) value = configureLoader(context) }
    // A contact takes changes when one of its raw contacts is the phone's own or of an account that syncs them back.
    val writable = remember(editable) { if (editable) store.writableTypes() else emptySet() }
    val withKind = remember(all, kind, postal) {
        all?.let { every -> if (editable) every.filter { c -> c.accounts.any { it.isEmpty() || it.substringBefore('/') in writable } } else every }?.let { list ->
            when (kind) {
                PickKind.CONTACT -> list
                PickKind.PHONE -> list.filter { it.phones.isNotEmpty() }
                PickKind.EMAIL -> list.filter { it.emails.isNotEmpty() }
                PickKind.POSTAL -> postal?.let { addressed -> list.filter { it.id in addressed } }
            }?.let { Contacts.sorted(it, settings.sortOrder) }
        }
    }
    val shown = remember(withKind, query) { withKind?.let { Contacts.search(it, query) } }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val bottomInset = edgeToEdgeBottom()
    // The title bare and pinned, no Close in a bar: Cancel is a button at the bottom, in the thumb's reach, and the
    // system back goes back to the app that asked too (Frontr's point 55, Suite U10).
    // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
    // The buttons' measured height (PageButtons' room): the list ends above Cancel, at any font size.
    val buttonsRoom = remember { mutableStateOf(PageButtonsRoom) }
    FloatingFrame(
        bottom = buttonsRoom.value + 24.dp + bottomInset,
        scroll = listState,
        softEdge = true,
        overlay = {
            PageButtons(Modifier.align(Alignment.BottomCenter), room = buttonsRoom) {
                BoldButton(onClick = onClose) { Text("Cancel") }
            }
        },
        top = {
            FloatingTop(title = title)
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.TopCenter) { SetupZone() }
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 6.dp)) {
                SearchPill(query, { query = it }, hint = "Search", modifier = Modifier.widthIn(max = 560.dp).weight(1f, fill = false).fillMaxWidth(), floating = true)
            }
        }
    ) { padding ->
        val list = shown
        when {
            // Refused: said once the setup card no longer asks, with its way back.
            !canRead -> if (setup.cardStep != SetupStep.CONTACTS) EmptyZone(
                title = "Contacts not allowed", message = "", icon = AppIcons.Contacts, modifier = Modifier.fillMaxSize().padding(padding),
                actionLabel = "Allow", onAction = { setup.run(SetupStep.CONTACTS) }
            )
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingMark(size = 72.dp) }
            list.isEmpty() -> EmptyZone(title = "No one to pick", message = "", icon = AppIcons.Search, modifier = Modifier.fillMaxSize().padding(padding))
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                // Rows fade while more lie below, gone from Cancel's top edge down (the room less the 16 dp above it):
                // the kit's softBottomEdge.
                // https://raw.githubusercontent.com/android/snippets/main/compose/snippets/src/main/java/com/example/compose/snippets/graphics/GraphicsModifiersSnippets.kt#FadedEdgeBox
                modifier = Modifier.fillMaxSize().softBottomEdge({ buttonsRoom.value - 16.dp + bottomInset }, { if (listState.canScrollForward) 1f else 0f })
            ) {
                items(list, key = { it.id }) { c ->
                    PersonLine(
                        name = Contacts.shown(c, settings.lastNameFirst),
                        photo = c.photo,
                        subtitle = when (kind) {
                            PickKind.PHONE -> c.phones.firstOrNull()?.let { Numbers.format(context, it) } + if (c.phones.size > 1) " +${c.phones.size - 1}" else ""
                            PickKind.EMAIL -> c.emails.firstOrNull() + if (c.emails.size > 1) " +${c.emails.size - 1}" else ""
                            else -> c.company ?: c.phones.firstOrNull()?.let { Numbers.format(context, it) }
                        },
                        starred = c.starred,
                        look = c.look,
                        onOpen = {
                            haptics.tick()
                            if (kind == PickKind.CONTACT) onPicked(ContactsContract.Contacts.getLookupUri(c.id, c.lookup)) else choosing = c
                        }
                    )
                }
            }
        }
    }

    choosing?.let { c ->
        val rows by produceState<List<PickRow>?>(null, c.id, kind) { value = rowsOf(context, c.id, kind) }
        val r = rows
        // One row: no question to ask.
        LaunchedEffect(r) {
            if (r != null && r.size == 1) {
                choosing = null
                onPicked(r[0].uri)
            }
            if (r != null && r.isEmpty()) choosing = null
        }
        if (r != null && r.size > 1) {
            ZoneAlertDialog(
                onDismissRequest = { choosing = null },
                title = { Text(c.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        r.forEach { row ->
                            // A choice inside a dialog: Material 3's large corner, 16 dp (ShapeDefaults,
                            // https://developer.android.com/reference/kotlin/androidx/compose/material3/ShapeDefaults).
                            ZoneSurface(shape = ShapeDefaults.Large, onClick = {
                                choosing = null
                                onPicked(row.uri)
                            }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                                    Text(row.value, style = MaterialTheme.typography.titleMedium)
                                    Text(row.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                },
                confirmButton = { QuietButton(onClick = { choosing = null }) { Text("Cancel") } }
            )
        }
    }
}

/**
 * Who has a postal address: the model's postal picker loads the rows of StructuredPostal alone, so only people with an
 * address are offered (its number and email pickers load their own rows the same way).
 * https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/list/PostalAddressListAdapter.java#configureLoader
 */
private suspend fun configureLoader(context: android.content.Context): Set<Long> = withContext(Dispatchers.IO) {
    val builder = StructuredPostal.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.REMOVE_DUPLICATE_ENTRIES, "true")
    val projection = arrayOf(StructuredPostal.CONTACT_ID)
    runCatching {
        context.contentResolver.query(builder.build(), projection, null, null, null)?.use { loader ->
            buildSet { while (loader.moveToNext()) add(loader.getLong(0)) }
        }
    }.getOrNull().orEmpty()
}

/** The rows of [kind] a contact has, each as the URI of its own row. */
private suspend fun rowsOf(context: android.content.Context, contactId: Long, kind: PickKind): List<PickRow> = withContext(Dispatchers.IO) {
    val (uri, value, field) = when (kind) {
        PickKind.PHONE -> Triple(Phone.CONTENT_URI, Phone.NUMBER, Field.PHONE)
        PickKind.EMAIL -> Triple(Email.CONTENT_URI, Email.ADDRESS, Field.EMAIL)
        PickKind.POSTAL -> Triple(StructuredPostal.CONTENT_URI, StructuredPostal.FORMATTED_ADDRESS, Field.POSTAL)
        PickKind.CONTACT -> return@withContext emptyList()
    }
    runCatching {
        context.contentResolver.query(uri, arrayOf(ContactsContract.Data._ID, value, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3), "${ContactsContract.Data.CONTACT_ID} = ?", arrayOf(contactId.toString()), null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val v = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    add(PickRow(ContentUris.withAppendedId(uri, c.getLong(0)), if (kind == PickKind.PHONE) Numbers.format(context, v) else v, field.label(context.resources, c.getInt(2), c.getString(3))))
                }
            }
        }
    }.getOrNull().orEmpty().distinctBy { it.value }
}
