package com.yaz.contacts.feature.tidy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.yaz.contacts.ui.component.BoldButton
import com.yaz.contacts.ui.component.QuietButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yaz.contacts.core.contacts.Contact
import com.yaz.contacts.core.contacts.Contacts
import com.yaz.contacts.core.contacts.Group
import com.yaz.contacts.core.dial.Numbers
import com.yaz.contacts.core.handoff.Reach
import com.yaz.contacts.data.contacts.ContactStore
import com.yaz.contacts.data.contacts.ContactWriter
import com.yaz.contacts.data.settings.SettingsStore
import com.yaz.contacts.feature.common.PersonLine
import com.yaz.contacts.ui.component.EmptyZone
import com.yaz.contacts.ui.component.FloatingFrame
import com.yaz.contacts.ui.component.FloatingTop
import com.yaz.contacts.feature.common.ActionTile
import com.yaz.contacts.feature.common.EvenRows
import com.yaz.contacts.ui.component.SearchPill
import com.yaz.contacts.ui.component.ZoneAlertDialog
import com.yaz.contacts.ui.component.rememberHaptics
import com.yaz.contacts.ui.component.PageGutter
import com.yaz.contacts.ui.icon.AppIcons
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * One label: the people in it, a way to write to all of them at once in
 * the messaging app or by mail, to add or take out people, rename or
 * delete it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelScreen(
    id: Long, onBack: () -> Unit, onOpen: (Long) -> Unit,
    // Everyone and the labels, as the store reads them; a screenshot test gives fixed ones, the store being empty on the JVM.
    everyone: List<Contact>? = null, labels: List<Group>? = null
) {
    val store: ContactStore = koinInject()
    val writer: ContactWriter = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val settings by settingsStore.settings.collectAsState()
    val storedAll by store.contacts.collectAsState()
    val storedGroups by store.groups.collectAsState()
    val all = everyone ?: storedAll
    val groups = labels ?: storedGroups
    LaunchedEffect(Unit) { store.refresh() }
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val label = groups.firstOrNull { it.id == id }
    val members = remember(all, id, settings.sortOrder) { Contacts.sorted(all.orEmpty().filter { id in it.groups }, settings.sortOrder) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    FloatingFrame(
        bottom = 24.dp,
        scroll = listState,
        softEdge = true,
        top = {
            // The label's name bare and pinned, no back arrow (the system back leaves); Rename joins the page's action
            // tiles (Frontr's point 55).
            // https://github.com/213YaZ786/Frontr/blob/main/app/src/main/java/com/frontr/app/feature/search/SearchScreen.kt#SearchScreen
            FloatingTop(title = label?.title ?: "Label")
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "actions") {
                EvenRows(minSlot = 72.dp, modifier = Modifier.widthIn(max = 640.dp).padding(bottom = 8.dp)) {
                    val numbers = members.mapNotNull { it.phones.firstOrNull() }
                    val emails = members.mapNotNull { it.emails.firstOrNull() }
                    // Everyone at once: a group conversation in the messaging app.
                    if (numbers.isNotEmpty() && Reach.canMessage(context)) ActionTile(AppIcons.Message, "Message all") { Reach.message(context, numbers) }
                    if (emails.isNotEmpty() && Reach.canEmail(context)) ActionTile(AppIcons.Email, "Email all") { Reach.email(context, emails) }
                    ActionTile(AppIcons.PersonAdd, "Add people") { adding = true }
                    // As GroupMembersFragment's onPrepareOptionsMenu shows them: none on a read only label, the
                    // account's own.
                    // https://raw.githubusercontent.com/LineageOS/android_packages_apps_Contacts/lineage-24.0/src/com/android/contacts/group/GroupMembersFragment.java#onPrepareOptionsMenu
                    val isGroupReadOnly = label != null && label.readOnly
                    if (!isGroupReadOnly) ActionTile(AppIcons.Edit, "Rename") { renaming = true }
                    if (!isGroupReadOnly) ActionTile(AppIcons.Delete, "Delete label", MaterialTheme.colorScheme.error) { deleting = true }
                }
            }
            // One thing said; its action is the Add people tile just above.
            if (members.isEmpty()) item { EmptyZone(title = "No one here yet", message = "", icon = AppIcons.Label) }
            items(members, key = { it.id }) { c ->
                PersonLine(
                    name = Contacts.shown(c, settings.lastNameFirst),
                    photo = c.photo,
                    subtitle = c.phones.firstOrNull()?.let { Numbers.format(context, it) } ?: c.emails.firstOrNull(),
                    starred = c.starred,
                    onOpen = { onOpen(c.id) },
                    trailing = {
                        IconButton(onClick = {
                            haptics.tick()
                            scope.launch { writer.setInGroup(id, listOf(c.id), false) }
                        }) { Icon(AppIcons.PersonRemove, "Take out of the label") }
                    }
                )
            }
        }
    }

    if (adding) {
        var query by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
        val others = remember(all, query) { Contacts.search(Contacts.sorted(all.orEmpty().filter { id !in it.groups }, settings.sortOrder), query) }
        ZoneAlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add to ${label?.title ?: "the label"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchPill(query, { query = it }, hint = "Search")
                    LazyColumn(Modifier.widthIn(max = 520.dp).heightIn(max = 380.dp).fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(others, key = { it.id }) { c ->
                            PersonLine(
                                name = c.name, photo = c.photo, subtitle = null, starred = false, selected = c.id in picked,
                                onOpen = {
                                    haptics.toggle(c.id !in picked)
                                    picked = if (c.id in picked) picked - c.id else picked + c.id
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                BoldButton(filled = picked.isNotEmpty(), onClick = {
                    adding = false
                    if (picked.isNotEmpty()) scope.launch { if (writer.setInGroup(id, picked, true)) haptics.done() }
                }) { Text(if (picked.isEmpty()) "Cancel" else "Add ${picked.size}") }
            }
        )
    }
    if (renaming) {
        val existing by androidx.compose.runtime.produceState(emptySet<String>(), label?.account) { value = label?.let { store.existingGroups(it.account) }.orEmpty() }
        GroupNameEditDialog(
            dialogTitle = "Rename",
            positiveButton = "Save",
            mGroupName = label?.title.orEmpty(),
            mIsInsert = false,
            mExistingGroups = existing,
            dismiss = { renaming = false },
            onGroupNameEditCompleted = { name -> scope.launch { writer.renameGroup(id, name) } }
        )
    }
    if (deleting) {
        ZoneAlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${label?.title ?: "this label"}?") },
            text = { Text("Its people stay in your contacts") },
            confirmButton = {
                BoldButton(filled = true, onClick = {
                    deleting = false
                    scope.launch {
                        if (writer.deleteGroup(id)) {
                            haptics.reject()
                            onBack()
                        }
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { QuietButton(onClick = { deleting = false }) { Text("Cancel") } }
        )
    }
}
